package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BtnState
import com.lite.shower.ui.components.BtnType
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette

class PrecheckPassScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val allowSaveAsDefault: Boolean,
    private val onConfirmStart: () -> Unit,
    private val onSelectSku: (String) -> Unit,
    private val onSaveAsDefault: () -> Unit,
    private val onResetHome: () -> Unit,
    private val onOpenLogin: () -> Unit,
    private val onCancelFlow: (() -> Unit)? = null
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = if (allowSaveAsDefault) "add_pass_screen" else "precheck_pass_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun onBack(): Boolean {
        (onCancelFlow ?: onResetHome).invoke()
        return true
    }

    override fun render(state: SessionState) {
        val pre = state.precheckResult ?: return
        val key = listOf(
            state.stage.name,
            state.mode.name,
            state.sn,
            state.skuId,
            pre.warnings.joinToString(";"),
            state.location?.let { "${it.lat}|${it.lng}|${it.accuracyMeters}" }.orEmpty(),
            state.loginRequired.toString(),
            FixLogic.skuAvailabilityKeyPart(pre.skus.map { it.skuId to (it.stockState to it.scanAvailable) })
        ).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(state, pre)
    }

    private fun rebuild(state: SessionState, pre: PrecheckResult) {
        rootView.removeAllViews()
        val isWarning = state.stage == SessionStage.PRECHECK_WARNING
        val title = when {
            allowSaveAsDefault -> "添加设备预检通过"
            isWarning -> "预检有提示"
            else -> "预检通过"
        }
        val cancelFlow = onCancelFlow ?: onResetHome
        val header = PageHeaders.subPage(context, title) { cancelFlow() }
        val bottom = if (allowSaveAsDefault) {
            UiButtons.primary(context, "保存为默认设备并返回主页") { onSaveAsDefault() }
        } else {
            UiButtons.primary(context, "确认出水口，继续启动") { onConfirmStart() }
        }
        val scaffold = context.buildPageScaffold(header, bottom, contentBottomPaddingDp = 24)
        val content = scaffold.content

        context.addCenteredPill(
            content,
            if (isWarning) StatusTone.WARNING else StatusTone.SAGE,
            if (isWarning) "有提示，可继续" else "预检通过",
            0
        )

        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    DeviceDisplay.deviceName(deviceStore, state),
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            card.addView(
                context.uiText(
                    "设备 SN：${state.sn}",
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                ),
                context.uiVlp(10)
            )
            val outlet = DeviceDisplay.outletText(deviceStore, state)
            card.addView(
                context.uiText(
                    "出水口：$outlet（${state.skuId}）",
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                ),
                context.uiVlp(6)
            )
            card.addView(
                context.uiText(
                    "参考价：${DeviceDisplay.referencePriceText(deviceStore, state)}（非封顶价，以支付宝账单为准）",
                    DesignTokens.TEXT_SIZE_CAPTION,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                    colorSlot = { it.textMuted }
                ),
                context.uiVlp(6)
            )
        }

        if (!allowSaveAsDefault) {
            context.addCardBlock(content, 14) { card ->
                card.addView(
                    context.uiText(
                        "现场定位",
                        DesignTokens.TEXT_SIZE_CARD_TITLE,
                        bold = true,
                        lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                        colorSlot = { it.textPrimary }
                    )
                )
                val loc = state.location
                if (loc != null) {
                    card.addView(
                        context.uiText(
                            DisplayFormat.formatCoordinate(loc.lat, loc.lng),
                            DesignTokens.TEXT_SIZE_BODY,
                            lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                            colorSlot = { it.textPrimary }
                        ),
                        context.uiVlp(8)
                    )
                    card.addView(
                        context.uiText(
                            "定位精度 ${loc.accuracyMeters.toInt()}m · 坐标仅用于展示",
                            DesignTokens.TEXT_SIZE_CAPTION,
                            lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                            colorSlot = { it.textMuted }
                        ),
                        context.uiVlp(4)
                    )
                } else {
                    card.addView(
                        context.uiText(
                            "尚未获取现场定位",
                            DesignTokens.TEXT_SIZE_BODY,
                            lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                            colorSlot = { it.textBody }
                        ),
                        context.uiVlp(8)
                    )
                }
            }
        }

        if (pre.warnings.isNotEmpty()) {
            context.addNoticeBlock(content, UiNoticeTone.WARNING, pre.warnings.joinToString("\n"), 14)
        }
        if (state.loginRequired) {
            context.addNoticeBlock(
                content,
                UiNoticeTone.WARNING,
                "登录状态可能已失效，请先完成登录后再继续。",
                14
            )
            content.addView(
                UiButtons.secondary(context, "去登录") { onOpenLogin() },
                context.uiVlp(10)
            )
        }

        if (pre.skus.size > 1) {
            content.addView(
                UiCards.sectionHeader(context, "选择出水口"),
                context.uiVlp(24)
            )
            content.addView(
                context.uiText(
                    "参考价仅展示，实际以支付宝账单为准",
                    DesignTokens.TEXT_SIZE_CAPTION,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                    colorSlot = { it.textMuted }
                ),
                context.uiVlp(6)
            )
            pre.skus.forEach { sku ->
                val selected = sku.skuId == state.skuId
                val unavailableSuffix = if (Phase4Logic.isSkuAvailable(sku)) "" else " · 当前不可用"
                val label = (if (selected) "已选 · " else "") +
                    "${DisplayFormat.outletText(sku)} · ${sku.skuId}$unavailableSuffix"
                val btn = UiButtons.btn(
                    context,
                    if (selected) BtnType.PRIMARY else BtnType.SECONDARY,
                    BtnState.DEFAULT,
                    label
                ) { onSelectSku(sku.skuId) }
                content.addView(btn, context.uiVlp(8))
            }
        }

        content.addView(
            context.uiText(
                "只读预检不产生费用；启动前还会进行现场定位与二次确认。",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(18)
        )

        val secondary = if (allowSaveAsDefault) {
            UiButtons.secondary(context, "取消添加") { cancelFlow() }
        } else {
            UiButtons.secondary(context, if (onCancelFlow != null) "重新输入 SN" else "重新选择设备") { cancelFlow() }
        }
        content.addView(secondary, context.uiVlp(10))

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}

