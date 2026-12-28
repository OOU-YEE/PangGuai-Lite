package com.lite.shower.ui.screens

import android.content.Context
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.OrdersDataSource
import com.lite.shower.data.QiekjOrdersDataSource
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.ListRows
import com.lite.shower.ui.components.OrderWidgets
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 37 订单详情（只读）：POST order/detail(orderId)。
 * 不放任何去支付/取消/删除/联系商家/故障上报/再次启动按钮，不展示完整 SN（仅尾 5 位星号掩码）。
 */
class OrderDetailScreen(
    private val context: Context,
    private val orderId: String,
    private val orderNo: String = "",
    private val tokenProvider: () -> String,
    private val scope: CoroutineScope,
    private val onBack: () -> Unit,
    private val ordersSource: OrdersDataSource? = null,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "order_detail_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val source: OrdersDataSource get() =
        OrdersDataSource.debugOverride() ?: ordersSource ?: QiekjOrdersDataSource(tokenProvider)
    private var detail: OrderDetailSummary? = null
    private var loading: Boolean = false
    private var errorMessage: String? = null
    private var started: Boolean = false
    private var disposed: Boolean = false
    private var requestGeneration: Int = 0

    override fun onShown() {
        disposed = false
    }

    override fun onRefresh() {
        if (!started) {
            started = true
            loadDetail()
        }
    }

    override fun onDispose() {
        disposed = true
        requestGeneration++
    }

    override fun render(state: SessionState) {
        disposed = false
        if (!started) {
            started = true
            loadDetail()
        }
    }

    fun loadDetail() {
        val gen = ++requestGeneration
        loading = true
        errorMessage = null
        rebuild()
        scope.launch {
            val res = try {
                source.orderDetail(orderId, orderNo)
            } catch (_: Exception) {
                null
            }
            if (disposed || gen != requestGeneration) return@launch
            loading = false
            if (res != null && res.ok && res.data != null) {
                detail = res.data
            } else {
                detail = null
                errorMessage = res?.errorMessage?.ifBlank { "加载失败，请稍后重试" } ?: "网络异常，请稍后重试"
            }
            rebuild()
        }
    }


    private fun rebuild() {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "订单详情", onBack))
        val content = scaffold.content
        val d = detail
        when {
            loading && d == null -> {
                content.addView(UiCards.textCard(context, "加载中…", "正在获取订单详情，请稍候。"), context.uiVlp(8))
            }
            errorMessage != null && d == null -> {
                val card = UiCards.card(context)
                card.addView(
                    context.uiText("加载失败", DesignTokens.TEXT_SIZE_CARD_TITLE, bold = true, colorSlot = { it.textPrimary }),
                    context.uiVlp(0)
                )
                card.addView(
                    context.uiText(errorMessage.orEmpty(), DesignTokens.TEXT_SIZE_BODY, lineHeightDp = 21f, colorSlot = { it.textBody }),
                    context.uiVlp(10)
                )
                val retry = UiButtons.secondary(context, "重试") { loadDetail() }
                retry.tag = "order_detail_retry_btn"
                card.addView(retry, context.uiVlp(16))
                content.addView(card, context.uiVlp(8))
            }
            d != null -> buildDetail(content, d)
        }
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun buildDetail(content: LinearLayout, d: OrderDetailSummary) {
        val nowMs = nowMsProvider()
        val statusBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = "order_status_area"
            setPadding(context.dp(4), 0, context.dp(4), 0)
        }
        val status = OrdersLogic.detailStatusText(d.orderStatus, d.orderType, d.createTime, nowMs)
        val desc = if (d.commissionTrade) {
            "特殊计费订单，实际费用以支付宝账单为准"
        } else {
            OrdersLogic.detailStatusDescription(d.orderStatus, d.orderType, d.createTime, nowMs)
        }
        statusBox.addView(
            context.uiText(status, DesignTokens.TEXT_SIZE_HEADER_TITLE, bold = true, lineHeightDp = 26f, colorSlot = { it.textPrimary }),
            context.uiVlp(0)
        )
        statusBox.addView(
            context.uiText(desc, DesignTokens.TEXT_SIZE_CAPTION, lineHeightDp = 18f, colorSlot = { it.textMuted }),
            context.uiVlp(2)
        )
        content.addView(statusBox, context.uiVlp(8))

        val amountCard = UiCards.card(context).apply { tag = "order_amount_card" }
        amountCard.addView(
            context.uiText("实付金额", DesignTokens.TEXT_SIZE_CAPTION, colorSlot = { it.textMuted }),
            context.uiVlp(0)
        )
        amountCard.addView(
            context.uiText("¥${OrdersLogic.detailPaidText(d)}", DesignTokens.POINTS_NUMBER_TEXT_SIZE, bold = true, lineHeightDp = 34f, colorSlot = { it.textPrimary }),
            context.uiVlp(4)
        )
        amountCard.addView(
            OrderWidgets.amountRow(context, "订单总额", "¥${OrdersLogic.formatMoney2(OrdersLogic.detailTotalAmount(d))}"),
            context.uiVlp(8)
        )
        val integralDiscount = OrdersLogic.integralDiscountAmount(d)
        if (integralDiscount.signum() > 0) {
            amountCard.addView(
                OrderWidgets.amountRow(context, "积分抵扣", "−¥${OrdersLogic.formatMoney2(integralDiscount)}").apply { tag = "order_amount_integral_discount" },
                context.uiVlp(0)
            )
        }
        val paymentDiscount = OrdersLogic.parseAmount(d.paymentDiscountPrice)
        if (paymentDiscount.signum() > 0) {
            amountCard.addView(
                OrderWidgets.amountRow(context, "支付优惠", "−¥${OrdersLogic.formatMoney2(paymentDiscount)}"),
                context.uiVlp(0)
            )
        }
        val otherDiscount = OrdersLogic.parseAmount(d.discountPrice)
        if (otherDiscount.signum() > 0) {
            amountCard.addView(
                OrderWidgets.amountRow(context, "优惠", "−¥${OrdersLogic.formatMoney2(otherDiscount)}"),
                context.uiVlp(0)
            )
        }
        if (d.commissionTrade) {
            amountCard.addView(
                context.uiText("特殊计费订单：展示原始金额字段，实际费用以支付宝账单为准", DesignTokens.TEXT_SIZE_CAPTION, lineHeightDp = 18f, colorSlot = { it.textMuted }),
                context.uiVlp(10)
            )
        }
        content.addView(amountCard, context.uiVlp(16))

        content.addView(UiCards.sectionHeader(context, "订单信息"), context.uiVlp(24))
        val infoGroup = UiCards.group(context)
        infoGroup.tag = "order_info_group"
        val items = OrdersLogic.detailInfoRows(d)
        items.forEachIndexed { index, item ->
            val icon = when (item.label) {
                "设备名称" -> BasicIconType.DEVICE
                "出水口" -> BasicIconType.DROPLET
                "设备编号" -> BasicIconType.SHIELD
                "订单编号" -> BasicIconType.DOC
                "支付信息" -> BasicIconType.CHECK
                else -> BasicIconType.CLOCK
            }
            val row = ListRows.info(
                context,
                icon,
                item.label,
                item.value,
                showDivider = index < items.size - 1
            )
            row.tag = "order_info_${item.label}"
            infoGroup.addView(row)
        }
        content.addView(infoGroup, context.uiVlp(12))

        content.addView(
            context.uiText("只读订单详情 · 实际扣费与退款以支付宝账单为准", DesignTokens.TEXT_SIZE_CAPTION, lineHeightDp = 18f, colorSlot = { it.textMuted }),
            context.uiVlp(8)
        )
    }
}
