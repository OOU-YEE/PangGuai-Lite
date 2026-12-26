package com.lite.shower.ui.screens

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.DeviceStore
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette

/**
 * S04/S05 运行中：同一 Screen 仅随当前 Palette 重绘。
 * 页面只展示本地计时、设备名与出水口、免密自动结算说明、物理结束键兜底提示；不展示金额/订单号/状态码/SN 明细/日志。
 */
class RunningScreen(
    private val context: Context,
    private val deviceStore: DeviceStore
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "running_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val timerView = context.uiText(
        "00:00",
        DesignTokens.TEXT_SIZE_TIMER,
        bold = true,
        lineHeightDp = DesignTokens.SAMPLE_RUNNING_TIMER_LINE_HEIGHT,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    ).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val deviceNameView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_DEVICE_NAME,
        bold = true,
        lineHeightDp = 34f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
    private val outletView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY + 1f,
        lineHeightDp = 21f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textBody }
    )

    init {
        val header = PageHeaders.running(context, "淋浴进行中")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 32,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        content.addView(timerView, context.uiVlp(0))
        content.addView(
            context.uiText(
                "已用水时长（本地计时）",
                DesignTokens.TEXT_SIZE_BODY,
                lineHeightDp = 20f,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(4)
        )
        content.addView(deviceNameView, context.uiVlp(24))
        content.addView(outletView, context.uiVlp(4))
        content.addView(
            UiCards.textCard(
                context,
                "免密自动结算",
                "结束后按实际用水自动扣费，不预估当前费用。\n具体扣款明细以支付宝账单为准。"
            ),
            context.uiVlp(24)
        )
        content.addView(
            context.uiText(
                "远程结束未响应时，请长按设备机身的结束键",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(20)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        timerView.text = DisplayFormat.formatElapsed(state.elapsedMs ?: 0L)
        deviceNameView.text = DeviceDisplay.deviceName(deviceStore, state)
        outletView.text = DeviceDisplay.outletText(deviceStore, state)
    }
}

class SyncLostScreen(
    private val context: Context,
    private val deviceStore: DeviceStore
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "sync_lost_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val timerView = context.uiText(
        "本地已计时 00:00",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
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
        colorSlot = { it.textBody }
    )

    init {
        val header = PageHeaders.running(context, "状态同步中断")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 22,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.WARNING, "网络中断 · 本地计时继续", 0)
        content.addView(timerView, context.uiVlp(20))
        content.addView(deviceView, context.uiVlp(8))
        context.addCardBlock(content, 20) { card ->
            card.addView(
                context.uiText(
                    "断网不代表已停水",
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            card.addView(messageView, context.uiVlp(8))
        }
        content.addView(
            context.uiText(
                "网络恢复后将自动重新同步；如现场异常请立即结束热水或长按机身物理结束键。",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(18)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        timerView.text = "本地已计时 ${DisplayFormat.formatElapsed(state.elapsedMs ?: 0L)}"
        messageView.text = state.noticeMessage.ifBlank {
            "当前无法同步设备状态，本地计时继续。网络恢复后将自动重新同步；如现场异常请立即结束热水。"
        }
        deviceView.text = "${DeviceDisplay.deviceName(deviceStore, state)} · ${DeviceDisplay.outletText(deviceStore, state)}"
    }
}

class DeviceErrorScreen(
    private val context: Context,
    private val deviceStore: DeviceStore
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "device_error_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val timerView = context.uiText(
        "本地已计时 00:00",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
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
        colorSlot = { it.textBody }
    )

    init {
        val header = PageHeaders.running(context, "设备异常")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 22,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.DANGER, "设备上报异常", 0)
        content.addView(timerView, context.uiVlp(20))
        content.addView(deviceView, context.uiVlp(8))
        context.addCardBlock(content, 20) { card ->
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
        content.addView(
            context.uiText(
                statePhysicalHint(),
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(18)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        timerView.text = "本地已计时 ${DisplayFormat.formatElapsed(state.elapsedMs ?: 0L)}"
        messageView.text = state.noticeMessage.ifBlank {
            "设备异常提醒，请检查现场；可远程结束或长按机身物理结束键。"
        }
        deviceView.text = "${DeviceDisplay.deviceName(deviceStore, state)} · ${DeviceDisplay.outletText(deviceStore, state)}"
    }

    private fun statePhysicalHint(): String =
        "若现场仍在出水或远程结束未生效，请立即长按机身物理结束键"
}

class EndFailedScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val onRetryEnd: () -> Unit,
    private val onLeaveHomeKeepingClue: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "end_failed_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val timerView = context.uiText(
        "本地已计时 00:00",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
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
        colorSlot = { it.textBody }
    )

    init {
        val header = PageHeaders.running(context, "结束未成功")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 20,
            contentBottomPaddingDp = 110,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.DANGER, "远程结束未成功", 0)
        content.addView(timerView, context.uiVlp(20))
        content.addView(
            context.uiText(
                "本地计时仍保留",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(4)
        )
        content.addView(deviceView, context.uiVlp(10))
        context.addCardBlock(content, 20) { card ->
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
        content.addView(
            context.uiText(
                "返回主页不等于已停水；下次打开会先核实设备状态。",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(18)
        )
        content.addView(
            UiButtons.danger(context, "重试结束") { onRetryEnd() },
            context.uiVlp(14)
        )
        content.addView(
            UiButtons.secondary(context, "返回主页并留意现场水流") { onLeaveHomeKeepingClue() },
            context.uiVlp(10)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        timerView.text = "本地已计时 ${DisplayFormat.formatElapsed(state.elapsedMs ?: 0L)}"
        messageView.text = state.noticeMessage.ifBlank {
            "远程结束未成功，若现场仍在出水请立即长按机身物理结束键。"
        }
        deviceView.text = "${DeviceDisplay.deviceName(deviceStore, state)} · ${DeviceDisplay.outletText(deviceStore, state)}"
    }
}
