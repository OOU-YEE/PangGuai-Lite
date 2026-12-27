package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.BuildConfig
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.DeviceStoreThemeBridge
import com.lite.shower.data.TokenStore
import com.lite.shower.data.PointsRepository
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.InfoRowView
import com.lite.shower.ui.components.ListRows
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.ThemeCards
import com.lite.shower.ui.components.ThemePreviewCard
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.components.UiSwitchView
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.InkDarkPalette
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.WarmStonePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

class SettingsScreen(
    private val context: Context,
    private val tokenStore: TokenStore,
    private val deviceStore: DeviceStore,
    private val onOpenAccount: () -> Unit,
    private val onOpenDevices: () -> Unit,
    private val onOpenAppearance: () -> Unit,
    private val onOpenGuide: () -> Unit,
    private val onOpenAbout: () -> Unit,
    private val onBack: () -> Unit,
    private val onAutoSignInChanged: ((Boolean) -> Unit)? = null
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "settings_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun onShown() {
        lastKey = ""
    }

    override fun render(state: SessionState) {
        val savedToken = tokenStore.loadToken()
        val tokenStatus = Phase4Logic.tokenStatusText(savedToken)
        val defaultName = deviceStore.defaultDevice()?.name ?: "未添加设备"
        val themeName = ThemeManager.current.displayName
        val version = BuildConfig.VERSION_NAME
        val autoSignIn = PointsRepository.autoSignInEnabled(context)
        val key = listOf(tokenStatus, defaultName, themeName, version, autoSignIn.toString()).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(tokenStatus, defaultName, themeName, version, autoSignIn)
    }

    private fun rebuild(tokenStatus: String, defaultName: String, themeName: String, version: String, autoSignIn: Boolean) {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "设置", onBack))
        val group = UiCards.group(context)
        group.addView(ListRows.settings(context, BasicIconType.USER, "登录", "短信验证码登录或 Token 导入", tokenStatus, true, onOpenAccount))
        val switchView = UiSwitchView(context).apply {
            tag = "auto_signin_switch"
            contentDescription = "自动签到"
            setChecked(autoSignIn, animate = false)
            onToggleRequest = { target ->
                PointsRepository.setAutoSignInEnabled(context, target)
                setChecked(target, animate = true)
                lastKey = ""
                onAutoSignInChanged?.invoke(target)
            }
        }
        val autoRow = ListRows.settings(
            ctx = context,
            icon = BasicIconType.CHECK,
            title = "自动签到",
            subtitle = "打开 App 时自动完成今日签到",
            showDivider = true,
            onClick = null
        ).apply {
            tag = "auto_signin_row"
            setActionView(switchView)
            setOnClickListener {
                if (switchView.isEnabled) switchView.performClick()
            }
        }
        group.addView(autoRow)
        group.addView(ListRows.settings(context, BasicIconType.DEVICE, "设备管理", "添加设备、切换默认与状态检测", defaultName, true, onOpenDevices))
        group.addView(ListRows.settings(context, BasicIconType.PALETTE, "外观", "浅色暖石 / 暗色墨玉", themeName, true, onOpenAppearance))
        group.addView(ListRows.settings(context, BasicIconType.GUIDE, "使用说明", "启动、出水与结束注意事项", null, true, onOpenGuide))
        group.addView(ListRows.settings(context, BasicIconType.INFO, "关于", "品牌与版本信息", version, false, onOpenAbout))
        scaffold.content.addView(group, context.uiVlp(8))
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}

