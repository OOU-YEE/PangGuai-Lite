package com.lite.shower.ui.shell

import android.app.Activity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.lite.shower.data.CouponDataSource
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponItem
import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.CouponSelection
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PointsRepository
import com.lite.shower.data.QiekjCouponDataSource
import com.lite.shower.data.TokenReadCache
import com.lite.shower.data.TokenStore
import com.lite.shower.session.ActionResult
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.ui.components.AppDialogs
import com.lite.shower.ui.components.BtnType
import com.lite.shower.ui.components.CouponRowState
import com.lite.shower.ui.components.CouponRowView
import com.lite.shower.ui.components.CouponWidgets
import com.lite.shower.ui.components.D2DialogSpec
import com.lite.shower.ui.components.D4DialogSpec
import com.lite.shower.ui.components.ModalController
import com.lite.shower.ui.components.ModalShellView
import com.lite.shower.ui.components.PointsDeductMode
import com.lite.shower.ui.components.PointsDeductRowView
import com.lite.shower.ui.components.PointsDeductSpec
import com.lite.shower.ui.components.PointsWidgets
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.screens.CouponLogic
import com.lite.shower.ui.screens.DeviceDisplay
import com.lite.shower.ui.screens.PointsLogic
import com.lite.shower.ui.screens.UiNoticeTone
import com.lite.shower.ui.screens.uiText
import com.lite.shower.ui.screens.uiVlp
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 核心弹窗宿主：D2 / D4 / 17 统一通过 ModalController 插入 rootFrame 的第 1 层，
 * 位于 screenContainer 之上、ControlBarHost 之下；遮罩高度由 ModalController 对齐轨道顶缘。
 */
