package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.DeviceStore
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette

class CheckingScreen(private val context: Context) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "checking_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun render(state: SessionState) {
        val key = listOf(
            state.stage.name,
            state.d2Visible.toString(),
            state.sn,
            state.skuId,
            (state.precheckResult != null).toString(),
            state.location != null
        ).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(state)
    }

    private fun rebuild(state: SessionState) {
        rootView.removeAllViews()
        val title = if (state.d2Visible) "确认出水口" else "正在检查"
        val header = PageHeaders.running(context, title)
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 28,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        val passed = state.d2Visible || state.precheckResult != null
        context.addCenteredPill(
            content,
            if (state.d2Visible) StatusTone.SAGE else StatusTone.WARNING,
            if (state.d2Visible) "检查已通过" else "正在检查设备与定位",
            0
        )
        val activeIndex = when {
            state.d2Visible -> 2
            state.precheckResult != null -> 1
            else -> 0
        }
        content.addView(
            StatusWidgets.steps(
                context,
                listOf("检查设备", "现场定位", "出水确认"),
                activeIndex = activeIndex,
                completedCount = activeIndex
            ),
            context.centerVlp(26)
        )
        content.addView(
            context.heroTitle(
                if (state.d2Visible) "请确认出水口与现场信息" else "正在检查设备与定位"
            ),
            context.uiVlp(28)
        )
        content.addView(
            context.heroBody(
                if (state.d2Visible) {
                    "确认弹窗会展示完整设备与定位信息，确认后才会发起启动。"
                } else if (passed) {
                    "设备信息已读取，正在获取现场定位，请稍候…"
                } else {
                    "正在读取设备信息并获取现场定位，请稍候…"
                }
            ),
            context.uiVlp(10)
        )
        if (state.sn.isNotBlank()) {
            content.addView(
                context.uiText(
                    "设备 ${DisplayFormat.maskSn(state.sn)}",
                    DesignTokens.TEXT_SIZE_BODY,
                    gravity = Gravity.CENTER,
                    colorSlot = { it.textMuted }
                ),
                context.uiVlp(20)
            )
        }
        content.addView(
            context.uiText(
                "只读预检不产生费用",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(14)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}

class ConfirmingScreen(
    private val context: Context,
    private val deviceStore: DeviceStore
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "confirming_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val header = PageHeaders.running(context, "正在启动")
    private val pill = StatusWidgets.pill(context, StatusTone.WARNING, "正在提交启动指令")
    private val bodyTitle = context.heroTitle("正在远程解锁下单…")
    private val progressView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
    private val deviceView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        gravity = Gravity.CENTER,
        colorSlot = { it.textBody }
    )
    private val captionView = context.uiText(
        "等待确认期间，可随时使用底部「结束热水」；取消弹窗不会重置轮询。",
        DesignTokens.TEXT_SIZE_CAPTION,
        gravity = Gravity.CENTER,
        colorSlot = { it.textMuted }
    )

    init {
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 36,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        content.addView(pill, context.centerVlp(0))
        content.addView(
            StatusWidgets.steps(
                context,
                listOf("检查设备", "现场定位", "出水确认"),
                activeIndex = 2,
                completedCount = 2
            ),
            context.centerVlp(26)
        )
        content.addView(bodyTitle, context.uiVlp(28))
        content.addView(progressView, context.uiVlp(14))
        content.addView(deviceView, context.uiVlp(14))
        content.addView(captionView, context.uiVlp(22))
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        when (state.stage) {
            SessionStage.UNLOCKING -> {
                pill.setStatus(StatusTone.WARNING, "正在提交启动指令")
                bodyTitle.text = "正在远程解锁下单…"
                progressView.text = "请勿重复点击启动"
            }
            SessionStage.CONFIRMING -> {
                pill.setStatus(StatusTone.SAGE, "等待出水确认")
                bodyTitle.text = "解锁请求已受理，正在确认设备出水"
                progressView.text = "出水确认 ${state.confirmAttempt.coerceAtLeast(0)}/15"
            }
            SessionStage.UNLOCK_FAILED -> {
                pill.setStatus(StatusTone.DANGER, "启动未成功")
                bodyTitle.text = "请查看失败原因"
                progressView.text = "启动未完成"
            }
            else -> Unit
        }
        val name = DeviceDisplay.deviceName(deviceStore, state)
        val outlet = DeviceDisplay.outletText(deviceStore, state)
        deviceView.text = "$name · $outlet"
    }
}

class TimeoutScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val onRetryStart: () -> Unit,
    private val onLeaveHomeKeepingClue: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "timeout_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val header = PageHeaders.running(context, "未确认出水")
    private val timerView = context.uiText(
        "本地已计时 00:00",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
    private val deviceView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        gravity = Gravity.CENTER,
        colorSlot = { it.textBody }
    )

    init {
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 20,
            contentBottomPaddingDp = 110,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.WARNING, "未确认 ≠ 未出水", 0)
        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    "未收到设备出水确认，设备可能仍在启动或已经出水，请立即检查现场水流。",
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                )
            )
        }
        content.addView(timerView, context.uiVlp(22))
        content.addView(deviceView, context.uiVlp(10))
        content.addView(
            context.uiText(
                "再次尝试启动会重新弹出启动确认，不会直接下发指令。",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(18)
        )
        content.addView(
            UiButtons.secondary(context, "再次尝试启动") { onRetryStart() },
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
        deviceView.text = "${DeviceDisplay.deviceName(deviceStore, state)} · ${DeviceDisplay.outletText(deviceStore, state)}"
    }
}
