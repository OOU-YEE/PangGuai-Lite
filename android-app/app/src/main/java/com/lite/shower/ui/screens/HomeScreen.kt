package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.SavedDevice
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BtnCapsuleType
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.PointsWidgets
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.ThemeCards
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

data class HomeActions(
    val onOpenSettings: () -> Unit,
    val onOpenPoints: () -> Unit,
    val onOpenLogin: () -> Unit,
    val onOpenDevices: () -> Unit,
    val onAddDeviceScan: () -> Unit
)

/**
 * 01 常规主页 / 09 首启未添加设备态。
 * 页面只根据 DeviceStore.defaultDevice() 自动切换；不承载配置表单或扫码主入口（09 例外）。
 */
class HomeScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val hasToken: () -> Boolean,
    private val actions: HomeActions
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "home_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun render(state: SessionState) {
        val device = deviceStore.defaultDevice()
        val key = listOf(
            device?.sn.orEmpty(),
            device?.name.orEmpty(),
            device?.skuId.orEmpty(),
            device?.skuLabel.orEmpty(),
            device?.referencePrice.orEmpty(),
            device?.payment.orEmpty(),
            hasToken().toString(),
            state.noticeMessage
        ).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(device, state.noticeMessage)
    }

    private fun rebuild(device: SavedDevice?, noticeMessage: String) {
        rootView.removeAllViews()
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            bindPalette { p -> setBackgroundColor(p.pageBg) }
        }
        val statusText = if (hasToken()) "已登录" else "未登录"
        column.addView(
            PageHeaders.home(context, statusText, actions.onOpenSettings, actions.onOpenLogin),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(DesignTokens.HEIGHT_HEADER))
        )
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (device == null) gravity = Gravity.CENTER_HORIZONTAL
            val px = context.dp(DesignTokens.SPACING_PAGE_X)
            if (device == null) {
                setPadding(px, context.dp(96), px, context.dp(32))
            } else {
                setPadding(px, context.dp(16), px, context.dp(120))
            }
        }
        if (device == null) {
            buildFirstLaunch(content, noticeMessage)
        } else {
            buildHome(content, device, noticeMessage)
        }
        scroll.addView(
            content,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        column.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        rootView.addView(
            column,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun buildHome(content: LinearLayout, device: SavedDevice, noticeMessage: String) {
        val card = UiCards.card(context)
        card.tag = "home_device_card"
        val topLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topLine.addView(
            context.uiText(
                "当前默认设备",
                DesignTokens.TEXT_SIZE_CAPTION,
                lineHeightDp = 20f,
                colorSlot = { it.textBody }
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        topLine.addView(StatusWidgets.pill(context, StatusTone.SAGE, "待机 · 可启动"))
        card.addView(topLine)
        card.addView(
            context.uiText(
                device.name,
                DesignTokens.TEXT_SIZE_DEVICE_NAME,
                bold = true,
                lineHeightDp = 34f,
                colorSlot = { it.textPrimary }
            ),
            context.uiVlp(12)
        )
        val outlet = device.skuLabel.ifBlank { "默认出水口" }
        val payment = device.payment.ifBlank { "支付宝免密" }
        card.addView(
            context.uiText(
                "$outlet · $payment",
                DesignTokens.TEXT_SIZE_BODY + 1f,
                lineHeightDp = 21f,
                colorSlot = { it.textBody }
            ),
            context.uiVlp(8)
        )
        card.addView(
            context.uiDivider(),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(1)).apply {
                topMargin = context.dp(14)
            }
        )
        val largeFont = context.resources.configuration.fontScale >= 1.5f
        val bottomLine = LinearLayout(context).apply {
            orientation = if (largeFont) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        val snText = context.uiText(
            "设备编号 ${DisplayFormat.maskSn(device.sn)}",
            DesignTokens.TEXT_SIZE_CAPTION,
            colorSlot = { it.textBody }
        )
        val checkText = context.uiText(
            "启动前自动完成检查",
            DesignTokens.TEXT_SIZE_CAPTION,
            colorSlot = { it.textBody }
        )
        if (largeFont) {
            bottomLine.addView(
                snText,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = context.dp(10)
                }
            )
            bottomLine.addView(
                checkText,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = context.dp(4)
                }
            )
        } else {
            bottomLine.addView(
                snText,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    topMargin = context.dp(10)
                }
            )
            bottomLine.addView(
                checkText,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = context.dp(10)
                }
            )
        }
        card.addView(bottomLine)
        content.addView(card, context.uiVlp(0))

        val pointsCard = PointsWidgets.card(context).setContent(
            signedToday = false,
            pointsText = "—",
            approxAmountText = "约合 — 元",
            statusText = "暂未开通",
            signTitle = "积分与签到",
            signSubtitle = "积分服务将在后续版本接入",
            ctaText = "查看明细 ›",
            ctaType = BtnCapsuleType.SUBTLE,
            onCardClick = actions.onOpenPoints,
            onCtaClick = actions.onOpenPoints
        ).apply { tag = "home_points_card" }
        content.addView(pointsCard, context.uiVlp(14))

        if (noticeMessage.isNotBlank()) {
            context.addNoticeBlock(content, UiNoticeTone.NEUTRAL, noticeMessage, 14)
        }
    }

    private fun buildFirstLaunch(content: LinearLayout, noticeMessage: String) {
        content.addView(
            ThemeCards.brandMark(context, DesignTokens.SIZE_BRAND_MARK_FIRST_LAUNCH),
            context.centerVlp(0)
        )
        content.addView(
            context.uiText(
                "先绑定一台淋浴设备",
                DesignTokens.TEXT_SIZE_DEVICE_NAME,
                bold = true,
                lineHeightDp = 34f,
                gravity = Gravity.CENTER,
                colorSlot = { it.textPrimary }
            ),
            context.uiVlp(16)
        )
        content.addView(
            context.uiText(
                "扫码识别机身设备后保存为默认设备\n以后打开 App 即可直接开启热水",
                DesignTokens.TEXT_SIZE_BODY + 1f,
                lineHeightDp = 24f,
                gravity = Gravity.CENTER,
                colorSlot = { it.textBody }
            ),
            context.uiVlp(14)
        )
        val scanBtn = UiButtons.primary(context, "扫码添加设备") { actions.onAddDeviceScan() }
        scanBtn.tag = "first_launch_scan_btn"
        content.addView(scanBtn, context.uiVlp(44))
        content.addView(
            context.uiText(
                "也可在「设置 → 设备管理」手动输入编号添加",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(14)
        )
        if (noticeMessage.isNotBlank()) {
            context.addNoticeBlock(content, UiNoticeTone.NEUTRAL, noticeMessage, 16)
        }
    }
}