class AppearanceScreen(
    private val context: Context,
    private val themeBridge: DeviceStoreThemeBridge,
    private val onBack: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "appearance_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lightCard: ThemePreviewCard? = null
    private var darkCard: ThemePreviewCard? = null

    override fun onShown() {
        refreshSelection()
    }

    private fun refreshSelection() {
        val currentId = ThemeManager.current.id
        lightCard?.setSelectedState(currentId == WarmStonePalette.id)
        darkCard?.setSelectedState(currentId == InkDarkPalette.id)
    }

    private fun selectPalette(palette: ThemePalette) {
        if (themeBridge.persistAndApply(palette.id)) {
            refreshSelection()
        }
    }

    override fun render(state: SessionState) {
        if (lightCard != null) {
            refreshSelection()
            return
        }
        rebuild()
    }

    private fun rebuild() {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "外观", onBack))
        val content = scaffold.content

        content.addView(UiCards.sectionHeader(context, "主题模式"), context.uiVlp(4))
        val cardsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        val warmCard = ThemeCards.previewCard(context, WarmStonePalette, ThemeManager.current.id == WarmStonePalette.id, ::selectPalette)
        val inkCard = ThemeCards.previewCard(context, InkDarkPalette, ThemeManager.current.id == InkDarkPalette.id, ::selectPalette)
        lightCard = warmCard
        darkCard = inkCard
        cardsRow.addView(
            warmCard,
            LinearLayout.LayoutParams(context.dp(DesignTokens.THEME_CARD_WIDTH), LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        cardsRow.addView(
            inkCard,
            LinearLayout.LayoutParams(context.dp(DesignTokens.THEME_CARD_WIDTH), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = context.dp(DesignTokens.THEME_CARD_GAP)
            }
        )
        content.addView(cardsRow, context.uiVlp(12))

        content.addView(UiCards.sectionHeader(context, "应用效果预览"), context.uiVlp(24))
        val liveRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        liveRow.addView(
            ThemeCards.livePreview(context, WarmStonePalette),
            LinearLayout.LayoutParams(context.dp(DesignTokens.THEME_LIVE_WIDTH), context.dp(DesignTokens.THEME_LIVE_HEIGHT))
        )
        liveRow.addView(
            ThemeCards.livePreview(context, InkDarkPalette),
            LinearLayout.LayoutParams(context.dp(DesignTokens.THEME_LIVE_WIDTH), context.dp(DesignTokens.THEME_LIVE_HEIGHT)).apply {
                marginStart = context.dp(DesignTokens.THEME_CARD_GAP)
            }
        )
        content.addView(liveRow, context.uiVlp(12))
        content.addView(
            context.uiText(
                "点击上方主题卡即可立即切换并保存偏好；重启 App 后保持所选主题。",
                DesignTokens.TEXT_SIZE_CAPTION,
                lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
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

class GuideScreen(
    private val context: Context,
    private val origin: Phase4Logic.GuideOrigin,
    private val onBackAction: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "guide_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var built: Boolean = false

    override fun onBack(): Boolean {
        onBackAction()
        return true
    }

    override fun render(state: SessionState) {
        if (built) return
        built = true
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "使用说明") { onBackAction() })
        val content = scaffold.content

        content.addView(UiCards.sectionHeader(context, "使用流程"), context.uiVlp(4))
        val flowGroup = UiCards.group(context)
        flowGroup.addView(
            ListRows.info(
                context, BasicIconType.DEVICE, "第一步：选择或扫码添加设备",
                "在首页确认默认设备与出水口，或在设备管理中添加并设为默认。", true,
                InfoRowView.RowHeightMode.STANDARD
            )
        )
        flowGroup.addView(
            ListRows.info(
                context, BasicIconType.SHIELD, "第二步：自动完成检查与定位",
                "点击「开始热水」后自动进行只读预检与现场定位，未通过时给出原因。", true,
                InfoRowView.RowHeightMode.STANDARD
            )
        )
        flowGroup.addView(
            ListRows.info(
                context, BasicIconType.DROPLET, "第三步：核对信息确认出水",
                "核对完整 SN、出水口、现场坐标与 method=15 免密说明后再确认启动。", true,
                InfoRowView.RowHeightMode.STANDARD
            )
        )
        flowGroup.addView(
            ListRows.info(
                context, BasicIconType.STOP, "第四步：结束后留意结算",
                "结束后按实际用水由支付宝免密结算，费用与结果以支付宝账单为准。", false,
                InfoRowView.RowHeightMode.STANDARD
            )
        )
        content.addView(flowGroup, context.uiVlp(12))

        content.addView(UiCards.sectionHeader(context, "遇到问题"), context.uiVlp(24))
        val helpGroup = UiCards.group(context)
        helpGroup.addView(
            ListRows.info(
                context, BasicIconType.STOP, "现场仍在出水怎么办",
                "立即点击底部「结束热水」远程结束，或直接长按机身物理结束键。",
                true, InfoRowView.RowHeightMode.NOTE
            )
        )
        helpGroup.addView(
            ListRows.info(
                context, BasicIconType.INFO, "结束结果与扣费口径",
                "远程结束受理不代表现场已停水，请以现场水流和支付宝账单为准。",
                true, InfoRowView.RowHeightMode.NOTE
            )
        )
        helpGroup.addView(
            ListRows.info(
                context, BasicIconType.SHIELD, "登录与 Token 说明",
                "Token 仅加密保存在本机；清除本地 Token 不会触发远程结束。",
                false, InfoRowView.RowHeightMode.NOTE
            )
        )
        content.addView(helpGroup, context.uiVlp(12))

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}

class AboutScreen(
    private val context: Context,
    private val onBack: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "about_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var built: Boolean = false

    override fun render(state: SessionState) {
        if (built) return
        built = true
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "关于", onBack))
        val content = scaffold.content

        val brandCard = UiCards.card(context).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        brandCard.addView(ThemeCards.brandMark(context, 52), LinearLayout.LayoutParams(context.dp(52), context.dp(52)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        brandCard.addView(
            context.uiText("月半Lite", DesignTokens.TEXT_SIZE_DEVICE_NAME, bold = true, lineHeightDp = 32f, gravity = Gravity.CENTER, colorSlot = { it.textPrimary }),
            context.uiVlp(14)
        )
        brandCard.addView(
            context.uiText("版本 ${BuildConfig.VERSION_NAME}", DesignTokens.TEXT_SIZE_BODY, gravity = Gravity.CENTER, colorSlot = { it.textMuted }),
            context.uiVlp(6)
        )
        content.addView(brandCard, context.uiVlp(8))

        content.addView(UiCards.sectionHeader(context, "说明"), context.uiVlp(24))
        val infoGroup = UiCards.group(context)
        infoGroup.addView(
            ListRows.info(context, BasicIconType.LOCK, "本地加密存储", "Token 经 Android Keystore 加密后保存在本机，界面仅显示加载状态与长度。", true)
        )
        infoGroup.addView(
            ListRows.info(context, BasicIconType.SHIELD, "日志脱敏", "运行与调试信息不展示 Token 明文，界面不放置原始日志抽屉。", true)
        )
        infoGroup.addView(
            ListRows.info(context, BasicIconType.DROPLET, "结算与扣费说明", "采用 method=15 支付宝免密结算，参考价非封顶价，实际扣费以支付宝账单为准。", false)
        )
        content.addView(infoGroup, context.uiVlp(12))

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}
