package com.lite.shower.debug

import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.KeyValueStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.RunPhase
import com.lite.shower.data.SavedDevice
import com.lite.shower.data.SessionClue
import com.lite.shower.data.SkuInfo
import com.lite.shower.session.ActionResult
import com.lite.shower.session.FlowMode
import com.lite.shower.session.LocationGateway
import com.lite.shower.session.LocationTracker
import com.lite.shower.session.RawLocation
import com.lite.shower.session.SessionRuntime
import com.lite.shower.session.SessionStage
import com.lite.shower.session.ShowerNetworkGateway
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.session.ShowerSyncReading
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

class ControllerCheckActivity : AppCompatActivity() {
    private val tag = "Phase2ControllerCheck"
    private lateinit var bodyColumn: LinearLayout
    private var renderJob: Job? = null

    private class MemoryKv : KeyValueStore {
        val map = linkedMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
        override fun remove(key: String) { map.remove(key) }
    }

    private class FakeNet : ShowerNetworkGateway {
        val unlockCount = AtomicInteger(0)
        val syncCount = AtomicInteger(0)
        val remoteEndCount = AtomicInteger(0)
        var precheckBlock: suspend (String) -> PrecheckResult = { demoPre(it) }
        var syncBlock: suspend (Int) -> ShowerSyncReading = { ShowerSyncReading(1) }
        var remoteEndBlock: suspend () -> Pair<Boolean, String> = { Pair(true, "远程结束请求已受理（请确认现场已停止出水）") }

