package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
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
import com.lite.shower.ui.components.UiBtnView
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 36 使用记录（订单列表，只读）：order/list pageSize=40、orderStatus=""、displayTag="004"。
 * 未登录/空态/失败态齐全；加载更多在途禁重复点击；二级页无 ControlBar。
 * 行规格按 design-system §7.1 定稿 Comp/OrderListRow 实现。
 */
class OrderListScreen(
    private val context: Context,
    private val tokenProvider: () -> String,
    private val scope: CoroutineScope,
    private val onBack: () -> Unit,
    private val onOpenLogin: () -> Unit,
    private val onOpenOrder: (OrderItemSummary) -> Unit,
    private val ordersSource: OrdersDataSource? = null,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "order_list_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val source: OrdersDataSource get() =
        OrdersDataSource.debugOverride() ?: ordersSource ?: QiekjOrdersDataSource(tokenProvider)
    private var ui = OrdersListUiState()
    private var started: Boolean = false
    private var disposed: Boolean = false
    private var lastTokenLoaded: String? = null
    private var loadMoreBtn: UiBtnView? = null
    private var requestGeneration: Int = 0

    override fun onShown() {
        disposed = false
    }

    override fun onRefresh() {
        val token = tokenProvider().trim()
        if (token != lastTokenLoaded) {
            started = false
        }
        if (!started) {
            started = true
            loadFirstPage()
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
            loadFirstPage()
        } else {
            rebuild()
        }
    }

    fun loadFirstPage() {
        val token = tokenProvider().trim()
        lastTokenLoaded = token
        requestGeneration++
        val gen = requestGeneration
        if (token.isEmpty()) {
            ui = OrdersListUiState()
            rebuild()
            return
        }
        ui = ui.copy(loadingInitial = true, errorMessage = null)
        rebuild()
        scope.launch {
            val res = try {
                source.orderList(1, OrdersLogic.PAGE_SIZE, "", OrdersLogic.DISPLAY_TAG_SHOWER)
            } catch (_: Exception) {
                null
            }
            if (disposed || gen != requestGeneration) return@launch
            ui = if (res != null && res.ok && res.data != null) {
                val raw = OrdersLogic.dedupeOrdersById(res.data.items)
                val merged = OrdersLogic.mergeAdditionalOrders(raw)
                OrdersLogic.pageActionResultCumulative(OrdersListUiState(), 1, res.data.rawCount, raw, merged)
            } else {
                OrdersLogic.firstPageFailureResult(
                    ui,
                    res?.errorMessage?.ifBlank { "加载失败，请稍后重试" } ?: "网络异常，请稍后重试"
                )
            }
            rebuild()
        }
    }

    fun loadMore() {
        if (!ui.canLoadMore || ui.loadingMore || ui.loadingInitial) return
        if (tokenProvider().isBlank()) return
        val requestedPage = ui.nextPage
        val gen = requestGeneration
        ui = ui.copy(loadingMore = true)
        rebuild()
        scope.launch {
            val res = try {
                source.orderList(requestedPage, OrdersLogic.PAGE_SIZE, "", OrdersLogic.DISPLAY_TAG_SHOWER)
            } catch (_: Exception) {
                null
            }
            if (disposed || gen != requestGeneration) return@launch
            if (res != null && res.ok && res.data != null) {
                ui = OrdersLogic.appendPage(ui, requestedPage, res.data.rawCount, res.data.items)
            } else {
                ui = ui.copy(loadingMore = false)
            }
            rebuild()
        }
    }

    private fun rebuild() {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "使用记录", onBack))
        val content = scaffold.content
        val nowMs = nowMsProvider()
        when {
            tokenProvider().isBlank() -> {
                buildStateCard(content, "登录后查看使用记录", "登录后可查看近一年淋浴使用记录与实付明细。", "去登录", true, onOpenLogin)
            }
            ui.loadingInitial && ui.items.isEmpty() -> {
                buildStateCard(content, "加载中…", "正在获取使用记录，请稍候。", null, false, null)
            }
            ui.errorMessage != null && ui.items.isEmpty() -> {
                buildStateCard(content, "加载失败", ui.errorMessage.orEmpty(), "重试", false) { loadFirstPage() }
            }
            ui.items.isEmpty() -> {
                val card = UiCards.card(context).apply { tag = "orders_empty_card" }
                card.addView(
                    context.uiText("暂无使用记录", DesignTokens.TEXT_SIZE_BODY, lineHeightDp = 22f, gravity = Gravity.CENTER, colorSlot = { it.textMuted }),
                    context.uiVlp(24)
                )
                card.addView(context.uiSpacer(24))
                content.addView(card, context.uiVlp(8))
            }
            else -> {
                val group = UiCards.group(context)
                group.tag = "orders_list_group"
                ui.items.forEachIndexed { index, item ->
                    val title = when {
                        item.machineName.isNotBlank() && item.outletText().isNotBlank() -> "${item.machineName} · ${item.outletText()}"
                        item.machineName.isNotBlank() -> item.machineName
                        else -> "淋浴订单"
                    }
                    val paid = OrdersLogic.formatMoney2(OrdersLogic.listPaidAmount(item))
                    val row = OrderWidgets.row(context).setContent(
                        title = title,
                        timeText = OrdersLogic.listTimeText(item.createTime),
                        amountText = "¥$paid",
                        amountPrefix = OrdersLogic.listAmountPrefix(item.orderStatus, item.orderType, item.createTime, nowMs),
                        statusText = OrdersLogic.listStatusText(item.orderStatus, item.orderType, item.createTime, nowMs),
                        emphasizeStatus = OrdersLogic.isUnpaidHighlighted(item.orderStatus, item.orderType, item.createTime, nowMs),
                        showDivider = index < ui.items.size - 1,
                        onRowClick = if (item.id.isNotBlank()) ({ onOpenOrder(item) }) else null
                    )
                    row.tag = "order_row_${item.id}"
                    group.addView(row)
                }
                content.addView(group, context.uiVlp(8))
                if (ui.canLoadMore) {
                    val btn = UiButtons.secondary(context, if (ui.loadingMore) "加载中…" else "加载更多") { loadMore() }
                    if (ui.loadingMore) btn.setBtnState(com.lite.shower.ui.components.BtnState.LOADING)
                    btn.tag = "orders_load_more_btn"
                    loadMoreBtn = btn
                    content.addView(btn, context.uiVlp(16))
                } else {
                    loadMoreBtn = null
                }
                if (OrdersLogic.shouldShowFooterHint(ui)) {
                    content.addView(
                        context.uiText(
                            OrdersLogic.TIMEOUT_FOOTER_TEXT,
                            DesignTokens.TEXT_SIZE_CAPTION,
                            gravity = Gravity.CENTER,
                            colorSlot = { it.textMuted }
                        ),
                        context.uiVlp(14)
                    )
                }
            }
        }
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun buildStateCard(
        content: LinearLayout,
        title: String,
        body: String,
        buttonText: String?,
        primaryButton: Boolean,
        action: (() -> Unit)?
    ) {
        val card = UiCards.card(context)
        card.tag = "orders_state_card"
        card.addView(
            context.uiText(title, DesignTokens.TEXT_SIZE_CARD_TITLE, bold = true, gravity = Gravity.CENTER, colorSlot = { it.textPrimary }),
            context.uiVlp(8)
        )
        if (body.isNotBlank()) {
            card.addView(
                context.uiText(body, DesignTokens.TEXT_SIZE_BODY, lineHeightDp = 21f, gravity = Gravity.CENTER, colorSlot = { it.textBody }),
                context.uiVlp(10)
            )
        }
        content.addView(card, context.uiVlp(12))
        if (buttonText != null && action != null) {
            val btn = if (primaryButton) UiButtons.primary(context, buttonText) { action() }
            else UiButtons.secondary(context, buttonText) { action() }
            btn.tag = if (primaryButton) "orders_go_login_btn" else "orders_retry_btn"
            content.addView(btn, context.uiVlp(8))
        }
    }
}
