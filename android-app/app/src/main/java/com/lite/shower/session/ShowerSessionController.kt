package com.lite.shower.session

import com.lite.shower.data.CouponSelection
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.RunPhase
import com.lite.shower.data.SessionClue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class FlowMode {
    NORMAL_START,
    ADD_DEVICE,
    STOP_ONLY
}

enum class SessionStage {
    HOME,
    PRECHECKING,
    PRECHECK_BLOCKED,
    LOCATION_DENIED,
    LOCATION_TIMEOUT,
    PRECHECK_WARNING,
    PRECHECK_PASSED,
    D2_PENDING,
    UNLOCKING,
    CONFIRMING,
    RUNNING,
    SYNC_LOST,
    DEVICE_ERROR,
    TIMEOUT,
    ENDED,
    END_FAILED,
    UNLOCK_FAILED,
    STOP_CONFIRM,
    RECOVERY_VERIFYING,
    RECOVERY_UNCONFIRMED
}

enum class SessionScope(val key: String) {
    PRECHECK("precheck"),
    SHOWER_SYNC("showerSync"),
    MSG_SYNC("msgSync"),
    REMOTE_END("remoteEnd")
}

data class SessionState(
    val epoch: Long = 0L,
    val mode: FlowMode = FlowMode.NORMAL_START,
    val stage: SessionStage = SessionStage.HOME,
    val phase: RunPhase = RunPhase.IDLE,
    val precheckGeneration: Long = 0L,
    val sn: String = "",
    val goodsId: String = "",
    val skuId: String = "",
    val precheckResult: PrecheckResult? = null,
    val blockers: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val location: LocationFix? = null,
    val locationMessage: String = "",
    val d2Visible: Boolean = false,
    val d4Visible: Boolean = false,
    val d4GoodsId: String = "",
    val confirmAttempt: Int = 0,
    val remoteEndAccepted: Boolean = false,
    val endInProgress: Boolean = false,
    val serverMessage: String = "",
    val noticeMessage: String = "",
    val supportAppUserFinish: Boolean? = null,
    val loginRequired: Boolean = false,
    val recoveryNeedsLogin: Boolean = false,
    val recoveryClue: SessionClue? = null,
    val clockBasis: ClockBasis = ClockBasis.NONE,
    val elapsedMs: Long? = null,
    val clockLabel: String = "尚未开始计时"
) {
    val isStartLocked: Boolean
        get() = phase == RunPhase.UNLOCKING || phase == RunPhase.CONFIRMING || phase == RunPhase.RUNNING ||
            stage == SessionStage.UNLOCKING || stage == SessionStage.CONFIRMING ||
            stage == SessionStage.RUNNING || stage == SessionStage.SYNC_LOST ||
            stage == SessionStage.DEVICE_ERROR || stage == SessionStage.END_FAILED ||
            endInProgress

    val canShowRemoteEndEntry: Boolean
        get() = d4GoodsId.isNotBlank() || goodsId.isNotBlank()

    val compatibilityWarning: String?
        get() = if (supportAppUserFinish == false) {
            "该设备可能不支持 App 远程停止，若指令未生效请立即长按机身结束键"
        } else null

    val physicalEndHint: String
        get() = "若现场仍在出水或远程结束未生效，请立即长按机身物理结束键"
}

sealed class ActionResult {
    data object Accepted : ActionResult()
    data class Rejected(val reason: String, val requiresLogin: Boolean = false) : ActionResult()
}

