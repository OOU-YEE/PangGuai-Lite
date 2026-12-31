package com.lite.shower

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PointsRepository
import com.lite.shower.data.TokenReadCache
import com.lite.shower.data.TokenStore
import com.lite.shower.session.ActionResult
import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionRuntime
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.ui.ScanActivity
import com.lite.shower.ui.ScanMode
import com.lite.shower.ui.components.SafeAreaInsets
import com.lite.shower.ui.nav.AppRoute
import com.lite.shower.ui.nav.DragSession
import com.lite.shower.ui.nav.NavDragDirection
import com.lite.shower.ui.nav.NavSwipeAction
import com.lite.shower.ui.nav.NavSwipeContainer
import com.lite.shower.ui.nav.NavSwipePageState
import com.lite.shower.ui.nav.NavTransition
import com.lite.shower.ui.nav.ScreenRouter
import com.lite.shower.ui.nav.StageRouteMapper
import com.lite.shower.ui.screens.CheckingScreen
import com.lite.shower.ui.screens.ConfirmingScreen
import com.lite.shower.ui.screens.CouponCenterScreen
import com.lite.shower.ui.screens.DeviceErrorScreen
import com.lite.shower.ui.screens.DeviceDetailScreen
import com.lite.shower.ui.screens.DevicesManageScreen
import com.lite.shower.ui.screens.EndFailedScreen
import com.lite.shower.ui.screens.EndedScreen
import com.lite.shower.ui.screens.FixLogic
import com.lite.shower.ui.screens.HomeActions
import com.lite.shower.ui.screens.HomeScreen
import com.lite.shower.ui.screens.LocationDeniedScreen
import com.lite.shower.ui.screens.LocationTimeoutScreen
import com.lite.shower.ui.screens.OrderDetailScreen
import com.lite.shower.ui.screens.OrderListScreen
import com.lite.shower.ui.screens.PlaceholderScreen
import com.lite.shower.ui.screens.PrecheckBlockedScreen
import com.lite.shower.ui.screens.PrecheckPassScreen
import com.lite.shower.ui.screens.AccountScreen
import com.lite.shower.ui.screens.AboutScreen
import com.lite.shower.ui.screens.AppearanceScreen
import com.lite.shower.ui.screens.GuideScreen
import com.lite.shower.ui.screens.Phase4Logic
import com.lite.shower.ui.screens.PointsCenterScreen
import com.lite.shower.ui.screens.PointsLogic
import com.lite.shower.ui.screens.RecoveryUnconfirmedScreen
import com.lite.shower.ui.screens.RecoveryVerifyingScreen
import com.lite.shower.ui.screens.RemoteEndAcceptedScreen
import com.lite.shower.ui.screens.RunningScreen
import com.lite.shower.ui.screens.Screen
import com.lite.shower.ui.screens.SettingsScreen
import com.lite.shower.ui.screens.SnInputScreen
import com.lite.shower.ui.screens.SnPrecheckLoadingScreen
import com.lite.shower.ui.screens.StopConfirmScreen
import com.lite.shower.ui.screens.SyncLostScreen
import com.lite.shower.ui.screens.TimeoutScreen
import com.lite.shower.ui.shell.ControlBarHost
import com.lite.shower.ui.shell.ControlBarState
import com.lite.shower.ui.shell.OverlayHost
import com.lite.shower.ui.shell.SessionExitPolicy
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.bindPalette
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

class MainActivity : AppCompatActivity() {
    companion object {
        @Volatile
        private var recoveredControllerRef: WeakReference<ShowerSessionController>? = null

        private const val TAG_SETTINGS = "page_28"
        private const val TAG_ACCOUNT = "page_29"
        private const val TAG_APPEARANCE = "page_30"
        private const val TAG_GUIDE = "page_31"
        private const val TAG_ABOUT = "page_32"
        private const val TAG_DEVICES = "page_33"
        private const val TAG_DEVICE_DETAIL = "page_34"
        private const val TAG_SN_START = "page_07"
        private const val TAG_SN_ADD = "page_07a"
        private const val TAG_FLOW_LOADING = "page_08_flow"
        private const val TAG_FLOW_PASS = "page_flow_pass"
        private const val TAG_POINTS = "page_35"
        private const val TAG_ORDERS = "page_36_orders"
        private const val TAG_ORDER_DETAIL = "page_37_order"
        private const val TAG_COUPONS = "page_38_coupons"
        private const val DESIGN_FALLBACK_WIDTH_DP = 390

        internal fun resetColdStartRecoveryForDebug() {
            recoveredControllerRef = null
        }
    }

    private lateinit var controller: ShowerSessionController
    private lateinit var deviceStore: DeviceStore
    private lateinit var tokenStore: TokenStore
    private lateinit var rootFrame: FrameLayout
    private lateinit var screenContainer: NavSwipeContainer
    private lateinit var router: ScreenRouter
    private val pointsRepository: PointsRepository by lazy {
        PointsRepository.getInstance(this) { TokenReadCache.load(this, tokenStore) }
    }
    private var autoSignInJob: kotlinx.coroutines.Job? = null
    private lateinit var controlBarHost: ControlBarHost
    private lateinit var overlayHost: OverlayHost
    private val screenCache = mutableMapOf<AppRoute, Screen>()
    private var hasToken: Boolean = false

    // Phase 4 添加链与手输链临时导航上下文（仅客户端导航用，不写入协议层）
    private var manualFlowActive: Boolean = false
    private var addFlowActive: Boolean = false
    private var addOriginTag: String = ScreenRouter.BASE_TAG
    private var d2FromManualFlow: Boolean = false
    private var d2ManualSn: String = ""
    private var lastSkuAlignedKey: String? = null

    // R5-C 跟手拖拽：预构建的 28 页（同一时刻最多一个）与各二级页的回退落点解析器
    private data class BackTarget(val screen: Screen, val targetTag: String?)
    private val backPlans = java.util.WeakHashMap<Screen, () -> BackTarget?>()
    private var prebuiltSettings: SettingsScreen? = null

    private val paletteListener = ThemeManager.PaletteChangeListener { palette ->
        ThemeManager.applySystemBars(this, palette)
    }

