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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class PointsR2LogicTest {

    @Test
    fun a1AccountSwitchKeepsNewTokenInFlightRefreshAliveAndCommitsNewData() = runTest {
        val aStarted = CompletableDeferred<Unit>()
        val aGate = CompletableDeferred<Unit>()
        var currentToken = "TOK_A"

        val source = object : PointsDataSource {
            override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> {
                if (token == "TOK_A") {
                    aStarted.complete(Unit)
                    aGate.await()
                    return PointsFetch(true, UserBalanceData("111", "0.11", "900"))
                }
                return PointsFetch(true, UserBalanceData("222", "0.22", "1500"))
            }

            override suspend fun todaySignIn(token: String): PointsFetch<Boolean> {
                if (token == "TOK_A") aGate.await()
                return PointsFetch(true, token == "TOK_B")
            }

            override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> {
                if (token == "TOK_A") aGate.await()
                return PointsFetch(true, SignInActivityInfo("ACT_$token", if (token == "TOK_B") 8 else 3))
            }

            override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> =
                PointsFetch(true, SignInOutcome("12", "4"))

            override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
                if (token == "TOK_A") aGate.await()
                return PointsFetch(true, DailyStatsData(if (token == "TOK_B") 12 else 0, 36))
            }

            override suspend fun isCaptchaRequired(token: String) = PointsFetch(true, false)
            override suspend fun limitRule(token: String) = error("unused")
            override suspend fun checkUserIsRisk(token: String) = PointsFetch(true, false)
        }

        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { currentToken })
        val oldAJob = async { repo.refresh(includeDailyStats = true) }
        aStarted.await()
        // 模拟 AccountScreen.importToken 直接覆盖 token（无空 token 过渡）后 B 的新 refresh 发起
        currentToken = "TOK_B"
        val bJob = async { repo.refresh(includeDailyStats = true) }
        // 让 B 的 refresh 先完成
        bJob.await()
        // 随后 A 的慢请求才返回，走 token 变化分支——不得误杀 B 的结果或把 loggedIn 置 false
        aGate.complete(Unit)
        oldAJob.await()

        val snap = repo.snapshot
        assertTrue(snap.loggedIn)
        assertFalse(snap.balanceFailed)
        assertEquals("222", snap.pointsText)
        assertEquals("0.22", snap.integralAmount)
        assertEquals(true, snap.signedToday)
        assertEquals(12, snap.dailyEarned)
        assertEquals(36, snap.dailyUnearned)
        assertEquals("ACT_TOK_B", snap.activityId)
        assertEquals(8, snap.signDays)
    }

    @Test
    fun a1TokenClearedToEmptyStillInvalidatesEverythingIncludingInFlightB() = runTest {
        val slowGate = CompletableDeferred<Unit>()
        var currentToken = "TOK_B"
        val source = object : PointsDataSource by fakeSource("B") {
            override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> {
                slowGate.await()
                return PointsFetch(true, UserBalanceData("222", "0.22", "1500"))
            }
        }
        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { currentToken })
        val job = async { repo.refresh(includeDailyStats = true) }
        delay(10L)
        currentToken = ""
        slowGate.complete(Unit)
        job.await()

        val snap = repo.snapshot
        assertFalse(snap.loggedIn)
        assertEquals("—", snap.pointsText)
        assertNull(snap.dailyEarned)
        assertEquals("", snap.activityId)
    }

    @Test
    fun a2EnsureActivityIdDropsStaleCacheAfterAccountSwitchAndReusesForSameToken() = runTest {
        var currentToken = "TOK_A"
        val activityCalls = mutableListOf<String>()
        val source = object : PointsDataSource by fakeSource("A") {
            override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> {
                activityCalls.add(token)
                val id = if (token == "TOK_A") "ACT_A" else "ACT_B"
                return PointsFetch(true, SignInActivityInfo(id, if (token == "TOK_A") 3 else 9))
            }
        }
        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { currentToken })

        val firstA = repo.ensureActivityId()
        assertEquals("ACT_A", firstA.value?.activityId)
        // 同 token 第二次调用走缓存，不重复请求
        val cachedA = repo.ensureActivityId()
        assertEquals("ACT_A", cachedA.value?.activityId)
        assertEquals(listOf("TOK_A"), activityCalls)

        // 直切 token B（无空 token 过渡、也未调 invalidate）
        currentToken = "TOK_B"
        val firstB = repo.ensureActivityId()
        assertEquals("ACT_B", firstB.value?.activityId)
        assertEquals(listOf("TOK_A", "TOK_B"), activityCalls)
        assertEquals("ACT_B", repo.snapshot.activityId)

        // 换号后 refresh(false) 也不会保留 ACT_A 的缓存
        currentToken = "TOK_A"
        repo.ensureActivityId()
        currentToken = "TOK_B"
        val seenDuringRefresh = mutableListOf<String>()
        repo.refresh(includeDailyStats = false)
        val bAgain = repo.ensureActivityId()
        seenDuringRefresh.add(bAgain.value?.activityId.orEmpty())
        assertEquals(listOf("ACT_B"), seenDuringRefresh)
        assertFalse(seenDuringRefresh.contains("ACT_A"))
    }

    @Test
    fun a2StaleCachedActivityIdCannotTriggerCrossAccountDoSignIn() = runTest {
        var currentToken = "TOK_A"
        val signedIds = mutableListOf<Pair<String, String>>()
        val source = object : PointsDataSource by fakeSource("A") {
            override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> =
                PointsFetch(true, SignInActivityInfo("ACT_$token", 1))

            override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> {
                signedIds.add(token to activityId)
                return PointsFetch(true, SignInOutcome("12", "2"))
            }
        }
        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { currentToken })
        repo.ensureActivityId()
        currentToken = "TOK_B"
        val actB = repo.ensureActivityId().value!!
        repo.performSignInActivity(actB)
        assertEquals(listOf("TOK_B" to "ACT_TOK_B"), signedIds)
    }

    @Test
    fun b1BlankActivityIdRejectedLocallyWithoutDispatchAndDoesNotWriteSuppressDate() = runTest {
        var doCalled = 0
        val source = object : PointsDataSource by fakeSource("A") {
            override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> {
                doCalled++
                return PointsFetch(false, msg = "服务端拒绝", code = 500)
            }
        }
        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { "TOK_A" })
        val blankRes = repo.performSignInActivity(SignInActivityInfo("   ", null))
        assertFalse(blankRes.ok)
        assertFalse(blankRes.requestDispatched)
        assertEquals(0, doCalled)
        assertFalse(PointsLogic.shouldRecordAutoSignFailDate(blankRes.requestDispatched, blankRes.msg))
    }

    @Test
    fun b2ExplicitNullFallsBackToLegacyButBothMissingStillFail() {
        val nullWithLegacy = PointsLogic.parseDailyStatsFields(
            mapOf("dailyEarnIntegral" to null, "dailyEarnedIntegral" to 9, "dailyUnearnedIntegral" to 20)
        )
        assertEquals(9, nullWithLegacy?.dailyEarned)
        assertEquals(20, nullWithLegacy?.dailyUnearned)

        // 双缺失仍失败（不静默兜 0）
        assertNull(PointsLogic.parseDailyStatsFields(mapOf("dailyUnearnedIntegral" to 36)))
        // 双 null 仍失败
        assertNull(
            PointsLogic.parseDailyStatsFields(
                mapOf("dailyEarnIntegral" to null, "dailyEarnedIntegral" to null, "dailyUnearnedIntegral" to 36)
            )
        )
        // 新字段非空优先于 legacy
        val preferNew = PointsLogic.parseDailyStatsFields(
            mapOf("dailyEarnIntegral" to 12, "dailyEarnedIntegral" to 9, "dailyUnearnedIntegral" to 36)
        )
        assertEquals(12, preferNew?.dailyEarned)
    }

    private fun fakeSource(idSuffix: String) = object : PointsDataSource {
        override suspend fun userBalance(token: String) = PointsFetch(true, UserBalanceData("120", "0.30", "1250"))
        override suspend fun todaySignIn(token: String) = PointsFetch(true, false)
        override suspend fun signInActivity(token: String) =
            PointsFetch(true, SignInActivityInfo("ACT_$token$idSuffix", 3))
        override suspend fun doSignIn(token: String, activityId: String) =
            PointsFetch(true, SignInOutcome("12", "4"))
        override suspend fun dailStatistics(token: String) = PointsFetch(true, DailyStatsData(12, 36))
        override suspend fun isCaptchaRequired(token: String) = PointsFetch(true, false)
        override suspend fun limitRule(token: String) = error("unused")
        override suspend fun checkUserIsRisk(token: String) = PointsFetch(true, false)
    }
}
