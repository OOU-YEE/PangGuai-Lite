package com.lite.shower.ui.screens

import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.components.UiInputView
import com.lite.shower.ui.components.UiInputs
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 07 SnInputScreen(mode=START)：仅启动预检（08 → 11A/11 → D2），无保存默认按钮。
 * 07A SnInputScreen(mode=ADD)：只读预检（08A → 11B → 保存默认回 01），取消回来源 09 或 33。
 */
class SnInputScreen(
    private val context: Context,
    val mode: FlowMode,
    initialSn: String = "",
    private val onBackClick: () -> Unit,
    private val onSubmitSn: (String, FlowMode) -> Unit
) : Screen {
    init {
        require(mode == FlowMode.NORMAL_START || mode == FlowMode.ADD_DEVICE)
    }

    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = if (mode == FlowMode.ADD_DEVICE) "sn_input_add_screen" else "sn_input_start_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var built = false
    private val snInput: UiInputView = UiInputs.sn(context, "请输入 15 位设备 SN").apply {
        tag = "sn_input_field"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        imeOptions = EditorInfo.IME_ACTION_DONE
        if (initialSn.isNotBlank()) setText(initialSn)
    }

    override fun onBack(): Boolean {
        onBackClick.invoke()
        return true
    }

    fun currentSn(): String = snInput.text?.toString().orEmpty()

    override fun render(state: SessionState) {
        if (built) return
        built = true
        val isAdd = mode == FlowMode.ADD_DEVICE
        val title = if (isAdd) "手动添加设备" else "手动输入 SN"
        val scaffold = context.buildPageScaffold(
            PageHeaders.subPage(context, title) { onBackClick.invoke() },
            bottomButton = UiButtons.primary(
                context,
                if (isAdd) "只读预检并保存" else "开始预检"
            ) {
                submit()
            }.apply { tag = "sn_input_submit_btn" }
        )
        val content = scaffold.content
        val card = UiCards.card(context)
        card.addView(
            context.uiText(
                if (isAdd) "输入机身标签上的设备编号，先进行只读预检。" else "输入机身标签上的设备编号，预检通过后进入启动确认。",
                DesignTokens.TEXT_SIZE_CARD_BODY,
                lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_BODY,
                colorSlot = { it.textBody }
            )
        )
        card.addView(snInput, context.uiVlp(14))
        content.addView(card, context.uiVlp(8))

        context.addNoticeBlock(
            content,
            UiNoticeTone.NEUTRAL,
            if (isAdd) {
                "预检通过后需在下一页确认保存才会写入本机设备列表；未确认前不会保存或设为默认，全程不发起出水。"
            } else {
                "此入口仅用于启动前预检，不会保存默认设备。添加设备请从「设备管理」或首启引导进入。"
            },
            14
        )
        content.addView(
            UiButtons.secondary(context, if (isAdd) "取消添加" else "返回") { onBackClick.invoke() },
            context.uiVlp(10)
        )

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun submit() {
        val sn = currentSn().trim()
        if (!Regex("^[A-Za-z0-9]{6,32}$").matches(sn)) {
            android.widget.Toast.makeText(context, "请输入有效的设备 SN（6–32 位字母或数字）", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        onSubmitSn(sn, mode)
    }
}

/**
 * 08 / 08A 手输或添加链预检中态：无定时跳页，完全由真实预检接口状态驱动，返回取消协程并清临时数据。
 */
class SnPrecheckLoadingScreen(
    private val context: Context,
    private val flowMode: FlowMode,
    private val onCancelBack: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = if (flowMode == FlowMode.ADD_DEVICE) "precheck_add_loading_screen" else "precheck_manual_loading_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var built = false
    private var lastSn = ""

    override fun onBack(): Boolean {
        onCancelBack()
        return true
    }

    override fun render(state: SessionState) {
        if (built && state.sn == lastSn) return
        built = true
        lastSn = state.sn
        rootView.removeAllViews()
        val isAdd = flowMode == FlowMode.ADD_DEVICE
        val scaffold = context.buildPageScaffold(
            PageHeaders.subPage(context, if (isAdd) "添加设备预检中" else "正在预检") { onCancelBack() },
            contentTopPaddingDp = 28,
            centerContent = true
        )
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.WARNING, if (isAdd) "正在执行只读预检" else "正在预检设备", 0)
        content.addView(
            context.heroTitle(if (isAdd) "正在读取设备信息" else "正在检查设备状态"),
            context.uiVlp(24)
        )
        content.addView(
            context.heroBody(
                "预检完成后将自动展示结果，请稍候…\n本页不会自动定时跳转，也不会发起解锁。"
            ),
            context.uiVlp(12)
        )
        if (state.sn.isNotBlank()) {
            content.addView(
                context.uiText(
                    "设备编号 ${DisplayFormat.maskSn(state.sn)}",
                    DesignTokens.TEXT_SIZE_BODY,
                    gravity = Gravity.CENTER,
                    colorSlot = { it.textMuted }
                ),
                context.uiVlp(18)
            )
        }
        content.addView(
            UiButtons.secondary(context, "取消预检并返回") { onCancelBack() },
            context.uiVlp(28)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}
