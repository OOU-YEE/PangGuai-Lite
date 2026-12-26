package com.lite.shower

import com.lite.shower.data.SessionClue
import com.lite.shower.session.ClockBasis
import com.lite.shower.session.LocationTracker
import com.lite.shower.session.LocationOutcome
import com.lite.shower.session.RawLocation
import com.lite.shower.session.SessionClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionClockTest {
    @Test
    fun wallClockJumpDoesNotAffectMonotonicAnchorDuration() {
        var elapsed = 1_000_000L
        var wall = 1_700_000_000_000L
        val clock = SessionClock({ elapsed }, { wall })
        clock.startNewSession(SessionClue("SN1", "SKU1", wall, 7L))

        elapsed += 222_000L
        wall -= 8_000_000L
        assertEquals(222_000L, clock.readDuration().elapsedMs)
        assertEquals("03:42", clock.readDuration().formatted)

        wall += 99_999_999L
        assertEquals(222_000L, clock.readDuration().elapsedMs)
    }

    @Test
    fun processRecoverySameBootRebuildsEstimatedAnchorAndLabelsEstimate() {
        var elapsed = 5_000_000L
        val wall = 1_700_000_300_000L
        val clock = SessionClock({ elapsed }, { wall })
        val clue = SessionClue("SN1", "SKU1", startWallMs = wall - 185_000L, bootCount = 10L, bootWallMs = wall - 5_000_000L)
        clock.restoreAfterServerVerified(clue, currentBootCount = 10L, currentBootWallMs = wall - 5_000_000L)

        assertEquals(ClockBasis.ESTIMATED_SAME_BOOT, clock.snapshot.basis)
        assertEquals(185_000L, clock.readDuration().elapsedMs)
        assertEquals("03:05", clock.readDuration().formatted)
        assertEquals("时长按本地记录估算，以服务端与现场为准", clock.readDuration().label)

        elapsed += 15_000L
        assertEquals(200_000L, clock.readDuration().elapsedMs)
    }

    @Test
    fun bootCountChangeOrMonotonicResetDiscardsOldAnchorAndCountsFromReverified() {
        var elapsed = 2_000L
        val wall = 1_700_000_000_000L
        val clock = SessionClock({ elapsed }, { wall })
        val clue = SessionClue("SN1", "SKU1", startWallMs = wall - 900_000L, bootCount = 11L, bootWallMs = wall - 3_600_000L)

        clock.restoreAfterServerVerified(clue, currentBootCount = 12L, currentBootWallMs = wall - 2_000L)
        assertEquals(ClockBasis.SINCE_REBOOT_VERIFIED, clock.snapshot.basis)
        assertEquals(0L, clock.readDuration().elapsedMs)
        assertEquals("自重新核实后开始计时", clock.readDuration().label)

        elapsed += 65_000L
        assertEquals(65_000L, clock.readDuration().elapsedMs)
    }

    @Test
    fun anomalousWallClockFutureOrOver24hReportsUnknownDurationWithoutFakeNumbers() {
        val elapsed = 30 * 3600_000L
        val wall = 1_700_000_000_000L
        val clock = SessionClock({ elapsed }, { wall })
        val futureClue = SessionClue("SN1", "SKU1", startWallMs = wall + 60_000L, bootCount = 1L)
        clock.restoreAfterServerVerified(futureClue, 1L, wall)
        assertEquals(ClockBasis.UNKNOWN_DURATION, clock.snapshot.basis)
        assertNull(clock.readDuration().elapsedMs)
        assertEquals("--:--", clock.readDuration().formatted)

        val tooOldClue = SessionClue("SN1", "SKU1", startWallMs = wall - 25L * 3600_000L, bootCount = 1L)
        clock.restoreAfterServerVerified(tooOldClue, 1L, wall)
        assertEquals(ClockBasis.UNKNOWN_DURATION, clock.snapshot.basis)
        assertNull(clock.readDuration().elapsedMs)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LocationTrackerTest {
    @Test
    fun freshAccurateCacheIsAcceptedWithoutSingleUpdate() = runTest {
        val elapsed = 10_000L
        val gw = FakeLocationGateway()
        gw.cached.add(RawLocation(31.2, 121.4, 50f, 5_000L))
        val tracker = LocationTracker(gw, elapsedRealtimeProvider = { elapsed })
        val outcome = tracker.getCurrentLocation()
        assertTrue(outcome is LocationOutcome.Success)
        assertEquals(0, gw.singleCalls)
    }

    @Test
    fun staleOrLowAccuracyCacheTriggersSingleUpdateWithTimeoutGuard() = runTest {
        val elapsed = 200_000L
        val gw = FakeLocationGateway()
        gw.cached.add(RawLocation(31.2, 121.4, 50f, elapsed - 61_000L))
        gw.cached.add(RawLocation(31.2, 121.4, 500f, elapsed))
        gw.singleResult = RawLocation(31.23040123, 121.47370123, 20f, elapsed)
        val tracker = LocationTracker(gw, elapsedRealtimeProvider = { elapsed })

        val outcome = tracker.getCurrentLocation()
        assertTrue(outcome is LocationOutcome.Success)
        val fix = (outcome as LocationOutcome.Success).fix
        assertEquals(31.23040, fix.lat, 0.00001)
        assertEquals("31.23040, 121.47370", fix.coordinateForDisplay)
        assertEquals(1, gw.singleCalls)
    }

    @Test
    fun permissionAndTimeoutPathsReturnExplicitNonSuccessStates() = runTest {
        val gw = FakeLocationGateway()
        gw.permissionGranted = false
        val tracker = LocationTracker(gw, elapsedRealtimeProvider = { 0L })
        assertEquals(LocationOutcome.PermissionDenied, tracker.getCurrentLocation())

        gw.permissionGranted = true
        gw.locationEnabled = false
        assertEquals(LocationOutcome.LocationDisabled, tracker.getCurrentLocation())

        gw.locationEnabled = true
        gw.singleDelayMs = 30_000L
        val shortTimeout = LocationTracker(gw, { 0L }, timeoutMs = 100L)
        assertTrue(shortTimeout.getCurrentLocation() is LocationOutcome.Timeout)
    }

    @Test
    fun r7FreshFixLowAccuracyOrOutOfBoundsCoordinateIsNotSuccess() = runTest {
        val elapsed = 50_000L
        val gw = FakeLocationGateway()
        val tracker = LocationTracker(gw, elapsedRealtimeProvider = { elapsed })

        gw.singleResult = RawLocation(31.23040123, 121.47370123, 2000f, elapsed)
        val lowAccuracy = tracker.getCurrentLocation()
        assertTrue(lowAccuracy is LocationOutcome.Failure)
        assertTrue((lowAccuracy as LocationOutcome.Failure).message.contains("精度"))

        gw.singleResult = RawLocation(1.0, 10.0, 15f, elapsed)
        val outOfBounds = tracker.getCurrentLocation()
        assertTrue(outOfBounds is LocationOutcome.Failure)

        gw.singleResult = RawLocation(31.23040123, 121.47370123, 15f, elapsed)
        val valid = tracker.getCurrentLocation()
        assertTrue(valid is LocationOutcome.Success)
        assertEquals(31.23040123, (valid as LocationOutcome.Success).fix.lat, 0.0)
    }
}
