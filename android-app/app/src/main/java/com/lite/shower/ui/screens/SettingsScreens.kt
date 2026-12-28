package com.lite.shower.ui.screens

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.net.toUri
import com.lite.shower.BuildConfig
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.DeviceStoreThemeBridge
import com.lite.shower.data.DownloadOutcome
import com.lite.shower.data.HttpUpdateDataSource
import com.lite.shower.data.TokenReadCache
import com.lite.shower.data.TokenStore
import com.lite.shower.data.UpdateCheckResult
import com.lite.shower.data.UpdateDataSource
import com.lite.shower.data.UpdateInstaller
import com.lite.shower.data.PointsRepository
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.BtnState
import com.lite.shower.ui.components.InfoRowView
import com.lite.shower.ui.components.ListRows
import com.lite.shower.ui.components.ModalController
import com.lite.shower.ui.components.ModalShellView
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.SettingsRowView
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.io.File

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
        val savedToken = TokenReadCache.load(context, tokenStore)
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
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        cardsRow.addView(
            inkCard,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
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
            LinearLayout.LayoutParams(0, context.dp(DesignTokens.THEME_LIVE_HEIGHT), 1f)
        )
        liveRow.addView(
            ThemeCards.livePreview(context, InkDarkPalette),
            LinearLayout.LayoutParams(0, context.dp(DesignTokens.THEME_LIVE_HEIGHT), 1f).apply {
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
    private val scope: CoroutineScope,
    private val onToast: (String) -> Unit,
    private val onBack: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "about_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var built: Boolean = false
    private var updateRow: SettingsRowView? = null
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var checkInFlight: Boolean = false
    private var downloadInFlight: Boolean = false
    private var downloadSeq: Long = 0L
    private val modal = ModalController(context)

    override fun onDispose() {
        checkJob?.cancel()
        downloadJob?.cancel()
        downloadInFlight = false
        modal.dismissAll(notifyCallback = false)
    }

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

        content.addView(UiCards.sectionHeader(context, "更新"), context.uiVlp(24))
        val updateGroup = UiCards.group(context)
        val row = ListRows.settings(
            context,
            BasicIconType.INFO,
            "检查更新",
            "从 GitHub Releases 获取最新版本",
            UpdateLogic.idleStatusText(BuildConfig.VERSION_NAME),
            false
        ) { startCheck() }
        row.tag = "about_check_update"
        updateRow = row
        updateGroup.addView(row)
        content.addView(updateGroup, context.uiVlp(12))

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

    private fun setStatus(text: String) {
        val view = updateRow?.statusView ?: return
        view.text = text
        if (view.visibility != View.VISIBLE) view.visibility = View.VISIBLE
    }

    private fun startCheck() {
        if (checkInFlight) return
        checkInFlight = true
        setStatus(UpdateLogic.STATUS_CHECKING)
        checkJob?.cancel()
        checkJob = scope.launch {
            val source = UpdateDataSource.debugOverride() ?: HttpUpdateDataSource(context.applicationContext)
            val result = try {
                source.fetchLatest()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                UpdateCheckResult.Failure(UpdateLogic.UpdateFailureKind.UNKNOWN, e.message ?: "")
            } finally {
                checkInFlight = false
            }
            when (result) {
                is UpdateCheckResult.Success -> handleRelease(result.release)
                is UpdateCheckResult.Failure -> {
                    setStatus(UpdateLogic.STATUS_FAILED)
                    val text = UpdateLogic.failureText(result.kind)
                    onToast("$text，可到浏览器下载")
                    showBrowserFallbackDialog("检查更新失败", null, text)
                }
            }
        }
    }

    private fun handleRelease(release: UpdateLogic.ReleaseInfo) {
        val local = BuildConfig.VERSION_NAME
        when (UpdateLogic.decideUpdate(release.tagName, local)) {
            UpdateLogic.UpdateDecision.IGNORE -> {
                setStatus(UpdateLogic.idleStatusText(local))
            }
            UpdateLogic.UpdateDecision.LATEST -> {
                setStatus(UpdateLogic.STATUS_LATEST)
                onToast("已是最新版本 v$local")
            }
            UpdateLogic.UpdateDecision.NEWER -> {
                setStatus(UpdateLogic.STATUS_NEWER)
                showNewVersionDialog(release)
            }
        }
    }

    private fun showNewVersionDialog(release: UpdateLogic.ReleaseInfo) {
        val shell = ModalShellView(context).configureShell("发现新版本", showCloseButton = false)
        val urlAllowed = release.hasApk && UpdateLogic.isAllowedDownloadUrl(release.apkUrl.orEmpty())
        val canDownload = urlAllowed && !release.digestInvalid
        val lines = mutableListOf(
            "最新版本：${release.tagName}",
            "当前版本：v${BuildConfig.VERSION_NAME}"
        )
        if (release.hasApk) lines.add("安装包：${UpdateLogic.formatSize(release.apkSize)}")
        if (canDownload && release.apkSha256 == null) {
            lines.add("未提供校验值，安装前请自行确认来源")
        }
        shell.addSlotView(ModalShellView.paramCard(context, lines))
        val notes = UpdateLogic.releaseNotesPreview(release.notes)
        if (notes.isNotBlank()) {
            shell.addSlotView(
                context.uiText(
                    notes,
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = 22f,
                    colorSlot = { it.textBody }
                )
            )
        }
        if (canDownload) {
            shell.setButtons(
                leftText = "稍后",
                rightText = "下载更新",
                onLeft = { modal.dismissAll(notifyCallback = false) },
                onRight = {
                    if (!downloadInFlight) {
                        modal.dismissAll(notifyCallback = false)
                        startDownload(release)
                    }
                }
            )
        } else {
            val note = when {
                !release.hasApk -> "该版本未提供可安装的 APK，请到 GitHub Releases 页面下载。"
                release.digestInvalid -> "安装包校验值格式无效，为安全起见请到 GitHub Releases 页面下载。"
                else -> "安装包下载地址不受信任，请到 GitHub Releases 页面下载。"
            }
            shell.addSlotView(
                UiCards.accentNote(context, note)
            )
            shell.setButtons(
                leftText = "关闭",
                rightText = "打开下载页",
                onLeft = { modal.dismissAll(notifyCallback = false) },
                onRight = {
                    modal.dismissAll(notifyCallback = false)
                    openBrowser(release.htmlUrl)
                }
            )
        }
        modal.showDialog(shell, cancelable = true, kind = "app_update", onCancel = { modal.dismissAll(notifyCallback = false) })
    }

    private fun startDownload(release: UpdateLogic.ReleaseInfo) {
        if (downloadInFlight) return
        val url = release.apkUrl.orEmpty()
        if (!UpdateLogic.isAllowedDownloadUrl(url)) {
            val text = UpdateLogic.downloadFailureText(UpdateLogic.DownloadFailureKind.BAD_URL)
            onToast(text)
            showBrowserFallbackDialog("下载失败", release.htmlUrl, text)
            return
        }
        if (release.digestInvalid) {
            showBrowserFallbackDialog(
                "无法下载更新",
                release.htmlUrl,
                "安装包校验值格式无效，请到浏览器下载"
            )
            return
        }
        downloadInFlight = true
        val seq = ++downloadSeq
        val shell = ModalShellView(context).configureShell("正在下载更新", showCloseButton = false)
        val progressCard = ModalShellView.paramCard(context, listOf("下载进度：0%", "已下载 0 B"))
        val progressLines = ModalShellView.paramCardTextViews(progressCard)
        val lineProgress = progressLines.getOrNull(0)
        val lineBytes = progressLines.getOrNull(1)
        shell.addSlotView(progressCard)
        shell.addSlotView(
            UiCards.accentNote(context, "下载完成后将校验安装包并打开系统安装确认页，是否安装由你确认。")
        )
        val (_, rightBtn) = shell.setButtons(
            leftText = "取消下载",
            rightText = "下载中…",
            onLeft = {
                downloadJob?.cancel()
                downloadInFlight = false
                modal.dismissAll(notifyCallback = false)
            },
            onRight = null
        )
        rightBtn.setBtnState(BtnState.LOADING)
        modal.showDialog(shell, cancelable = false, kind = "app_update_download")
        val previous = downloadJob
        var lastUiAt = 0L
        downloadJob = scope.launch {
            try {
                previous?.cancelAndJoin()
                val source = UpdateDataSource.debugOverride() ?: HttpUpdateDataSource(context.applicationContext)
                val jobScope = this
                val outcome = try {
                    source.downloadApk(url, release.apkSha256) { done, total ->
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastUiAt >= 200L || (total > 0 && done >= total)) {
                            lastUiAt = now
                            jobScope.launch(Dispatchers.Main.immediate) progress@ {
                                if (modal.activeKind != "app_update_download") return@progress
                                lineProgress?.text =
                                    if (total > 0) "下载进度：${(done * 100 / total).coerceIn(0, 100)}%" else "下载进度：计算中"
                                lineBytes?.text =
                                    if (total > 0) "已下载 ${UpdateLogic.formatSize(done)} / ${UpdateLogic.formatSize(total)}"
                                    else "已下载 ${UpdateLogic.formatSize(done)}"
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.IO, e.message ?: "")
                }
                if (modal.activeKind != "app_update_download") return@launch
                modal.dismissAll(notifyCallback = false)
                when (outcome) {
                    is DownloadOutcome.Success -> onDownloadSuccess(outcome, release)
                    is DownloadOutcome.Failure -> onDownloadFailure(outcome, release)
                }
            } finally {
                if (seq == downloadSeq) downloadInFlight = false
            }
        }
    }

    private fun onDownloadSuccess(outcome: DownloadOutcome.Success, release: UpdateLogic.ReleaseInfo) {
        if (BuildConfig.DEBUG && UpdateDataSource.debugOverride() != null) {
            onToast("[fake] 安装意图已就绪")
            return
        }
        val file = File(outcome.filePath)
        if (!file.exists()) {
            val text = "安装包文件不存在，请重新下载或到浏览器下载"
            onToast(text)
            showBrowserFallbackDialog("下载失败", release.htmlUrl, text)
            return
        }
        if (!UpdateInstaller.canRequestInstall(context)) {
            showInstallPermissionDialog(file, release)
            return
        }
        installOrFallback(file, release)
    }

    private fun installOrFallback(file: File, release: UpdateLogic.ReleaseInfo) {
        if (!UpdateInstaller.launchInstall(context, file)) {
            val text = "系统拦截了安装，请到浏览器下载后手动安装"
            onToast(text)
            showBrowserFallbackDialog("无法打开系统安装页", release.htmlUrl, text)
        }
    }

    private fun onDownloadFailure(failure: DownloadOutcome.Failure, release: UpdateLogic.ReleaseInfo) {
        val text = UpdateLogic.downloadFailureText(failure.kind)
        onToast(text)
        val title = if (failure.kind == UpdateLogic.DownloadFailureKind.CHECKSUM_MISMATCH) "校验失败" else "下载失败"
        showBrowserFallbackDialog(title, release.htmlUrl, text)
    }

    private fun showInstallPermissionDialog(file: File, release: UpdateLogic.ReleaseInfo) {
        val shell = ModalShellView(context).configureShell("需要安装权限", showCloseButton = false)
        shell.addSlotView(
            ModalShellView.paramCard(
                context,
                listOf(
                    "请先允许「月半Lite」安装未知应用",
                    "授权后返回本页，再点「继续安装」"
                )
            )
        )
        shell.addSlotView(UiCards.accentNote(context, "系统会要求你确认是否安装，本应用不会静默安装。"))
        var rightBtn: TextView? = null
        val buttons = shell.setButtons(
            leftText = "取消",
            rightText = "去授权",
            onLeft = { modal.dismissAll(notifyCallback = false) },
            onRight = {
                if (UpdateInstaller.canRequestInstall(context)) {
                    modal.dismissAll(notifyCallback = false)
                    installOrFallback(file, release)
                } else if (UpdateInstaller.openUnknownSourcesSettings(context)) {
                    rightBtn?.text = "继续安装"
                } else {
                    onToast("无法打开系统设置，请手动到设置中允许安装未知应用")
                }
            }
        )
        rightBtn = buttons.second
        modal.showDialog(shell, cancelable = true, kind = "app_update_permission", onCancel = { modal.dismissAll(notifyCallback = false) })
    }

    private fun showBrowserFallbackDialog(title: String, htmlUrl: String?, message: String? = null) {
        val shell = ModalShellView(context).configureShell(title, showCloseButton = false)
        if (!message.isNullOrBlank()) {
            shell.addSlotView(ModalShellView.paramCard(context, listOf(message)))
        }
        shell.addSlotView(UiCards.accentNote(context, "可到 GitHub Releases 页面用浏览器下载安装包，再手动安装。"))
        shell.setButtons(
            leftText = "关闭",
            rightText = "打开下载页",
            onLeft = { modal.dismissAll(notifyCallback = false) },
            onRight = {
                modal.dismissAll(notifyCallback = false)
                openBrowser(htmlUrl)
            }
        )
        modal.showDialog(shell, cancelable = true, kind = "app_update_fallback", onCancel = { modal.dismissAll(notifyCallback = false) })
    }

    private fun openBrowser(htmlUrl: String?) {
        val url = UpdateLogic.browserFallbackUrl(htmlUrl)
        val ok = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.isSuccess
        if (!ok) onToast("无法打开浏览器，请手动访问 $url")
    }
}
