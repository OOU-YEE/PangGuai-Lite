package com.lite.shower

import com.lite.shower.data.DailyStatsData
import com.lite.shower.data.PointsDataSource
import com.lite.shower.data.PointsFetch
import com.lite.shower.data.PointsRepository
import com.lite.shower.data.QiekjPointsDataSource
import com.lite.shower.data.SignInActivityInfo
import com.lite.shower.data.SignInOutcome
import com.lite.shower.data.UserBalanceData
import com.lite.shower.ui.screens.PointsLogic
import com.lite.shower.ui.screens.PointsSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicInteger

class PointsR3LogicTest {
    @Test
    fun centerRetryVisibleForStatsOnlyFailureAndHiddenWhenLoadingOrLoggedOut() {
        val statsFail = PointsSnapshot(
            loggedIn = true,
            loading = false,
            balanceLoaded = true,
            balanceFailed = false,
            pointsText = "12",
            signedToday = true,
            dailyStatsFailed = true
        )
        assertTrue(PointsLogic.shouldShowCenterRetry(statsFail))
        assertFalse(PointsLogic.shouldShowCenterRetry(statsFail.copy(loading = true)))
        assertFalse(PointsLogic.shouldShowCenterRetry(statsFail.copy(loggedIn = false)))
        assertFalse(PointsLogic.shouldShowCenterRetry(statsFail.copy(dailyStatsFailed = false)))
        assertFalse(PointsLogic.shouldShowCenterRetry(statsFail.copy(loading = false, dailyStatsLoading = true)))
        assertTrue(PointsLogic.shouldShowCenterRetry(statsFail.copy(dailyStatsFailed = false, balanceFailed = true)))
        assertTrue(PointsLogic.shouldShowCenterRetry(statsFail.copy(dailyStatsFailed = false, signedToday = null)))
    }

    @Test
    fun centerDailyRowsDistinguishInFlightFailureAndSuccessWithoutFakeZero() {
        val base = PointsSnapshot(loggedIn = true, balanceLoaded = true, cumulateIntegralText = "1250")
        val inFlight = PointsLogic.centerDailyRows(base.copy(loading = true))
        assertEquals(2, inFlight.size)
        assertEquals("加载中…", inFlight[0].subtitle)
        assertEquals("—", inFlight[0].value)
        assertEquals("累计积分", inFlight[1].title)
        assertEquals("1250", inFlight[1].value)
        assertEquals("points_cumulate_row", inFlight[1].tag)
        val baseDoneStatsSlow = base.copy(loading = false, dailyStatsLoading = true, dailyStatsFailed = false)
        assertEquals("加载中…", PointsLogic.centerDailyRows(baseDoneStatsSlow)[0].subtitle)
        assertFalse(PointsLogic.shouldShowCenterRetry(baseDoneStatsSlow))

        val failed = PointsLogic.centerDailyRows(base.copy(loading = false, dailyStatsFailed = true))
        assertEquals(2, failed.size)
        assertEquals("日统计加载失败", failed[0].subtitle)
        assertEquals("—", failed[0].value)
        assertEquals("累计积分", failed[1].title)
        assertEquals("1250", failed[1].value)
        assertEquals("points_cumulate_row", failed[1].tag)

        val ok = PointsLogic.centerDailyRows(base.copy(loading = false, dailyEarned = 12, dailyUnearned = 36))
        assertEquals(2, ok.size)
        assertEquals("日统计累计入账", ok[0].subtitle)
        assertEquals("+12", ok[0].value)
        assertEquals("points_daily_earned_row", ok[0].tag)
        assertEquals("累计积分", ok[1].title)
        assertEquals("1250", ok[1].value)
        assertEquals("points_cumulate_row", ok[1].tag)
        assertTrue(ok.none { it.title == "今日待获积分" })
    }

    @Test
    fun centerDailyRowsNeverEmitsUnearnedRowInAllStates() {
        val noCumulate = PointsSnapshot(loggedIn = true, balanceLoaded = false)
        val loadingRow = PointsLogic.centerDailyRows(noCumulate.copy(loading = true))
        assertEquals(1, loadingRow.size)
        assertEquals("points_daily_earned_loading_row", loadingRow[0].tag)
        val failedRow = PointsLogic.centerDailyRows(noCumulate.copy(dailyStatsFailed = true))
        assertEquals(1, failedRow.size)
        assertEquals("points_daily_earned_fallback_row", failedRow[0].tag)
        val okRow = PointsLogic.centerDailyRows(noCumulate.copy(dailyEarned = 12, dailyUnearned = 36))
        assertEquals(1, okRow.size)
        assertEquals("points_daily_earned_row", okRow[0].tag)

        val withCumulate = PointsSnapshot(loggedIn = true, balanceLoaded = true, cumulateIntegralText = "1250")
        val states = listOf(
            withCumulate.copy(loading = true),
            withCumulate.copy(dailyStatsFailed = true),
            withCumulate.copy(dailyEarned = 12, dailyUnearned = 36)
        )
        states.forEach { snap ->
            val rows = PointsLogic.centerDailyRows(snap)
            assertEquals(2, rows.size)
            assertEquals("points_cumulate_row", rows[1].tag)
        }
        (listOf(loadingRow, failedRow, okRow) + states.map { PointsLogic.centerDailyRows(it) }).forEach { rows ->
            assertTrue(rows.none { it.title == "今日待获积分" })
            assertTrue(rows.none { it.tag.startsWith("points_daily_unearned") })
        }
    }

