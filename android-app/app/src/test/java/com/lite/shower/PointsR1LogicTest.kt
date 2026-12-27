package com.lite.shower

import android.content.SharedPreferences
import com.lite.shower.data.DailyStatsData
import com.lite.shower.data.PointsDataSource
import com.lite.shower.data.PointsFetch
import com.lite.shower.data.PointsRepository
import com.lite.shower.data.SignInActivityInfo
import com.lite.shower.data.SignInOutcome
import com.lite.shower.data.UserBalanceData
import com.lite.shower.ui.screens.PointsLogic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class PointsR1LogicTest {

    @Test
    fun dailyStatsParserUsesRealFieldAndRejectsMissingOrInvalidFields() {
        val ok = PointsLogic.parseDailyStatsFields(
            mapOf("dailyEarnIntegral" to 12, "dailyUnearnedIntegral" to 36)
        )
        assertNotNull(ok)
        assertEquals(12, ok!!.dailyEarned)
        assertEquals(36, ok.dailyUnearned)

        val legacyOk = PointsLogic.parseDailyStatsFields(
            mapOf("dailyEarnedIntegral" to 8, "dailyUnearnedIntegral" to 20)
        )
        assertEquals(8, legacyOk?.dailyEarned)

        assertNull(PointsLogic.parseDailyStatsFields(mapOf("dailyUnearnedIntegral" to 36)))
        assertNull(PointsLogic.parseDailyStatsFields(mapOf("dailyEarnIntegral" to 12)))
        assertNull(PointsLogic.parseDailyStatsFields(null))
        assertNull(
            PointsLogic.parseDailyStatsFields(
                mapOf("dailyEarnIntegral" to "abc", "dailyUnearnedIntegral" to 36)
            )
        )
        assertNull(
            PointsLogic.parseDailyStatsFields(
                mapOf("dailyEarnIntegral" to null, "dailyUnearnedIntegral" to 36)
            )
        )
        val strNums = PointsLogic.parseDailyStatsFields(
            mapOf("dailyEarnIntegral" to "12", "dailyUnearnedIntegral" to "36")
        )
        assertEquals(PointsLogic.parseDailyStatsFields(mapOf("dailyEarnIntegral" to 12, "dailyUnearnedIntegral" to 36)), strNums)
    }

    @Test
    fun serverApproxAmountRejectsNegativeAndNonNumeric() {
        assertNull(PointsLogic.serverApproxAmount("-5"))
        assertNull(PointsLogic.serverApproxAmount("-0.01"))
        assertNull(PointsLogic.serverApproxAmount("abc"))
        assertNull(PointsLogic.serverApproxAmount("  "))
        assertNull(PointsLogic.serverApproxAmount(null))
        assertEquals("约合金额 —", PointsLogic.balanceAmountLabel("-5"))
        assertEquals("0.30", PointsLogic.serverApproxAmount("0.30"))
        assertEquals("≈0.03元", PointsLogic.balanceAmountLabel("0.03"))
        assertEquals("0", PointsLogic.serverApproxAmount("0"))
    }

    @Test
    fun autoSignFailSuppressionOnlyForDispatchedServerFailure() {
        assertFalse(PointsLogic.shouldRecordAutoSignFailDate(false, "签到请求正在处理中，请勿重复提交"))
        assertFalse(PointsLogic.shouldRecordAutoSignFailDate(false, "登录状态已变化"))
        assertFalse(PointsLogic.shouldRecordAutoSignFailDate(true, "签到请求正在处理中，请勿重复提交"))
        assertTrue(PointsLogic.shouldRecordAutoSignFailDate(true, "今日名额已满"))
        assertTrue(PointsLogic.shouldRecordAutoSignFailDate(true, "请先完成滑块安全验证"))
    }

    @Test
    fun repositoryAutoSignLockContentionDoesNotPersistSuppressionDate() = runTest {
        val prefs = InMemoryPrefs()
        val activityGate = CompletableDeferred<Unit>()
        val activityEntered = CompletableDeferred<Unit>()
        val src = object : PointsDataSource by fakeSource() {
            override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> {
                activityEntered.complete(Unit)
                activityGate.await()
                return PointsFetch(true, SignInActivityInfo("ACT_1", 3))
            }
        }
        val repo = PointsRepository(sourceProvider = { src }, tokenProvider = { "TOK_A" })
        repo.autoSignPrefs = prefs.proxy
        repo.autoSignInSettingProvider = { true }

        val autoJob = async { repo.tryAutoSignIn(stageLocked = false, attemptTag = "b3_test") }
        activityEntered.await()
        // 手动签到在 autoSignIn 的 ensureActivityId 挂起窗口内抢先持锁
        repo.signInMutex.lock()
        activityGate.complete(Unit)
        delay(50L)
        val finishedWithoutWaitingForLock = autoJob.isCompleted
        repo.signInMutex.unlock()
        val autoOk = autoJob.await()

        assertTrue(finishedWithoutWaitingForLock)
        assertFalse(autoOk)
        assertFalse(repo.lastAutoSignInAttemptLog.contains("SKIP_GATE"))
        assertNull(prefs.map[PointsRepository.AUTO_SIGN_FAIL_DATE_KEY])

        // 对照：真实服务端拒绝（requestDispatched=true）写抑制键
        val failSrc = object : PointsDataSource by fakeSource() {
            override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> =
                PointsFetch(false, msg = "今日名额已满", code = 4101)
        }
        val repoFail = PointsRepository(sourceProvider = { failSrc }, tokenProvider = { "TOK_A" })
        repoFail.autoSignPrefs = prefs.proxy
        repoFail.autoSignInSettingProvider = { true }
        val failOk = repoFail.tryAutoSignIn(stageLocked = false, attemptTag = "b3_real_fail")
        assertFalse(failOk)
        assertEquals(prefs.map[PointsRepository.AUTO_SIGN_FAIL_DATE_KEY], java.time.LocalDate.now().toString())
    }

    @Test
    fun concurrentProjectionStatsSurvivesNonStatsRefreshAndLogoutDiscardsBoth() = runTest {
        val statsGate = CompletableDeferred<Unit>()
        val source = object : PointsDataSource {
            override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> {
                delay(20L)
                return PointsFetch(true, UserBalanceData("120", "0.30", "1250"))
            }

            override suspend fun todaySignIn(token: String): PointsFetch<Boolean> {
                delay(20L)
                return PointsFetch(true, false)
            }

            override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> {
                delay(20L)
                return PointsFetch(true, SignInActivityInfo("ACT_1", 3))
            }

            override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> =
                PointsFetch(true, SignInOutcome("12", "4"))

            override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
                statsGate.await()
                return PointsFetch(true, DailyStatsData(12, 36))
            }

            override suspend fun isCaptchaRequired(token: String): PointsFetch<Boolean> = PointsFetch(true, false)
            override suspend fun limitRule(token: String) = error("unused")
            override suspend fun checkUserIsRisk(token: String): PointsFetch<Boolean> = PointsFetch(true, false)
        }
        var currentToken = "TOK_A"
        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { currentToken })

        val full = async { repo.refresh(includeDailyStats = true) }
        delay(60L)
        val base = async { repo.refresh(includeDailyStats = false) }
        base.await()
        statsGate.complete(Unit)
        full.await()

        val merged = repo.snapshot
        assertEquals(12, merged.dailyEarned)
        assertEquals(36, merged.dailyUnearned)
        assertFalse(merged.dailyStatsFailed)
        assertEquals("120", merged.pointsText)
        assertEquals(false, merged.signedToday)

        // 登出/Token 切换仍全丢弃
        val sourceSlow = object : PointsDataSource by source {
            override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> {
                delay(200L)
                return PointsFetch(true, UserBalanceData("999", "9.99", "999"))
            }

            override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
                delay(200L)
                return PointsFetch(true, DailyStatsData(99, 99))
            }
        }
        val repoToken = PointsRepository(sourceProvider = { sourceSlow }, tokenProvider = { currentToken })
        val slowJob = async { repoToken.refresh(includeDailyStats = true) }
        delay(30L)
        currentToken = ""
        repoToken.invalidateForLogout()
        delay(250L)
        slowJob.await()
        assertFalse(repoToken.snapshot.loggedIn)
        assertEquals("—", repoToken.snapshot.pointsText)
        assertNull(repoToken.snapshot.dailyEarned)
    }

    private class InMemoryPrefs {
        val map = mutableMapOf<String, Any?>()
        val proxy: SharedPreferences = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getString" -> map[args?.get(0)] ?: args?.get(1)
                "edit" -> Proxy.newProxyInstance(
                    SharedPreferences.Editor::class.java.classLoader,
                    arrayOf(SharedPreferences.Editor::class.java)
                ) { proxySelf, em, ea ->
                    when (em.name) {
                        "putString" -> { map[ea?.get(0) as String] = ea[1]; proxySelf }
                        "remove" -> { map.remove(ea?.get(0)); proxySelf }
                        "apply" -> null
                        "commit" -> true
                        else -> proxySelf
                    }
                }
                else -> null
            }
        } as SharedPreferences
    }

    private fun fakeSource() = object : PointsDataSource {
        override suspend fun userBalance(token: String) = PointsFetch(true, UserBalanceData("120", "0.30", "1250"))
        override suspend fun todaySignIn(token: String) = PointsFetch(true, false)
        override suspend fun signInActivity(token: String) = PointsFetch(true, SignInActivityInfo("ACT_1", 3))
        override suspend fun doSignIn(token: String, activityId: String) =
            PointsFetch(true, SignInOutcome("12", "4"))
        override suspend fun dailStatistics(token: String) = PointsFetch(true, DailyStatsData(12, 36))
        override suspend fun isCaptchaRequired(token: String) = PointsFetch(true, false)
        override suspend fun limitRule(token: String) = error("unused")
        override suspend fun checkUserIsRisk(token: String) = PointsFetch(true, false)
    }
}
