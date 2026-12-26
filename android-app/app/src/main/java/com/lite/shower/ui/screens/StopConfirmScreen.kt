package com.lite.shower.ui.screens

import android.content.Context
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.DeviceStore
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette

/**
 * 27A 紧急停水确认（本阶段简化版）：只读预检识别出 goodsId 后，直接进入 D4，绝不经过 D2。
 */
class StopConfirmScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val onOpenRemoteEnd: () -> Unit,
    private val onResetHome: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "stop_confirm_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val snView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
        colorSlot = { it.textPrimary }
    )
    private val outletView = context.uiText(
        "",
        DesignTokens.TEXT_SIZE_BODY,
        lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
        colorSlot = { it.textBody }
    )

    init {
        val header = PageHeaders.running(context, "确认停止当前设备")
        val bottom = UiButtons.danger(context, "直接远程结束当前设备") { onOpenRemoteEnd() }
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = bottom,
            contentTopPaddingDp = 20,
            contentBottomPaddingDp = 110,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.WARNING, "停水模式 · 不进入启动确认", 0)
        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    "当前设备",
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            card.addView(snView, context.uiVlp(10))
            card.addView(outletView, context.uiVlp(6))
        }
        context.addNoticeBlock(
            content,
            UiNoticeTone.WARNING,
            "将直接进入远程结束确认，不会发起启动或解锁。请现场确认水流，必要时长按机身物理结束键。",
            14
        )
        content.addView(
            UiButtons.secondary(context, "返回主页") { onResetHome() },
            context.uiVlp(14)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    override fun render(state: SessionState) {
        snView.text = if (state.sn.isBlank()) "设备 SN：未识别" else "设备 SN：${state.sn}"
        outletView.text = "出水口：${DeviceDisplay.outletText(deviceStore, state)}（${state.skuId.ifBlank { "未识别" }}）"
    }
}