    @Test
    fun centerDailyNoteIsBaseSentenceWithoutEstimate() {
        assertEquals(
            "注：明细为今日积分日统计口径（非逐笔流水），余额与签到以服务端为准。",
            PointsLogic.CENTER_DAILY_NOTE
        )
        assertFalse(PointsLogic.CENTER_DAILY_NOTE.contains("待获"))
        assertFalse(PointsLogic.CENTER_DAILY_NOTE.contains("400"))
        assertFalse(PointsLogic.CENTER_DAILY_NOTE.contains("估算"))
    }

    @Test
    fun repositoryTracksDailyStatsLoadingIndependentlyFromBaseLoading() = runTest {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val baseSource = object : com.lite.shower.data.PointsDataSource by com.lite.shower.data.QiekjPointsDataSource({ "TOK_UNIT" }) {
            override suspend fun userBalance(token: String) =
                com.lite.shower.data.PointsFetch(true, com.lite.shower.data.UserBalanceData("16", "0.04", "12"))
            override suspend fun todaySignIn(token: String) = com.lite.shower.data.PointsFetch(true, true)
            override suspend fun signInActivity(token: String) =
                com.lite.shower.data.PointsFetch(true, com.lite.shower.data.SignInActivityInfo("ACT1", 2))
            override suspend fun dailStatistics(token: String): com.lite.shower.data.PointsFetch<com.lite.shower.data.DailyStatsData> {
                gate.await()
                return com.lite.shower.data.PointsFetch(true, com.lite.shower.data.DailyStatsData(4, 20))
            }
        }
        val repo = com.lite.shower.data.PointsRepository(sourceProvider = { baseSource }, tokenProvider = { "TOK_UNIT" })
        val job = async { repo.refresh(includeDailyStats = true) }
        kotlinx.coroutines.yield()
        kotlinx.coroutines.delay(50)
        assertTrue(repo.snapshot.dailyStatsLoading)
        gate.complete(Unit)
        job.await()
        assertFalse(repo.snapshot.dailyStatsLoading)
        assertFalse(repo.snapshot.dailyStatsFailed)
        assertEquals(4, repo.snapshot.dailyEarned)
    }

    @Test
    fun emptyTokenRefreshEarlyReturnClearsDailyStatsLoading() = runTest {
        val gate = CompletableDeferred<Unit>()
        var currentToken = "TOK_UNIT"
        val source = object : PointsDataSource {
            override suspend fun userBalance(token: String) =
                PointsFetch(true, UserBalanceData("16", "0.04", "12"))
            override suspend fun todaySignIn(token: String) = PointsFetch(true, true)
            override suspend fun signInActivity(token: String) =
                PointsFetch(true, SignInActivityInfo("ACT1", 2))
            override suspend fun doSignIn(token: String, activityId: String) =
                PointsFetch(true, SignInOutcome("12", "4"))
            override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
                gate.await()
                return PointsFetch(true, DailyStatsData(4, 20))
            }
            override suspend fun isCaptchaRequired(token: String) = PointsFetch(true, false)
            override suspend fun limitRule(token: String) = error("unused")
            override suspend fun checkUserIsRisk(token: String) = PointsFetch(true, false)
        }
        val repo = PointsRepository(sourceProvider = { source }, tokenProvider = { currentToken })
        val inFlight = async { repo.refresh(includeDailyStats = true) }
        var waited = 0
        while (!repo.snapshot.dailyStatsLoading && waited < 100) {
            delay(10)
            waited += 10
        }
        assertTrue(repo.snapshot.dailyStatsLoading)

        currentToken = ""
        val early = repo.refresh(includeDailyStats = true)
        assertFalse(early.loggedIn)
        assertFalse(early.dailyStatsLoading)
        assertFalse(repo.snapshot.dailyStatsLoading)

        gate.complete(Unit)
        inFlight.await()
        assertFalse(repo.snapshot.dailyStatsLoading)
    }

    @Test
    fun nonNumericNewDailyFieldDoesNotFallbackToValidLegacy() {
        val parsed = PointsLogic.parseDailyStatsFields(
            mapOf("dailyEarnIntegral" to "abc", "dailyEarnedIntegral" to 9, "dailyUnearnedIntegral" to 20)
        )
        assertNull(parsed)
    }

    @Test
    fun qiekjDataSourceBlankActivityIdDoesNotDispatchRequest() = runTest {
        val ds = QiekjPointsDataSource({ "TOK_UNIT" })
        val client = ds.sharedClientForTest()
        val interceptorField: Field = client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }
        val originalInterceptors = interceptorField.get(client.httpClient)
        val calls = AtomicInteger(0)
        val stubInterceptor = Interceptor { chain ->
            calls.incrementAndGet()
            val req = chain.request()
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{\"code\":0,\"msg\":\"ok\",\"data\":{\"signInResult\":true}}".toResponseBody("application/json".toMediaType()))
                .build()
        }
        try {
            interceptorField.set(client.httpClient, listOf(stubInterceptor))
            val blankRes = ds.doSignIn("TOK_UNIT", "   ")
            assertFalse(blankRes.ok)
            assertFalse(blankRes.requestDispatched)
            assertEquals(0, calls.get())

            ds.doSignIn("TOK_UNIT", "ACT_VALID")
            assertEquals(1, calls.get())
        } finally {
            interceptorField.set(client.httpClient, originalInterceptors)
        }
    }
}
