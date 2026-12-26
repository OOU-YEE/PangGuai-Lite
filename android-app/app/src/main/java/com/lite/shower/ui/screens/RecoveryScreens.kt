package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette

class RecoveryVerifyingScreen(private val context: Context) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "recovery_verifying_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val deviceView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        gravity = Gravity.CENTER,
        colorSlot = { it.textMuted }
    )

    init {
        val header = PageHeaders.running(context, "正在核实设备状态")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 60,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.NEUTRAL, "正在核实", 0)
        content.addView(
            context.heroTitle("正在核实设备状态"),
            context.uiVlp(24)
        )
        content.addView(
            context.heroBody("正在向服务端查询设备当前状态，请稍候…\n未确认前不会直接显示为用水中。"),
            context.uiVlp(10)
        )
        content.addView(deviceView, context.uiVlp(18))
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        deviceView.text = if (state.sn.isBlank()) "" else "设备 ${DisplayFormat.maskSn(state.sn)}"
    }
}

class RecoveryUnconfirmedScreen(
    private val context: Context,
    private val onRetryRecovery: () -> Unit,
    private val onStopScan: () -> Unit,
    private val onOpenLogin: () -> Unit,
    private val onLeaveHomeKeepingClue: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "recovery_unconfirmed_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val messageView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
        colorSlot = { it.textBody }
    )
    private val deviceView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        gravity = Gravity.CENTER,
        colorSlot = { it.textMuted }
    )
    private val loginHolder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        val header = PageHeaders.running(context, "设备状态待确认")
        val bottom = UiButtons.primary(context, "重新核实") { onRetryRecovery() }
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = bottom,
            contentTopPaddingDp = 20,
            contentBottomPaddingDp = 110,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.DANGER, "尚未确认", 0)
        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    "请立即检查现场水流",
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            card.addView(messageView, context.uiVlp(8))
        }
        content.addView(deviceView, context.uiVlp(14))
        content.addView(loginHolder, context.uiVlp(0))
        content.addView(
            UiButtons.secondary(context, "扫码重扫停水") { onStopScan() },
            context.uiVlp(14)
        )
        content.addView(
            UiButtons.secondary(context, "返回主页") { onLeaveHomeKeepingClue() },
            context.uiVlp(10)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        messageView.text = state.noticeMessage.ifBlank {
            "暂时无法确认设备状态。未确认不代表未出水；请立即检查现场，必要时长按机身物理结束键。"
        }
        deviceView.text = if (state.sn.isBlank()) "" else "设备 ${DisplayFormat.maskSn(state.sn)}"
        loginHolder.removeAllViews()
        if (state.loginRequired || state.recoveryNeedsLogin) {
            context.addNoticeBlock(
                loginHolder,
                UiNoticeTone.WARNING,
                "登录状态可能已失效，无法查询设备状态。",
                14
            )
            loginHolder.addView(
                UiButtons.secondary(context, "去登录") { onOpenLogin() },
                context.uiVlp(10)
            )
        }
    }
}
