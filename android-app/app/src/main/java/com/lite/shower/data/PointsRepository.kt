package com.lite.shower.data

import android.content.Context
import android.util.Log
import com.lite.shower.BuildConfig
import com.lite.shower.ui.screens.PointsLogic
import com.lite.shower.ui.screens.PointsSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import org.json.JSONObject

data class PointsFetch<T>(
    val ok: Boolean,
    val value: T? = null,
    val msg: String = "",
    val code: Int? = null,
    val requestDispatched: Boolean = true
)

data class UserBalanceData(
    val integralText: String,
    val integralAmount: String?,
    val cumulateIntegralText: String?
)

data class SignInActivityInfo(
    val activityId: String,
    val signInDays: Int?
)

data class SignInOutcome(
    val totalIntegral: String,
    val totalDays: String
)

data class DailyStatsData(
    val dailyEarned: Int,
    val dailyUnearned: Int
)

data class LimitRuleData(
    val integralTotal: Int,
    val isUserIntegral: Boolean,
    val minUsageCount: Int
)

interface PointsDataSource {
    suspend fun userBalance(token: String): PointsFetch<UserBalanceData>
    suspend fun todaySignIn(token: String): PointsFetch<Boolean>
    suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo>
    suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome>
    suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData>
    suspend fun isCaptchaRequired(token: String): PointsFetch<Boolean>
    suspend fun limitRule(token: String): PointsFetch<LimitRuleData>
    suspend fun checkUserIsRisk(token: String): PointsFetch<Boolean>

    companion object {
        @Volatile
        private var debugOverride: PointsDataSource? = null

        fun debugOverride(): PointsDataSource? = if (BuildConfig.DEBUG) debugOverride else null

        fun setDebugOverrideForTest(source: PointsDataSource?) {
            if (BuildConfig.DEBUG) debugOverride = source
        }
    }
}

