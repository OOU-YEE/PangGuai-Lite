package com.lite.shower

import com.lite.shower.data.CouponSelection
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.RunPhase
import com.lite.shower.data.SavedDevice
import com.lite.shower.data.SessionClue
import com.lite.shower.session.ActionResult
import com.lite.shower.session.FlowMode
import com.lite.shower.session.LocationTracker
import com.lite.shower.session.SessionStage
import com.lite.shower.session.ShowerNetworkGateway
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.session.ShowerSyncReading
import com.lite.shower.session.applyStoredToken
import com.lite.shower.ui.shell.SessionExitPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShowerSessionControllerTest {
    private val createdControllers = mutableListOf<ShowerSessionController>()

    private fun sessionTest(body: suspend kotlinx.coroutines.test.TestScope.() -> Unit) = runTest {
        try {
            this.body()
        } finally {
            createdControllers.forEach { it.dispose() }
            createdControllers.clear()
        }
    }

    private fun newController(
        net: ShowerNetworkGateway,
        store: DeviceStore,
        dispatcher: CoroutineDispatcher,
        hasToken: () -> Boolean = { true },
        wall: () -> Long = { 1_700_000_000_000L },
        elapsed: () -> Long = { 100_000L },
        bootCount: () -> Long = { 5L },
        locationGateway: FakeLocationGateway? = null
    ): ShowerSessionController {
        val tracker = LocationTracker(locationGateway ?: FakeLocationGateway(), elapsedRealtimeProvider = { elapsed() })
        val c = ShowerSessionController(
            network = net,
            deviceStore = store,
            locationTracker = tracker,
            hasTokenProvider = hasToken,
            elapsedRealtimeProvider = elapsed,
            wallClockProvider = wall,
            bootCountProvider = bootCount,
            dispatcher = dispatcher
        )
        createdControllers.add(c)
        return c
    }

    private suspend fun reachRunning(controller: ShowerSessionController, advance: (Long) -> Unit) {
        controller.startPrecheck("SN1234567890123", FlowMode.NORMAL_START, attachLocation = true)
        advance(1)
        assertTrue(controller.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertTrue(controller.startUnlock() is ActionResult.Accepted)
        advance(1)
        assertEquals(SessionStage.RUNNING, controller.state.value.stage)
    }

    @Test
    fun c6LateOldPrecheckIsDiscardedByEpochAndGeneration() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val gates = mutableMapOf<String, CompletableDeferred<PrecheckResult>>()
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn ->
                val gate = CompletableDeferred<PrecheckResult>()
                synchronized(gates) { gates[sn] = gate }
                gate.await()
            }
        }
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)

        c.startPrecheck("SNA123456", attachLocation = false)
        runCurrent()
        c.startPrecheck("SNB654321", attachLocation = false)
        runCurrent()
        assertNull(c.state.value.precheckResult)
        assertEquals("SNB654321", c.state.value.sn)

        gates["SNB654321"]!!.complete(makePrecheck(sn = "SNB654321", warnings = listOf("w")))
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_WARNING, c.state.value.stage)
        assertEquals("SNB654321", c.state.value.precheckResult!!.sn)

        gates["SNA123456"]!!.complete(makePrecheck(sn = "SNA123456", blockers = listOf("OLD_BLOCK")))
        advanceTimeBy(10)
        runCurrent()
        assertEquals("SNB654321", c.state.value.sn)
        assertEquals("SNB654321", c.state.value.precheckResult!!.sn)
        assertFalse(c.state.value.blockers.contains("OLD_BLOCK"))
    }

    @Test
    fun c6ExceptionClearsOldPrecheckResultWithoutResidue() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)

        net.precheckHandler = { makePrecheck(sn = it) }
        c.startPrecheck("SN_FIRST_1", attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertNotNull(c.state.value.precheckResult)
        assertEquals(SessionStage.PRECHECK_PASSED, c.state.value.stage)

        net.precheckHandler = { throw RuntimeException("服务端 msg 原文：第1行失败\n第2行详情不截断") }
        c.startPrecheck("SN_SECOND_2", attachLocation = false)
        assertNull(c.state.value.precheckResult)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_BLOCKED, c.state.value.stage)
        assertNull(c.state.value.precheckResult)
        assertTrue(c.state.value.serverMessage.contains("第2行详情不截断"))
        assertEquals(2, c.state.value.serverMessage.lines().size)
    }

    @Test
    fun syncLostRecoversOnNextPollOrForegroundAndOldSeqCannotOverwrite() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)
        net.precheckHandler = { makePrecheck(sn = it) }
        net.syncResponses.add(ShowerSyncReading(status = 1))

        reachRunning(c) { advanceTimeBy(it) }
        assertEquals(SessionStage.RUNNING, c.state.value.stage)

        net.syncResponses.clear()
        net.syncResponses.add(ShowerSyncReading(status = -1, transportError = "timeout"))
        advanceTimeBy(1_600)
        runCurrent()
        assertEquals(SessionStage.SYNC_LOST, c.state.value.stage)
        assertTrue(c.state.value.noticeMessage.contains("断网不代表已停水"))

        net.syncResponses.clear()
        net.syncResponses.add(ShowerSyncReading(status = 1))
        assertTrue(c.onAppForeground())
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.RUNNING, c.state.value.stage)
    }

    @Test
    fun outOfOrderShowerSyncOldLateResponseIsDroppedBySeq() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val baseNet = FakeNetworkGateway().apply {
            precheckHandler = { makePrecheck(sn = it) }
        }
        val store = DeviceStore(FakeKeyValueStore())
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        var callIdx = 0
        val customNet = object : ShowerNetworkGateway by baseNet {
            override suspend fun showerSync(skuId: String): ShowerSyncReading {
                val idx = callIdx++
                if (idx == 0) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                    return ShowerSyncReading(status = -1, transportError = "OLD_LATE_ERROR")
                }
                return ShowerSyncReading(status = 1)
            }
        }
        val c2 = newController(customNet, store, testDispatcher, elapsed = { testScheduler.currentTime })
        reachRunning(c2) { advanceTimeBy(it) }

        advanceTimeBy(1_500)
        runCurrent()
        firstStarted.await()
        assertTrue(c2.onAppForeground())
        runCurrent()

        releaseFirst.complete(Unit)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.RUNNING, c2.state.value.stage)
        assertFalse(c2.state.value.noticeMessage.contains("OLD_LATE_ERROR"))
    }

    @Test
    fun c1RemoteEndFailureEntersEndFailedNeverFakeRunningAndKeepsChecking() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)
        net.precheckHandler = { makePrecheck(sn = it, supportAppUserFinish = false) }

        reachRunning(c) { advanceTimeBy(it) }
        assertTrue(c.state.value.compatibilityWarning.orEmpty().contains("不支持 App 远程停止"))

        net.remoteEndResult = Pair(false, "远程结束未成功：code=500 msg=服务器繁忙\n请稍后重试，若仍在出水请长按设备结束键")
        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()

        val s = c.state.value
        assertEquals(SessionStage.END_FAILED, s.stage)
        assertFalse(s.phase == RunPhase.RUNNING)
        assertFalse(s.remoteEndAccepted)
        assertTrue(s.serverMessage.contains("请稍后重试"))
        assertTrue(s.noticeMessage.contains("物理结束键"))
        assertNotNull(store.loadSessionClue())

        val syncCallsBefore = net.showerSyncCalls.get()
        advanceTimeBy(3_100)
        runCurrent()
        assertEquals(SessionStage.END_FAILED, c.state.value.stage)
        assertTrue(net.showerSyncCalls.get() > syncCallsBefore)
    }

    @Test
    fun startUnlockIsRejectedInUnlockingConfirmingAndRunningWithZeroExtraNetworkCalls() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)
        net.precheckHandler = { makePrecheck(sn = it) }

        val releaseUnlock = CompletableDeferred<Pair<Boolean, String>>()
        net.unlockHandler = { releaseUnlock.await() }
        c.startPrecheck("SN1234567890123", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        assertTrue(c.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertTrue(c.startUnlock() is ActionResult.Accepted)
        runCurrent()
        assertEquals(SessionStage.UNLOCKING, c.state.value.stage)
        assertEquals(1, net.unlockCalls.get())

        assertTrue(c.startUnlock() is ActionResult.Rejected)
        assertEquals(1, net.unlockCalls.get())

        releaseUnlock.complete(Pair(true, "MSG1|ORD1"))
        runCurrent()
        advanceTimeBy(1)
        runCurrent()
        assertEquals(SessionStage.RUNNING, c.state.value.stage)

        assertTrue(c.startUnlock() is ActionResult.Rejected)
        assertEquals(1, net.unlockCalls.get())

        val confirmNet = FakeNetworkGateway().apply {
            precheckHandler = { makePrecheck(sn = it) }
            unlockHandler = { Pair(true, "MSG2|ORD2") }
            pollMsgSyncHandler = { _, cb ->
                cb(1, false, "pending")
                CompletableDeferred<Boolean>().await()
            }
        }
        val cConfirm = newController(confirmNet, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cConfirm.startPrecheck("SN1234567890123", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        cConfirm.confirmPrecheckAndOpenD2()
        cConfirm.startUnlock()
        runCurrent()
        assertEquals(SessionStage.CONFIRMING, cConfirm.state.value.stage)
        assertTrue(cConfirm.startUnlock() is ActionResult.Rejected)
        assertEquals(1, confirmNet.unlockCalls.get())
    }

    @Test
    fun recoveryOnlyReadsShowerSyncAndSplitsByStatus() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val nowWall = 1_700_000_000_000L
        store.saveSessionClue(SessionClue("SN_REC_01", "SKU_REC", nowWall - 200_000L, 5L, nowWall - 500_000L))
        val net = FakeNetworkGateway()
        net.syncResponses.add(ShowerSyncReading(status = 1))
        val c = newController(net, store, testDispatcher, hasToken = { true }, wall = { nowWall }, elapsed = { 1_000_000L }, bootCount = { 5L })
        assertTrue(c.recoverOnColdStart())
        assertEquals(SessionStage.RECOVERY_VERIFYING, c.state.value.stage)
        runCurrent()
        assertEquals(SessionStage.RUNNING, c.state.value.stage)
        assertEquals(1, net.showerSyncCalls.get())
        assertEquals(0, net.unlockCalls.get())
        assertEquals(0, net.precheckCalls.get())
        assertEquals("时长按本地记录估算，以服务端与现场为准", c.state.value.clockLabel)
        assertEquals(200_000L, c.currentDuration().elapsedMs)

        val storeEnded = DeviceStore(FakeKeyValueStore())
        storeEnded.saveSessionClue(SessionClue("SN_REC_01", "SKU_REC", nowWall, 5L))
        val netEnded = FakeNetworkGateway()
        netEnded.syncResponses.add(ShowerSyncReading(status = 3))
        val cEnded = newController(netEnded, storeEnded, testDispatcher, hasToken = { true })
        cEnded.recoverOnColdStart()
        runCurrent()
        assertEquals(SessionStage.HOME, cEnded.state.value.stage)
        assertNull(storeEnded.loadSessionClue())
        assertEquals(0, netEnded.unlockCalls.get())

        val storeOffline = DeviceStore(FakeKeyValueStore())
        storeOffline.saveSessionClue(SessionClue("SN_REC_01", "SKU_REC", nowWall, 5L))
        val netOffline = FakeNetworkGateway()
        netOffline.syncResponses.add(ShowerSyncReading(status = -1, transportError = "offline"))
        val cOffline = newController(netOffline, storeOffline, testDispatcher, hasToken = { true })
        cOffline.recoverOnColdStart()
        runCurrent()
        assertEquals(SessionStage.RECOVERY_UNCONFIRMED, cOffline.state.value.stage)
        assertNotNull(storeOffline.loadSessionClue())
        assertEquals(0, netOffline.unlockCalls.get())
    }

    @Test
    fun recoveryWithoutTokenShowsLoginGuidanceAndNeverCallsNetworkOrClearsClue() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        store.saveSessionClue(SessionClue("SN_REC_01", "SKU_REC", 1_700_000_000_000L, 5L))
        val net = FakeNetworkGateway()
        val c = newController(net, store, testDispatcher, hasToken = { false })
        assertTrue(c.recoverOnColdStart())
        runCurrent()
        val s = c.state.value
        assertEquals(SessionStage.RECOVERY_UNCONFIRMED, s.stage)
        assertTrue(s.recoveryNeedsLogin)
        assertTrue(s.noticeMessage.contains("长按机身结束键"))
        assertEquals(0, net.showerSyncCalls.get())
        assertEquals(0, net.unlockCalls.get())
        assertNotNull(store.loadSessionClue())
    }

    @Test
    fun stopModeNeverEntersD2OrUnlockAndCallsRemoteEndWithBlankOrderNo() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)
        net.precheckHandler = { makePrecheck(sn = it, blockers = listOf("categoryCode!=08"), goodsId = "GID_STOP") }

        c.startPrecheck("SN_STOP_123", FlowMode.STOP_ONLY, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.STOP_CONFIRM, c.state.value.stage)
        assertTrue(c.confirmPrecheckAndOpenD2() is ActionResult.Rejected)
        assertFalse(c.state.value.d2Visible)
        assertTrue(c.startUnlock() is ActionResult.Rejected)
        assertEquals(0, net.unlockCalls.get())

        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(1, net.remoteEndCalls.get())
        assertEquals("GID_STOP" to "", net.lastRemoteEndArgs.single())
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        assertTrue(c.state.value.noticeMessage.contains("现场确认"))
        assertEquals(0, net.unlockCalls.get())
    }

    @Test
    fun smsCooldownUsesPersistedStoreBeforeCaptchaAndSavesAfterSuccess() = sessionTest {
        var now = 10_000_000L
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        val net = FakeNetworkGateway()
        val c = newController(net, store, Dispatchers.Unconfined, wall = { now })

        assertEquals(0, c.canRequestSmsNow())
        val msg = c.sendSmsWithCaptcha("13812346621", "captcha-param")
        assertEquals("验证码已发送", msg)
        assertEquals(1, net.smsCalls.get())
        assertEquals(now + 60_000L, store.smsCooldownUntilMs())

        now += 10_000L
        assertEquals(50, c.canRequestSmsNow())
        val reopenedController = newController(net, DeviceStore(kv), Dispatchers.Unconfined, wall = { now })
        try {
            reopenedController.sendSmsWithCaptcha("13812346621", "captcha-param-2")
            throw AssertionError("Should have been blocked by cooldown")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("50"))
        }
        assertEquals(1, net.smsCalls.get())
    }

    @Test
    fun r1SameSnPrecheckRejectedDuringUnlockingAndRunningWithoutDisturbingSession() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher, elapsed = { 100_000L + testScheduler.currentTime })
        reachRunning(c) { advanceTimeBy(it) }
        assertEquals(SessionStage.RUNNING, c.state.value.stage)

        val elapsedBefore = c.state.value.elapsedMs!!
        assertFalse(c.startPrecheck("SN1234567890123", FlowMode.NORMAL_START))
        assertFalse(c.startPrecheck("SN1234567890123", FlowMode.ADD_DEVICE))
        assertEquals(1, net.precheckCalls.get())
        assertEquals(SessionStage.RUNNING, c.state.value.stage)

        advanceTimeBy(3_200)
        runCurrent()
        assertTrue(c.state.value.elapsedMs!! >= elapsedBefore + 2_000L)
        assertTrue(net.showerSyncCalls.get() >= 1)

        assertTrue(c.openRemoteEndDialog())
        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        assertEquals("GID123" to "ORDER001", net.lastRemoteEndArgs.single())

        val unlockGate = CompletableDeferred<Pair<Boolean, String>>()
        val netU = FakeNetworkGateway().apply { unlockHandler = { unlockGate.await() } }
        val cU = newController(netU, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cU.startPrecheck("SN_U_123456", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        cU.confirmPrecheckAndOpenD2()
        cU.startUnlock()
        runCurrent()
        assertEquals(SessionStage.UNLOCKING, cU.state.value.stage)
        assertFalse(cU.startPrecheck("SN_U_123456", FlowMode.NORMAL_START))
        assertEquals(1, netU.precheckCalls.get())
        assertEquals(SessionStage.UNLOCKING, cU.state.value.stage)
    }

    @Test
    fun r1StopOnlyPrecheckCanStillTakeOverWhileStartLocked() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val c = newController(net, DeviceStore(FakeKeyValueStore()), testDispatcher)
        reachRunning(c) { advanceTimeBy(it) }
        assertTrue(c.state.value.isStartLocked)

        assertTrue(c.startPrecheck("SN_EMERGENCY_B", FlowMode.STOP_ONLY))
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.STOP_CONFIRM, c.state.value.stage)
        assertEquals("SN_EMERGENCY_B", c.state.value.sn)
        assertFalse(c.state.value.d2Visible)
    }

    @Test
    fun r2LateUnlockPollTrueOrFalseAfterRemoteEndAcceptedCannotOverwriteEnded() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)

        val pollGateTrue = CompletableDeferred<Boolean>()
        val netTrue = FakeNetworkGateway().apply {
            pollMsgSyncHandler = { _, _ ->
                try {
                    pollGateTrue.await()
                } catch (_: kotlinx.coroutines.CancellationException) {
                }
                true
            }
        }
        val cTrue = newController(netTrue, DeviceStore(FakeKeyValueStore()), testDispatcher, elapsed = { 100_000L + testScheduler.currentTime })
        cTrue.startPrecheck("SN_R2_TRUE", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        cTrue.confirmPrecheckAndOpenD2()
        cTrue.startUnlock()
        runCurrent()
        assertEquals(SessionStage.CONFIRMING, cTrue.state.value.stage)
        assertTrue(cTrue.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, cTrue.state.value.stage)
        val frozenElapsed = cTrue.state.value.elapsedMs

        pollGateTrue.complete(true)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(SessionStage.ENDED, cTrue.state.value.stage)
        assertEquals(RunPhase.ENDED, cTrue.state.value.phase)
        assertEquals(frozenElapsed, cTrue.state.value.elapsedMs)

        val pollGateFalse = CompletableDeferred<Boolean>()
        val netFalse = FakeNetworkGateway().apply {
            pollMsgSyncHandler = { _, _ ->
                try {
                    pollGateFalse.await()
                } catch (_: kotlinx.coroutines.CancellationException) {
                }
                false
            }
        }
        val cFalse = newController(netFalse, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cFalse.startPrecheck("SN_R2_FALSE", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        cFalse.confirmPrecheckAndOpenD2()
        cFalse.startUnlock()
        runCurrent()
        assertEquals(SessionStage.CONFIRMING, cFalse.state.value.stage)
        cFalse.remoteEnd()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, cFalse.state.value.stage)
        pollGateFalse.complete(false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, cFalse.state.value.stage)
        assertFalse(cFalse.state.value.stage == SessionStage.TIMEOUT)
    }

    @Test
    fun r2LateUnlockFailureOrExceptionAfterRemoteEndAcceptedCannotOverwriteEnded() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val unlockGate = CompletableDeferred<Pair<Boolean, String>>()
        val net = FakeNetworkGateway().apply {
            unlockHandler = {
                try {
                    unlockGate.await()
                } catch (_: kotlinx.coroutines.CancellationException) {
                }
                Pair(false, "LATE_UNLOCK_FAIL")
            }
        }
        val c = newController(net, DeviceStore(FakeKeyValueStore()), testDispatcher)
        c.startPrecheck("SN_R2_UF", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        c.confirmPrecheckAndOpenD2()
        c.startUnlock()
        runCurrent()
        assertEquals(SessionStage.UNLOCKING, c.state.value.stage)
        c.remoteEnd()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        unlockGate.complete(Pair(false, "LATE_UNLOCK_FAIL"))
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        assertFalse(c.state.value.serverMessage.contains("LATE_UNLOCK_FAIL"))

        val throwGate = CompletableDeferred<Pair<Boolean, String>>()
        val netEx = FakeNetworkGateway().apply {
            unlockHandler = {
                try {
                    throwGate.await()
                } catch (_: kotlinx.coroutines.CancellationException) {
                    throw RuntimeException("LATE_UNLOCK_EXCEPTION")
                }
                Pair(true, "MSG|ORD")
            }
        }
        val cEx = newController(netEx, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cEx.startPrecheck("SN_R2_EX", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        cEx.confirmPrecheckAndOpenD2()
        cEx.startUnlock()
        runCurrent()
        cEx.remoteEnd()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, cEx.state.value.stage)
        throwGate.complete(Pair(true, "MSG|ORD"))
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, cEx.state.value.stage)
        assertFalse(cEx.state.value.serverMessage.contains("LATE_UNLOCK_EXCEPTION"))
    }

    @Test
    fun r3EndFailedSurvivesLateForegroundTransportErrorAndKeepsVerificationMode() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val baseNet = FakeNetworkGateway()
        val fgStarted = CompletableDeferred<Unit>()
        val fgRelease = CompletableDeferred<Unit>()
        var blockNextSync = false
        val net = object : ShowerNetworkGateway by baseNet {
            override suspend fun showerSync(skuId: String): ShowerSyncReading {
                if (blockNextSync) {
                    blockNextSync = false
                    fgStarted.complete(Unit)
                    fgRelease.await()
                    return ShowerSyncReading(status = -1, transportError = "LATE_FG_TRANSPORT_ERROR")
                }
                return baseNet.showerSync(skuId)
            }
        }
        baseNet.syncResponses.add(ShowerSyncReading(status = 1))
        val c = newController(net, DeviceStore(FakeKeyValueStore()), testDispatcher)
        reachRunning(c) { advanceTimeBy(it) }

        baseNet.remoteEndResult = Pair(false, "结束失败需核查")
        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.END_FAILED, c.state.value.stage)

        blockNextSync = true
        assertTrue(c.onAppForeground())
        advanceTimeBy(10)
        runCurrent()
        fgStarted.await()

        fgRelease.complete(Unit)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.END_FAILED, c.state.value.stage)
        assertFalse(c.state.value.phase == RunPhase.RUNNING)
        assertTrue(c.state.value.noticeMessage.contains("物理结束键"))

        baseNet.syncResponses.clear()
        baseNet.syncResponses.add(ShowerSyncReading(status = 1))
        advanceTimeBy(3_100)
        runCurrent()
        assertEquals(SessionStage.END_FAILED, c.state.value.stage)
        assertFalse(c.state.value.phase == RunPhase.RUNNING)
        assertTrue(c.state.value.noticeMessage.contains("物理结束键"))
        assertTrue(c.openRemoteEndDialog())
    }

    @Test
    fun r4RecoveryRunningKeepsGoodsIdFromClueOrDeviceStoreFallbackAndRemoteEndWorks() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val nowWall = 1_700_000_000_000L

        val store = DeviceStore(FakeKeyValueStore())
        store.saveSessionClue(SessionClue("SN_NO_DEV", "SKU_1", nowWall - 60_000L, 5L, goodsId = "GID_FROM_CLUE"))
        assertNull(store.getDevice("SN_NO_DEV"))
        val net = FakeNetworkGateway().apply { syncResponses.add(ShowerSyncReading(status = 1)) }
        val c = newController(net, store, testDispatcher, wall = { nowWall })
        assertTrue(c.recoverOnColdStart())
        runCurrent()
        assertEquals(SessionStage.RUNNING, c.state.value.stage)
        assertEquals("GID_FROM_CLUE", c.state.value.goodsId)
        assertEquals("GID_FROM_CLUE", c.state.value.d4GoodsId)
        assertTrue(c.openRemoteEndDialog())
        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals("GID_FROM_CLUE", net.lastRemoteEndArgs.single().first)

        val legacyKv = FakeKeyValueStore()
        val legacyStore = DeviceStore(legacyKv)
        legacyStore.saveDevice(com.lite.shower.data.SavedDevice("SN_LEGACY", "旧设备", "SKU_1", goodsId = "GID_FROM_DEVICE"))
        legacyStore.saveSessionClue(SessionClue("SN_LEGACY", "SKU_1", nowWall - 30_000L, 5L))
        legacyKv.map.remove("activeSessionGoodsId")
        assertEquals("", legacyStore.loadSessionClue()!!.goodsId)
        val netLegacy = FakeNetworkGateway().apply { syncResponses.add(ShowerSyncReading(status = 1)) }
        val cLegacy = newController(netLegacy, legacyStore, testDispatcher, wall = { nowWall })
        cLegacy.recoverOnColdStart()
        runCurrent()
        assertEquals(SessionStage.RUNNING, cLegacy.state.value.stage)
        assertEquals("GID_FROM_DEVICE", cLegacy.state.value.goodsId)
        assertTrue(cLegacy.openRemoteEndDialog())
    }

    @Test
    fun r5StopOnlyEndingDeviceBDoesNotClearClueOfDeviceA() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val clueA = SessionClue("SN_A_CLUE", "SKU_A", 1_700_000_000_000L, 5L, goodsId = "GID_A")
        store.saveSessionClue(clueA)
        val net = FakeNetworkGateway()
        val c = newController(net, store, testDispatcher)

        assertTrue(c.startPrecheck("SN_B_STOP", FlowMode.STOP_ONLY))
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.STOP_CONFIRM, c.state.value.stage)
        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        assertEquals(clueA, store.loadSessionClue())
    }

    @Test
    fun r5EndedStatusSyncOnlyClearsClueWhenSnMatches() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val net = FakeNetworkGateway()
        val c = newController(net, store, testDispatcher)
        reachRunning(c) { advanceTimeBy(it) }
        val otherClue = SessionClue("SN_OTHER_DEVICE", "SKU_OTHER", 1_700_000_000_000L, 5L, goodsId = "GID_OTHER")
        store.saveSessionClue(otherClue)

        net.syncResponses.clear()
        net.syncResponses.add(ShowerSyncReading(status = 3))
        assertTrue(c.onAppForeground())
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        assertEquals(otherClue, store.loadSessionClue())
    }

    @Test
    fun r6EmptyStoredTokenClearsInMemoryClientToken() {
        var clientToken = "TOKEN_OLD_IN_MEMORY"
        applyStoredToken("TOKEN_NEW", clientToken) { clientToken = it }
        assertEquals("TOKEN_NEW", clientToken)

        applyStoredToken("", clientToken) { clientToken = it }
        assertEquals("", clientToken)
        assertFalse(clientToken.isNotBlank())

        clientToken = "KEEP_SAME"
        applyStoredToken("KEEP_SAME", clientToken) { error("不应重复 setToken") }
        assertEquals("KEEP_SAME", clientToken)
    }

    @Test
    fun n2ClockFreezesOnRemoteEndAcceptedAndOnStatusEndedSync() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway()
        val c = newController(net, DeviceStore(FakeKeyValueStore()), testDispatcher, elapsed = { 100_000L + testScheduler.currentTime })
        reachRunning(c) { advanceTimeBy(it) }
        advanceTimeBy(4_000)
        runCurrent()
        assertTrue(c.currentDuration().elapsedMs!! > 0L)

        c.remoteEnd()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        val endedElapsed = c.state.value.elapsedMs
        assertEquals(endedElapsed, c.currentDuration().elapsedMs)
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(endedElapsed, c.state.value.elapsedMs)
        assertEquals(endedElapsed, c.currentDuration().elapsedMs)

        val net2 = FakeNetworkGateway()
        val c2 = newController(net2, DeviceStore(FakeKeyValueStore()), testDispatcher, elapsed = { 100_000L + testScheduler.currentTime })
        reachRunning(c2) { advanceTimeBy(it) }
        advanceTimeBy(4_000)
        runCurrent()
        net2.syncResponses.clear()
        net2.syncResponses.add(ShowerSyncReading(status = 5))
        c2.onAppForeground()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c2.state.value.stage)
        val syncEndedElapsed = c2.state.value.elapsedMs
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(syncEndedElapsed, c2.state.value.elapsedMs)
        assertEquals(syncEndedElapsed, c2.currentDuration().elapsedMs)
    }

    @Test
    fun n3UnlockExceptionEntersUnlockFailedAndClearsMatchingClue() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val net = FakeNetworkGateway().apply {
            unlockHandler = { throw RuntimeException("模拟 unlock 网络异常") }
        }
        val store = DeviceStore(FakeKeyValueStore())
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_UNLOCK_EX", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        c.confirmPrecheckAndOpenD2()
        c.startUnlock()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.UNLOCK_FAILED, c.state.value.stage)
        assertEquals("模拟 unlock 网络异常", c.state.value.serverMessage)
        assertNull(store.loadSessionClue())
        assertFalse(c.state.value.phase == RunPhase.RUNNING)
    }

    @Test
    fun n4RetryLocationStageGuardAndLateLocationDoesNotRevertD2Stage() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val locGate = CompletableDeferred<Unit>()
        val locGateway = FakeLocationGateway()
        locGateway.cached.add(com.lite.shower.session.RawLocation(31.23, 121.47, 30f, 50_000L))
        var singleCalls = 0
        val slowLocGateway = object : com.lite.shower.session.LocationGateway by locGateway {
            override suspend fun requestSingleLocation(): com.lite.shower.session.RawLocation {
                singleCalls++
                locGate.await()
                return locGateway.singleResult.copy(elapsedRealtimeMs = 50_000L)
            }
        }
        val net = FakeNetworkGateway()
        val store = DeviceStore(FakeKeyValueStore())
        val tracker = LocationTracker(slowLocGateway, elapsedRealtimeProvider = { 50_000L })
        val c = ShowerSessionController(
            network = net,
            deviceStore = store,
            locationTracker = tracker,
            elapsedRealtimeProvider = { testScheduler.currentTime + 100_000L },
            dispatcher = testDispatcher
        )
        createdControllers.add(c)

        assertFalse(c.retryLocation())
        c.startPrecheck("SN_LOC_N4", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_PASSED, c.state.value.stage)
        assertNotNull(c.state.value.location)
        locGateway.cached.clear()
        assertTrue(c.retryLocation())
        runCurrent()
        assertEquals(1, singleCalls)

        assertTrue(c.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertEquals(SessionStage.D2_PENDING, c.state.value.stage)
        assertFalse(c.retryLocation())
        assertEquals(1, singleCalls)

        locGate.complete(Unit)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.D2_PENDING, c.state.value.stage)

        reachRunning(c) { advanceTimeBy(it) }
        assertFalse(c.retryLocation())
        c.remoteEnd()
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.ENDED, c.state.value.stage)
        assertFalse(c.retryLocation())
    }

    @Test
    fun f1EndFailedLeaveHomeKeepsClueAndWarmReopenRecovers() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val net = FakeNetworkGateway()
        val c = newController(net, store, testDispatcher)
        reachRunning(c) { advanceTimeBy(it) }
        net.remoteEndResult = Pair(false, "模拟远程结束失败")
        assertTrue(c.remoteEnd() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.END_FAILED, c.state.value.stage)
        assertNotNull(store.loadSessionClue())

        c.resetToHome(clearClue = false)
        assertEquals(SessionStage.HOME, c.state.value.stage)
        assertNotNull(store.loadSessionClue())

        val reopened = newController(
            FakeNetworkGateway(),
            store,
            testDispatcher,
            hasToken = { false }
        )
        assertTrue(reopened.recoverOnColdStart())
        assertEquals(SessionStage.RECOVERY_UNCONFIRMED, reopened.state.value.stage)
        assertNotNull(store.loadSessionClue())
    }

    @Test
    fun f2StopOnlyBlockedExitKeepsExistingClueForRecovery() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val clue = SessionClue(
            lastActiveSn = "SN_A_CLUE",
            skuId = "SKU_A",
            startWallMs = 1_700_000_000_000L,
            bootCount = 5L,
            goodsId = "GID_A"
        )
        store.saveSessionClue(clue)
        val net = FakeNetworkGateway().apply {
            precheckHandler = {
                makePrecheck(sn = it, blockers = listOf("未识别到可停止设备"), goodsId = "")
            }
        }
        val c = newController(net, store, testDispatcher)
        assertTrue(c.startPrecheck("SN_B_STOP", FlowMode.STOP_ONLY))
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_BLOCKED, c.state.value.stage)
        assertEquals(FlowMode.STOP_ONLY, c.state.value.mode)
        assertFalse(SessionExitPolicy.shouldClearClueOnHomeReset(c.state.value))

        c.resetToHome(clearClue = SessionExitPolicy.shouldClearClueOnHomeReset(c.state.value))
        assertEquals(clue, store.loadSessionClue())

        val reopened = newController(
            FakeNetworkGateway(),
            store,
            testDispatcher,
            hasToken = { false }
        )
        assertTrue(reopened.recoverOnColdStart())
        assertEquals(SessionStage.RECOVERY_UNCONFIRMED, reopened.state.value.stage)
        assertEquals(clue, store.loadSessionClue())
    }

    @Test
    fun f3TimeoutRetryD2CancelKeepsClueAndStaysTimeout() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val net = FakeNetworkGateway().apply {
            pollMsgSyncHandler = { _, _ -> false }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_TIMEOUT_01", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        assertTrue(c.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertTrue(c.startUnlock() is ActionResult.Accepted)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.TIMEOUT, c.state.value.stage)
        assertNotNull(store.loadSessionClue())

        assertTrue(c.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertEquals(SessionStage.D2_PENDING, c.state.value.stage)
        assertTrue(c.state.value.d2Visible)
        c.dismissD2()
        assertEquals(SessionStage.TIMEOUT, c.state.value.stage)
        assertFalse(c.state.value.d2Visible)
        assertFalse(SessionExitPolicy.shouldResetHomeAfterD2Cancel(c.state.value.stage))
        assertNotNull(store.loadSessionClue())

        val reopened = newController(
            FakeNetworkGateway(),
            store,
            testDispatcher,
            hasToken = { false }
        )
        assertTrue(reopened.recoverOnColdStart())
        assertEquals(SessionStage.RECOVERY_UNCONFIRMED, reopened.state.value.stage)
        assertNotNull(store.loadSessionClue())
    }

    @Test
    fun startUnlockPassesSelectedCouponToGatewayAndDefaultsToNull() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val sel = CouponSelection("P1", 6, "A1", "OLD1", "ORG1")

        val netWithCoupon = FakeNetworkGateway()
        val cWithCoupon = newController(netWithCoupon, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cWithCoupon.startPrecheck("SN_COUPON_A", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        assertTrue(cWithCoupon.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertTrue(cWithCoupon.startUnlock(useIntegral = false, selectedCoupon = sel) is ActionResult.Accepted)
        runCurrent()
        assertEquals(1, netWithCoupon.unlockCalls.get())
        assertEquals(sel, netWithCoupon.lastSelectedCoupon)
        assertEquals(listOf<CouponSelection?>(sel), netWithCoupon.unlockSelectedCoupons.toList())

        val netDefault = FakeNetworkGateway()
        val cDefault = newController(netDefault, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cDefault.startPrecheck("SN_COUPON_B", attachLocation = true)
        advanceTimeBy(10)
        runCurrent()
        assertTrue(cDefault.confirmPrecheckAndOpenD2() is ActionResult.Accepted)
        assertTrue(cDefault.startUnlock() is ActionResult.Accepted)
        runCurrent()
        assertEquals(1, netDefault.unlockCalls.get())
        assertNull(netDefault.lastSelectedCoupon)
        assertEquals(listOf<CouponSelection?>(null), netDefault.unlockSelectedCoupons.toList())
    }

    @Test
    fun startUnlockWithCouponIsStillRejectedBeforeD2AndInStopOnlyMode() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val sel = CouponSelection("P1", 7, "A1", "OLD1", "ORG1")

        val netFresh = FakeNetworkGateway()
        val cFresh = newController(netFresh, DeviceStore(FakeKeyValueStore()), testDispatcher)
        assertTrue(cFresh.startUnlock(useIntegral = true, selectedCoupon = sel) is ActionResult.Rejected)
        assertEquals(0, netFresh.unlockCalls.get())
        assertTrue(netFresh.unlockSelectedCoupons.isEmpty())

        val netStop = FakeNetworkGateway().apply {
            precheckHandler = { makePrecheck(sn = it, blockers = listOf("categoryCode!=08"), goodsId = "GID_STOP") }
        }
        val cStop = newController(netStop, DeviceStore(FakeKeyValueStore()), testDispatcher)
        cStop.startPrecheck("SN_COUPON_STOP", FlowMode.STOP_ONLY, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.STOP_CONFIRM, cStop.state.value.stage)
        assertTrue(cStop.startUnlock(useIntegral = true, selectedCoupon = sel) is ActionResult.Rejected)
        assertEquals(0, netStop.unlockCalls.get())
        assertTrue(netStop.unlockSelectedCoupons.isEmpty())
    }

    @Test
    fun precheckSuccessBackfillsSavedDeviceCouponIdentity() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        store.saveDevice(
            SavedDevice(
                sn = "SN_BF_1", name = "1316", skuId = "SKU_1", skuLabel = "1号出水口",
                referencePrice = "0.00", goodsId = "1100790958", categoryCode = "08",
                payment = "after", supportAppUserFinish = true,
                lastPrecheckSummary = "预检通过 · 1号出水口", lastPrecheckAt = 1798299343175L,
                customName = false
            )
        )
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn -> makePrecheck(sn = sn, goodsId = "1100790958").copy(orgId = "200062473") }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_BF_1", FlowMode.NORMAL_START, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_PASSED, c.state.value.stage)
        val after = DeviceStore(kv).getDevice("SN_BF_1")!!
        assertEquals("200062473", after.orgId)
        assertEquals("08", after.categoryCode)
        assertEquals("1100790958", after.goodsId)
        assertEquals("1316", after.name)
        assertEquals("SKU_1", after.skuId)
        assertEquals("1号出水口", after.skuLabel)
        assertEquals("0.00", after.referencePrice)
        assertEquals("after", after.payment)
        assertEquals(true, after.supportAppUserFinish)
        assertEquals("预检通过 · 1号出水口", after.lastPrecheckSummary)
        assertEquals(1798299343175L, after.lastPrecheckAt)
        assertEquals(false, after.customName)
        assertEquals("SN_BF_1", store.defaultSn())
        assertEquals("SN_BF_1", DeviceStore(kv).defaultSn())
    }

    @Test
    fun stopOnlyPrecheckAlsoBackfillsSavedDeviceCouponIdentity() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        store.saveDevice(SavedDevice("SN_STOP_BF", "设备", "SKU_1", goodsId = "G_STOP", categoryCode = "08"))
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn ->
                makePrecheck(sn = sn, goodsId = "G_STOP").copy(orgId = "ORG_STOP", categoryCode = "08")
            }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_STOP_BF", FlowMode.STOP_ONLY, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.STOP_CONFIRM, c.state.value.stage)
        assertEquals("ORG_STOP", store.getDevice("SN_STOP_BF")!!.orgId)
    }

    @Test
    fun precheckBlankIdentityDoesNotOverwriteExistingSavedValues() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        store.saveDevice(
            SavedDevice("SN_BLANK_1", "设备", "SKU_1", goodsId = "G_KEEP", categoryCode = "07", orgId = "ORG_KEEP")
        )
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn ->
                makePrecheck(sn = sn).copy(orgId = "", categoryCode = "", goodsId = "")
            }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_BLANK_1", FlowMode.NORMAL_START, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        val after = store.getDevice("SN_BLANK_1")!!
        assertEquals("ORG_KEEP", after.orgId)
        assertEquals("G_KEEP", after.goodsId)
        assertEquals("07", after.categoryCode)
        assertEquals(1, store.listDevices().size)
    }

    @Test
    fun precheckDifferentSnDoesNotWriteSavedDevice() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        store.saveDevice(SavedDevice("SN_OTHER_1", "已有设备", "SKU_1", goodsId = "G_OTHER", categoryCode = "08"))
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn ->
                makePrecheck(sn = sn, goodsId = "G_NEW").copy(orgId = "ORG_NEW", categoryCode = "08")
            }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_NEW_1", FlowMode.NORMAL_START, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(1, store.listDevices().size)
        assertNull(store.getDevice("SN_NEW_1"))
        assertEquals("", store.getDevice("SN_OTHER_1")!!.orgId)
    }

    @Test
    fun stalePrecheckOrFailureDoesNotWriteBackIdentity() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        store.saveDevice(SavedDevice("SN_STALE_1", "旧设备", "SKU_1", goodsId = "G_STALE", categoryCode = "08"))
        val gate = CompletableDeferred<PrecheckResult>()
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn ->
                when (sn) {
                    "SN_STALE_1" -> gate.await()
                    "SN_FAIL_1" -> throw IllegalStateException("boom")
                    else -> makePrecheck(sn = sn, goodsId = "G_FRESH").copy(orgId = "ORG_FRESH")
                }
            }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_STALE_1", FlowMode.NORMAL_START, attachLocation = false)
        runCurrent()
        c.startPrecheck("SN_FRESH_1", FlowMode.NORMAL_START, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals("SN_FRESH_1", c.state.value.sn)
        gate.complete(makePrecheck(sn = "SN_STALE_1", goodsId = "G_STALE").copy(orgId = "ORG_STALE"))
        advanceTimeBy(10)
        runCurrent()
        assertEquals("", store.getDevice("SN_STALE_1")!!.orgId)

        c.startPrecheck("SN_FAIL_1", FlowMode.NORMAL_START, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_BLOCKED, c.state.value.stage)
        assertEquals("", store.getDevice("SN_STALE_1")!!.orgId)
        assertNull(store.getDevice("SN_FAIL_1"))
    }

    @Test
    fun addFlowSaveSelectedDeviceStillUpsertsPrecheckOrgId() = sessionTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val store = DeviceStore(FakeKeyValueStore())
        val net = FakeNetworkGateway().apply {
            precheckHandler = { sn ->
                makePrecheck(sn = sn, goodsId = "G_ADD").copy(orgId = "ORG_ADD", categoryCode = "08")
            }
        }
        val c = newController(net, store, testDispatcher)
        c.startPrecheck("SN_ADD_1", FlowMode.ADD_DEVICE, attachLocation = false)
        advanceTimeBy(10)
        runCurrent()
        assertEquals(SessionStage.PRECHECK_PASSED, c.state.value.stage)
        assertTrue(c.saveSelectedDeviceFromPrecheck(setAsDefault = true))
        val saved = store.getDevice("SN_ADD_1")!!
        assertEquals("ORG_ADD", saved.orgId)
        assertEquals("08", saved.categoryCode)
        assertEquals("G_ADD", saved.goodsId)
        assertEquals("SN_ADD_1", store.defaultSn())
    }
}