        override suspend fun precheck(sn: String, onLog: (String) -> Unit) = precheckBlock(sn)
        override suspend fun unlockOnce(pre: PrecheckResult, skuId: String, lat: Double, lng: Double, onLog: (String) -> Unit, useIntegral: Boolean, selectedCoupon: com.lite.shower.data.CouponSelection?): Pair<Boolean, String> {
            unlockCount.incrementAndGet()
            delay(120)
            return Pair(true, "FAKE_MSG_01|FAKE_ORDER_01")
        }
        override suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
            onAttempt(1, true, "state=OK")
            return true
        }
        override suspend fun showerSync(skuId: String): ShowerSyncReading {
            val idx = syncCount.getAndIncrement()
            return syncBlock(idx)
        }
        override suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String> {
            remoteEndCount.incrementAndGet()
            return remoteEndBlock()
        }
        override suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String) = "ok"
    }

    private class FakeLoc : LocationGateway {
        override fun hasLocationPermission() = true
        override fun isLocationEnabled() = true
        override fun lastKnownFixes() = listOf(RawLocation(31.23040123, 121.47370123, 25f, SystemClock.elapsedRealtime()))
        override suspend fun requestSingleLocation() = RawLocation(31.23040123, 121.47370123, 25f, SystemClock.elapsedRealtime())
    }

    companion object {
        private fun demoPre(sn: String): PrecheckResult = PrecheckResult(
            sn = sn, goodsId = "DEMO_GID_1", skuId = "SKU_10023", categoryCode = "08",
            isBluetooth = 0, payment = "按时", deviceErrorCode = null, needRealName = false,
            locNeedCheck = false, supportAppUserFinish = false,
            skus = listOf(SkuInfo("SKU_10023", "1号淋浴口", "1号淋浴", "1.50", 1, true)),
            warnings = emptyList(), blockers = emptyList()
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.restoreById(SessionRuntime.deviceStore(this).paletteId())
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = PageHeaders.subPage(this, "Phase 2 会话状态机自检（仅 debug）") { finish() }
        root.addView(header)

        val scroll = ScrollView(this)
        bodyColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(32))
        }
        scroll.addView(bodyColumn)
        root.addView(scroll)
        root.bindPalette { p -> root.setBackgroundColor(p.pageBg) }
        setContentView(root)

        val mode = intent.getStringExtra("mode") ?: "fake"
        when (mode) {
            "fake" -> runFakeChecks()
            "seed_clue" -> seedRealClue()
            "inspect_clue" -> inspectRealClueAndRecover()
            "foreground_demo" -> foregroundDemo()
        }
    }

    private fun addCard(title: String, body: String) {
        val card = UiCards.textCard(this, title, body)
        bodyColumn.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
    }

    private fun runFakeChecks() {
        val net = FakeNet()
        val store = DeviceStore(MemoryKv())
        val c = ShowerSessionController(
            network = net,
            deviceStore = store,
            locationTracker = LocationTracker(FakeLoc(), elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }),
            hasTokenProvider = { true },
            dispatcher = Dispatchers.Main.immediate
        )

        renderJob = CoroutineScope(Dispatchers.Main).launch {
            c.startPrecheck("PHASE2A001", FlowMode.NORMAL_START, attachLocation = true)
            delay(150)
            val openD2 = c.confirmPrecheckAndOpenD2()
            val start1 = c.startUnlock()
            val start2 = c.startUnlock()
            val start3 = c.startUnlock()
            delay(300)
            val unlockedCountAfterTriple = net.unlockCount.get()
            val runningStage = c.state.value.stage

            val unlockGate = CompletableDeferred<Unit>()
            val netGate = FakeNet()
            val slowNet = object : ShowerNetworkGateway by netGate {
                override suspend fun precheck(sn: String, onLog: (String) -> Unit) = demoPre(sn)
                override suspend fun unlockOnce(pre: PrecheckResult, skuId: String, lat: Double, lng: Double, onLog: (String) -> Unit, useIntegral: Boolean, selectedCoupon: com.lite.shower.data.CouponSelection?): Pair<Boolean, String> {
                    netGate.unlockCount.incrementAndGet()
                    unlockGate.await()
                    return Pair(true, "MSG_X|ORD_X")
                }
                override suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
                    unlockGate.await()
                    return true
                }
            }
            val slowStore = DeviceStore(MemoryKv())
            val cSlow = ShowerSessionController(slowNet, slowStore, LocationTracker(FakeLoc(), elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }), dispatcher = Dispatchers.Main.immediate)
            cSlow.startPrecheck("PHASE2B001", FlowMode.NORMAL_START, attachLocation = true)
            delay(80)
            cSlow.confirmPrecheckAndOpenD2()
            cSlow.startUnlock()
            delay(60)
            val phaseAtUnlocking = cSlow.state.value.stage.name
            val rejectInUnlocking = cSlow.startUnlock()
            val unlockCallsWhileLocked = netGate.unlockCount.get()
            unlockGate.complete(Unit)
            delay(60)
            val confirmingStageReached = cSlow.state.value.stage.name == "CONFIRMING" || cSlow.state.value.stage.name == "RUNNING"
            val confirmLockReject = cSlow.startUnlock() is ActionResult.Rejected
            delay(150)
            val runningReject = cSlow.startUnlock() is ActionResult.Rejected && netGate.unlockCount.get() == 1
            val lockStagesOk = confirmLockOk(rejectInUnlocking, unlockCallsWhileLocked) && confirmingStageReached && confirmLockReject && runningReject

            val c6Gates = mutableMapOf<String, CompletableDeferred<PrecheckResult>>()
            val net6 = FakeNet()
            net6.precheckBlock = { sn ->
                val gate = CompletableDeferred<PrecheckResult>()
                synchronized(c6Gates) { c6Gates[sn] = gate }
                gate.await()
            }
            val c6 = ShowerSessionController(net6, DeviceStore(MemoryKv()), LocationTracker(FakeLoc(), elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }), dispatcher = Dispatchers.Main.immediate)
            c6.startPrecheck("LATEOLD01")
            delay(40)
            c6.startPrecheck("NEWFAST02")
            delay(40)
            c6Gates["NEWFAST02"]!!.complete(demoPre("NEWFAST02"))
            delay(60)
            c6Gates["LATEOLD01"]!!.complete(demoPre("LATEOLD01"))
            delay(60)
            val c6Pass = c6.state.value.sn == "NEWFAST02" && c6.state.value.precheckResult?.sn == "NEWFAST02"

            val netEnd = FakeNet()
            netEnd.remoteEndBlock = { Pair(false, "远程结束未成功：code=500 msg=模拟失败原文\n第二行说明") }
            val cEnd = ShowerSessionController(netEnd, DeviceStore(MemoryKv()), LocationTracker(FakeLoc(), elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }), dispatcher = Dispatchers.Main.immediate)
            cEnd.startPrecheck("ENDFAIL01", FlowMode.NORMAL_START, attachLocation = true)
            delay(80)
            cEnd.confirmPrecheckAndOpenD2()
            cEnd.startUnlock()
            delay(250)
            val beforeEndStage = cEnd.state.value.stage
            cEnd.remoteEnd()
            delay(150)
            val endFailedOk = cEnd.state.value.stage == SessionStage.END_FAILED && cEnd.state.value.phase != RunPhase.RUNNING

            moveTaskToBack(true)
            delay(800)
            val keepStage = c.state.value.stage == SessionStage.RUNNING

            val allPass = openD2 is ActionResult.Accepted &&
                start1 is ActionResult.Accepted &&
                start2 is ActionResult.Rejected &&
                start3 is ActionResult.Rejected &&
                unlockedCountAfterTriple == 1 &&
                runningStage == SessionStage.RUNNING &&
                lockStagesOk && c6Pass && beforeEndStage == SessionStage.RUNNING && endFailedOk

            Log.i(tag, "CHECK_ANTIREENTRY=${if (start2 is ActionResult.Rejected && start3 is ActionResult.Rejected && unlockedCountAfterTriple == 1) "PASS" else "FAIL"} unlockCalls=$unlockedCountAfterTriple")
            Log.i(tag, "CHECK_LOCKING_STAGES=${if (lockStagesOk) "PASS" else "FAIL"} unlockingStage=$phaseAtUnlocking reject=$rejectInUnlocking")
            Log.i(tag, "CHECK_C6_OUT_OF_ORDER=${if (c6Pass) "PASS" else "FAIL"} finalSn=${c6.state.value.sn}")
            Log.i(tag, "CHECK_C1_END_FAILED=${if (endFailedOk) "PASS" else "FAIL"} stage=${cEnd.state.value.stage} phase=${cEnd.state.value.phase}")
            Log.i(tag, "CHECK_FOREGROUND_SESSION_KEEP=${if (keepStage) "PASS" else "FAIL"} stage=${c.state.value.stage} clock=${c.currentDuration().formatted}")
            Log.i(tag, "CHECK_ALL=${if (allPass && keepStage) "PASS" else "FAIL"}")

            runOnUiThread {
                bodyColumn.removeAllViews()
                addCard(
                    "自检汇总：${if (allPass && keepStage) "PASS" else "FAIL"}",
                    "防重拒绝（UNLOCKING/CONFIRMING/RUNNING 零新增 unlock）：${if (lockStagesOk) "PASS" else "FAIL"}（unlockOnce 调用 ${netGate.unlockCount.get()} 次）\n" +
                        "C6 先发后至旧响应丢弃：${if (c6Pass) "PASS" else "FAIL"}\n" +
                        "C1 远程结束失败进 END_FAILED 不伪造 RUNNING：${if (endFailedOk) "PASS" else "FAIL"}\n" +
                        "切后台回前台会话与单调计时保持：${if (keepStage) "PASS" else "FAIL"}（当前计时 ${c.currentDuration().formatted}）"
                )
            }
            c.dispose()
            cSlow.dispose()
            c6.dispose()
            cEnd.dispose()
        }
    }

    private fun confirmLockOk(reject: ActionResult, calls: Int): Boolean = reject is ActionResult.Rejected && calls == 1

    private fun seedRealClue() {
        val store = SessionRuntime.deviceStore(this)
        store.saveSessionClue(
            SessionClue(
                lastActiveSn = "EMUKILLSN001",
                skuId = "SKU_DEMO_KILL",
                startWallMs = System.currentTimeMillis() - 65_000L,
                bootCount = readBootCount(),
                bootWallMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
            )
        )
        Log.i(tag, "SEED_CLUE_DONE clue=${store.loadSessionClue()}")
        addCard("已写入未闭环会话线索", store.loadSessionClue().toString())
    }

    private fun inspectRealClueAndRecover() {
        val store = SessionRuntime.deviceStore(this)
        val clueBefore = store.loadSessionClue()
        Log.i(tag, "RECOVERY_CLUE_BEFORE=$clueBefore")
        if (clueBefore != null && store.getDevice(clueBefore.lastActiveSn) == null) {
            store.saveDevice(SavedDevice(clueBefore.lastActiveSn, "杀进程测试设备", clueBefore.skuId))
        }
        val controller = SessionRuntime.controller(this)
        controller.recoverOnColdStart()
        CoroutineScope(Dispatchers.Main).launch {
            delay(2500)
            val s = controller.state.value
            Log.i(tag, "RECOVERY_AFTER_RESULT stage=${s.stage} phase=${s.phase} sn=${s.sn} skuId=${s.skuId} needsLogin=${s.recoveryNeedsLogin} clockBasis=${s.clockBasis} notice=${s.noticeMessage}")
            addCard("杀进程重进恢复核实结果", "stage=${s.stage}\nphase=${s.phase}\nclockBasis=${s.clockBasis}\nnotice=${s.noticeMessage}")
        }
    }

    private fun foregroundDemo() {
        val controller = SessionRuntime.controller(this)
        CoroutineScope(Dispatchers.Main).launch {
            controller.onAppForeground()
            delay(300)
            Log.i(tag, "FOREGROUND_KEEP stage=${controller.state.value.stage} hash=${System.identityHashCode(controller)}")
        }
        addCard("真实 SessionRuntime 单例", "controller hash=${System.identityHashCode(controller)} stage=${controller.state.value.stage}")
    }

    private fun readBootCount(): Long {
        return try {
            Settings.Global.getLong(contentResolver, Settings.Global.BOOT_COUNT, -1L)
        } catch (_: Exception) {
            -1L
        }
    }

    override fun onDestroy() {
        renderJob?.cancel()
        super.onDestroy()
    }
}