class QiekjPointsDataSource(
    private val tokenProvider: () -> String,
    private val dailStatsApiOverride: (suspend (String) -> ApiResult)? = null
) : PointsDataSource {
    private val client: QiekjClient get() = sharedClient

    private companion object {
        val sharedClient = QiekjClient()
    }

    internal fun sharedClientForTest(): QiekjClient = sharedClient

    private fun errorMsg(r: ApiResult): String =
        r.msg.ifBlank { r.transportError.orEmpty().ifBlank { "请求失败，请稍后重试" } }

    override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> {
        val r = client.userBalance(tokenOverride = token)
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val o = r.dataObj ?: return PointsFetch(false, msg = "余额数据为空", code = r.code)
        val integralRaw = optString(o, "integral")
        if (integralRaw.isBlank()) return PointsFetch(false, msg = "积分余额字段缺失", code = r.code)
        return PointsFetch(
            true,
            UserBalanceData(
                integralText = integralRaw,
                integralAmount = optString(o, "integralAmount").ifBlank { null },
                cumulateIntegralText = optString(o, "cumulateIntegral").ifBlank { null }
            ),
            code = r.code
        )
    }

    override suspend fun todaySignIn(token: String): PointsFetch<Boolean> {
        val r = client.todaySignIn(tokenOverride = token)
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val o = r.dataObj
        val flag = when {
            o != null && o.has("isSignIn") && !o.isNull("isSignIn") -> o.optBoolean("isSignIn")
            r.data is Boolean -> r.data as Boolean
            else -> return PointsFetch(false, msg = "签到状态字段缺失", code = r.code)
        }
        return PointsFetch(true, flag, code = r.code)
    }

    override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> {
        val r = client.signInAcList(tokenOverride = token)
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val obj = when (val d = r.data) {
            is JSONObject -> d
            is org.json.JSONArray -> if (d.length() > 0) d.optJSONObject(0) else null
            else -> null
        } ?: return PointsFetch(false, msg = "签到活动数据为空", code = r.code)
        val id = optString(obj, "id")
        if (id.isBlank()) return PointsFetch(false, msg = "签到活动 ID 缺失", code = r.code)
        val rule = obj.optJSONObject("ruleSignInDTO")
        val days = rule?.optInt("signInDays", 0)?.takeIf { it > 0 }
        return PointsFetch(true, SignInActivityInfo(id, days), code = r.code)
    }

    override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> {
        if (activityId.isBlank()) {
            return PointsFetch(false, msg = "缺少签到活动 ID", requestDispatched = false)
        }
        val r = client.doUserSignIn(activityId, tokenOverride = token)
        val resultFlag = r.dataObj?.let { o ->
            if (o.has("signInResult") && !o.isNull("signInResult")) o.optBoolean("signInResult") else null
        } ?: if (r.data is Boolean) (r.data as Boolean) else null
        val ok = PointsLogic.isSignInSuccess(r.isCodeOk, resultFlag)
        val msg = when {
            ok -> ""
            r.isCodeOk -> r.msg.ifBlank { "服务端未确认本次签到成功" }
            else -> errorMsg(r)
        }
        return PointsFetch(
            ok = ok,
            value = SignInOutcome(
                totalIntegral = optString(r.dataObj, "totalIntegral"),
                totalDays = optString(r.dataObj, "totalDays")
            ),
            msg = msg,
            code = r.code
        )
    }

    override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
        val r = if (BuildConfig.DEBUG && dailStatsApiOverride != null) {
            dailStatsApiOverride.invoke(token)
        } else {
            client.dailStatistics(tokenOverride = token)
        }
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val o = r.dataObj ?: return PointsFetch(false, msg = "日统计数据为空", code = r.code, requestDispatched = true)
        val map = mutableMapOf<String, Any?>()
        o.keys().forEach { k -> map[k] = if (o.isNull(k)) null else o.opt(k) }
        val parsed = PointsLogic.parseDailyStatsFields(map)
            ?: return PointsFetch(
                false,
                msg = "日统计字段缺失或非法（需 dailyEarnIntegral、dailyUnearnedIntegral）",
                code = r.code
            )
        return PointsFetch(
            true,
            DailyStatsData(
                dailyEarned = parsed.dailyEarned,
                dailyUnearned = parsed.dailyUnearned
            ),
            code = r.code
        )
    }

    override suspend fun isCaptchaRequired(token: String): PointsFetch<Boolean> {
        val r = client.isCaptcha(tokenOverride = token)
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val flag = (r.data as? Boolean) ?: r.dataObj?.let {
            if (it.has("isCaptcha")) it.optBoolean("isCaptcha") else null
        } ?: return PointsFetch(false, msg = "验证码开关返回格式异常", code = r.code)
        return PointsFetch(true, flag, code = r.code)
    }

    /** 诊断日志只在 debug 构建输出；任何日志异常不得影响解析与返回值。 */
    private fun logLimitRuleDiag(r: ApiResult) {
        if (!BuildConfig.DEBUG) return
        runCatching {
            val o = r.dataObj
            val flagHas = o?.has("isUserIntegral") == true
            val flagNull = flagHas && o!!.isNull("isUserIntegral")
            val flagRaw = o?.takeIf { it.has("isUserIntegral") && !it.isNull("isUserIntegral") }?.opt("isUserIntegral")
            val resolved = PointsLogic.resolveIsUserIntegral(
                fieldMissingOrNull = !flagHas || flagNull,
                presentValue = o?.optBoolean("isUserIntegral", false) ?: false
            )
            val line = PointsLogic.limitRuleDiagLine(
                PointsLogic.LimitRuleDiag(
                    versionName = QiekjClient.VERSION_NAME,
                    code = r.code,
                    msg = r.msg,
                    dataIsObject = o != null,
                    dataKeys = o?.let { obj -> buildList { obj.keys().forEach { add(it) } } } ?: emptyList(),
                    flagHas = flagHas,
                    flagNull = flagNull,
                    flagRawType = when {
                        o == null -> "no-data"
                        !flagHas -> "absent"
                        flagNull -> "null"
                        else -> flagRaw?.javaClass?.simpleName ?: "unknown"
                    },
                    flagRawValue = when {
                        o == null || !flagHas -> ""
                        flagNull -> "null"
                        else -> flagRaw.toString()
                    },
                    integralTotalRaw = o?.takeIf { it.has("integralTotal") && !it.isNull("integralTotal") }
                        ?.opt("integralTotal")?.toString() ?: "",
                    minUsageCountRaw = o?.takeIf { it.has("minUsageCount") && !it.isNull("minUsageCount") }
                        ?.opt("minUsageCount")?.toString() ?: "",
                    resolvedIsUserIntegral = resolved
                )
            )
            Log.d(PointsLogic.DEDUCT_DIAG_TAG, line)
        }
    }

    private fun logRiskDiag(r: ApiResult) {
        if (!BuildConfig.DEBUG) return
        runCatching {
            val parsed = r.data as? Boolean
            val line = PointsLogic.riskDiagLine(
                PointsLogic.RiskDiag(
                    code = r.code,
                    msg = r.msg,
                    dataRawType = r.data?.javaClass?.simpleName ?: "null",
                    dataRawValue = if (r.data is Boolean) r.data.toString() else "",
                    parsedOk = r.isCodeOk && parsed != null,
                    parsedValue = parsed
                )
            )
            Log.d(PointsLogic.DEDUCT_DIAG_TAG, line)
        }
    }

    override suspend fun limitRule(token: String): PointsFetch<LimitRuleData> {
        val r = client.limitRule(tokenOverride = token)
        logLimitRuleDiag(r)
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val o = r.dataObj ?: return PointsFetch(false, msg = "抵扣规则数据为空", code = r.code)
        val flagHas = o.has("isUserIntegral")
        val flagNull = flagHas && o.isNull("isUserIntegral")
        return PointsFetch(
            true,
            LimitRuleData(
                integralTotal = o.optInt("integralTotal", 0),
                isUserIntegral = PointsLogic.resolveIsUserIntegral(
                    fieldMissingOrNull = !flagHas || flagNull,
                    presentValue = o.optBoolean("isUserIntegral", false)
                ),
                minUsageCount = o.optInt("minUsageCount", 0)
            ),
            code = r.code
        )
    }

    override suspend fun checkUserIsRisk(token: String): PointsFetch<Boolean> {
        val r = client.checkUserIsRisk(tokenOverride = token)
        logRiskDiag(r)
        if (!r.isCodeOk) return PointsFetch(false, msg = errorMsg(r), code = r.code)
        val flag = (r.data as? Boolean) ?: return PointsFetch(false, msg = "风控接口返回格式异常", code = r.code)
        return PointsFetch(true, flag, code = r.code)
    }

    private fun optString(o: JSONObject?, key: String): String {
        if (o == null || !o.has(key) || o.isNull(key)) return ""
        val v = o.optString(key, "")
        return if (v == "null") "" else v.trim()
    }
}

