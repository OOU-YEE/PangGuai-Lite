package com.lite.shower.session

import com.lite.shower.data.SessionClue

enum class ClockBasis {
    NONE,
    MONOTONIC,
    ESTIMATED_SAME_BOOT,
    UNKNOWN_DURATION,
    SINCE_REBOOT_VERIFIED
}

data class ClockSnapshot(
    val basis: ClockBasis = ClockBasis.NONE,
    val anchorElapsedMs: Long? = null,
    val startWallMs: Long = 0L,
    val bootCount: Long = -1L
) {
    val label: String
        get() = when (basis) {
            ClockBasis.MONOTONIC -> "本次启动本地计时"
            ClockBasis.ESTIMATED_SAME_BOOT -> "时长按本地记录估算，以服务端与现场为准"
            ClockBasis.UNKNOWN_DURATION -> "时长未知，以现场水流与账单为准"
            ClockBasis.SINCE_REBOOT_VERIFIED -> "自重新核实后开始计时"
            ClockBasis.NONE -> "尚未开始计时"
        }
}

data class DurationReading(
    val elapsedMs: Long?,
    val formatted: String,
    val label: String
)

class SessionClock(
    private val elapsedRealtimeProvider: () -> Long,
    private val wallClockProvider: () -> Long
) {
    companion object {
        const val MAX_REASONABLE_DURATION_MS = 24L * 60L * 60L * 1000L
        const val BOOT_WALL_TOLERANCE_MS = 5L * 60L * 1000L

        fun formatDuration(elapsedMs: Long?): String {
            if (elapsedMs == null) return "--:--"
            val totalSeconds = (elapsedMs.coerceAtLeast(0L)) / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }

    var snapshot: ClockSnapshot = ClockSnapshot()
        private set

    private var frozenElapsedMs: Long? = null

    val hasAnchor: Boolean get() = snapshot.anchorElapsedMs != null

    fun reset() {
        snapshot = ClockSnapshot()
        frozenElapsedMs = null
    }

    fun startNewSession(clue: SessionClue? = null): ClockSnapshot {
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallClockProvider()
        frozenElapsedMs = null
        snapshot = ClockSnapshot(
            basis = ClockBasis.MONOTONIC,
            anchorElapsedMs = nowElapsed,
            startWallMs = clue?.startWallMs ?: nowWall,
            bootCount = clue?.bootCount ?: -1L
        )
        return snapshot
    }

    fun restoreAfterServerVerified(
        clue: SessionClue,
        currentBootCount: Long,
        currentBootWallMs: Long
    ): ClockSnapshot {
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallClockProvider()
        frozenElapsedMs = null
        val bootCountChanged = clue.bootCount >= 0L && currentBootCount >= 0L && clue.bootCount != currentBootCount
        val bootWallJumped = clue.bootWallMs > 0L && currentBootWallMs > 0L &&
            kotlin.math.abs(currentBootWallMs - clue.bootWallMs) > BOOT_WALL_TOLERANCE_MS
        val elapsedSinceStartWall = nowWall - clue.startWallMs
        val monotonicWentBackwards = elapsedSinceStartWall >= 0L && nowElapsed < elapsedSinceStartWall - 60_000L

        if (bootCountChanged || bootWallJumped || monotonicWentBackwards) {
            snapshot = ClockSnapshot(
                basis = ClockBasis.SINCE_REBOOT_VERIFIED,
                anchorElapsedMs = nowElapsed,
                startWallMs = nowWall,
                bootCount = currentBootCount
            )
            return snapshot
        }

        if (elapsedSinceStartWall < 0L || elapsedSinceStartWall > MAX_REASONABLE_DURATION_MS) {
            snapshot = ClockSnapshot(
                basis = ClockBasis.UNKNOWN_DURATION,
                anchorElapsedMs = nowElapsed,
                startWallMs = clue.startWallMs,
                bootCount = currentBootCount
            )
            return snapshot
        }

        val newAnchor = nowElapsed - elapsedSinceStartWall
        snapshot = if (newAnchor >= 0L) {
            ClockSnapshot(
                basis = ClockBasis.ESTIMATED_SAME_BOOT,
                anchorElapsedMs = newAnchor,
                startWallMs = clue.startWallMs,
                bootCount = currentBootCount
            )
        } else {
            ClockSnapshot(
                basis = ClockBasis.UNKNOWN_DURATION,
                anchorElapsedMs = nowElapsed,
                startWallMs = clue.startWallMs,
                bootCount = currentBootCount
            )
        }
        return snapshot
    }

    fun freeze() {
        frozenElapsedMs = readDuration().elapsedMs
    }

    fun readDuration(): DurationReading {
        val anchor = snapshot.anchorElapsedMs
        val elapsed = if (frozenElapsedMs != null) {
            frozenElapsedMs
        } else if (anchor == null || snapshot.basis == ClockBasis.NONE || snapshot.basis == ClockBasis.UNKNOWN_DURATION) {
            null
        } else {
            (elapsedRealtimeProvider() - anchor).coerceAtLeast(0L)
        }
        return DurationReading(elapsed, formatDuration(elapsed), snapshot.label)
    }
}