class PrecheckBlockedScreen(
    private val context: Context,
    private val onRescan: (FlowMode) -> Unit,
    private val onResetHome: () -> Unit,
    private val onOpenLogin: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "precheck_blocked_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun onBack(): Boolean {
        onResetHome()
        return true
    }

    override fun render(state: SessionState) {
        val key = listOf(
            state.stage.name,
            state.mode.name,
            state.sn,
            state.blockers.joinToString(";"),
            state.serverMessage,
            state.loginRequired.toString()
        ).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(state)
    }

    private fun rebuild(state: SessionState) {
        rootView.removeAllViews()
        val title = when (state.mode) {
            FlowMode.ADD_DEVICE -> "添加预检未通过"
            FlowMode.STOP_ONLY -> "未识别到可停止设备"
            else -> "预检未通过"
        }
        val rescanLabel = when (state.mode) {
            FlowMode.ADD_DEVICE -> "重新扫码添加"
            FlowMode.STOP_ONLY -> "重新扫码识别"
            else -> "重新扫码识别"
        }
        val header = PageHeaders.subPage(context, title) { onResetHome() }
        val bottom = UiButtons.primary(context, rescanLabel) { onRescan(state.mode) }
        val scaffold = context.buildPageScaffold(header, bottom, contentBottomPaddingDp = 24)
        val content = scaffold.content

        context.addCenteredPill(content, StatusTone.DANGER, "无法继续", 0)
        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    if (state.sn.isBlank()) "未识别到设备" else "设备 SN：${state.sn}",
                    DesignTokens.TEXT_SIZE_CARD_TITLE,
                    bold = true,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_TITLE,
                    colorSlot = { it.textPrimary }
                )
            )
            val reasons = state.blockers.ifEmpty {
                listOf(state.serverMessage.ifBlank { "服务端未返回具体拦截原因，请稍后重试。" })
            }
            reasons.forEachIndexed { index, reason ->
                card.addView(
                    context.uiText(
                        "· $reason",
                        DesignTokens.TEXT_SIZE_BODY,
                        lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                        colorSlot = { it.textBody }
                    ),
                    context.uiVlp(if (index == 0) 10 else 6)
                )
            }
        }

        if (state.loginRequired) {
            context.addNoticeBlock(
                content,
                UiNoticeTone.WARNING,
                "登录状态可能已失效，请先完成登录后再试。",
                14
            )
            content.addView(
                UiButtons.secondary(context, "去登录") { onOpenLogin() },
                context.uiVlp(10)
            )
        }
        content.addView(
            UiButtons.secondary(context, "返回主页") { onResetHome() },
            context.uiVlp(14)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}

