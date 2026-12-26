package com.lite.shower.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.lite.shower.MainActivity
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.SavedDevice
import com.lite.shower.data.SessionClue
import com.lite.shower.data.SkuInfo
import com.lite.shower.data.TokenStore
import com.lite.shower.session.LocationGateway
import com.lite.shower.session.LocationTracker
import com.lite.shower.session.RawLocation
import com.lite.shower.session.SessionRuntime
import com.lite.shower.session.ShowerNetworkGateway
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.session.ShowerSyncReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Debug-only fake session harness for walking the real MainActivity shell/screens/overlays
 * without a production token or real device. Never included in release builds.
 */
object FakeSessionRuntime {
    const val DEMO_SN = "869108060000001"
    const val DEMO_SKU = "SKU_10023"
    const val DEMO_GOODS_ID = "DEMO_GID_10023"
    const val DEMO_TOKEN = "FAKE_DEBUG_TOKEN_NOT_PRODUCTION"
    const val TAG = "Phase3FakeSession"

    @Volatile var syncMode: String = "ok"
    @Volatile var unlockMode: String = "ok"
    @Volatile var precheckWarnings: Boolean = false
    @Volatile var syncDelayMs: Long = 120L
    @Volatile var precheckDelayMs: Long = 900L
    @Volatile var unlockDelayMs: Long = 700L
    @Volatile var remoteEndDelayMs: Long = 500L
    @Volatile var pollTimeout: Boolean = false
    @Volatile var remoteEndFail: Boolean = false
    @Volatile var precheckBlock: Boolean = false
    @Volatile var multiSku: Boolean = false
    @Volatile var precheckThrowLoginRequired: Boolean = false
    @Volatile var fakeLoginDelayMs: Long = 900L
    @Volatile var flipSkuUnavailabilityOnNextCall: Boolean = false
    @Volatile var skuFlipMode: Boolean = false
    val fakeLoginCalls = AtomicInteger(0)
    val bgDriveJobs = java.util.concurrent.CopyOnWriteArrayList<kotlinx.coroutines.Job>()
    val skuPrecheckCallCounter = AtomicInteger(0)

    val precheckCalls = AtomicInteger(0)
    val unlockCalls = AtomicInteger(0)
    val syncCalls = AtomicInteger(0)
    val remoteEndCalls = AtomicInteger(0)

    fun reset() {
        syncMode = "ok"
        unlockMode = "ok"
        precheckWarnings = false
        syncDelayMs = 120L
        precheckDelayMs = 900L
        unlockDelayMs = 700L
        remoteEndDelayMs = 500L
        fakeLoginDelayMs = 900L
        pollTimeout = false
        remoteEndFail = false
        precheckBlock = false
        multiSku = false
        precheckThrowLoginRequired = false
        fakeLoginCalls.set(0)
        flipSkuUnavailabilityOnNextCall = false
        skuFlipMode = false
        skuPrecheckCallCounter.set(0)
        bgDriveJobs.forEach { it.cancel() }
        bgDriveJobs.clear()
        precheckCalls.set(0)
        unlockCalls.set(0)
        syncCalls.set(0)
        remoteEndCalls.set(0)
    }
}

object FakeSessionTracker {
    @Volatile var lastMainActivity: android.app.Activity? = null
}

