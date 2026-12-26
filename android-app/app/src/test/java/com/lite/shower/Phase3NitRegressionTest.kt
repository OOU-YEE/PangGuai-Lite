package com.lite.shower

import com.lite.shower.ui.components.ControlBarMode
import com.lite.shower.ui.components.ControlBarView
import com.lite.shower.ui.shell.SessionExitPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3NitRegressionTest {
    @Test
    fun n1IdleLeftPillOnlyClickableWhenVisibleAndAboveAlphaThreshold() {
        assertTrue(ControlBarView.isLeftPillClickable(ControlBarMode.IDLE, 96, 1f))
        assertTrue(ControlBarView.isLeftPillClickable(ControlBarMode.IDLE, 96, 0.6f))
        assertFalse(ControlBarView.isLeftPillClickable(ControlBarMode.IDLE, 96, 0.5f))
        assertFalse(ControlBarView.isLeftPillClickable(ControlBarMode.IDLE, 0, 1f))
        assertFalse(ControlBarView.isLeftPillClickable(ControlBarMode.RESULT, 0, 1f))
    }

    @Test
    fun n1TransitionAndRunningLeftPillNeverClickableEvenAtMidAnimationFrame() {
        listOf(ControlBarMode.TRANSITION, ControlBarMode.RUNNING).forEach { mode ->
            listOf(0f, 0.2f, 0.5f, 0.75f, 1f).forEach { alpha ->
                assertFalse(
                    "$mode alpha=$alpha must not be clickable",
                    ControlBarView.isLeftPillClickable(mode, leftW = 64, leftAlpha = alpha)
                )
            }
        }
    }

    @Test
    fun n3EndedRestartMirrorsStartHotWaterGuards() {
        assertEquals(
            SessionExitPolicy.RestartAction.OPEN_LOGIN,
            SessionExitPolicy.decideEndedRestart(hasToken = false, hasDevice = true, isStartLocked = false, sn = "869108060000001")
        )
        assertEquals(
            SessionExitPolicy.RestartAction.ADD_DEVICE,
            SessionExitPolicy.decideEndedRestart(hasToken = true, hasDevice = false, isStartLocked = false, sn = "869108060000001")
        )
        assertEquals(
            SessionExitPolicy.RestartAction.ADD_DEVICE,
            SessionExitPolicy.decideEndedRestart(hasToken = true, hasDevice = true, isStartLocked = false, sn = "")
        )
        assertEquals(
            SessionExitPolicy.RestartAction.REJECT_LOCKED,
            SessionExitPolicy.decideEndedRestart(hasToken = false, hasDevice = false, isStartLocked = true, sn = "869108060000001")
        )
        assertEquals(
            SessionExitPolicy.RestartAction.START_PRECHECK,
            SessionExitPolicy.decideEndedRestart(hasToken = true, hasDevice = true, isStartLocked = false, sn = "869108060000001")
        )
    }
}