class LocationTimeoutScreen(
    private val context: Context,
    private val onRetryLocation: () -> Unit,
    private val onResetHome: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "location_timeout_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun onBack(): Boolean {
        onResetHome()
        return true
    }

    override fun render(state: SessionState) {
        val key = listOf(state.stage.name, state.sn, state.locationMessage).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(state)
    }

    private fun rebuild(state: SessionState) {
        rootView.removeAllViews()
        val header = PageHeaders.subPage(context, "定位超时") { onResetHome() }
        val bottom = UiButtons.primary(context, "重新获取定位") { onRetryLocation() }
        val scaffold = context.buildPageScaffold(header, bottom, contentBottomPaddingDp = 24)
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.WARNING, "未获取到现场定位", 0)
        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    state.locationMessage.ifBlank {
                        "15 秒内未获取到现场位置，请靠近窗户或到室外后重试。"
                    },
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                )
            )
        }
        content.addView(
            context.uiText(
                "定位仅用于现场校验；未获取定位时无法进入启动确认。",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(14)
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
}

class LocationDeniedScreen(
    private val context: Context,
    private val onOpenSystemSettings: () -> Unit,
    private val onRequestPermission: () -> Unit,
    private val onResetHome: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "location_denied_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""

    override fun onBack(): Boolean {
        onResetHome()
        return true
    }

    override fun render(state: SessionState) {
        val key = listOf(state.stage.name, state.sn, state.locationMessage).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(state)
    }

    private fun rebuild(state: SessionState) {
        rootView.removeAllViews()
        val header = PageHeaders.subPage(context, "需要定位权限") { onResetHome() }
        val bottom = UiButtons.primary(context, "去系统设置") { onOpenSystemSettings() }
        val scaffold = context.buildPageScaffold(header, bottom, contentBottomPaddingDp = 24)
        val content = scaffold.content
        context.addCenteredPill(content, StatusTone.DANGER, "定位权限被拒绝", 0)
        context.addCardBlock(content, 18) { card ->
            card.addView(
                context.uiText(
                    state.locationMessage.ifBlank {
                        "定位权限被拒绝，请在系统设置中开启定位权限后重试。"
                    },
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textBody }
                )
            )
        }
        context.addNoticeBlock(
            content,
            UiNoticeTone.NEUTRAL,
            "开启定位权限后返回本页，系统会自动重新获取定位；没有定位权限无法启动设备。",
            14
        )
        content.addView(
            UiButtons.secondary(context, "已开启，重新检测") { onRequestPermission() },
            context.uiVlp(14)
        )
        content.addView(
            UiButtons.secondary(context, "返回主页") { onResetHome() },
            context.uiVlp(10)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}