class FakeNetworkGateway : ShowerNetworkGateway {
    override suspend fun precheck(sn: String, onLog: (String) -> Unit): PrecheckResult {
        FakeSessionRuntime.precheckCalls.incrementAndGet()
        delay(FakeSessionRuntime.precheckDelayMs)
        if (FakeSessionRuntime.precheckThrowLoginRequired) {
            throw IllegalStateException("模拟服务端鉴权失败：未登录或 Token 失效")
        }
        if (FakeSessionRuntime.precheckBlock) {
            return PrecheckResult(
                sn = sn,
                goodsId = "",
                skuId = "",
                categoryCode = "08",
                isBluetooth = 0,
                payment = "支付宝免密",
                deviceErrorCode = null,
                needRealName = false,
                locNeedCheck = false,
                supportAppUserFinish = true,
                skus = emptyList(),
                warnings = emptyList(),
                blockers = listOf("模拟停水预检拦截：未识别到可停止设备")
            )
        }
        val flipCall = FakeSessionRuntime.skuPrecheckCallCounter.incrementAndGet()
        val skuList = if (FakeSessionRuntime.skuFlipMode) {
            // R7 走查：保持默认选中 SKU_10023 可用，翻转非选中 SKU_20002 可用性
            val secondStock = if (flipCall % 2 == 1) 1 else 0
            listOf(
                SkuInfo(
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    name = "1号淋浴口",
                    feature = "1号出水口",
                    price = "1.50",
                    stockState = 1,
                    scanAvailable = true
                ),
                SkuInfo(
                    skuId = "SKU_20002",
                    name = "2号淋浴口",
                    feature = "2号出水口",
                    price = "2.00",
                    stockState = secondStock,
                    scanAvailable = true
                )
            )
        } else if (FakeSessionRuntime.multiSku) {
            listOf(
                SkuInfo(
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    name = "1号淋浴口",
                    feature = "1号出水口",
                    price = "1.50",
                    stockState = 1,
                    scanAvailable = true
                ),
                SkuInfo(
                    skuId = "SKU_20002",
                    name = "2号淋浴口",
                    feature = "2号出水口",
                    price = "2.00",
                    stockState = 1,
                    scanAvailable = true
                ),
                SkuInfo(
                    skuId = "SKU_30003",
                    name = "3号淋浴口",
                    feature = "3号出水口",
                    price = "2.50",
                    stockState = 0,
                    scanAvailable = true
                )
            )
        } else {
            listOf(
                SkuInfo(
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    name = "1号淋浴口",
                    feature = "1号出水口",
                    price = "1.50",
                    stockState = 1,
                    scanAvailable = true
                )
            )
        }
        return PrecheckResult(
            sn = sn,
            goodsId = FakeSessionRuntime.DEMO_GOODS_ID,
            skuId = FakeSessionRuntime.DEMO_SKU,
            categoryCode = "08",
            isBluetooth = 0,
            payment = "支付宝免密",
            deviceErrorCode = null,
            needRealName = false,
            locNeedCheck = false,
            supportAppUserFinish = true,
            skus = skuList,
            warnings = if (FakeSessionRuntime.precheckWarnings) {
                listOf("模拟非阻断提示：请确认设备旁无人")
            } else {
                emptyList()
            },
            blockers = emptyList()
        )
    }

    override suspend fun unlockOnce(
        pre: PrecheckResult,
        skuId: String,
        lat: Double,
        lng: Double,
        onLog: (String) -> Unit
    ): Pair<Boolean, String> {
        FakeSessionRuntime.unlockCalls.incrementAndGet()
        delay(FakeSessionRuntime.unlockDelayMs)
        return if (FakeSessionRuntime.unlockMode == "fail") {
            Pair(false, "启动失败：模拟风控拒绝\n第二行服务端原文")
        } else {
            Pair(true, "FAKE_MSG_001|FAKE_ORDER_001")
        }
    }

    override suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
        if (FakeSessionRuntime.pollTimeout) return false
        onAttempt(1, true, "state=OK")
        return true
    }

    override suspend fun showerSync(skuId: String): ShowerSyncReading {
        FakeSessionRuntime.syncCalls.incrementAndGet()
        delay(FakeSessionRuntime.syncDelayMs)
        return when (FakeSessionRuntime.syncMode) {
            "transport" -> ShowerSyncReading(-1, transportError = "模拟断网")
            "device_error" -> ShowerSyncReading(6, msg = "设备异常（模拟）")
            "ended" -> ShowerSyncReading(3, msg = "用水已结束（模拟）")
            else -> ShowerSyncReading(1, msg = "运行中（模拟）")
        }
    }

    override suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String> {
        FakeSessionRuntime.remoteEndCalls.incrementAndGet()
        delay(FakeSessionRuntime.remoteEndDelayMs)
        if (FakeSessionRuntime.remoteEndFail) {
            return Pair(false, "远程结束未成功（模拟；请检查现场水流并长按机身物理结束键）")
        }
        return Pair(true, "远程结束请求已受理（模拟；请现场确认已停止出水）")
    }

    override suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String = "ok"
}