    private val scanLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val sn = data.getStringExtra(ScanActivity.RESULT_SN).orEmpty().trim()
        val mode = data.getStringExtra(ScanActivity.RESULT_MODE)
        val manual = data.getBooleanExtra(ScanActivity.RESULT_MANUAL, false)
        handleScanPrecheckResult(sn, mode, manual)
    }

    private fun handleScanPrecheckResult(rawSn: String, rawMode: String?, manual: Boolean) {
        val sn = rawSn.trim()
        if (sn.isEmpty()) {
            toast("未识别到设备 SN")
            return
        }
        val mode = ScanMode.fromWire(rawMode)
        val flowMode = when (mode) {
            ScanMode.ADD -> FlowMode.ADD_DEVICE
            ScanMode.STOP -> FlowMode.STOP_ONLY
            ScanMode.START -> FlowMode.NORMAL_START
        }
        when {
            mode == ScanMode.ADD && manual -> {
                openSnInput(FlowMode.ADD_DEVICE, initialSn = sn)
            }
            mode == ScanMode.START && manual -> {
                openSnInput(FlowMode.NORMAL_START, initialSn = sn)
            }
            mode == ScanMode.ADD -> {
                startAddPrecheck(sn)
            }
            else -> {
                if (!FixLogic.shouldProceedScanPrecheck(flowMode, hasUsableToken())) {
                    clearTransientChainFlags()
                    toast("请先登录或导入 Token 后再进行预检")
                    openAccount()
                    return
                }
                val flagsBefore = FixLogic.precheckFlagsAfterSubmit(flowMode, tokenPresent = true, precheckStarted = true)
                manualFlowActive = flagsBefore.manualFlowActive
                addFlowActive = flagsBefore.addFlowActive
                val started = controller.startPrecheck(sn, flowMode, attachLocation = mode == ScanMode.START)
                val flags = FixLogic.precheckFlagsAfterSubmit(flowMode, hasUsableToken(), started)
                manualFlowActive = flags.manualFlowActive
                addFlowActive = flags.addFlowActive
                if (!started) toast("当前流程正在进行中，无法重复启动")
            }
        }
    }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                hasLocationPermission()
            if (granted) {
                val state = controller.state.value
                if (state.stage == SessionStage.LOCATION_DENIED || state.stage == SessionStage.LOCATION_TIMEOUT) {
                    if (!controller.retryLocation()) {
                        toast("当前无法重新获取定位，请返回主页重试")
                    }
                }
            } else {
                toast("未获得定位权限，请在系统设置中开启后重试")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deviceStore = SessionRuntime.deviceStore(this)
        ThemeManager.applySystemBars(this, ThemeManager.current)
        controller = SessionRuntime.controller(this)
        tokenStore = TokenStore(this)
        hasToken = TokenReadCache.load(this, tokenStore).isNotBlank()

        rootFrame = FrameLayout(this).apply {
            tag = "root_frame"
            bindPalette { p -> setBackgroundColor(p.pageBg) }
        }
        // T9：Android 15+ 强制 edge-to-edge 下由根容器消费顶部安全区（statusBars ∪ displayCutout）；
        // 旧系统/API<30 派发 0 且 cutout 项按 API≥30 门控 → padding 为 0，布局零变化。必须原样返回 insets。
        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { v, insets ->
            v.setPadding(0, SafeAreaInsets.topPx(insets), 0, 0)
            insets
        }
        screenContainer = NavSwipeContainer(
            context = this,
            pageStateProvider = { currentSwipePageState() },
            onNavSwipe = { action -> handleNavSwipe(action) },
            onDragStart = { direction -> handleNavDragStart(direction) }
        ).apply {
            tag = "screen_container"
            bindPalette { p -> setBackgroundColor(p.pageBg) }
        }
        controlBarHost = ControlBarHost(this)
        overlayHost = OverlayHost(
            activity = this,
            rootFrame = rootFrame,
            controller = controller,
            deviceStore = deviceStore,
            onOpenGuide = { openGuideFromSession() },
            onRequiresLogin = { openAccountViaSettings() },
            onToast = { toast(it) },
            onCancelD2Flow = {
                if (d2FromManualFlow) {
                    d2FromManualFlow = false
                    val snToRestore = d2ManualSn
                    controller.resetToHome(clearClue = SessionExitPolicy.shouldClearClueOnHomeReset(controller.state.value))
                    if (!router.finishFlowToTag(TAG_SN_START)) {
                        openSnInput(FlowMode.NORMAL_START, snToRestore)
                    }
                } else if (SessionExitPolicy.shouldResetHomeAfterD2Cancel(controller.state.value.stage)) {
                    controller.resetToHome()
                }
            }
        )

        rootFrame.addView(
            screenContainer,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        rootFrame.addView(
            controlBarHost.dockLayer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        setContentView(rootFrame)

        router = ScreenRouter(screenContainer)
        router.onStackChanged = {
            val current = controller.state.value
            router.topScreen?.render(current)
            renderChrome(current)
        }
        router.onChromeChanged = { renderChrome(controller.state.value) }
        wireControlBar()

        if (shouldRunColdStartRecovery(savedInstanceState)) {
            recoveredControllerRef = WeakReference(controller)
            controller.recoverOnColdStart()
        }
        scheduleAutoSignInIfNeeded()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                controller.state.collect { state -> renderState(state) }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBack()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            try {
                val trackerClass = Class.forName("com.lite.shower.debug.FakeSessionTracker")
                val instance = trackerClass.getField("INSTANCE").get(null)
                val setter = trackerClass.getMethod("setLastMainActivity", android.app.Activity::class.java)
                setter.invoke(instance, this)
            } catch (e: Exception) {
                android.util.Log.w("MainActivity", "debug tracker attach skipped: ${e.message}")
            }
        }
        ThemeManager.applySystemBars(this, ThemeManager.current)
        ThemeManager.addOnPaletteChangedListener(paletteListener)
        hasToken = TokenReadCache.load(this, tokenStore).isNotBlank()
        controller.onAppForeground()
        if (SessionExitPolicy.shouldRecoverOnForeground(
                controller.state.value,
                deviceStore.loadSessionClue() != null
            )
        ) {
            controller.recoverOnColdStart()
        }
        val state = controller.state.value
        if ((state.stage == SessionStage.LOCATION_DENIED || state.stage == SessionStage.LOCATION_TIMEOUT) &&
            hasLocationPermission()
        ) {
            controller.retryLocation()
        }
        if (::router.isInitialized) {
            router.topScreen?.let { top ->
                if (router.depth > 1) {
                    top.onShown()
                    top.onRefresh()
                }
            }
            renderState(state)
        }
    }

    override fun onPause() {
        if (::screenContainer.isInitialized) {
            screenContainer.abortActiveGesture()
        }
        ThemeManager.removeOnPaletteChangedListener(paletteListener)
        super.onPause()
    }

    override fun onDestroy() {
        if (::screenContainer.isInitialized) {
            screenContainer.abortActiveGesture()
        }
        disposePrebuiltSettings()
        if (::overlayHost.isInitialized) {
            overlayHost.dismissAll()
        }
        if (::router.isInitialized) {
            router.disposeAll()
        }
        screenCache.values.forEach { screen -> screen.onDispose() }
        screenCache.clear()
        super.onDestroy()
    }

    private fun disposePrebuiltSettings() {
        val pending = prebuiltSettings ?: return
        prebuiltSettings = null
        if (::screenContainer.isInitialized) {
            screenContainer.removeView(pending.rootView)
        }
        pending.onDispose()
    }

    private fun wireControlBar() {
        controlBarHost.bar.onStartClick = { onStartHotWater() }
        controlBarHost.bar.onSwitchDevice = { openDevices(NavTransition.SLIDE_LEFT) }
        controlBarHost.bar.onEndClick = { onEndHotWater() }
        controlBarHost.bar.onResultLeftClick = { onResultLeft() }
        controlBarHost.bar.onResultRightClick = { onResultRight() }
    }

    private fun renderState(state: SessionState) {
        if (manualFlowActive || addFlowActive) {
            renderFlowChainState(state)
            return
        }
        alignDefaultSkuIfNeeded(state)
        val route = StageRouteMapper.map(state)
        val screen = screenFor(route)
        if (router.baseRoute != route) {
            router.setBase(route, screen)
        }
        screen.render(state)
        renderChrome(state)
    }

    /**
     * 手输启动链（07→08→11A/11→D2）与添加链（05A/07A→08A→11B→01）的栈协调。
     * 所有推进都由真实 controller.state 驱动，无任何原型定时跳页。
     */
    private fun renderFlowChainState(state: SessionState) {
        val flowScreen = router.topScreen
        if (!FixLogic.canFlowChainOverrideTop(router.topTag)) {
            flowScreen?.render(state)
            renderChrome(state)
            return
        }
        alignDefaultSkuIfNeeded(state)
        when {
            state.stage == SessionStage.PRECHECKING -> {
                if (flowScreen !is SnPrecheckLoadingScreen) {
                    val mode = if (addFlowActive) FlowMode.ADD_DEVICE else FlowMode.NORMAL_START
                    router.push(AppRoute.CHECKING, SnPrecheckLoadingScreen(this, mode) {
                        if (addFlowActive) cancelAddFlowToOrigin() else cancelManualFlowToInput()
                    }, TAG_FLOW_LOADING)
                } else {
                    flowScreen.render(state)
                }
            }
            state.d2Visible && state.stage == SessionStage.D2_PENDING -> {
                d2FromManualFlow = manualFlowActive && !addFlowActive
                d2ManualSn = state.sn
                clearTransientChainFlags()
                router.clearToBase()
                val route = StageRouteMapper.map(state)
                val base = screenFor(route)
                router.setBase(route, base)
                screenFor(StageRouteMapper.map(state)).render(state)
            }
            state.stage == SessionStage.PRECHECK_PASSED || state.stage == SessionStage.PRECHECK_WARNING -> {
                if (addFlowActive) {
                    if (router.topTag != TAG_FLOW_PASS || flowScreen !is PrecheckPassScreen) {
                        router.replaceTop(AppRoute.ADD_PASS, TAG_FLOW_PASS, createAddPassScreen())
                    } else {
                        flowScreen?.render(state)
                    }
                } else {
                    if (router.topTag != TAG_FLOW_PASS || flowScreen !is PrecheckPassScreen) {
                        router.replaceTop(AppRoute.PRECHECK_PASS, TAG_FLOW_PASS, createManualPassScreen(state.stage == SessionStage.PRECHECK_WARNING))
                    } else {
                        flowScreen?.render(state)
                    }
                }
            }
            state.stage == SessionStage.PRECHECK_BLOCKED -> {
                if (router.topTag != TAG_FLOW_PASS || flowScreen !is PrecheckBlockedScreen) {
                    router.replaceTop(
                        AppRoute.PRECHECK_BLOCKED,
                        TAG_FLOW_PASS,
                        PrecheckBlockedScreen(
                            context = this,
                            onRescan = { mode -> launchScan(mode.toScanMode()) },
                            onResetHome = {
                                if (addFlowActive) cancelAddFlowToOrigin() else cancelManualFlowToInput()
                            },
                            onOpenLogin = { openAccountViaSettings() }
                        )
                    )
                } else {
                    flowScreen?.render(state)
                }
            }
            state.stage == SessionStage.LOCATION_TIMEOUT || state.stage == SessionStage.LOCATION_DENIED -> {
                val tag = TAG_FLOW_PASS + "_loc_" + state.stage.name
                if (router.topTag != tag) {
                    val locScreen: Screen = if (state.stage == SessionStage.LOCATION_TIMEOUT) {
                        LocationTimeoutScreen(
                            context = this,
                            onRetryLocation = { handleRetryLocation() },
                            onResetHome = { cancelManualFlowToInput() }
                        )
                    } else {
                        LocationDeniedScreen(
                            context = this,
                            onOpenSystemSettings = { openAppSettings() },
                            onRequestPermission = { handleRequestLocationPermission() },
                            onResetHome = { cancelManualFlowToInput() }
                        )
                    }
                    router.replaceTop(
                        if (state.stage == SessionStage.LOCATION_TIMEOUT) AppRoute.LOCATION_TIMEOUT else AppRoute.LOCATION_DENIED,
                        tag,
                        locScreen
                    )
                } else {
                    flowScreen?.render(state)
                }
            }
            state.stage == SessionStage.HOME -> {
                // resetToHome 触发（例如从外部恢复回主页）：回到来源
                val origin = addOriginTag
                val wasAdd = addFlowActive
                clearTransientChainFlags()
                val targetTag = if (wasAdd) origin else TAG_SN_START
                val tagInStack = stackContainsTag(targetTag)
                val finishedToTarget = if (tagInStack) router.finishFlowToTag(targetTag) else false
                val originSatisfied = FixLogic.isHomeOriginSatisfied(
                    tagInStack = tagInStack,
                    finishFlowToTagReturned = finishedToTarget,
                    isTargetOnTop = router.topTag == targetTag
                )
                val originFinished = FixLogic.shouldClearStackOnHomeReturn(
                    originExistsAndFinished = originSatisfied,
                    isStackDeeperThanBase = router.depth > 1
                )
                if (originFinished) {
                    router.clearToBase()
                }
                val route = StageRouteMapper.map(state)
                val base = screenFor(route)
                router.setBase(route, base)
                base.render(state)
            }
            Phase4Logic.shouldClearTransientPrecheckFrames(state) -> {
                // 进入下单/运行等正式主链阶段：清掉临时手输/添加栈帧，回到主链 base
                clearTransientChainFlags()
                d2FromManualFlow = false
                router.clearToBase()
                val route = StageRouteMapper.map(state)
                val base = screenFor(route)
                router.setBase(route, base)
                base.render(state)
            }
        }
        renderChrome(state)
    }

    /**
     * 计划 §8.3：START 链预检结果首次落地时按已存默认出水口优先级对齐一次，
     * 后续用户在 11A 手动点选其它 SKU 不被重复覆盖。
     */
    private fun alignDefaultSkuIfNeeded(state: SessionState) {
        val pre = state.precheckResult ?: return
        val key = "${state.sn}|${state.epoch}|${System.identityHashCode(pre)}"
        if (!FixLogic.shouldAutoAlignSku(state.stage, state.mode, state.d2Visible, lastSkuAlignedKey, key)) return
        lastSkuAlignedKey = key
        val savedSku = deviceStore.getDevice(state.sn)?.skuId
        val chosen = Phase4Logic.chooseDefaultSkuId(savedSku, pre.skuId, pre.skus)
        val targetSku = pre.skus.firstOrNull { it.skuId == chosen }
        if (chosen.isNotBlank() && chosen != state.skuId && targetSku != null && Phase4Logic.isSkuAvailable(targetSku)) {
            controller.selectSku(chosen)
        }
    }

    private fun clearTransientChainFlags() {
        manualFlowActive = false
        addFlowActive = false
    }

    private fun renderChrome(state: SessionState) {
        val route = router.baseRoute ?: StageRouteMapper.map(state)
        val hasDevice = deviceStore.defaultSn() != null
        val secondaryOpen = router.depth > 1
        controlBarHost.render(ControlBarState.forState(state, route, hasDevice, secondaryOpen), state)
        if (secondaryOpen) {
            overlayHost.hide()
        } else {
            overlayHost.render(state)
        }
    }

    private fun screenFor(route: AppRoute): Screen = screenCache.getOrPut(route) { createScreen(route) }

    private fun createScreen(route: AppRoute): Screen = when (route) {
        AppRoute.HOME -> HomeScreen(
            context = this,
            deviceStore = deviceStore,
            hasToken = { hasToken },
            actions = HomeActions(
                onOpenSettings = { openSettings(NavTransition.SLIDE_LEFT) },
                onOpenPoints = { openPointsCenter() },
                onOpenLogin = { openAccount(NavTransition.SLIDE_RIGHT) },
                onOpenDevices = { openDevices(NavTransition.SLIDE_LEFT) },
                onAddDeviceScan = { launchScan(ScanMode.ADD) },
                onOpenOrders = { openOrderList() },
                onOpenCoupons = { openCouponCenter() }
            ),
            tokenProvider = { TokenReadCache.load(this, tokenStore) },
            scope = lifecycleScope,
            pointsRepository = pointsRepository
        )
        AppRoute.CHECKING -> CheckingScreen(this)
        AppRoute.PRECHECK_PASS,
        AppRoute.PRECHECK_WARNING -> PrecheckPassScreen(
            context = this,
            deviceStore = deviceStore,
            allowSaveAsDefault = false,
            onConfirmStart = { handleConfirmStart() },
            onSelectSku = { skuId -> handleSelectSku(skuId) },
            onSaveAsDefault = {},
            onResetHome = { controller.resetToHome() },
            onOpenLogin = { openAccount() }
        )
        AppRoute.ADD_PASS -> PrecheckPassScreen(
            context = this,
            deviceStore = deviceStore,
            allowSaveAsDefault = true,
            onConfirmStart = {},
            onSelectSku = { skuId -> handleSelectSku(skuId) },
            onSaveAsDefault = { handleSaveAddDeviceToHome() },
            onResetHome = { controller.resetToHome() },
            onOpenLogin = { openAccountViaSettings() }
        )
        AppRoute.PRECHECK_BLOCKED -> PrecheckBlockedScreen(
            context = this,
            onRescan = { mode -> launchScan(mode.toScanMode()) },
            onResetHome = { resetHomeForCurrentFlow() },
            onOpenLogin = { openAccount() }
        )
        AppRoute.LOCATION_TIMEOUT -> LocationTimeoutScreen(
            context = this,
            onRetryLocation = { handleRetryLocation() },
            onResetHome = { controller.resetToHome() }
        )
        AppRoute.LOCATION_DENIED -> LocationDeniedScreen(
            context = this,
            onOpenSystemSettings = { openAppSettings() },
            onRequestPermission = { handleRequestLocationPermission() },
            onResetHome = { controller.resetToHome() }
        )
        AppRoute.CONFIRMING -> ConfirmingScreen(this, deviceStore)
        AppRoute.RUNNING -> RunningScreen(this, deviceStore)
        AppRoute.SYNC_LOST -> SyncLostScreen(this, deviceStore)
        AppRoute.DEVICE_ERROR -> DeviceErrorScreen(this, deviceStore)
        AppRoute.TIMEOUT -> TimeoutScreen(
            context = this,
            deviceStore = deviceStore,
            onRetryStart = { handleRetryTimeoutStart() },
            onLeaveHomeKeepingClue = { controller.resetToHome(clearClue = false) }
        )
        AppRoute.ENDED -> EndedScreen(this)
        AppRoute.REMOTE_END_ACCEPTED -> RemoteEndAcceptedScreen(this)
        AppRoute.END_FAILED -> EndFailedScreen(
            context = this,
            deviceStore = deviceStore,
            onRetryEnd = { handleOpenRemoteEnd() },
            onLeaveHomeKeepingClue = { controller.resetToHome(clearClue = false) }
        )
        AppRoute.STOP_CONFIRM -> StopConfirmScreen(
            context = this,
            deviceStore = deviceStore,
            onOpenRemoteEnd = { handleOpenRemoteEnd() },
            onResetHome = { resetHomeForCurrentFlow() }
        )
        AppRoute.RECOVERY_VERIFYING -> RecoveryVerifyingScreen(this)
        AppRoute.RECOVERY_UNCONFIRMED -> RecoveryUnconfirmedScreen(
            context = this,
            onRetryRecovery = {
                if (!controller.retryRecovery()) toast("当前无法重新核实设备状态")
            },
            onStopScan = { launchScan(ScanMode.STOP) },
            onOpenLogin = { openAccount() },
            onLeaveHomeKeepingClue = { controller.resetToHome(clearClue = false) }
        )
        else -> PlaceholderScreen(this, "二级页面", "请通过对应页面入口进入") { finishFlowToTag(TAG_SETTINGS) }
    }

    private fun onStartHotWater() {
        if (router.depth > 1) return
        val state = controller.state.value
        if (state.isStartLocked) {
            toast("当前已有进行中的启动或用水流程，请勿重复启动")
            return
        }
        val device = deviceStore.defaultDevice()
        if (device == null) {
            launchScan(ScanMode.ADD)
            return
        }
        if (!hasUsableToken()) {
            openAccount()
            return
        }
        if (!controller.startPrecheck(device.sn, FlowMode.NORMAL_START, attachLocation = true)) {
            toast("当前无法开始预检，请稍后重试")
        }
    }

    private fun onEndHotWater() {
        if (overlayHost.activeKind == OverlayHost.KIND_D4) return
        val state = controller.state.value
        if (!state.canShowRemoteEndEntry) {
            launchScan(ScanMode.STOP)
            return
        }
        handleOpenRemoteEnd()
    }

    private fun handleOpenRemoteEnd() {
        if (overlayHost.activeKind == OverlayHost.KIND_D4) return
        val state = controller.state.value
        if (!state.canShowRemoteEndEntry) {
            toast("尚未识别设备，请先扫码识别")
            return
        }
        if (!controller.openRemoteEndDialog()) {
            toast("尚未识别设备，请先扫码识别")
        }
    }

    private fun handleConfirmStart() {
        when (val result = controller.confirmPrecheckAndOpenD2()) {
            is ActionResult.Accepted -> Unit
            is ActionResult.Rejected -> toast(result.reason)
        }
    }

    private fun handleSelectSku(skuId: String) {
        val sku = controller.state.value.precheckResult?.skus?.firstOrNull { it.skuId == skuId }
        if (sku != null && !Phase4Logic.isSkuAvailable(sku)) {
            toast("该出水口当前不可用")
            return
        }
        if (!controller.selectSku(skuId)) {
            toast("当前无法切换出水口，请重新预检")
        }
    }

    private fun handleSaveAddDevice() {
        handleSaveAddDeviceToHome()
    }

    private fun handleSaveAddDeviceToHome() {
        if (controller.saveSelectedDeviceFromPrecheck(setAsDefault = true)) {
            clearTransientChainFlags()
            d2FromManualFlow = false
            controller.resetToHome()
            val home = screenFor(AppRoute.HOME)
            home.render(controller.state.value)
            router.resetToBase(AppRoute.HOME, home)
            renderChrome(controller.state.value)
            toast("已保存为默认设备")
        } else {
            toast("保存设备失败，请重新预检")
        }
    }

    private fun createAddPassScreen(): PrecheckPassScreen = PrecheckPassScreen(
        context = this,
        deviceStore = deviceStore,
        allowSaveAsDefault = true,
        onConfirmStart = {},
        onSelectSku = { skuId -> handleSelectSku(skuId) },
        onSaveAsDefault = { handleSaveAddDeviceToHome() },
        onResetHome = { cancelAddFlowToOrigin() },
        onOpenLogin = { openAccountViaSettings() },
        onCancelFlow = { cancelAddFlowToOrigin() }
    )

    private fun createManualPassScreen(isWarning: Boolean): PrecheckPassScreen = PrecheckPassScreen(
        context = this,
        deviceStore = deviceStore,
        allowSaveAsDefault = false,
        onConfirmStart = { handleConfirmStart() },
        onSelectSku = { skuId -> handleSelectSku(skuId) },
        onSaveAsDefault = {},
        onResetHome = { cancelManualFlowToInput() },
        onOpenLogin = { openAccountViaSettings() },
        onCancelFlow = { cancelManualFlowToInput() }
    )

    private fun openSnInput(mode: FlowMode, initialSn: String = "") {
        val tag = if (mode == FlowMode.ADD_DEVICE) TAG_SN_ADD else TAG_SN_START
        val sameInputAlreadyTop = router.topTag == tag && router.topScreen is SnInputScreen
        if (FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = mode,
                manualFlowActive = manualFlowActive,
                addFlowActive = addFlowActive,
                controllerStage = controller.state.value.stage,
                controllerMode = controller.state.value.mode,
                sameInputAlreadyTop = sameInputAlreadyTop
            )
        ) {
            clearTransientChainFlags()
            controller.resetToHome()
        }
        if (mode == FlowMode.ADD_DEVICE) {
            addOriginTag = if (stackContainsTag(TAG_DEVICES)) TAG_DEVICES else ScreenRouter.BASE_TAG
        }
        val screen = SnInputScreen(
            context = this,
            mode = mode,
            initialSn = initialSn,
            onBackClick = {
                if (mode == FlowMode.ADD_DEVICE) cancelAddFlowToOrigin() else cancelManualFlowToInput()
            },
            onSubmitSn = { inputSn, flowMode -> submitSnPrecheck(inputSn, flowMode) }
        )
        if (router.topTag == tag && router.topScreen is SnInputScreen) {
            router.pop()
        }
        router.push(
            if (mode == FlowMode.ADD_DEVICE) AppRoute.SN_INPUT_ADD else AppRoute.SN_INPUT_START,
            screen,
            tag,
            transition = NavTransition.SLIDE_LEFT
        )
        screen.render(controller.state.value)
        renderChrome(controller.state.value)
    }

    private fun submitSnPrecheck(sn: String, mode: FlowMode) {
        val tokenPresent = hasUsableToken()
        if (!tokenPresent) {
            if (mode == FlowMode.ADD_DEVICE) {
                addOriginTag = if (stackContainsTag(TAG_DEVICES)) TAG_DEVICES else ScreenRouter.BASE_TAG
            }
            val flags = FixLogic.precheckFlagsAfterSubmit(mode, tokenPresent = false, precheckStarted = false)
            manualFlowActive = flags.manualFlowActive
            addFlowActive = flags.addFlowActive
            toast("请先登录或导入 Token 后再进行预检")
            openAccount()
            return
        }
        if (mode == FlowMode.ADD_DEVICE) {
            addOriginTag = if (stackContainsTag(TAG_DEVICES)) TAG_DEVICES else ScreenRouter.BASE_TAG
            startAddPrecheck(sn)
        } else {
            // controller.startPrecheck 会同步发射 PRECHECKING，需先挂链旗标避免主链抢渲染 08；
            // 若返回 false（启动锁拒绝等）立即按失败结果复位为 false。
            manualFlowActive = true
            addFlowActive = false
            val started = controller.startPrecheck(sn, FlowMode.NORMAL_START, attachLocation = true)
            val flags = FixLogic.precheckFlagsAfterSubmit(mode, tokenPresent = true, precheckStarted = started)
            manualFlowActive = flags.manualFlowActive
            addFlowActive = flags.addFlowActive
            if (started) {
                lastSkuAlignedKey = null
            } else {
                toast("当前流程正在进行中，无法重复启动")
            }
        }
    }

    private fun startAddPrecheck(sn: String): Boolean {
        if (!hasUsableToken()) {
            addOriginTag = if (stackContainsTag(TAG_DEVICES)) TAG_DEVICES else addOriginTag
            val flags = FixLogic.precheckFlagsAfterSubmit(FlowMode.ADD_DEVICE, tokenPresent = false, precheckStarted = false)
            manualFlowActive = flags.manualFlowActive
            addFlowActive = flags.addFlowActive
            toast("请先登录或导入 Token 后再添加设备")
            openAccount()
            return false
        }
        // 同样预挂添加链旗标防同步 PRECHECKING 发射被主链抢走；失败立即由下方 flags 复位 false。
        addFlowActive = true
        manualFlowActive = false
        val started = controller.startPrecheck(sn, FlowMode.ADD_DEVICE, attachLocation = false)
        val flags = FixLogic.precheckFlagsAfterSubmit(FlowMode.ADD_DEVICE, tokenPresent = true, precheckStarted = started)
        manualFlowActive = flags.manualFlowActive
        addFlowActive = flags.addFlowActive
        if (!started) {
            toast("当前流程正在进行中，无法重复启动")
            return false
        }
        // 扫码直进预检时，08A 放在当前页之上，11B 取消可清栈回来源
        if (flags.shouldPushLoading && router.topTag != TAG_FLOW_LOADING && router.topScreen !is SnPrecheckLoadingScreen) {
            router.push(AppRoute.CHECKING, SnPrecheckLoadingScreen(this, FlowMode.ADD_DEVICE) { cancelAddFlowToOrigin() }, TAG_FLOW_LOADING)
        }
        return true
    }

    private fun hasUsableToken(): Boolean {
        val present = FixLogic.hasUsableToken(TokenReadCache.load(this, tokenStore))
        hasToken = present
        return present
    }

    private fun stackContainsTag(tag: String): Boolean = router.tags.contains(tag)

    private fun cancelAddFlowToOrigin() {
        val origin = addOriginTag
        clearTransientChainFlags()
        controller.resetToHome()
        when {
            origin == TAG_DEVICES && stackContainsTag(TAG_DEVICES) -> router.finishFlowToTag(TAG_DEVICES)
            origin != ScreenRouter.BASE_TAG && stackContainsTag(origin) -> router.finishFlowToTag(origin)
            else -> {
                router.clearToBase()
                val route = AppRoute.HOME
                val base = screenFor(route)
                router.setBase(route, base)
                base.render(controller.state.value)
            }
        }
        renderChrome(controller.state.value)
    }

    private fun cancelManualFlowToInput() {
        clearTransientChainFlags()
        d2FromManualFlow = false
        controller.resetToHome()
        if (!router.finishFlowToTag(TAG_SN_START)) {
            router.clearToBase()
            val base = screenFor(AppRoute.HOME)
            router.setBase(AppRoute.HOME, base)
            base.render(controller.state.value)
        }
        renderChrome(controller.state.value)
    }

    private fun handleRetryTimeoutStart() {
        when (val result = controller.confirmPrecheckAndOpenD2()) {
            is ActionResult.Accepted -> Unit
            is ActionResult.Rejected -> toast(result.reason)
        }
    }

    private fun handleRetryLocation() {
        if (!hasLocationPermission()) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }
        if (!controller.retryLocation()) {
            toast("当前无法重新获取定位，请返回主页重试")
        }
    }

    private fun handleRequestLocationPermission() {
        if (hasLocationPermission()) {
            if (!controller.retryLocation()) {
                toast("当前无法重新获取定位，请返回主页重试")
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun onResultLeft() {
        when (router.baseRoute) {
            AppRoute.ENDED -> controller.resetToHome()
            AppRoute.REMOTE_END_ACCEPTED -> {
                resetHomeForCurrentFlow()
                openGuideFromSession()
            }
            else -> Unit
        }
    }

    private fun onResultRight() {
        when (router.baseRoute) {
            AppRoute.ENDED -> {
                val restartAction = SessionExitPolicy.decideEndedRestart(
                    hasToken = hasUsableToken(),
                    hasDevice = deviceStore.defaultSn() != null,
                    isStartLocked = controller.state.value.isStartLocked,
                    sn = controller.state.value.sn
                )
                when (restartAction) {
                    SessionExitPolicy.RestartAction.REJECT_LOCKED -> {
                        toast("当前已有进行中的启动或用水流程，请勿重复启动")
                        return
                    }
                    SessionExitPolicy.RestartAction.OPEN_LOGIN -> {
                        openAccount()
                        return
                    }
                    SessionExitPolicy.RestartAction.ADD_DEVICE -> {
                        controller.resetToHome()
                        launchScan(ScanMode.ADD)
                        return
                    }
                    SessionExitPolicy.RestartAction.START_PRECHECK -> Unit
                }
                val sn = controller.state.value.sn
                if (sn.isBlank() || !controller.startPrecheck(sn, FlowMode.NORMAL_START, attachLocation = true)) {
                    controller.resetToHome()
                    toast("无法再次启动，请返回主页重试")
                }
            }
            AppRoute.REMOTE_END_ACCEPTED -> resetHomeForCurrentFlow()
            else -> Unit
        }
    }

    private fun currentSwipePageState(): NavSwipePageState {
        if (!::overlayHost.isInitialized || !::router.isInitialized) return NavSwipePageState.OTHER
        if (overlayHost.isShowing() || addFlowActive || manualFlowActive) return NavSwipePageState.OTHER
        if (router.depth == 1 && router.baseRoute == AppRoute.HOME) return NavSwipePageState.HOME_BASE
        if (router.depth > 1 && router.topTransition == NavTransition.SLIDE_LEFT &&
            !isSwipeExcludedFlowTag(router.topTag)
        ) {
            return NavSwipePageState.SECONDARY_LEFT
        }
        // R5-D：仅主页栈底右入的 29 登录页可右滑返回；28→29 设置链（SLIDE_LEFT）与叠页天然不满足。
        if (router.depth > 1 && router.baseRoute == AppRoute.HOME &&
            router.topTransition == NavTransition.SLIDE_RIGHT &&
            router.topTag == TAG_ACCOUNT && !isSwipeExcludedFlowTag(router.topTag)
        ) {
            return NavSwipePageState.SECONDARY_RIGHT
        }
        return NavSwipePageState.OTHER
    }

    /**
     * 07 手输/预检流程页以 SLIDE_LEFT 入栈且提交前流程旗标尚未置位，
     * 按交接单「流程页左滑不触发」口径在此显式排除，避免与流程取消语义冲突。
     */
    private fun isSwipeExcludedFlowTag(tag: String?): Boolean = when (tag) {
        TAG_SN_START, TAG_SN_ADD, TAG_FLOW_LOADING, TAG_FLOW_PASS -> true
        else -> false
    }

    private fun handleNavSwipe(action: NavSwipeAction) {
        when (action) {
            NavSwipeAction.OPEN_SETTINGS -> openSettings()
            NavSwipeAction.BACK -> handleBack()
            NavSwipeAction.BACK_RIGHT -> handleBack()
            NavSwipeAction.NONE -> Unit
        }
    }

    // ---- R5-C/R5-D 双向跟手拖拽 ----

    private fun handleNavDragStart(direction: NavDragDirection): DragSession? = when (direction) {
        NavDragDirection.OPEN_SETTINGS -> startHomeDragToSettings()
        NavDragDirection.BACK -> startBackDrag(direction)
        NavDragDirection.BACK_RIGHT -> startBackDrag(direction)
    }

    /** 主页右滑：预构建 28 盖在主页之上（新页在上，与点按推入层序一致），随拖拽自左盖入；主页视差右移退让。 */
    private fun startHomeDragToSettings(): DragSession? {
        if (prebuiltSettings != null) return null
        if (router.depth != 1 || router.baseRoute != AppRoute.HOME) return null
        val home = router.topScreen ?: return null
        val settings = buildSettingsScreen()
        val settingsView = settings.rootView
        settingsView.animate().cancel()
        settingsView.alpha = 1f
        settingsView.translationX = -containerWidthPx().toFloat()
        router.cancelPendingExits()
        screenContainer.addView(settingsView, dragLayoutParams())
        settings.render(controller.state.value)
        prebuiltSettings = settings
        val homeView = home.rootView
        // T12：仅 OPEN_SETTINGS 跟手路径接入 dock 淡出（startBackDrag 不传 onProgress）。
        controlBarHost.startDragFollow()
        return DragSession(
            topView = settingsView,
            lowerView = homeView,
            onProgress = { p -> controlBarHost.updateDragFollow(p) },
            onCommitAction = {
                controlBarHost.endDragFollow()
                if (prebuiltSettings === settings) prebuiltSettings = null
                homeView.translationX = 0f
                router.adoptPush(AppRoute.SETTINGS, settings, TAG_SETTINGS, NavTransition.SLIDE_LEFT)
                settings.render(controller.state.value)
                renderChrome(controller.state.value)
            },
            onAbortAction = {
                controlBarHost.endDragFollow()
                if (prebuiltSettings === settings) prebuiltSettings = null
                homeView.translationX = 0f
                screenContainer.removeView(settingsView)
                settings.onDispose()
            }
        )
    }

    /**
     * 返回跟手拖出：BACK（左入页左滑）与 BACK_RIGHT（右入页右滑）共用。
     * 仅下层初始视差位移方向不同（BACK：+w*parallax，下层自右归位；BACK_RIGHT：-w*parallax，下层自左归位），
     * 落点解析、DragSession 机制与完成/放弃回调方向无关。
     */
    private fun startBackDrag(direction: NavDragDirection): DragSession? {
        val landing = peekBackLanding() ?: return null
        val top = router.topScreen ?: return null
        val targetTag = backPlans[top]?.invoke()?.takeIf { it.screen === landing }?.targetTag
        val lower = landing
        val lowerView = lower.rootView
        lowerView.animate().cancel()
        val parallaxOffset = containerWidthPx() * DesignTokens.NAV_DRAG_PARALLAX
        lowerView.translationX = if (direction == NavDragDirection.BACK_RIGHT) -parallaxOffset else parallaxOffset
        lowerView.alpha = 1f
        lower.onShown()
        val topView = top.rootView
        return DragSession(
            topView = topView,
            lowerView = lowerView,
            onCommitAction = {
                val landed = if (targetTag == null) {
                    router.popAdopted()
                } else {
                    router.finishFlowToTagAdopted(targetTag)
                }
                if (!landed) {
                    topView.translationX = 0f
                    lowerView.translationX = 0f
                    lowerView.alpha = 1f
                }
            },
            onAbortAction = {
                topView.translationX = 0f
                lowerView.translationX = 0f
                lowerView.alpha = 1f
            }
        )
    }

    /** 当前栈顶「预期回退落点」：按 handleBack() 的 onBack 语义解析，与紧邻下一层引用一致才返回。 */
    private fun peekBackLanding(): Screen? {
        if (router.depth < 2) return null
        val top = router.topScreen ?: return null
        val target = backPlans[top]?.invoke() ?: return null
        return if (target.screen === router.belowTopScreen) target.screen else null
    }

    private fun expectedLandingForTag(tag: String?): Screen? {
        if (router.depth < 2) return null
        if (router.tags.getOrNull(router.depth - 2) != tag) return null
        return router.belowTopScreen
    }

    /** Screen.onBack() 默认 false → handleBack() 走 router.pop()，落点即紧邻下一层。 */
    private fun registerPopBackPlan(screen: Screen) {
        backPlans[screen] = {
            router.belowTopScreen?.let { BackTarget(it, null) }
        }
    }

    /** Screen.onBack() 覆写为 finishFlowToTag(tag) 的页面：落点 = 栈内该 tag 的 Entry。 */
    private fun registerTagBackPlan(screen: Screen, tagProvider: () -> String?) {
        backPlans[screen] = {
            val tag = tagProvider()
            expectedLandingForTag(tag)?.let { BackTarget(it, tag) }
        }
    }

    private fun containerWidthPx(): Int =
        if (screenContainer.width > 0) {
            screenContainer.width
        } else {
            (DESIGN_FALLBACK_WIDTH_DP * resources.displayMetrics.density).toInt()
        }

    private fun dragLayoutParams(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            Gravity.TOP or Gravity.START
        )

    private fun handleBack() {
        if (overlayHost.handleBack()) return
        val top = router.topScreen
        if (router.depth > 1 && top != null) {
            if (top.onBack()) return
            if (router.pop()) return
        }
        if (router.pop()) return
        val route = router.baseRoute ?: AppRoute.HOME
        val state = controller.state.value
        val runningChain = state.isStartLocked ||
            state.stage == SessionStage.TIMEOUT ||
            state.stage == SessionStage.SYNC_LOST ||
            state.stage == SessionStage.DEVICE_ERROR ||
            state.stage == SessionStage.END_FAILED
        when {
            runningChain -> toast("退出 App 不会自动停水，可使用底部「结束热水」")
            addFlowActive -> cancelAddFlowToOrigin()
            manualFlowActive -> cancelManualFlowToInput()
            route == AppRoute.HOME -> finish()
            route == AppRoute.RECOVERY_VERIFYING || route == AppRoute.RECOVERY_UNCONFIRMED -> finish()
            else -> resetHomeForCurrentFlow()
        }
    }

    private fun shouldRunColdStartRecovery(savedInstanceState: Bundle?): Boolean {
        val sameController = recoveredControllerRef?.get() === controller
        return SessionExitPolicy.shouldRunColdStartRecovery(
            savedInstanceStatePresent = savedInstanceState != null,
            hasSessionClue = deviceStore.loadSessionClue() != null,
            controllerAlreadyHandled = sameController
        )
    }

    private fun resetHomeForCurrentFlow() {
        val state = controller.state.value
        controller.resetToHome(clearClue = SessionExitPolicy.shouldClearClueOnHomeReset(state))
    }

    private fun launchScan(mode: ScanMode) {
        scanLauncher.launch(
            Intent(this, ScanActivity::class.java).putExtra(ScanActivity.EXTRA_MODE, mode.wire)
        )
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun pushSecondary(
        route: AppRoute,
        tag: String,
        screen: Screen,
        transition: NavTransition = NavTransition.SLIDE_LEFT
    ) {
        router.push(route, screen, tag, transition)
        screen.render(controller.state.value)
        renderChrome(controller.state.value)
    }

    private fun finishFlowToTag(tag: String) {
        if (router.finishFlowToTag(tag)) return
        if (router.topTag != tag) {
            router.clearToBase(notifyStackChanged = false)
        }
        val top = router.topScreen ?: return
        top.onShown()
        top.onRefresh()
        top.render(controller.state.value)
        renderChrome(controller.state.value)
    }

    private fun buildSettingsScreen(): SettingsScreen {
        val screen = SettingsScreen(
            context = this,
            tokenStore = tokenStore,
            deviceStore = deviceStore,
            onOpenAccount = { openAccount() },
            onOpenDevices = { openDevices() },
            onOpenAppearance = { openAppearance() },
            onOpenGuide = { openGuideFromSettings() },
            onOpenAbout = { openAbout() },
            onBack = { finishFlowToTag(ScreenRouter.BASE_TAG) },
            onAutoSignInChanged = { enabled -> if (enabled) scheduleAutoSignInIfNeeded() }
        )
        registerPopBackPlan(screen)
        return screen
    }

    private fun openSettings(transition: NavTransition = NavTransition.SLIDE_LEFT) {
        if (router.topTag == TAG_SETTINGS) return
        pushSecondary(
            AppRoute.SETTINGS,
            TAG_SETTINGS,
            buildSettingsScreen(),
            transition = transition
        )
    }

    private fun openAccount(transition: NavTransition = NavTransition.SLIDE_LEFT) {
        if (router.topTag == TAG_ACCOUNT) return
        pushSecondary(AppRoute.ACCOUNT, TAG_ACCOUNT, buildAccountScreen(), transition = transition)
    }

    private fun buildAccountScreen(): AccountScreen {
        val screen = AccountScreen(
            context = this,
            tokenStore = tokenStore,
            deviceStore = deviceStore,
            controller = controller,
            scope = lifecycleScope,
            onTokenChanged = {
                hasToken = TokenReadCache.load(this, tokenStore).isNotBlank()
                if (router.baseRoute == AppRoute.HOME && router.depth == 1) {
                    (screenCache[AppRoute.HOME] as? HomeScreen)?.onShown()
                }
                router.topScreen?.let { top ->
                    top.render(controller.state.value)
                }
                renderChrome(controller.state.value)
            },
            onBack = { finishFlowToTag(if (stackContainsTag(TAG_SETTINGS)) TAG_SETTINGS else ScreenRouter.BASE_TAG) },
            onFlowFinished = {
                hasToken = TokenReadCache.load(this, tokenStore).isNotBlank()
                // 登录成功 / 导入 Token 成功统一 finishFlowTo(28)：栈中无 28 时回栈底主页
                finishFlowToTag(if (stackContainsTag(TAG_SETTINGS)) TAG_SETTINGS else ScreenRouter.BASE_TAG)
            },
            onToast = { toast(it) }
        )
        registerPopBackPlan(screen)
        return screen
    }

    private fun openAccountViaSettings() {
        if (stackContainsTag(TAG_ACCOUNT)) return
        if (!stackContainsTag(TAG_SETTINGS)) openSettings()
        openAccount()
    }

    private fun openAppearance() {
        if (router.topTag == TAG_APPEARANCE) return
        val screen = AppearanceScreen(this, SessionRuntime.themeBridge(this)) {
            finishFlowToTag(if (stackContainsTag(TAG_SETTINGS)) TAG_SETTINGS else ScreenRouter.BASE_TAG)
        }
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.APPEARANCE, TAG_APPEARANCE, screen)
    }

    private fun openGuideFromSettings() {
        if (router.topTag == TAG_GUIDE) return
        val screen = GuideScreen(this, Phase4Logic.GuideOrigin.SETTINGS) {
            finishFlowToTag(if (stackContainsTag(TAG_SETTINGS)) TAG_SETTINGS else ScreenRouter.BASE_TAG)
        }
        // GuideScreen.onBack 走 onBackAction：SETTINGS 源 finishFlowToTag(SETTINGS/BASE)
        registerTagBackPlan(screen) {
            if (stackContainsTag(TAG_SETTINGS)) TAG_SETTINGS else ScreenRouter.BASE_TAG
        }
        pushSecondary(AppRoute.GUIDE, TAG_GUIDE, screen)
    }

    private fun openGuideFromSession() {
        if (router.topTag == TAG_GUIDE) return
        val screen = GuideScreen(this, Phase4Logic.GuideOrigin.SESSION) {
            clearTransientChainFlags()
            controller.resetToHome(clearClue = SessionExitPolicy.shouldClearClueOnHomeReset(controller.state.value))
            router.clearToBase()
            val base = screenFor(AppRoute.HOME)
            router.setBase(AppRoute.HOME, base)
            base.render(controller.state.value)
            renderChrome(controller.state.value)
        }
        // SESSION 源回退 = clearToBase + setBase(新 Home 实例)，不是紧邻下一层 -> 不注册，降级 R5-B 抬手
        backPlans[screen] = { null }
        pushSecondary(AppRoute.GUIDE, TAG_GUIDE, screen)
    }

    private fun openAbout() {
        if (router.topTag == TAG_ABOUT) return
        val screen = AboutScreen(
            context = this,
            scope = lifecycleScope,
            onToast = { toast(it) },
            onBack = {
                finishFlowToTag(if (stackContainsTag(TAG_SETTINGS)) TAG_SETTINGS else ScreenRouter.BASE_TAG)
            }
        )
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.ABOUT, TAG_ABOUT, screen)
    }

    private fun openDevices(transition: NavTransition = NavTransition.SLIDE_LEFT) {
        if (router.topTag == TAG_DEVICES) return
        val originTag = router.topTag ?: ScreenRouter.BASE_TAG
        val screen = DevicesManageScreen(
            context = this,
            deviceStore = deviceStore,
            onBack = { finishFlowToTag(originTag) },
            onScanAdd = {
                addOriginTag = TAG_DEVICES
                launchScan(ScanMode.ADD)
            },
            onManualAdd = {
                addOriginTag = TAG_DEVICES
                openSnInput(FlowMode.ADD_DEVICE)
            },
            onOpenDetail = { sn -> openDeviceDetail(sn) },
            onToast = { toast(it) }
        )
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.DEVICES, TAG_DEVICES, screen, transition = transition)
    }

    private fun openDeviceDetail(sn: String) {
        val screen = DeviceDetailScreen(
            context = this,
            deviceStore = deviceStore,
            tokenStore = tokenStore,
            sn = sn,
            scope = lifecycleScope,
            onBackToManage = { finishFlowToTag(TAG_DEVICES) },
            onRemoved = { finishFlowToTag(TAG_DEVICES) },
            onToast = { toast(it) }
        )
        // DeviceDetailScreen.onBack -> onBackToManage -> finishFlowToTag(TAG_DEVICES)
        registerTagBackPlan(screen) { TAG_DEVICES }
        pushSecondary(AppRoute.DEVICE_DETAIL, TAG_DEVICE_DETAIL + "_" + sn, screen)
    }

    private fun openPointsPlaceholder() = openPointsCenter()

    private fun openPointsCenter() {
        if (router.topTag == TAG_POINTS) return
        val screen = PointsCenterScreen(
            context = this,
            repository = pointsRepository,
            tokenProvider = { TokenReadCache.load(this, tokenStore) },
            scope = lifecycleScope,
            onBack = { router.pop() },
            onOpenLogin = { openAccount() }
        )
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.POINTS_CENTER, TAG_POINTS, screen)
    }

    /**
     * Lite 增强自动签到：冷启动不阻塞首帧，进程内最多一次；
     * UNLOCKING/CONFIRMING/RUNNING 期间延后到回主页，一直锁定到进程结束则放弃本次。
     */
    internal fun scheduleAutoSignInIfNeeded() {
        if (!PointsRepository.autoSignInEnabled(this)) return
        if (autoSignInJob?.isActive == true) return
        autoSignInJob = lifecycleScope.launch {
            kotlinx.coroutines.delay(900L)
            repeat(40) { round ->
                val state = controller.state.value
                if (!state.isStartLocked) {
                    val ok = runCatching {
                        pointsRepository.tryAutoSignIn(stageLocked = state.isStartLocked, attemptTag = "home_round_$round")
                    }.getOrDefault(false)
                    if (ok) {
                        if (router.baseRoute == AppRoute.HOME && router.depth == 1) {
                            (screenCache[AppRoute.HOME] as? HomeScreen)?.let { home ->
                                home.onShown()
                                home.onRefresh()
                            }
                        }
                    }
                    return@launch
                }
                kotlinx.coroutines.delay(1500L)
            }
        }
    }

    private fun openOrderList() {
        if (router.topTag == TAG_ORDERS) return
        val screen = OrderListScreen(
            context = this,
            tokenProvider = { TokenReadCache.load(this, tokenStore) },
            scope = lifecycleScope,
            onBack = { router.pop() },
            onOpenLogin = { openAccount() },
            onOpenOrder = { item -> openOrderDetail(item.id, item.orderNo) }
        )
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.ORDER_LIST, TAG_ORDERS, screen)
    }

    private fun openOrderDetail(orderId: String, orderNo: String) {
        if (orderId.isBlank()) return
        val tag = "${TAG_ORDER_DETAIL}_$orderId"
        if (router.topTag == tag) return
        val screen = OrderDetailScreen(
            context = this,
            orderId = orderId,
            orderNo = orderNo,
            tokenProvider = { TokenReadCache.load(this, tokenStore) },
            scope = lifecycleScope,
            onBack = { router.pop() }
        )
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.ORDER_DETAIL, tag, screen)
    }

    private fun openCouponCenter() {
        if (router.topTag == TAG_COUPONS) return
        val screen = CouponCenterScreen(
            context = this,
            deviceStore = deviceStore,
            tokenProvider = { TokenReadCache.load(this, tokenStore) },
            scope = lifecycleScope,
            onBack = { router.pop() },
            onOpenLogin = { openAccount() }
        )
        registerPopBackPlan(screen)
        pushSecondary(AppRoute.COUPON_CENTER, TAG_COUPONS, screen)
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun FlowMode.toScanMode(): ScanMode = when (this) {
        FlowMode.ADD_DEVICE -> ScanMode.ADD
        FlowMode.STOP_ONLY -> ScanMode.STOP
        FlowMode.NORMAL_START -> ScanMode.START
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}

