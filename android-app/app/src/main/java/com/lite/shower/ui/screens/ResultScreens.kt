package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette

class EndedScreen(private val context: Context) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "ended_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val durationView = context.uiText(
        "本次时长 00:00",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )
    private val noticeHolder = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        val header = PageHeaders.running(context, "用水已结束")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 30,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.SAGE, "用水已结束", 0)
        content.addView(durationView, context.uiVlp(22))
        context.addCardBlock(content, 22) { card ->
            card.addView(
                context.uiText(
                    "免密将自动结算",
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            card.addView(
                context.uiText(
                    "根据设备状态同步：用水已结束，免密将自动结算，具体扣款以支付宝账单为准。请现场确认已停止出水。",
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                ),
                context.uiVlp(8)
            )
        }
        content.addView(noticeHolder, context.uiVlp(0))
        content.addView(
            context.uiText(
                "请现场确认水流已停止；如仍在出水请立即长按机身物理结束键。",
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
        durationView.text = "本次时长 ${DisplayFormat.formatElapsed(state.elapsedMs ?: 0L)}"
        noticeHolder.removeAllViews()
        if (state.noticeMessage.isNotBlank()) {
            context.addNoticeBlock(noticeHolder, UiNoticeTone.NEUTRAL, state.noticeMessage, 14)
        }
    }
}

class RemoteEndAcceptedScreen(private val context: Context) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "remote_end_accepted_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val durationView = context.uiText(
        "本次时长 00:00",
        DesignTokens.TEXT_SIZE_BIG_STAGE,
        bold = true,
        lineHeightDp = 42f,
        gravity = Gravity.CENTER,
        colorSlot = { it.textPrimary }
    )

    init {
        val header = PageHeaders.running(context, "结束请求已受理")
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 30,
            contentBottomPaddingDp = 120,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.WARNING, "请求已受理 · 请现场确认", 0)
        content.addView(durationView, context.uiVlp(22))
        context.addCardBlock(content, 22) { card ->
            card.addView(
                context.uiText(
                    "请现场确认已停止出水",
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            card.addView(
                context.uiText(
                    "远程结束请求已受理，实际停水以现场水流为准；若仍在出水请长按机身物理结束键。实际扣款以支付宝账单为准。",
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                ),
                context.uiVlp(8)
            )
        }
        content.addView(
            context.uiText(
                "本页不会自动跳转，请确认现场后再返回主页。",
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
        durationView.text = "本次时长 ${DisplayFormat.formatElapsed(state.elapsedMs ?: 0L)}"
    }
}