class ShowerSessionController(
    private val network: ShowerNetworkGateway,
    private val deviceStore: DeviceStore,
    private val locationTracker: LocationTracker? = null,
    private val hasTokenProvider: () -> Boolean = { true },
    private val elapsedRealtimeProvider: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val wallClockProvider: () -> Long = { System.currentTimeMillis() },
    private val bootCountProvider: () -> Long = { -1L },
    private val bootWallMsProvider: () -> Long = { 0L },
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    companion object {
        const val SHOWER_SYNC_INTERVAL_MS = 1_500L
        const val SMS_COOLDOWN_DURATION_MS = 60_000L
        const val PHYSICAL_END_HINT = "若现场仍在出水或远程结束未生效，请立即长按机身物理结束键"
        const val RECOVERY_PHYSICAL_GUIDANCE = "远程结束需先完成登录以查询设备信息；情况紧急请直接长按机身结束键"
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val lock = Any()
    private val sessionEpoch = AtomicLong(0L)
    private val requestSeq = AtomicLong(0L)
    private val lastAppliedSeq = ConcurrentHashMap<String, AtomicLong>()
    private val precheckGeneration = AtomicLong(0L)
    private val unlockInFlight = AtomicBoolean(false)
    private val remoteEndInFlight = AtomicBoolean(false)
    private val syncInFlight = AtomicBoolean(false)

    private var precheckJob: Job? = null
    private var unlockJob: Job? = null
    private var monitorJob: Job? = null
    private var tickerJob: Job? = null
    private var precheckStageBeforeD2: SessionStage = SessionStage.PRECHECK_PASSED
    private var isRecoveryMonitor = false
    private var inMemoryOrderNo: String = ""

    private val clock = SessionClock(elapsedRealtimeProvider, wallClockProvider)

    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun currentDuration(): DurationReading = clock.readDuration()

    fun currentSessionEpoch(): Long = sessionEpoch.get()

    fun dispose() {
        synchronized(lock) {
            sessionEpoch.incrementAndGet()
            monitorJob?.cancel()
            monitorJob = null
            tickerJob?.cancel()
            tickerJob = null
            precheckJob?.cancel()
            precheckJob = null
            unlockJob?.cancel()
            unlockJob = null
            scope.cancel()
        }
    }

    private fun lastSeqFor(scopeKey: String): AtomicLong =
        lastAppliedSeq.getOrPut(scopeKey) { AtomicLong(0L) }

    private fun canApply(epoch: Long, seq: Long, scopeType: SessionScope, sn: String, skuId: String): Boolean {
        synchronized(lock) {
            if (epoch != sessionEpoch.get()) return false
            if (sn.isNotEmpty() && _state.value.sn != sn) return false
            if (skuId.isNotEmpty() && _state.value.skuId != skuId) return false
            val tracker = lastSeqFor(scopeType.key)
            synchronized(tracker) {
                if (seq < tracker.get()) return false
                tracker.set(seq)
                return true
            }
        }
    }

    private fun nextEpochLocked() {
        sessionEpoch.incrementAndGet()
        monitorJob?.cancel()
        monitorJob = null
        tickerJob?.cancel()
        tickerJob = null
    }

    fun startPrecheck(
        snRaw: String,
        mode: FlowMode = FlowMode.NORMAL_START,
        attachLocation: Boolean = false
    ): Boolean {
        val sn = snRaw.trim()
        if (sn.isEmpty()) return false
        val epoch: Long
        val generation: Long
        val seq: Long
        synchronized(lock) {
            if (mode != FlowMode.STOP_ONLY && _state.value.isStartLocked) {
                return false
            }
            nextEpochLocked()
            precheckJob?.cancel()
            unlockJob?.cancel()
            unlockJob = null
            unlockInFlight.set(false)
            epoch = sessionEpoch.get()
            generation = precheckGeneration.incrementAndGet()
            seq = requestSeq.incrementAndGet()
            inMemoryOrderNo = ""
            _state.value = _state.value.copy(
                epoch = epoch,
                mode = mode,
                stage = SessionStage.PRECHECKING,
                phase = RunPhase.IDLE,
                precheckGeneration = generation,
                sn = sn,
                goodsId = "",
                skuId = "",
                precheckResult = null,
                blockers = emptyList(),
                warnings = emptyList(),
                location = null,
                locationMessage = "",
                d2Visible = false,
                d4Visible = false,
                d4GoodsId = "",
                confirmAttempt = 0,
                remoteEndAccepted = false,
                endInProgress = false,
                serverMessage = "",
                noticeMessage = "",
                supportAppUserFinish = null,
                loginRequired = false,
                recoveryNeedsLogin = false,
                recoveryClue = null,
                clockBasis = ClockBasis.NONE,
                elapsedMs = null,
                clockLabel = "尚未开始计时"
            )
        }

        precheckJob = scope.launch {
            try {
                val result = network.precheck(sn) { }
                val applyOk = canApply(epoch, seq, SessionScope.PRECHECK, sn, "") &&
                    generation == precheckGeneration.get()
                if (!applyOk) return@launch
                if (!isPrecheckFlowStage(_state.value.stage)) return@launch

                val selectedSku = result.skuId
                val applied = synchronized(lock) {
                    if (epoch != sessionEpoch.get() || generation != precheckGeneration.get() ||
                        !isPrecheckFlowStage(_state.value.stage)
                    ) return@synchronized false
                    _state.value = _state.value.copy(
                        precheckResult = result,
                        goodsId = result.goodsId,
                        skuId = selectedSku,
                        d4GoodsId = result.goodsId,
                        blockers = result.blockers,
                        warnings = result.warnings,
                        supportAppUserFinish = result.supportAppUserFinish
                    )
                    true
                }
                if (!applied) return@launch

                // 预检成功即定向回写已保存设备的优惠券身份字段（空值不覆盖旧值；不影响阶段流转）
                try {
                    deviceStore.updateCouponIdentity(
                        sn = result.sn,
                        orgId = result.orgId,
                        categoryCode = result.categoryCode,
                        goodsId = result.goodsId
                    )
                } catch (_: Exception) {
                    // 回写失败不阻断预检流程
                }

                if (mode == FlowMode.STOP_ONLY) {
                    synchronized(lock) {
                        if (epoch != sessionEpoch.get() || _state.value.stage != SessionStage.PRECHECKING) {
                            return@synchronized
                        }
                        _state.value = _state.value.copy(
                            stage = if (result.goodsId.isNotBlank()) SessionStage.STOP_CONFIRM else SessionStage.PRECHECK_BLOCKED,
                            phase = RunPhase.PRECHECKED,
                            serverMessage = result.blockers.joinToString("\n")
                        )
                    }
                    return@launch
                }

                if (result.blockers.isNotEmpty() || !result.canAttemptUnlock) {
                    synchronized(lock) {
                        if (epoch != sessionEpoch.get() || !isPrecheckFlowStage(_state.value.stage)) {
                            return@synchronized
                        }
                        _state.value = _state.value.copy(
                            stage = SessionStage.PRECHECK_BLOCKED,
                            phase = RunPhase.PRECHECKED
                        )
                    }
                    return@launch
                }

                if (attachLocation) {
                    resolveLocationForCurrentPrecheck(epoch, sn)
                } else {
                    setPrecheckOutcomeStage(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "预检异常"
                synchronized(lock) {
                    if (epoch != sessionEpoch.get() || generation != precheckGeneration.get() ||
                        _state.value.stage != SessionStage.PRECHECKING
                    ) return@launch
                    _state.value = _state.value.copy(
                        stage = SessionStage.PRECHECK_BLOCKED,
                        phase = RunPhase.IDLE,
                        precheckResult = null,
                        blockers = listOf(message),
                        serverMessage = message,
                        loginRequired = !hasTokenProvider()
                    )
                }
            }
        }
        return true
    }

    private fun setPrecheckOutcomeStage(result: PrecheckResult) {
        synchronized(lock) {
            if (!isPrecheckFlowStage(_state.value.stage)) return@synchronized
            _state.value = _state.value.copy(
                stage = if (result.warnings.isNotEmpty()) SessionStage.PRECHECK_WARNING else SessionStage.PRECHECK_PASSED,
                phase = RunPhase.PRECHECKED,
                d2Visible = false
            )
        }
    }

    suspend fun resolveLocationForCurrentPrecheck(expectedEpoch: Long? = null, expectedSn: String? = null): LocationOutcome? {
        val tracker = locationTracker ?: run {
            synchronized(lock) {
                if ((expectedEpoch == null || expectedEpoch == sessionEpoch.get()) &&
                    isPrecheckFlowStage(_state.value.stage)
                ) {
                    _state.value = _state.value.copy(
                        stage = SessionStage.LOCATION_TIMEOUT,
                        locationMessage = "当前环境未提供定位能力"
                    )
                }
            }
            return LocationOutcome.Failure("无定位能力")
        }
        val outcome = tracker.getCurrentLocation()
        synchronized(lock) {
            val epochOk = expectedEpoch == null || expectedEpoch == sessionEpoch.get()
            val snOk = expectedSn == null || _state.value.sn == expectedSn
            if (!epochOk || !snOk || !isPrecheckFlowStage(_state.value.stage)) return outcome
            when (outcome) {
                is LocationOutcome.Success -> {
                    val pre = _state.value.precheckResult
                    _state.value = _state.value.copy(
                        location = outcome.fix,
                        locationMessage = "已获取现场定位（精度 ${outcome.fix.accuracyMeters.toInt()}m）",
                        stage = if (pre != null && pre.warnings.isNotEmpty()) {
                            SessionStage.PRECHECK_WARNING
                        } else {
                            SessionStage.PRECHECK_PASSED
                        }
                    )
                }
                LocationOutcome.PermissionDenied -> {
                    _state.value = _state.value.copy(
                        location = null,
                        stage = SessionStage.LOCATION_DENIED,
                        locationMessage = "定位权限被拒绝，请在系统设置中开启定位权限后重试"
                    )
                }
                LocationOutcome.LocationDisabled -> {
                    _state.value = _state.value.copy(
                        location = null,
                        stage = SessionStage.LOCATION_TIMEOUT,
                        locationMessage = "系统定位开关未开启，请开启系统定位后重新获取定位"
                    )
                }
                is LocationOutcome.Timeout -> {
                    _state.value = _state.value.copy(
                        location = null,
                        stage = SessionStage.LOCATION_TIMEOUT,
                        locationMessage = outcome.message
                    )
                }
                is LocationOutcome.Failure -> {
                    _state.value = _state.value.copy(
                        location = null,
                        stage = SessionStage.LOCATION_TIMEOUT,
                        locationMessage = outcome.message
                    )
                }
            }
        }
        return outcome
    }

    fun retryLocation(): Boolean {
        val (epoch, sn, canUse) = synchronized(lock) {
            val s = _state.value
            Triple(
                sessionEpoch.get(),
                s.sn,
                isPrecheckFlowStage(s.stage) && !s.isStartLocked && s.precheckResult?.canAttemptUnlock == true
            )
        }
        if (!canUse) return false
        scope.launch { resolveLocationForCurrentPrecheck(epoch, sn) }
        return true
    }

    private fun isPrecheckFlowStage(stage: SessionStage): Boolean = stage in setOf(
        SessionStage.PRECHECKING,
        SessionStage.PRECHECK_WARNING,
        SessionStage.PRECHECK_PASSED,
        SessionStage.LOCATION_DENIED,
        SessionStage.LOCATION_TIMEOUT
    )

    fun selectSku(skuId: String): Boolean {
        synchronized(lock) {
            val current = _state.value
            if (current.isStartLocked) return false
            val pre = current.precheckResult ?: return false
            val match = pre.skus.firstOrNull { it.skuId == skuId } ?: return false
            _state.value = current.copy(skuId = match.skuId)
            return true
        }
    }

    fun confirmPrecheckAndOpenD2(): ActionResult {
        synchronized(lock) {
            val current = _state.value
            if (current.mode == FlowMode.STOP_ONLY) {
                return ActionResult.Rejected("停水模式绝不进入启动确认")
            }
            if (current.isStartLocked) return ActionResult.Rejected("当前流程已锁定启动")
            val pre = current.precheckResult ?: return ActionResult.Rejected("尚未完成预检")
            if (!pre.canAttemptUnlock) return ActionResult.Rejected("预检未通过：" + pre.blockers.joinToString("\n"))
            if (current.location == null) {
                return ActionResult.Rejected("请先获取现场定位")
            }
            precheckStageBeforeD2 = current.stage
            _state.value = current.copy(stage = SessionStage.D2_PENDING, d2Visible = true)
            return ActionResult.Accepted
        }
    }

    fun dismissD2() {
        synchronized(lock) {
            if (_state.value.stage == SessionStage.D2_PENDING) {
                _state.value = _state.value.copy(stage = precheckStageBeforeD2, d2Visible = false)
            } else {
                _state.value = _state.value.copy(d2Visible = false)
            }
        }
    }

    fun startUnlock(useIntegral: Boolean = false, selectedCoupon: CouponSelection? = null): ActionResult {
        val epoch: Long
        val seq: Long
        val pre: PrecheckResult
        val skuId: String
        val lat: Double
        val lng: Double

        synchronized(lock) {
            val current = _state.value
            if (current.mode == FlowMode.STOP_ONLY) {
                return ActionResult.Rejected("停水模式不允许发起解锁")
            }
            if (current.isStartLocked) {
                return ActionResult.Rejected("当前已有进行中的启动/用水流程，已拒绝重复启动")
            }
            if (current.stage != SessionStage.D2_PENDING && !current.d2Visible) {
                return ActionResult.Rejected("必须经过 D2 二次确认后才能启动")
            }
            val p = current.precheckResult ?: return ActionResult.Rejected("预检结果为空，禁止启动")
            if (!p.canAttemptUnlock) return ActionResult.Rejected("预检存在拦截项，禁止启动")
            val loc = current.location ?: return ActionResult.Rejected("缺少现场定位，禁止启动")
            if (!hasTokenProvider()) {
                _state.value = current.copy(loginRequired = true, noticeMessage = "请先完成登录后再启动；远程结束与启动均需有效登录凭证")
                return ActionResult.Rejected("未登录，请先登录", requiresLogin = true)
            }
            pre = p
            skuId = current.skuId.ifBlank { p.skuId }
            lat = loc.lat
            lng = loc.lng
            if (!unlockInFlight.compareAndSet(false, true)) {
                return ActionResult.Rejected("解锁请求正在提交，已拒绝重复提交")
            }
            nextEpochLocked()
            epoch = sessionEpoch.get()
            seq = requestSeq.incrementAndGet()
            clock.startNewSession()
            val startWall = wallClockProvider()
            deviceStore.saveSessionClue(
                SessionClue(
                    lastActiveSn = p.sn,
                    skuId = skuId,
                    startWallMs = startWall,
                    bootCount = bootCountProvider(),
                    bootWallMs = bootWallMsProvider(),
                    goodsId = pre.goodsId
                )
            )
            _state.value = current.copy(
                epoch = epoch,
                stage = SessionStage.UNLOCKING,
                phase = RunPhase.UNLOCKING,
                skuId = skuId,
                d2Visible = false,
                d4Visible = false,
                d4GoodsId = pre.goodsId,
                confirmAttempt = 0,
                serverMessage = "",
                noticeMessage = "",
                clockBasis = clock.snapshot.basis,
                clockLabel = clock.snapshot.label,
                endInProgress = false
            )
            startTickerLocked()
        }

        unlockJob = scope.launch {
            try {
                val (ok, payload) = network.unlockOnce(pre, skuId, lat, lng, { }, useIntegral = useIntegral, selectedCoupon = selectedCoupon)
                if (epoch != sessionEpoch.get()) return@launch
                if (!ok) {
                    val seqNow = requestSeq.incrementAndGet()
                    if (!canApply(epoch, seqNow, SessionScope.MSG_SYNC, pre.sn, skuId)) return@launch
                    synchronized(lock) {
                        if (epoch != sessionEpoch.get() || !isUnlockStage(_state.value.stage)) return@synchronized
                        clearSessionClueIfMatches(pre.sn)
                        _state.value = _state.value.copy(
                            stage = SessionStage.UNLOCK_FAILED,
                            phase = RunPhase.FAILED,
                            serverMessage = payload,
                            loginRequired = payload.contains("未登录") || payload.contains("Token"),
                            clockLabel = clock.readDuration().label
                        )
                    }
                    return@launch
                }
                val msgId = extractMsgId(payload)
                extractOrderNo(payload)
                val msgSeq = requestSeq.incrementAndGet()
                if (!canApply(epoch, msgSeq, SessionScope.MSG_SYNC, pre.sn, skuId)) return@launch
                synchronized(lock) {
                    if (epoch != sessionEpoch.get() || _state.value.stage != SessionStage.UNLOCKING) return@synchronized
                    _state.value = _state.value.copy(
                        stage = SessionStage.CONFIRMING,
                        phase = RunPhase.CONFIRMING,
                        confirmAttempt = 0
                    )
                }

                val started = network.pollMsgSync(msgId) { attempt, _, _ ->
                    if (epoch != sessionEpoch.get()) return@pollMsgSync
                    val aSeq = requestSeq.incrementAndGet()
                    if (!canApply(epoch, aSeq, SessionScope.MSG_SYNC, pre.sn, skuId)) return@pollMsgSync
                    synchronized(lock) {
                        if (_state.value.phase == RunPhase.CONFIRMING) {
                            _state.value = _state.value.copy(confirmAttempt = attempt)
                        }
                    }
                }
                if (epoch != sessionEpoch.get()) return@launch
                if (started) {
                    enterRunningFromConfirmedStart(epoch)
                } else {
                    synchronized(lock) {
                        if (epoch != sessionEpoch.get() || !isUnlockStage(_state.value.stage)) return@synchronized
                        _state.value = _state.value.copy(
                            stage = SessionStage.TIMEOUT,
                            phase = RunPhase.TIMEOUT,
                            noticeMessage = "未确认不等于未出水，设备可能仍在启动或已出水，请检查现场"
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (epoch != sessionEpoch.get()) return@launch
                synchronized(lock) {
                    if (epoch != sessionEpoch.get() || !isUnlockStage(_state.value.stage)) return@synchronized
                    clearSessionClueIfMatches(pre.sn)
                    _state.value = _state.value.copy(
                        stage = SessionStage.UNLOCK_FAILED,
                        phase = RunPhase.FAILED,
                        serverMessage = e.message ?: "启动流程异常",
                        clockLabel = clock.readDuration().label
                    )
                }
            } finally {
                unlockInFlight.set(false)
            }
        }
        return ActionResult.Accepted
    }

    private fun isUnlockStage(stage: SessionStage): Boolean =
        stage == SessionStage.UNLOCKING || stage == SessionStage.CONFIRMING

    private fun enterRunningFromConfirmedStart(epoch: Long) {
        val sn: String
        val skuId: String
        synchronized(lock) {
            if (epoch != sessionEpoch.get() || !isUnlockStage(_state.value.stage)) return
            val s = _state.value
            _state.value = s.copy(
                stage = SessionStage.RUNNING,
                phase = RunPhase.RUNNING,
                noticeMessage = ""
            )
            sn = s.sn
            skuId = s.skuId
            startTickerLocked()
            startMonitorLocked(s.epoch, sn, skuId)
        }
    }

    fun openRemoteEndDialog(): Boolean {
        synchronized(lock) {
            val s = _state.value
            val gid = s.goodsId.ifBlank { s.d4GoodsId }
            if (gid.isBlank()) return false
            _state.value = s.copy(d4Visible = true, d4GoodsId = gid)
            return true
        }
    }

    fun dismissRemoteEndDialog() {
        synchronized(lock) {
            _state.value = _state.value.copy(d4Visible = false)
        }
    }

    fun remoteEnd(): ActionResult {
        val epoch: Long
        val seq: Long
        val goodsId: String
        val orderNo: String
        val sn: String
        val skuId: String

        synchronized(lock) {
            val s = _state.value
            val gid = s.goodsId.ifBlank { s.d4GoodsId }
            if (gid.isBlank()) return ActionResult.Rejected("尚未识别设备，请扫码识别后再远程结束")
            if (s.endInProgress || !remoteEndInFlight.compareAndSet(false, true)) {
                return ActionResult.Rejected("远程结束请求正在处理中")
            }
            goodsId = gid
            orderNo = currentOrderNoForEnd()
            epoch = s.epoch
            seq = requestSeq.incrementAndGet()
            sn = s.sn
            skuId = s.skuId
            lastSeqFor(SessionScope.SHOWER_SYNC.key).set(requestSeq.get())
            monitorJob?.cancel()
            monitorJob = null
            _state.value = s.copy(
                d4Visible = false,
                endInProgress = true,
                noticeMessage = "正在提交远程结束请求…"
            )
        }

        scope.launch {
            try {
                val (ok, msg) = network.remoteEnd(goodsId, orderNo)
                if (!canApply(epoch, seq, SessionScope.REMOTE_END, "", "")) return@launch
                synchronized(lock) {
                    if (epoch != sessionEpoch.get()) return@synchronized
                    if (ok) {
                        isRecoveryMonitor = false
                        sessionEpoch.incrementAndGet()
                        unlockJob?.cancel()
                        unlockJob = null
                        unlockInFlight.set(false)
                        clearSessionClueIfMatches(sn)
                        tickerJob?.cancel()
                        tickerJob = null
                        clock.freeze()
                        _state.value = _state.value.copy(
                            epoch = sessionEpoch.get(),
                            stage = SessionStage.ENDED,
                            phase = RunPhase.ENDED,
                            remoteEndAccepted = true,
                            endInProgress = false,
                            serverMessage = msg,
                            noticeMessage = "请求已受理，请现场确认已停止出水；若仍在出水请长按机身物理结束键"
                        )
                        updateClockFieldsLocked()
                    } else {
                        _state.value = _state.value.copy(
                            stage = SessionStage.END_FAILED,
                            phase = RunPhase.FAILED,
                            remoteEndAccepted = false,
                            endInProgress = false,
                            serverMessage = msg,
                            noticeMessage = "远程结束未成功，$PHYSICAL_END_HINT"
                        )
                        if (sn.isNotBlank() && skuId.isNotBlank()) {
                            startMonitorLocked(epoch, sn, skuId, verificationAfterFailedEnd = true)
                        }
                    }
                    updateClockFieldsLocked()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                synchronized(lock) {
                    if (epoch != sessionEpoch.get()) return@synchronized
                    _state.value = _state.value.copy(
                        stage = SessionStage.END_FAILED,
                        phase = RunPhase.FAILED,
                        remoteEndAccepted = false,
                        endInProgress = false,
                        serverMessage = e.message ?: "远程结束异常",
                        noticeMessage = "远程结束未成功，$PHYSICAL_END_HINT"
                    )
                    if (sn.isNotBlank() && skuId.isNotBlank()) {
                        startMonitorLocked(epoch, sn, skuId, verificationAfterFailedEnd = true)
                    }
                }
            } finally {
                remoteEndInFlight.set(false)
            }
        }
        return ActionResult.Accepted
    }

    private fun currentOrderNoForEnd(): String = inMemoryOrderNo

    private fun performProtectedShowerSyncOnce(
        epoch: Long,
        sn: String,
        skuId: String,
        forRecovery: Boolean = false,
        clue: SessionClue? = null
    ) {
        if (!syncInFlight.compareAndSet(false, true)) return
        val seq = requestSeq.incrementAndGet()
        scope.launch {
            try {
                val reading = network.showerSync(skuId)
                val applied = canApply(epoch, seq, SessionScope.SHOWER_SYNC, sn, skuId)
                if (!applied) return@launch
                synchronized(lock) {
                    if (epoch != sessionEpoch.get()) return@synchronized
                    applyShowerReadingLocked(reading, epoch, sn, skuId, forRecovery, clue)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (!forRecovery) {
                    applyTransportFailureFallback(epoch, sn, skuId)
                } else {
                    markRecoveryUnconfirmed(epoch, "设备状态查询异常")
                }
            } finally {
                syncInFlight.set(false)
            }
        }
    }

    private fun startMonitorLocked(epoch: Long, sn: String, skuId: String, verificationAfterFailedEnd: Boolean = false) {
        monitorJob?.cancel()
        isRecoveryMonitor = verificationAfterFailedEnd
        monitorJob = scope.launch {
            while (true) {
                delay(SHOWER_SYNC_INTERVAL_MS)
                if (epoch != sessionEpoch.get()) break
                val stage = synchronized(lock) { _state.value.stage }
                val shouldContinue = stage in setOf(
                    SessionStage.RUNNING,
                    SessionStage.SYNC_LOST,
                    SessionStage.DEVICE_ERROR,
                    SessionStage.TIMEOUT,
                    SessionStage.END_FAILED
                )
                if (!shouldContinue) break
                val seq = requestSeq.incrementAndGet()
                try {
                    val reading = network.showerSync(skuId)
                    if (!canApply(epoch, seq, SessionScope.SHOWER_SYNC, sn, skuId)) continue
                    synchronized(lock) {
                        if (epoch != sessionEpoch.get()) break
                        applyShowerReadingLocked(reading, epoch, sn, skuId, forRecovery = false, clue = null)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    applyTransportFailureFallback(epoch, sn, skuId)
                }
            }
        }
    }

    private fun applyShowerReadingLocked(
        reading: ShowerSyncReading,
        epoch: Long,
        sn: String,
        skuId: String,
        forRecovery: Boolean,
        clue: SessionClue?
    ) {
        if (epoch != sessionEpoch.get()) return
        val s = _state.value
        when {
            reading.transportError != null || reading.status == -1 -> {
                if (forRecovery) {
                    markRecoveryUnconfirmed(epoch, "设备状态未确认：暂时无法连接服务端或未获取到有效状态")
                } else if (s.stage == SessionStage.END_FAILED || isRecoveryMonitor) {
                    _state.value = s.copy(noticeMessage = "状态核查网络中断，设备真实状态仍待确认。$PHYSICAL_END_HINT")
                } else {
                    _state.value = s.copy(
                        stage = SessionStage.SYNC_LOST,
                        noticeMessage = "状态同步中断（断网不代表已停水），本地计时继续，远程结束入口保持可用"
                    )
                    updateClockFieldsLocked()
                }
            }
            reading.status == 3 || reading.status == 5 -> {
                if (forRecovery) {
                    isRecoveryMonitor = false
                    clearSessionClueIfMatches(sn)
                    lastSeqFor(SessionScope.SHOWER_SYNC.key).set(requestSeq.get())
                    monitorJob?.cancel()
                    monitorJob = null
                    tickerJob?.cancel()
                    tickerJob = null
                    clock.reset()
                    _state.value = SessionState(
                        epoch = epoch,
                        stage = SessionStage.HOME,
                        phase = RunPhase.IDLE,
                        noticeMessage = "核实到设备当前无进行中用水状态，已返回主页"
                    )
                } else {
                    clearSessionClueIfMatches(s.sn.ifBlank { sn })
                    isRecoveryMonitor = false
                    tickerJob?.cancel()
                    tickerJob = null
                    clock.freeze()
                    _state.value = s.copy(
                        stage = SessionStage.ENDED,
                        phase = RunPhase.ENDED,
                        remoteEndAccepted = false,
                        recoveryClue = null,
                        serverMessage = reading.msg,
                        noticeMessage = "根据设备当前状态同步：用水已结束，免密将自动结算，以现场与支付宝账单为准"
                    )
                    updateClockFieldsLocked()
                }
            }
            reading.status == 6 -> {
                if (forRecovery) {
                    val (rSn, rSku, rGid) = restoreClueForRecoveryContext(clue, sn, skuId)
                    _state.value = s.copy(
                        stage = SessionStage.DEVICE_ERROR,
                        phase = RunPhase.FAILED,
                        sn = rSn,
                        skuId = rSku,
                        goodsId = rGid,
                        d4GoodsId = rGid,
                        recoveryClue = null,
                        noticeMessage = "同步发现设备异常，请检查设备与现场水流"
                    )
                    updateClockFieldsLocked()
                    persistUpdatedClockClueLocked()
                    startMonitorLocked(epoch, rSn, rSku)
                } else if (s.stage == SessionStage.END_FAILED || isRecoveryMonitor) {
                    _state.value = s.copy(noticeMessage = "结束核查中收到设备异常上报，远程结束结果仍待确认。$PHYSICAL_END_HINT")
                    updateClockFieldsLocked()
                } else {
                    _state.value = s.copy(
                        stage = SessionStage.DEVICE_ERROR,
                        phase = RunPhase.FAILED,
                        noticeMessage = "设备异常提醒，请检查现场；远程结束入口保持可用"
                    )
                    updateClockFieldsLocked()
                }
            }
            else -> {
                if (s.stage == SessionStage.ENDED || s.stage == SessionStage.UNLOCK_FAILED) return
                if (forRecovery) {
                    val (rSn, rSku, rGid) = restoreClueForRecoveryContext(clue, sn, skuId)
                    _state.value = s.copy(
                        stage = SessionStage.RUNNING,
                        phase = RunPhase.RUNNING,
                        sn = rSn,
                        skuId = rSku,
                        goodsId = rGid,
                        d4GoodsId = rGid,
                        recoveryClue = null,
                        noticeMessage = "根据设备当前状态同步恢复显示，不代表已重新绑定原订单"
                    )
                    updateClockFieldsLocked()
                    persistUpdatedClockClueLocked()
                    startMonitorLocked(epoch, rSn, rSku)
                } else {
                    val keepEndFailed = isRecoveryMonitor || s.stage == SessionStage.END_FAILED
                    _state.value = s.copy(
                        stage = if (keepEndFailed) SessionStage.END_FAILED else SessionStage.RUNNING,
                        phase = if (keepEndFailed) RunPhase.FAILED else RunPhase.RUNNING,
                        noticeMessage = if (keepEndFailed) {
                            "远程结束尚未确认成功，设备仍在上报服务状态；可重试结束。$PHYSICAL_END_HINT"
                        } else ""
                    )
                    updateClockFieldsLocked()
                }
            }
        }
    }

    private fun clearSessionClueIfMatches(sn: String) {
        if (sn.isBlank()) return
        if (deviceStore.loadSessionClue()?.lastActiveSn == sn) {
            deviceStore.clearSessionClue()
        }
    }

    private fun restoreClueForRecoveryContext(clue: SessionClue?, sn: String, skuId: String): Triple<String, String, String> {
        if (clue != null) {
            clock.restoreAfterServerVerified(clue, bootCountProvider(), bootWallMsProvider())
            val gid = clue.goodsId.ifBlank { deviceStore.getDevice(clue.lastActiveSn)?.goodsId.orEmpty() }
            return Triple(clue.lastActiveSn, clue.skuId, gid)
        }
        return Triple(sn, skuId, _state.value.goodsId)
    }

    private fun markRecoveryUnconfirmed(epoch: Long, message: String) {
        synchronized(lock) {
            if (epoch != sessionEpoch.get()) return
            val clue = _state.value.recoveryClue ?: deviceStore.loadSessionClue()
            _state.value = _state.value.copy(
                stage = SessionStage.RECOVERY_UNCONFIRMED,
                phase = RunPhase.IDLE,
                recoveryClue = clue,
                noticeMessage = "$message。未确认不代表未出水；可重试核实或扫码重扫停水。$PHYSICAL_END_HINT",
                serverMessage = ""
            )
        }
    }

    private fun applyTransportFailureFallback(epoch: Long, sn: String, skuId: String) {
        synchronized(lock) {
            if (epoch != sessionEpoch.get()) return
            val s = _state.value
            if (s.stage == SessionStage.END_FAILED || isRecoveryMonitor) {
                _state.value = s.copy(noticeMessage = "状态核查网络异常。$PHYSICAL_END_HINT")
            } else if (s.stage in setOf(SessionStage.RUNNING, SessionStage.DEVICE_ERROR)) {
                _state.value = s.copy(
                    stage = SessionStage.SYNC_LOST,
                    noticeMessage = "状态同步中断（网络异常，断网不代表已停水），本地计时继续"
                )
                updateClockFieldsLocked()
            }
        }
    }

    fun recoverOnColdStart(): Boolean {
        val clue = deviceStore.loadSessionClue() ?: run {
            synchronized(lock) {
                _state.value = SessionState(epoch = sessionEpoch.get(), stage = SessionStage.HOME)
            }
            return false
        }
        val epoch: Long
        synchronized(lock) {
            nextEpochLocked()
            epoch = sessionEpoch.get()
            _state.value = _state.value.copy(
                epoch = epoch,
                stage = SessionStage.RECOVERY_VERIFYING,
                phase = RunPhase.IDLE,
                sn = clue.lastActiveSn,
                skuId = clue.skuId,
                goodsId = clue.goodsId,
                d4GoodsId = clue.goodsId,
                recoveryClue = clue,
                precheckResult = null,
                noticeMessage = "正在核实设备状态…"
            )
        }
        if (!hasTokenProvider()) {
            markRecoveryUnconfirmed(epoch, "尚未登录，无法查询设备当前状态。$RECOVERY_PHYSICAL_GUIDANCE")
            synchronized(lock) {
                _state.value = _state.value.copy(recoveryNeedsLogin = true, loginRequired = true)
            }
            return true
        }
        performProtectedShowerSyncOnce(epoch, clue.lastActiveSn, clue.skuId, forRecovery = true, clue = clue)
        return true
    }

    fun retryRecovery(): Boolean = recoverOnColdStart()

    fun onAppForeground(): Boolean {
        val (epoch, sn, skuId) = synchronized(lock) {
            val s = _state.value
            val syncable = s.stage in setOf(
                SessionStage.RUNNING,
                SessionStage.SYNC_LOST,
                SessionStage.DEVICE_ERROR,
                SessionStage.END_FAILED,
                SessionStage.TIMEOUT
            )
            if (!syncable || s.skuId.isBlank()) return false
            Triple(s.epoch, s.sn, s.skuId)
        }
        performProtectedShowerSyncOnce(epoch, sn, skuId, forRecovery = false)
        return true
    }

    fun onNetworkAvailable(): Boolean {
        val s = state.value
        return when (s.stage) {
            SessionStage.SYNC_LOST -> onAppForeground()
            SessionStage.RECOVERY_UNCONFIRMED -> if (!s.recoveryNeedsLogin) retryRecovery() else false
            else -> false
        }
    }

    fun prepareLoginGuidanceForStop(): Boolean {
        synchronized(lock) {
            val s = _state.value
            _state.value = s.copy(
                stage = SessionStage.RECOVERY_UNCONFIRMED,
                serverMessage = "$RECOVERY_PHYSICAL_GUIDANCE；设备线索 SN：${s.sn.ifBlank { "未记录" }}",
                recoveryNeedsLogin = s.recoveryNeedsLogin || !hasTokenProvider(),
                loginRequired = !hasTokenProvider(),
                noticeMessage = PHYSICAL_END_HINT
            )
            return !hasTokenProvider()
        }
    }

    fun canRequestSmsNow(): Int {
        return deviceStore.smsCooldownRemainingSeconds(wallClockProvider())
    }

    suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String {
        val remaining = deviceStore.smsCooldownRemainingSeconds(wallClockProvider())
        if (remaining > 0) {
            throw IllegalStateException("短信冷却中，请等待 ${remaining} 秒后再重新获取")
        }
        val result = network.sendSmsWithCaptcha(phone, captchaVerifyParam)
        deviceStore.setSmsCooldownUntilMs(wallClockProvider() + SMS_COOLDOWN_DURATION_MS)
        return result
    }

    fun saveSelectedDeviceFromPrecheck(setAsDefault: Boolean): Boolean {
        val (pre, skuId, mode) = synchronized(lock) {
            Triple(_state.value.precheckResult, _state.value.skuId, _state.value.mode)
        }
        if (pre == null) return false
        val sku = pre.skus.firstOrNull { it.skuId == skuId } ?: pre.skus.firstOrNull()
        val label = sku?.let { it.feature.ifBlank { it.name } }.orEmpty()
        deviceStore.upsertFromPrecheck(
            pre.copy(skuId = sku?.skuId ?: pre.skuId),
            summary = if (pre.canAttemptUnlock) "预检通过 · $label" else "预检拦截：" + pre.blockers.joinToString("；"),
            nowMs = wallClockProvider(),
            setAsDefault = setAsDefault || mode == FlowMode.ADD_DEVICE
        )
        return true
    }

    fun resetToHome(clearClue: Boolean = true) {
        synchronized(lock) {
            nextEpochLocked()
            unlockJob?.cancel()
            unlockJob = null
            precheckJob?.cancel()
            precheckJob = null
            unlockInFlight.set(false)
            remoteEndInFlight.set(false)
            inMemoryOrderNo = ""
            if (clearClue) deviceStore.clearSessionClue()
            clock.reset()
            _state.value = SessionState(epoch = sessionEpoch.get(), stage = SessionStage.HOME)
        }
    }

    private fun updateClockFieldsLocked() {
        val reading = clock.readDuration()
        _state.value = _state.value.copy(
            clockBasis = clock.snapshot.basis,
            elapsedMs = reading.elapsedMs,
            clockLabel = reading.label
        )
    }

    private fun persistUpdatedClockClueLocked() {
        val s = _state.value
        if (s.sn.isBlank() || s.skuId.isBlank()) return
        val startWall = if (clock.snapshot.startWallMs > 0L) clock.snapshot.startWallMs else wallClockProvider()
        deviceStore.saveSessionClue(
            SessionClue(
                lastActiveSn = s.sn,
                skuId = s.skuId,
                startWallMs = startWall,
                bootCount = clock.snapshot.bootCount.takeIf { it >= 0L } ?: bootCountProvider(),
                bootWallMs = bootWallMsProvider(),
                goodsId = s.goodsId.ifBlank { s.d4GoodsId }
            )
        )
    }

    private fun startTickerLocked() {
        tickerJob?.cancel()
        val epoch = sessionEpoch.get()
        tickerJob = scope.launch {
            while (epoch == sessionEpoch.get()) {
                synchronized(lock) {
                    if (epoch != sessionEpoch.get()) return@launch
                    updateClockFieldsLocked()
                }
                delay(1000L)
            }
        }
    }

    private fun extractMsgId(payload: String): String = payload.substringBefore('|').trim()

    private fun extractOrderNo(payload: String): String {
        val idx = payload.indexOf('|')
        inMemoryOrderNo = if (idx >= 0) payload.substring(idx + 1).trim() else ""
        return inMemoryOrderNo
    }
}