/**
 * 积分进程内仓库：快照缓存 + 监听通知 + 手动/自动签到共享互斥防重入。
 * 所有异步刷新在调用方 scope 执行，响应写回前校验 token 未切换。
 */
class PointsRepository(
    private val sourceProvider: () -> PointsDataSource,
    private val tokenProvider: () -> String
) {
    companion object {
        @Volatile
        private var instance: PointsRepository? = null

        fun getInstance(context: Context, tokenProvider: () -> String): PointsRepository {
            instance?.let { return it }
            val app = context.applicationContext
            val safeTokenProvider: () -> String = if (context is android.app.Activity) {
                { TokenReadCache.load(app, TokenStore(app)) }
            } else {
                tokenProvider
            }
            return synchronized(this) {
                instance ?: PointsRepository(
                    sourceProvider = { PointsDataSource.debugOverride() ?: QiekjPointsDataSource(safeTokenProvider) },
                    tokenProvider = safeTokenProvider
                ).apply {
                    autoSignInSettingProvider = { autoSignInEnabled(app) }
                    autoSignPrefs = app.getSharedPreferences(DeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
                }.also { instance = it }
            }
        }

        fun autoSignInEnabled(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(DeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(AUTO_SIGN_IN_KEY, false)

        fun setAutoSignInEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(DeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(AUTO_SIGN_IN_KEY, enabled)
                .apply()
        }

        const val AUTO_SIGN_IN_KEY = "points_auto_signin_enabled"
        const val AUTO_SIGN_FAIL_DATE_KEY = "points_auto_signin_fail_date"
    }

    private val source: PointsDataSource get() = sourceProvider()
    val signInMutex = Mutex()
    var autoSignPrefs: android.content.SharedPreferences? = null

    @Volatile
    var snapshot: PointsSnapshot = PointsSnapshot(loggedIn = tokenProvider().isNotBlank())
        private set

    @Volatile
    private var autoSignInAttemptedThisColdStart: Boolean = false

    @Volatile
    var lastAutoSignInAttemptLog: String = ""
        private set

    private val listeners = mutableListOf<(PointsSnapshot) -> Unit>()
    private val refreshSeq = java.util.concurrent.atomic.AtomicInteger(0)
    private val statsSeq = java.util.concurrent.atomic.AtomicInteger(0)

    fun addListener(listener: (PointsSnapshot) -> Unit) {
        synchronized(listeners) { if (!listeners.contains(listener)) listeners.add(listener) }
    }

    fun removeListener(listener: (PointsSnapshot) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    private fun emit() {
        val snap = snapshot
        val copy = synchronized(listeners) { listeners.toList() }
        copy.forEach { it(snap) }
    }

    private fun update(next: PointsSnapshot) {
        snapshot = next
        emit()
    }

    fun invalidateForLogout() {
        refreshSeq.incrementAndGet()
        statsSeq.incrementAndGet()
        activityIdOwnerToken = ""
        update(PointsSnapshot(loggedIn = false))
    }

    // 主线程受限约定：所有调用方（refresh / ensureActivityId / invalidateForLogout）与 token 写入均在主线程串行执行，
    // 检查 activityIdOwnerToken 与写入 snapshot 之间无挂起点（suspend 调用均在写入之后），因此配对检查-写入等价原子，无需加锁。
    @Volatile
    private var activityIdOwnerToken: String = ""

    fun resetAutoSignInAttemptForDebug() {
        if (BuildConfig.DEBUG) autoSignInAttemptedThisColdStart = false
        autoSignPrefs?.edit()?.remove(AUTO_SIGN_FAIL_DATE_KEY)?.apply()
    }

    /** 并发拉余额 + 今日签到（+ 可选日统计/活动信息）；失败独立 fail-safe 到对应字段。 */
    suspend fun refresh(includeDailyStats: Boolean = false): PointsSnapshot = coroutineScope {
        val token = tokenProvider().trim()
        if (token.isEmpty()) {
            invalidateForLogout()
            return@coroutineScope snapshot
        }
        val mySeq = refreshSeq.incrementAndGet()
        val myStatsSeq = if (includeDailyStats) statsSeq.incrementAndGet() else -1
        // A2：activityId/signDays 缓存绑定 token；换号后立即清掉旧账号缓存，同账号刷新不清避免闪烁
        val ownerMismatch = activityIdOwnerToken != token
        if (ownerMismatch) activityIdOwnerToken = ""
        update(
            snapshot.copy(
                loggedIn = true,
                loading = true,
                dailyStatsLoading = if (includeDailyStats) true else snapshot.dailyStatsLoading,
                actionError = "",
                activityId = if (ownerMismatch) "" else snapshot.activityId,
                signDays = if (ownerMismatch) null else snapshot.signDays
            )
        )
        val balDeferred = async { runCatching { source.userBalance(token) }.getOrNull() }
        val todayDeferred = async { runCatching { source.todaySignIn(token) }.getOrNull() }
        val statsDeferred = if (includeDailyStats) {
            async { runCatching { source.dailStatistics(token) }.getOrNull() }
        } else null
        val activityDeferred = if (includeDailyStats) {
            async { runCatching { source.signInActivity(token) }.getOrNull() }
        } else null

        val bal = balDeferred.await()
        val today = todayDeferred.await()
        val stats = statsDeferred?.await()
        val activityInfo = activityDeferred?.await()
        if (tokenProvider().trim() != token) {
            // A1：token 为空才是真登出（双 seq 全作废）；非空说明已切新账号，仅丢弃本旧 token 结果，不误杀新账号在途刷新
            if (tokenProvider().trim().isEmpty()) {
                invalidateForLogout()
            }
            return@coroutineScope snapshot
        }
        // 基础投影（余额/今日签到）与 stats 投影各自按 seq 合并到最新 snapshot，互不覆盖对方字段
        if (mySeq == refreshSeq.get()) {
            val current = snapshot
            val baseMerged = current.copy(
                loggedIn = true,
                loading = false,
                balanceLoaded = bal?.ok == true,
                balanceFailed = bal?.ok != true,
                pointsText = if (bal?.ok == true) bal.value?.integralText ?: "—" else "—",
                integralAmount = if (bal?.ok == true) bal.value?.integralAmount else null,
                cumulateIntegralText = if (bal?.ok == true) bal.value?.cumulateIntegralText else null,
                signedToday = if (today?.ok == true) today.value else null,
                balanceError = if (bal?.ok != true) bal?.msg.orEmpty().ifBlank { "网络异常，积分余额加载失败" } else "",
                signStatusError = if (today?.ok != true) today?.msg.orEmpty().ifBlank { "签到状态查询失败，请稍后重试" } else ""
            )
            update(
                if (includeDailyStats && activityInfo?.ok == true && activityInfo.value != null) {
                    activityIdOwnerToken = token
                    baseMerged.copy(
                        activityId = activityInfo.value.activityId,
                        signDays = activityInfo.value.signInDays ?: baseMerged.signDays
                    )
                } else baseMerged
            )
        }
        if (includeDailyStats && myStatsSeq == statsSeq.get()) {
            val latest = snapshot
            update(
                latest.copy(
                    dailyStatsLoading = false,
                    dailyStatsFailed = stats?.ok != true,
                    dailyEarned = if (stats?.ok == true) stats.value?.dailyEarned else null,
                    dailyUnearned = if (stats?.ok == true) stats.value?.dailyUnearned else null
                )
            )
        }
        snapshot
    }

    suspend fun ensureActivityId(): PointsFetch<SignInActivityInfo> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return PointsFetch(false, msg = "请先登录后再签到")
        val cached = snapshot.activityId
        if (cached.isNotBlank() && activityIdOwnerToken == token) {
            return PointsFetch(true, SignInActivityInfo(cached, snapshot.signDays))
        }
        val res = runCatching { source.signInActivity(token) }.getOrElse { e ->
            if (e is CancellationException) throw e
            null
        }
        if (tokenProvider().trim() != token) {
            return PointsFetch(false, msg = "登录状态已变化", requestDispatched = false)
        }
        if (res != null && res.ok && res.value != null) {
            activityIdOwnerToken = token
            update(snapshot.copy(activityId = res.value.activityId, signDays = res.value.signInDays ?: snapshot.signDays))
            return res
        }
        return res ?: PointsFetch(false, msg = "签到活动加载失败，请稍后重试")
    }

    suspend fun isCaptchaRequired(): PointsFetch<Boolean> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return PointsFetch(false, msg = "请先登录后再签到")
        return runCatching { source.isCaptchaRequired(token) }.getOrNull()
            ?: PointsFetch(false, msg = "安全验证检查请求失败")
    }

    suspend fun loadLimitRule(): PointsFetch<LimitRuleData> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return PointsFetch(false, msg = "未登录")
        return runCatching { source.limitRule(token) }.getOrNull() ?: PointsFetch(false, msg = "抵扣规则请求异常")
    }

    suspend fun loadUserBalanceOnce(): PointsFetch<UserBalanceData> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return PointsFetch(false, msg = "未登录")
        return runCatching { source.userBalance(token) }.getOrNull() ?: PointsFetch(false, msg = "余额请求异常")
    }

    suspend fun checkRiskNow(): PointsFetch<Boolean> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return PointsFetch(false, msg = "未登录")
        return runCatching { source.checkUserIsRisk(token) }.getOrNull() ?: PointsFetch(false, msg = "风控检查请求异常")
    }

    /** 实际 doUserSignIn 动作（手动与自动共用互斥锁）。返回 true 表示服务端确认签到成功。 */
    suspend fun performSignInActivity(activity: SignInActivityInfo): PointsFetch<SignInOutcome> {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return PointsFetch(false, msg = "请先登录后再签到", requestDispatched = false)
        if (activity.activityId.isBlank()) {
            return PointsFetch(false, msg = "缺少签到活动 ID", requestDispatched = false)
        }
        if (!signInMutex.tryLock()) {
            return PointsFetch(
                false,
                msg = "签到请求正在处理中，请勿重复提交",
                code = null,
                requestDispatched = false
            )
        }
        try {
            val res = runCatching { source.doSignIn(token, activity.activityId) }.getOrElse { e ->
                if (e is CancellationException) throw e
                null
            }
            if (tokenProvider().trim() != token) {
                return PointsFetch(false, msg = "登录状态已变化", requestDispatched = false)
            }
            return res ?: PointsFetch(false, msg = "签到请求网络异常，请稍后重试", requestDispatched = true)
        } finally {
            signInMutex.unlock()
        }
    }

    fun clearActionError() {
        if (snapshot.actionError.isNotBlank() || snapshot.autoSignVerifyRequired) {
            update(snapshot.copy(actionError = "", autoSignVerifyRequired = false))
        }
    }

    fun markActionError(msg: String, verifyRequired: Boolean = false) {
        update(snapshot.copy(actionError = msg, autoSignVerifyRequired = verifyRequired))
    }

    fun applySignInSuccessLocal(totalDays: String) {
        autoSignPrefs?.edit()?.remove(AUTO_SIGN_FAIL_DATE_KEY)?.apply()
        update(
            snapshot.copy(
                signedToday = true,
                signDays = totalDays.toIntOrNull() ?: snapshot.signDays,
                actionError = "",
                autoSignVerifyRequired = false
            )
        )
    }

    /**
     * 冷启动自动签到（Lite 增强）：开关开 + Token + 非锁定阶段才尝试；每次冷启动最多一次。
     * 严格不预查 isCaptcha，成功静默刷新快照，需验证错误仅写标记供 tile 副文案提示。
     */
    suspend fun tryAutoSignIn(stageLocked: Boolean, attemptTag: String): Boolean {
        val enabled = autoSignInSettingProvider()
        if (!PointsLogic.shouldStartAutoSignIn(
                settingEnabled = enabled,
                hasToken = tokenProvider().isNotBlank(),
                alreadyAttemptedThisColdStart = autoSignInAttemptedThisColdStart,
                inFlight = signInMutex.isLocked,
                stageLocked = stageLocked
            )
        ) {
            lastAutoSignInAttemptLog = "AUTO_SIGNIN_SKIP_GATE enabled=$enabled hasToken=${tokenProvider().isNotBlank()} " +
                "attempted=$autoSignInAttemptedThisColdStart inFlight=${signInMutex.isLocked} stageLocked=$stageLocked"
            return false
        }
        val prefs = autoSignPrefs
        val todayDate = java.time.LocalDate.now().toString()
        val lastFailDate = prefs?.getString(AUTO_SIGN_FAIL_DATE_KEY, null)
        if (PointsLogic.shouldSuppressAutoSignRetry(lastFailDate, todayDate)) {
            lastAutoSignInAttemptLog = "AUTO_SIGNIN_SKIP_SUPPRESSED_DAY lastFail=$lastFailDate today=$todayDate"
            return false
        }
        autoSignInAttemptedThisColdStart = true
        val todayRes = runCatching { source.todaySignIn(tokenProvider().trim()) }.getOrNull()
        if (!PointsLogic.shouldExecuteAutoSignInAfterTodayCheck(todayRes?.ok == true, todayRes?.value)) {
            lastAutoSignInAttemptLog = "AUTO_SIGNIN_SKIP todayCheckOk=${todayRes?.ok == true} signed=${todayRes?.value} tag=$attemptTag"
            return false
        }
        val activityRes = ensureActivityId()
        if (!activityRes.ok || activityRes.value == null) {
            lastAutoSignInAttemptLog = "AUTO_SIGNIN_FAIL activity msg=${activityRes.msg}"
            return false
        }
        val signRes = performSignInActivity(activityRes.value)
        return if (signRes.ok) {
            applySignInSuccessLocal(signRes.value?.totalDays.orEmpty())
            refresh(includeDailyStats = false)
            lastAutoSignInAttemptLog = "AUTO_SIGNIN_OK totalIntegral=${signRes.value?.totalIntegral.orEmpty()}"
            true
        } else {
            if (PointsLogic.shouldRecordAutoSignFailDate(signRes.requestDispatched, signRes.msg)) {
                prefs?.edit()?.putString(AUTO_SIGN_FAIL_DATE_KEY, todayDate)?.apply()
            }
            val needVerify = PointsLogic.isVerificationRequiredError(signRes.code, signRes.msg)
            lastAutoSignInAttemptLog = "AUTO_SIGNIN_FAIL code=${signRes.code} needVerify=$needVerify msg=${signRes.msg}"
            if (needVerify) {
                markActionError("", verifyRequired = true)
            }
            false
        }
    }

    @Volatile
    var autoSignInSettingProvider: () -> Boolean = { false }
}