class OverlayHost(
    private val activity: Activity,
    private val rootFrame: FrameLayout,
    private val controller: ShowerSessionController,
    private val deviceStore: DeviceStore,
    private val onOpenGuide: () -> Unit,
    private val onRequiresLogin: () -> Unit,
    private val onToast: (String) -> Unit,
    private val onCancelD2Flow: (() -> Unit)? = null
) {
    private val modal = ModalController(activity)
    private var lastKind: String? = null
    private var lastKey: String = ""
    private var d2RuleJob: Job? = null
    private var d2RiskJob: Job? = null
    private var d2DeductRow: PointsDeductRowView? = null
    @Volatile
    private var d2UseIntegral: Boolean = false
    private var d2CouponRow: CouponRowView? = null
    private var d2CouponJob: Job? = null
    private var d2CouponItems: List<CouponItem> = emptyList()
    private var d2SelectedCoupon: CouponItem? = null
    private var d2CouponFetched: Boolean = false
    var lastDeductModeForDebug: PointsDeductMode? = null
        private set
    var lastDeductUseIntegralForDebug: Boolean = false
        private set
    @Volatile
    var lastCouponRowStateForDebug: CouponRowState? = null
        private set
    @Volatile
    var lastSelectedCouponForDebug: CouponSelection? = null
        private set

    val activeKind: String? get() = modal.activeKind

    fun isShowing(): Boolean = modal.isShowing()

    fun hide() {
        resetD2State()
        if (modal.isShowing()) modal.dismissOverlay(notifyCallback = false)
        lastKind = null
        lastKey = ""
    }

    fun dismissAll() {
        resetD2State()
        modal.dismissAll(notifyCallback = false)
        lastKind = null
        lastKey = ""
    }

    /** 重置全部 D2 态（积分抵扣 + 券行/已选券），不记忆上次选择。 */
    private fun resetD2State() {
        d2RuleJob?.cancel()
        d2RuleJob = null
        d2RiskJob?.cancel()
        d2RiskJob = null
        d2CouponJob?.cancel()
        d2CouponJob = null
        d2DeductRow = null
        d2CouponRow = null
        d2UseIntegral = false
        d2CouponItems = emptyList()
        d2SelectedCoupon = null
        d2CouponFetched = false
        lastDeductModeForDebug = null
        lastCouponRowStateForDebug = null
        lastSelectedCouponForDebug = null
    }

    fun render(state: SessionState) {
        val desired = when {
            state.d4Visible -> KIND_D4
            state.d2Visible && state.stage == SessionStage.D2_PENDING -> KIND_D2
            state.stage == SessionStage.UNLOCK_FAILED -> KIND_17
            else -> null
        }
        if (desired == null) {
            hide()
            return
        }
        val key = keyFor(desired, state)
        if (desired == lastKind && key == lastKey && modal.isShowing()) return
        hide()
        val shown = when (desired) {
            KIND_D2 -> showD2(state)
            KIND_D4 -> showD4(state)
            else -> showUnlockFailed(state)
        }
        if (shown) {
            lastKind = desired
            lastKey = key
        }
    }

    fun handleBack(): Boolean {
        return when (modal.activeKind) {
            KIND_D2_SELECTOR -> {
                closeCouponSelector()
                true
            }
            KIND_D4 -> {
                modal.dismissOverlay(notifyCallback = false)
                controller.dismissRemoteEndDialog()
                true
            }
            KIND_D2 -> {
                cancelD2()
                true
            }
            KIND_17 -> {
                modal.dismissOverlay(notifyCallback = false)
                controller.resetToHome()
                true
            }
            else -> if (modal.isShowing()) {
                modal.dismissOverlay(notifyCallback = false)
                true
            } else {
                false
            }
        }
    }

    private fun keyFor(kind: String, state: SessionState): String = when (kind) {
        KIND_D2 -> listOf(
            state.sn,
            state.skuId,
            state.goodsId,
            state.location?.lat?.toString().orEmpty(),
            state.location?.lng?.toString().orEmpty(),
            state.precheckResult?.skus?.joinToString(";") { "${it.skuId}:${it.price}" }.orEmpty(),
            state.supportAppUserFinish?.toString().orEmpty(),
            state.loginRequired.toString()
        ).joinToString("|")
        KIND_D4 -> listOf(
            state.sn,
            state.skuId,
            state.d4GoodsId,
            state.goodsId,
            state.supportAppUserFinish?.toString().orEmpty(),
            deviceStore.getDevice(state.sn)?.name.orEmpty()
        ).joinToString("|")
        else -> listOf(
            state.epoch.toString(),
            state.serverMessage,
            state.sn,
            state.skuId,
            state.loginRequired.toString()
        ).joinToString("|")
    }

    private fun showD2(state: SessionState): Boolean {
        val location = state.location ?: return false
        if (state.precheckResult == null) return false
        val spec = D2DialogSpec(
            fullSn = state.sn,
            deviceName = DeviceDisplay.deviceName(deviceStore, state),
            outletText = DeviceDisplay.outletText(deviceStore, state),
            skuId = state.skuId,
            latitude = location.lat,
            longitude = location.lng,
            referencePriceText = DeviceDisplay.referencePriceText(deviceStore, state),
            methodText = "method=15",
            confirmText = "确认启动一次",
            cancelText = "取消",
            pointsSpec = null, // 抵扣行由本宿主在弹窗生命周期内原地绑定，避免 key 变化重建 D2 壳
            onConfirm = {
                lastDeductUseIntegralForDebug = d2UseIntegral
                val selected = d2UseIntegral
                val couponSel = CouponLogic.selectionFor(d2SelectedCoupon)
                lastSelectedCouponForDebug = couponSel
                when (val result = controller.startUnlock(useIntegral = selected, selectedCoupon = couponSel)) {
                    is ActionResult.Accepted -> {
                        resetD2State()
                        modal.dismissOverlay(notifyCallback = false)
                    }
                    is ActionResult.Rejected -> {
                        if (result.requiresLogin) {
                            resetD2State()
                            dismissD2AndResetUnlessTimeout()
                            onRequiresLogin()
                        } else {
                            onToast(result.reason)
                        }
                    }
                }
            },
            onCancel = { cancelD2() }
        )
        val shell = AppDialogs.buildD2Shell(activity, spec) { cancelD2() }
        val deductRow = PointsWidgets.deductRow(
            activity,
            PointsDeductSpec(mode = PointsDeductMode.HIDDEN, onToggleRequest = {})
        ).apply {
            tag = "d2_points_deduct_row"
            visibility = android.view.View.GONE
        }
        shell.addSlotView(deductRow)
        d2DeductRow = deductRow
        d2UseIntegral = false
        lastDeductModeForDebug = PointsDeductMode.HIDDEN
        lastDeductUseIntegralForDebug = false
        val couponRow = CouponWidgets.row(
            activity,
            CouponLogic.d2RowSpec(fetched = false, items = emptyList(), selected = null, onClick = null)
        ).apply { tag = "d2_coupon_row" }
        shell.addSlotView(couponRow, DesignTokens.MODAL_ITEM_SPACING)
        d2CouponRow = couponRow
        d2CouponItems = emptyList()
        d2SelectedCoupon = null
        d2CouponFetched = false
        lastCouponRowStateForDebug = CouponRowState.NONE
        lastSelectedCouponForDebug = null
        modal.showInOverlay(
            parent = rootFrame,
            insertIndex = 1,
            shell = shell,
            cancelableOutside = false,
            kind = KIND_D2,
            onCancel = null
        )
        startD2DeductFlow(shell, deductRow)
        startD2CouponFlow(couponRow, state)
        return true
    }

    private fun startD2CouponFlow(row: CouponRowView, state: SessionState) {
        d2CouponJob?.cancel()
        val tokenStore = TokenStore(activity)
        val token = TokenReadCache.load(activity, tokenStore)
        val scope = (activity as? LifecycleOwner)?.lifecycleScope ?: return
        val pre = state.precheckResult ?: return
        if (token.trim().isEmpty()) {
            bindD2CouponRow()
            return
        }
        val org = pre.orgId
        val cat = pre.categoryCode
        val goods = pre.goodsId
        d2CouponJob = scope.launch {
            val source = CouponDataSource.debugOverride()
                ?: QiekjCouponDataSource { TokenReadCache.load(activity, tokenStore) }
            val result: CouponFetchResult = try {
                source.fetchCoupons(org, cat, goods)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                CouponFetchResult.Failure(CouponLogic.NETWORK_ERROR)
            }
            if (!modal.hasOverlayKind(KIND_D2) || d2CouponRow !== row) return@launch
            if (TokenReadCache.load(activity, tokenStore).trim() != token.trim()) return@launch
            d2CouponFetched = true
            d2CouponItems = if (result is CouponFetchResult.Success) CouponPolicy.availableItems(result.groups) else emptyList()
            d2SelectedCoupon = null
            bindD2CouponRow()
        }
    }

    private fun bindD2CouponRow() {
        val row = d2CouponRow ?: return
        val hasItems = d2CouponItems.isNotEmpty()
        val spec = CouponLogic.d2RowSpec(
            fetched = d2CouponFetched,
            items = d2CouponItems,
            selected = d2SelectedCoupon,
            onClick = if (hasItems) ({ openCouponSelector() }) else null
        )
        row.bindSpec(spec)
        lastCouponRowStateForDebug = spec.state
    }

    private fun openCouponSelector() {
        if (!modal.hasOverlayKind(KIND_D2) || d2CouponItems.isEmpty()) return
        if (modal.activeKind == KIND_D2_SELECTOR) return
        val spec = CouponLogic.selectorSpec(d2CouponItems, d2SelectedCoupon)
        val shell = CouponWidgets.selector(
            activity,
            spec,
            onCancel = { closeCouponSelector() },
            onConfirm = { chosenIndex ->
                d2SelectedCoupon = chosenIndex?.let { d2CouponItems.getOrNull(it) }
                bindD2CouponRow()
                closeCouponSelector()
            }
        )
        modal.pushOverlay(
            parent = rootFrame,
            shell = shell,
            cancelableOutside = false,
            kind = KIND_D2_SELECTOR,
            onCancel = null
        )
    }

    private fun closeCouponSelector() {
        if (modal.activeKind == KIND_D2_SELECTOR) {
            modal.popOverlay()
        }
    }

    private fun startD2DeductFlow(shell: ModalShellView, row: PointsDeductRowView) {
        d2RuleJob?.cancel()
        d2RiskJob?.cancel()
        val tokenStore = TokenStore(activity)
        val token = TokenReadCache.load(activity, tokenStore).trim()
        val scope = (activity as? LifecycleOwner)?.lifecycleScope ?: return
        val repo = PointsRepository.getInstance(activity) { TokenReadCache.load(activity, tokenStore) }
        var integralTotal = 0
        var amountText = "—"
        var minUsage = 0

        fun bind(mode: PointsDeductMode, onToggle: (Boolean) -> Unit) {
            lastDeductModeForDebug = mode
            if (mode == PointsDeductMode.HIDDEN) {
                row.visibility = android.view.View.GONE
                (row.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                    lp.topMargin = 0
                    row.layoutParams = lp
                }
                return
            }
            row.visibility = android.view.View.VISIBLE
            (row.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.topMargin = activity.dp(DesignTokens.MODAL_ITEM_SPACING)
                row.layoutParams = lp
            }
            row.bindSpec(
                PointsDeductSpec(
                    mode = mode,
                    integralTotalText = integralTotal.toString(),
                    integralAmountText = amountText,
                    minThresholdText = minUsage.toString(),
                    onToggleRequest = onToggle
                )
            )
        }

        lateinit var onToggle: (Boolean) -> Unit
        onToggle = { wantOn ->
            if (wantOn) {
                d2RiskJob?.cancel()
                bind(PointsDeductMode.CHECKING, onToggle)
                d2RiskJob = scope.launch {
                    val risk = repo.checkRiskNow()
                    if (!modal.hasOverlayKind(KIND_D2) || d2DeductRow !== row) return@launch
                    val next = PointsLogic.deductModeAfterRiskCheck(risk.ok, risk.value)
                    if (next == PointsDeductMode.ENABLED_ON) {
                        d2UseIntegral = true
                        bind(PointsDeductMode.ENABLED_ON, onToggle)
                    } else {
                        // fail-closed：接口失败或风控命中均强制回关，开关不记忆
                        d2UseIntegral = false
                        bind(PointsDeductMode.BLOCKED, onToggle)
                    }
                }
            } else {
                d2RiskJob?.cancel()
                d2UseIntegral = false
                bind(PointsDeductMode.DEFAULT_OFF, onToggle)
            }
        }

        bind(PointsDeductMode.HIDDEN, onToggle)
        if (token.isEmpty()) return
        d2RuleJob = scope.launch {
            val rule = repo.loadLimitRule()
            val bal = if (rule.ok && (rule.value?.integralTotal ?: 0) > 0) repo.loadUserBalanceOnce() else null
            if (!modal.hasOverlayKind(KIND_D2) || d2DeductRow !== row) return@launch
            if (TokenReadCache.load(activity, tokenStore).trim() != token) return@launch
            integralTotal = if (rule.ok) rule.value?.integralTotal ?: 0 else 0
            minUsage = rule.value?.minUsageCount ?: 0
            amountText = bal?.value?.let { PointsLogic.serverApproxAmount(it.integralAmount) } ?: "—"
            val mode = PointsLogic.initialDeductMode(
                loggedIn = token.isNotBlank(),
                ruleOk = rule.ok,
                integralTotal = integralTotal,
                isUserIntegral = rule.value?.isUserIntegral ?: false
            )
            bind(mode, onToggle)
        }
    }

    private fun cancelD2() {
        dismissD2AndResetUnlessTimeout()
    }

    private fun dismissD2AndResetUnlessTimeout() {
        modal.dismissOverlay(notifyCallback = false)
        controller.dismissD2()
        val custom = onCancelD2Flow
        if (custom != null) {
            custom.invoke()
            return
        }
        if (SessionExitPolicy.shouldResetHomeAfterD2Cancel(controller.state.value.stage)) {
            controller.resetToHome()
        }
    }

    private fun showD4(state: SessionState): Boolean {
        val spec = D4DialogSpec(
            fullSn = state.sn.ifBlank { "未识别" },
            deviceName = DeviceDisplay.deviceName(deviceStore, state),
            outletText = DeviceDisplay.outletText(deviceStore, state),
            skuId = state.skuId.ifBlank { "未识别" },
            supportAppUserFinish = DeviceDisplay.supportAppUserFinish(deviceStore, state),
            confirmText = "确认远程结束",
            cancelText = "取消",
            onConfirm = {
                when (val result = controller.remoteEnd()) {
                    is ActionResult.Accepted -> modal.dismissOverlay(notifyCallback = false)
                    is ActionResult.Rejected -> {
                        modal.dismissOverlay(notifyCallback = false)
                        controller.dismissRemoteEndDialog()
                        onToast(result.reason)
                    }
                }
            },
            onCancel = { cancelD4() }
        )
        val shell = AppDialogs.buildD4Shell(activity, spec) { cancelD4() }
        modal.showInOverlay(
            parent = rootFrame,
            insertIndex = 1,
            shell = shell,
            cancelableOutside = false,
            kind = KIND_D4,
            onCancel = null
        )
        return true
    }

    private fun cancelD4() {
        modal.dismissOverlay(notifyCallback = false)
        controller.dismissRemoteEndDialog()
    }

    private fun showUnlockFailed(state: SessionState): Boolean {
        val shell = ModalShellView(activity).configureShell(
            titleText = "启动未成功",
            showCloseButton = true,
            onCloseClick = { returnHome() }
        )
        shell.addSlotView(
            ModalShellView.paramCard(
                activity,
                listOf(
                    "设备 SN：${state.sn.ifBlank { "未识别" }}（${DeviceDisplay.deviceName(deviceStore, state)}）",
                    "出水口：${DeviceDisplay.outletText(deviceStore, state)}（${state.skuId.ifBlank { "未识别" }}）"
                )
            )
        )
        val msgCard = UiCards.card(activity).apply {
            tag = "unlock_failed_server_msg"
            addView(
                activity.uiText(
                    "服务端返回信息",
                    DesignTokens.TEXT_SIZE_CAPTION,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                    colorSlot = { it.textMuted }
                )
            )
            addView(
                activity.uiText(
                    state.serverMessage.ifBlank { "服务端未返回具体原因，请稍后重试或查看处理方法。" },
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                    colorSlot = { it.textPrimary }
                ),
                activity.uiVlp(6)
            )
        }
        shell.addSlotView(msgCard)
        shell.addSlotView(
            UiCards.accentNote(
                activity,
                "结果以支付宝账单为准。若现场仍在出水，请立即点击右下「结束热水」，或长按机身物理结束键。"
            )
        )
        if (state.loginRequired) {
            shell.addSlotView(
                UiCards.accentNote(
                    activity,
                    "登录状态可能已失效，请返回主页后前往登录。"
                )
            )
        }
        shell.setButtons(
            leftText = "返回主页",
            rightText = "查看处理方法",
            onLeft = { returnHome() },
            onRight = { openGuide() },
            rightType = BtnType.PRIMARY
        )
        modal.showInOverlay(
            parent = rootFrame,
            insertIndex = 1,
            shell = shell,
            cancelableOutside = false,
            kind = KIND_17,
            onCancel = null
        )
        return true
    }

    private fun returnHome() {
        modal.dismissOverlay(notifyCallback = false)
        controller.resetToHome()
    }

    private fun openGuide() {
        modal.dismissOverlay(notifyCallback = false)
        controller.resetToHome()
        onOpenGuide()
    }

    companion object {
        const val KIND_D2 = "d2"
        const val KIND_D4 = "d4"
        const val KIND_17 = "17"
        const val KIND_D2_SELECTOR = "d2_selector"
    }
}