class FakeLocationGateway : LocationGateway {
    override fun hasLocationPermission(): Boolean = true
    override fun isLocationEnabled(): Boolean = true
    override fun lastKnownFixes(): List<RawLocation> = listOf(
        RawLocation(31.23040123, 121.47370123, 25f, SystemClock.elapsedRealtime())
    )
    override suspend fun requestSingleLocation(): RawLocation =
        RawLocation(31.23040123, 121.47370123, 25f, SystemClock.elapsedRealtime())
}

class FakeSessionLauncherActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FakeSessionRuntime.reset()
        val scenario = intent.getStringExtra("scenario") ?: "normal"
        val palette = intent.getStringExtra("palette")
        val syncMode = intent.getStringExtra("syncMode")
        val syncDelay = intent.getStringExtra("syncDelayMs")?.toLongOrNull()
        if (syncMode != null) FakeSessionRuntime.syncMode = syncMode
        if (syncDelay != null) FakeSessionRuntime.syncDelayMs = syncDelay
        if (intent.getBooleanExtra("warnings", false)) FakeSessionRuntime.precheckWarnings = true
        if (intent.getBooleanExtra("unlockFail", false)) FakeSessionRuntime.unlockMode = "fail"
        if (intent.getBooleanExtra("pollTimeout", false)) FakeSessionRuntime.pollTimeout = true
        if (intent.getBooleanExtra("remoteEndFail", false)) FakeSessionRuntime.remoteEndFail = true
        if (intent.getBooleanExtra("precheckBlock", false)) FakeSessionRuntime.precheckBlock = true

        val store = SessionRuntime.deviceStore(this)
        store.listDevices().forEach { store.removeDevice(it.sn) }
        store.clearSessionClue()
        if (!intent.getBooleanExtra("noDevice", false)) {
            store.saveDevice(
                SavedDevice(
                    sn = FakeSessionRuntime.DEMO_SN,
                    name = "宿舍淋浴 01",
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    skuLabel = "1号出水口",
                    referencePrice = "1.50",
                    goodsId = FakeSessionRuntime.DEMO_GOODS_ID,
                    categoryCode = "08",
                    payment = "支付宝免密",
                    supportAppUserFinish = true
                ),
                setAsDefault = true
            )
        }
        if (!palette.isNullOrBlank()) {
            SessionRuntime.themeBridge(this).persistAndApply(palette)
        }

        val tokenStore = TokenStore(this)
        if (scenario == "recovery_notoken") {
            tokenStore.clear()
        } else {
            tokenStore.saveToken(FakeSessionRuntime.DEMO_TOKEN)
        }
        com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest(null)

        if (scenario == "recovery" || scenario == "recovery_notoken") {
            val now = System.currentTimeMillis()
            val bootCount = try {
                Settings.Global.getLong(contentResolver, Settings.Global.BOOT_COUNT, -1L)
            } catch (_: Exception) {
                -1L
            }
            store.saveSessionClue(
                SessionClue(
                    lastActiveSn = FakeSessionRuntime.DEMO_SN,
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    startWallMs = now - 70_000L,
                    bootCount = bootCount,
                    bootWallMs = now - SystemClock.elapsedRealtime(),
                    goodsId = FakeSessionRuntime.DEMO_GOODS_ID
                )
            )
        }

        val controller = ShowerSessionController(
            network = FakeNetworkGateway(),
            deviceStore = store,
            locationTracker = LocationTracker(
                FakeLocationGateway(),
                elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }
            ),
            hasTokenProvider = { tokenStore.loadToken().isNotBlank() },
            elapsedRealtimeProvider = { SystemClock.elapsedRealtime() },
            wallClockProvider = { System.currentTimeMillis() },
            bootCountProvider = {
                try {
                    Settings.Global.getLong(contentResolver, Settings.Global.BOOT_COUNT, -1L)
                } catch (_: Exception) {
                    -1L
                }
            },
            bootWallMsProvider = { System.currentTimeMillis() - SystemClock.elapsedRealtime() },
            dispatcher = Dispatchers.Default
        )
        injectController(controller)
        Log.i(
            FakeSessionRuntime.TAG,
            "LAUNCH scenario=$scenario palette=${palette.orEmpty()} sync=${FakeSessionRuntime.syncMode} " +
                "warnings=${FakeSessionRuntime.precheckWarnings} unlock=${FakeSessionRuntime.unlockMode}"
        )
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        )
        finish()
    }

    private fun injectController(controller: ShowerSessionController) {
        try {
            val field = SessionRuntime::class.java.getDeclaredField("controllerInstance")
            field.isAccessible = true
            (field.get(null) as? ShowerSessionController)?.dispose()
            MainActivity.resetColdStartRecoveryForDebug()
            field.set(null, controller)
        } catch (e: Exception) {
            Log.e(FakeSessionRuntime.TAG, "INJECT_FAILED", e)
        }
    }
}

class FakeSessionControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SET_SYNC -> {
                intent.getStringExtra("mode")?.let { FakeSessionRuntime.syncMode = it }
            }
            ACTION_SET_UNLOCK -> {
                intent.getStringExtra("mode")?.let { FakeSessionRuntime.unlockMode = it }
            }
            ACTION_SET_DELAYS -> {
                intent.getStringExtra("syncDelayMs")?.toLongOrNull()?.let {
                    FakeSessionRuntime.syncDelayMs = it
                }
                intent.getStringExtra("precheckDelayMs")?.toLongOrNull()?.let {
                    FakeSessionRuntime.precheckDelayMs = it
                }
                intent.getStringExtra("fakeLoginDelayMs")?.toLongOrNull()?.let {
                    FakeSessionRuntime.fakeLoginDelayMs = it
                    Log.i(FakeSessionRuntime.TAG, "DELAYS_UPDATED fakeLoginDelayMs=${FakeSessionRuntime.fakeLoginDelayMs}")
                }
            }
            ACTION_RESET -> {
                SessionRuntime.controller(context).resetToHome()
                FakeSessionRuntime.reset()
                com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest(null)
                Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_HOOK_CLEARED_BY_RESET fakeLoginDelayMs=${FakeSessionRuntime.fakeLoginDelayMs}")
            }
            ACTION_DEBUG_D1 -> {
                when (val d1Action = intent.getStringExtra("action")) {
                    "query_stats" -> {
                        Log.i(
                            FakeSessionRuntime.TAG,
                            "D1_STATS createdRef=${com.lite.shower.ui.CaptchaDialog.lastCreatedWebViewForTest != null} " +
                                "destroyedCount=${com.lite.shower.ui.CaptchaDialog.lastDestroyedCountForTest}"
                        )
                    }
                    "set_fake_login" -> {
                        com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest { _, _ ->
                            Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_EXEC_START delayMs=${FakeSessionRuntime.fakeLoginDelayMs}")
                            kotlinx.coroutines.delay(FakeSessionRuntime.fakeLoginDelayMs)
                            val callNo = FakeSessionRuntime.fakeLoginCalls.incrementAndGet()
                            Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_EXEC_DONE count=$callNo")
                            FakeSessionRuntime.DEMO_TOKEN + "_LOGIN_" + callNo
                        }
                        Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_HOOK_SET")
                    }
                    "clear_fake_login" -> {
                        com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest(null)
                        Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_HOOK_CLEARED")
                    }
                    "set_multi_sku" -> {
                        FakeSessionRuntime.multiSku = intent.getBooleanExtra("enabled", true)
                        Log.i(FakeSessionRuntime.TAG, "MULTI_SKU_SET enabled=${FakeSessionRuntime.multiSku}")
                    }
                    "set_throw_login" -> {
                        FakeSessionRuntime.precheckThrowLoginRequired = intent.getBooleanExtra("enabled", true)
                        Log.i(FakeSessionRuntime.TAG, "PRECHECK_THROW_SET enabled=${FakeSessionRuntime.precheckThrowLoginRequired}")
                    }
                    "clear_token_only" -> {
                        TokenStore(context).clear()
                        SessionRuntime.syncTokenFromStore()
                        Log.i(FakeSessionRuntime.TAG, "TOKEN_CLEARED_BY_DEBUG")
                    }
                    "save_sku" -> {
                        val store = SessionRuntime.deviceStore(context)
                        val sn = intent.getStringExtra("sn") ?: FakeSessionRuntime.DEMO_SN
                        val skuId = intent.getStringExtra("skuId") ?: FakeSessionRuntime.DEMO_SKU
                        val label = intent.getStringExtra("label") ?: "2号出水口"
                        val ok = store.updateSku(sn, skuId, label, "2.00")
                        Log.i(FakeSessionRuntime.TAG, "SKU_SAVED ok=$ok sn=$sn skuId=$skuId current=${store.getDevice(sn)?.skuId}")
                    }
                    "reset_controller_home" -> {
                        SessionRuntime.controller(context).resetToHome()
                        Log.i(FakeSessionRuntime.TAG, "CONTROLLER_RESET_HOME")
                    }
                    "drive_background_running" -> {
                        val controller = SessionRuntime.controller(context)
                        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                            val ok = controller.startPrecheck(FakeSessionRuntime.DEMO_SN, com.lite.shower.session.FlowMode.NORMAL_START, attachLocation = true)
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE startPrecheck=$ok")
                            delay(3500L)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val r1 = controller.confirmPrecheckAndOpenD2()
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE openD2=$r1 stage=${controller.state.value.stage}")
                            delay(400L)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val r2 = controller.startUnlock()
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE startUnlock=$r2")
                            delay(2500L)
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE finalStage=${controller.state.value.stage} locked=${controller.state.value.isStartLocked}")
                        }
                        FakeSessionRuntime.bgDriveJobs.add(job)
                        job.invokeOnCompletion { FakeSessionRuntime.bgDriveJobs.remove(job) }
                        Log.i(FakeSessionRuntime.TAG, "BG_DRIVE_STARTED activeJobs=${FakeSessionRuntime.bgDriveJobs.size}")
                    }
                    "cancel_bg_drive" -> {
                        FakeSessionRuntime.bgDriveJobs.forEach { it.cancel() }
                        FakeSessionRuntime.bgDriveJobs.clear()
                        Log.i(FakeSessionRuntime.TAG, "BG_DRIVE_CANCELLED remaining=${FakeSessionRuntime.bgDriveJobs.size}")
                    }
                    "scan_result" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        val modeWire = intent.getStringExtra("mode") ?: "start"
                        val scanSn = intent.getStringExtra("sn") ?: FakeSessionRuntime.DEMO_SN
                        if (act != null) {
                            val m = com.lite.shower.MainActivity::class.java.getDeclaredMethod(
                                "handleScanPrecheckResult",
                                String::class.java,
                                String::class.java,
                                Boolean::class.javaPrimitiveType
                            )
                            m.isAccessible = true
                            act.runOnUiThread {
                                m.invoke(act, scanSn, modeWire, false)
                                Log.i(FakeSessionRuntime.TAG, "SCAN_RESULT_INVOKED mode=$modeWire sn=$scanSn")
                            }
                        }
                    }
                    "same_frame_modal_dismiss" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val parentField = com.lite.shower.MainActivity::class.java.getDeclaredField("rootFrame")
                                parentField.isAccessible = true
                                val root = parentField.get(act) as android.view.ViewGroup
                                val modal = com.lite.shower.ui.components.ModalController(act)
                                repeat(10) {
                                    val shell = com.lite.shower.ui.components.ModalShellView(act).configureShell("同帧开关测试", showCloseButton = false)
                                    modal.showInOverlay(root, 1, shell, cancelableOutside = false, kind = "r3_test", onCancel = null)
                                    modal.dismissOverlay(notifyCallback = false)
                                }
                                Log.i(FakeSessionRuntime.TAG, "R3_SAME_FRAME_DISMISS_DONE count=10")
                            }
                        }
                    }
                    "r6_orphan_flow_frame" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router")
                                routerField.isAccessible = true
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val flagsMethod = clazz.getDeclaredMethod("clearTransientChainFlags")
                                flagsMethod.isAccessible = true
                                flagsMethod.invoke(act)
                                val manualField = clazz.getDeclaredField("manualFlowActive")
                                manualField.isAccessible = true
                                manualField.setBoolean(act, true)
                                router.push(
                                    com.lite.shower.ui.nav.AppRoute.CHECKING,
                                    com.lite.shower.ui.screens.SnPrecheckLoadingScreen(act, com.lite.shower.session.FlowMode.NORMAL_START) {},
                                    "page_08_flow"
                                )
                                SessionRuntime.controller(act).resetToHome()
                                Log.i(FakeSessionRuntime.TAG, "R6_ORPHAN_TRIGGERED topTag=${router.topTag} depth=${router.depth}")
                            }
                        }
                    }
                    "t2_on_top_home_reset" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val mfField = clazz.getDeclaredField("manualFlowActive").apply { isAccessible = true }
                                mfField.setBoolean(act, true)
                                SessionRuntime.controller(act).resetToHome()
                                act.window.decorView.postDelayed({
                                    Log.i(
                                        FakeSessionRuntime.TAG,
                                        "T2_ON_TOP_TRIGGERED tags=${router.tags} depth=${router.depth} " +
                                            "topTag=${router.topTag} base=${router.baseRoute} manual=${mfField.getBoolean(act)}"
                                    )
                                }, 300L)
                            }
                        }
                    }
                    "set_sku_flip" -> {
                        FakeSessionRuntime.skuFlipMode = intent.getBooleanExtra("enabled", true)
                        FakeSessionRuntime.skuPrecheckCallCounter.set(0)
                        Log.i(FakeSessionRuntime.TAG, "SKU_FLIP_SET enabled=${FakeSessionRuntime.skuFlipMode}")
                    }
                    "r7_render_sku_flip" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        val unavailable = intent.getBooleanExtra("unavailable", true)
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val top = router.topScreen
                                val st = SessionRuntime.controller(act).state.value
                                val pre = st.precheckResult
                                if (top is com.lite.shower.ui.screens.PrecheckPassScreen && pre != null) {
                                    val flipped = pre.copy(
                                        skus = listOf(
                                            pre.skus.firstOrNull { it.skuId == FakeSessionRuntime.DEMO_SKU }
                                                ?: SkuInfo(FakeSessionRuntime.DEMO_SKU, "1号淋浴口", "1号出水口", "1.50", 1, true),
                                            SkuInfo("SKU_20002", "2号淋浴口", "2号出水口", "2.00", if (unavailable) 0 else 1, true)
                                        )
                                    )
                                    val sameKeyFieldsExceptSkus = st.copy(skuId = FakeSessionRuntime.DEMO_SKU, precheckResult = flipped)
                                    top.render(sameKeyFieldsExceptSkus)
                                    Log.i(
                                        FakeSessionRuntime.TAG,
                                        "R7_RENDER_FLIP_DONE unavailable=$unavailable topIdentity=${System.identityHashCode(top)} " +
                                            "stage=${st.stage} skuId=${sameKeyFieldsExceptSkus.skuId} tag=${router.topTag}"
                                    )
                                } else {
                                    Log.e(FakeSessionRuntime.TAG, "R7_RENDER_FLIP_SKIPPED topClass=${top?.javaClass?.simpleName} hasPre=${pre != null}")
                                }
                            }
                        }
                    }
                    "inspect_stack" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router")
                                routerField.isAccessible = true
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val mf = clazz.getDeclaredField("manualFlowActive").apply { isAccessible = true }.getBoolean(act)
                                val af = clazz.getDeclaredField("addFlowActive").apply { isAccessible = true }.getBoolean(act)
                                val dockField = clazz.getDeclaredField("controlBarHost")
                                dockField.isAccessible = true
                                val dockHost = dockField.get(act)
                                val dockLayerField = dockHost.javaClass.getMethod("getDockLayer")
                                val dockLayer = dockLayerField.invoke(dockHost) as android.view.View
                                val st = SessionRuntime.controller(act).state.value
                                Log.i(
                                    FakeSessionRuntime.TAG,
                                    "STACK_INFO tags=${router.tags} depth=${router.depth} base=${router.baseRoute} topTag=${router.topTag} " +
                                        "topClass=${router.topScreen?.javaClass?.simpleName} manual=$mf add=$af stage=${st.stage} " +
                                        "d2=${st.d2Visible} dockVis=${dockLayer.visibility} dockChildVis=${(dockLayer as? android.view.ViewGroup)?.getChildAt(0)?.visibility}"
                                )
                            }
                        }
                    }
                    "inspect_scrim_geometry" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val parentField = com.lite.shower.MainActivity::class.java.getDeclaredField("rootFrame").apply { isAccessible = true }
                                val root = parentField.get(act) as android.view.ViewGroup
                                var ovInfo = "none"
                                var scrimInfo = "none"
                                for (i in 0 until root.childCount) {
                                    val child = root.getChildAt(i)
                                    if (child.tag == "modal_overlay" && child is android.view.ViewGroup) {
                                        val loc = IntArray(2)
                                        child.getLocationInWindow(loc)
                                        ovInfo = "idx=$i top=${loc[1]} h=${child.height}"
                                        val box = child.getChildAt(0)
                                        if (box != null) {
                                            val bloc = IntArray(2)
                                            box.getLocationInWindow(bloc)
                                            scrimInfo = "top=${bloc[1]} bottom=${bloc[1] + box.height} h=${box.height}"
                                        }
                                    }
                                }
                                val dockHostField = com.lite.shower.MainActivity::class.java.getDeclaredField("controlBarHost").apply { isAccessible = true }
                                val dockHost = dockHostField.get(act)
                                val dockLayer = dockHost.javaClass.getMethod("getDockLayer").invoke(dockHost) as android.view.View
                                val dloc = IntArray(2)
                                dockLayer.getLocationInWindow(dloc)
                                Log.i(
                                    FakeSessionRuntime.TAG,
                                    "SCRIM_GEO rootChildCount=${root.childCount} overlay=[$ovInfo] scrim=[$scrimInfo] " +
                                        "dockLayer=idx=${root.indexOfChild(dockLayer)} top=${dloc[1]} vis=${dockLayer.visibility} endY=${dloc[1] + dockLayer.height}"
                                )
                            }
                        }
                    }
                    "open_manual_start" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity
                        if (act != null) {
                            val m = com.lite.shower.MainActivity::class.java.getDeclaredMethod(
                                "openSnInput",
                                com.lite.shower.session.FlowMode::class.java,
                                String::class.java
                            )
                            m.isAccessible = true
                            val initSn = intent.getStringExtra("sn").orEmpty()
                            act.runOnUiThread { m.invoke(act, com.lite.shower.session.FlowMode.NORMAL_START, initSn) }
                            Log.i(FakeSessionRuntime.TAG, "OPEN_MANUAL_START_INVOKED initSn=$initSn")
                        } else {
                            Log.e(FakeSessionRuntime.TAG, "OPEN_MANUAL_START_FAILED no MainActivity ref")
                        }
                    }
                    "hide_keyboard" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity
                        act?.runOnUiThread {
                            val imm = act.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                            val v = act.currentFocus ?: act.window.decorView
                            imm?.hideSoftInputFromWindow(v.windowToken, 0)
                            v.clearFocus()
                        }
                        Log.i(FakeSessionRuntime.TAG, "HIDE_KEYBOARD_DONE")
                    }
                    "inspect_and_click" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity
                        val target = intent.getStringExtra("text") ?: "开始预检"
                        act?.runOnUiThread {
                            val root = act.window.decorView
                            val matches = ArrayList<android.view.View>()
                            fun walk(v: android.view.View) {
                                if (v is android.widget.TextView && v.text?.toString() == target) matches.add(v)
                                if (v is android.view.ViewGroup) {
                                    for (i in 0 until v.childCount) walk(v.getChildAt(i))
                                }
                            }
                            walk(root)
                            val sb = StringBuilder()
                            matches.forEachIndexed { idx, v ->
                                val loc = IntArray(2)
                                v.getLocationOnScreen(loc)
                                val parentLoc = IntArray(2)
                                (v.parent as? android.view.View)?.getLocationOnScreen(parentLoc)
                                sb.append("[$idx] w=${v.width} h=${v.height} screen=(${loc[0]},${loc[1]}) parentScreen=(${parentLoc[0]},${parentLoc[1]}) vis=${v.visibility} click=${v.isClickable} enabled=${v.isEnabled} ")
                            }
                            Log.i(FakeSessionRuntime.TAG, "INSPECT '$target' count=${matches.size}: $sb")
                            val v = matches.lastOrNull()
                            if (intent.getBooleanExtra("click", true) && v != null) {
                                var target: android.view.View? = v
                                while (target != null && !target.isClickable) {
                                    target = target.parent as? android.view.View
                                }
                                val ok = (target ?: v).performClick()
                                Log.i(FakeSessionRuntime.TAG, "INSPECT performClick result=$ok onClickable=${target != null}")
                            }
                        }
                    }
                    else -> d1Action?.let { com.lite.shower.ui.CaptchaDialog.debugInvokeBridgeActionForTest(it) }
                }
            }
            ACTION_DEBUG_COOLDOWN -> {
                val seconds = intent.getLongExtra("seconds", 60L)
                val store = SessionRuntime.deviceStore(context)
                store.setSmsCooldownUntilMs(System.currentTimeMillis() + seconds * 1000L)
                Log.i(FakeSessionRuntime.TAG, "COOLDOWN_SET seconds=$seconds until=${store.smsCooldownUntilMs()}")
            }
            ACTION_DEBUG_SEED_DEVICE -> {
                val store = SessionRuntime.deviceStore(context)
                val sn = intent.getStringExtra("sn") ?: "869108061515999"
                val asDefault = intent.getBooleanExtra("setDefault", false)
                store.saveDevice(
                    SavedDevice(
                        sn = sn,
                        name = intent.getStringExtra("name") ?: "宿舍淋浴 02",
                        skuId = "SKU_20002",
                        skuLabel = "2号出水口",
                        referencePrice = "2.00",
                        goodsId = "DEMO_GID_20002",
                        categoryCode = "08",
                        payment = "支付宝免密",
                        supportAppUserFinish = true
                    ),
                    setAsDefault = asDefault
                )
                Log.i(FakeSessionRuntime.TAG, "DEVICE_SEEDED sn=$sn default=${store.defaultSn()}")
            }
        }
        Log.i(
            FakeSessionRuntime.TAG,
            "CONTROL action=${intent.action} sync=${FakeSessionRuntime.syncMode} unlock=${FakeSessionRuntime.unlockMode} " +
                "precheckCalls=${FakeSessionRuntime.precheckCalls.get()} unlockCalls=${FakeSessionRuntime.unlockCalls.get()} " +
                "syncCalls=${FakeSessionRuntime.syncCalls.get()} remoteEndCalls=${FakeSessionRuntime.remoteEndCalls.get()}"
        )
    }

    companion object {
        const val ACTION_SET_SYNC = "com.lite.shower.debug.SET_SYNC_MODE"
        const val ACTION_SET_UNLOCK = "com.lite.shower.debug.SET_UNLOCK_MODE"
        const val ACTION_SET_DELAYS = "com.lite.shower.debug.SET_DELAYS"
        const val ACTION_RESET = "com.lite.shower.debug.RESET"
        const val ACTION_DEBUG_D1 = "com.lite.shower.debug.D1_TEST"
        const val ACTION_DEBUG_COOLDOWN = "com.lite.shower.debug.SET_COOLDOWN"
        const val ACTION_DEBUG_SEED_DEVICE = "com.lite.shower.debug.SEED_DEVICE"
    }
}
