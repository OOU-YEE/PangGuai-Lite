package com.lite.shower

import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.ScanProcessGuard
import com.lite.shower.ui.shell.SessionExitPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3FixRegressionTest {
    @Test
    fun f1ColdStartRecoveryCoversWarmReopenAndProcessRestore() {
        assertTrue(
            SessionExitPolicy.shouldRunColdStartRecovery(
                savedInstanceStatePresent = false,
                hasSessionClue = true,
                controllerAlreadyHandled = true
            )
        )
        assertTrue(
            SessionExitPolicy.shouldRunColdStartRecovery(
                savedInstanceStatePresent = true,
                hasSessionClue = true,
                controllerAlreadyHandled = false
            )
        )
        assertFalse(
            SessionExitPolicy.shouldRunColdStartRecovery(
                savedInstanceStatePresent = true,
                hasSessionClue = true,
                controllerAlreadyHandled = true
            )
        )
        assertFalse(
            SessionExitPolicy.shouldRunColdStartRecovery(
                savedInstanceStatePresent = false,
                hasSessionClue = false,
                controllerAlreadyHandled = true
            )
        )
        assertTrue(
            SessionExitPolicy.shouldRecoverOnForeground(
                SessionState(stage = SessionStage.HOME),
                hasSessionClue = true
            )
        )
        assertFalse(
            SessionExitPolicy.shouldRecoverOnForeground(
                SessionState(stage = SessionStage.HOME),
                hasSessionClue = false
            )
        )
        assertFalse(
            SessionExitPolicy.shouldRecoverOnForeground(
                SessionState(stage = SessionStage.RUNNING),
                hasSessionClue = true
            )
        )
    }

    @Test
    fun f2StopOnlyExitKeepsClueWhileStartAndAddExitClearIt() {
        assertFalse(
            SessionExitPolicy.shouldClearClueOnHomeReset(
                SessionState(stage = SessionStage.PRECHECK_BLOCKED, mode = FlowMode.STOP_ONLY)
            )
        )
        assertFalse(
            SessionExitPolicy.shouldClearClueOnHomeReset(
                SessionState(stage = SessionStage.STOP_CONFIRM, mode = FlowMode.STOP_ONLY)
            )
        )
        assertTrue(
            SessionExitPolicy.shouldClearClueOnHomeReset(
                SessionState(stage = SessionStage.PRECHECK_BLOCKED, mode = FlowMode.NORMAL_START)
            )
        )
        assertTrue(
            SessionExitPolicy.shouldClearClueOnHomeReset(
                SessionState(stage = SessionStage.PRECHECK_BLOCKED, mode = FlowMode.ADD_DEVICE)
            )
        )
    }

    @Test
    fun f3D2CancelKeepsTimeoutStageAndClue() {
        assertFalse(SessionExitPolicy.shouldResetHomeAfterD2Cancel(SessionStage.TIMEOUT))
        assertTrue(SessionExitPolicy.shouldResetHomeAfterD2Cancel(SessionStage.PRECHECK_PASSED))
        assertTrue(SessionExitPolicy.shouldResetHomeAfterD2Cancel(SessionStage.PRECHECK_WARNING))
    }

    @Test
    fun f4ScannerClosedBeforeProcessDoesNotCrashAndClosesFrame() {
        var closed = 0
        val submitted = ScanProcessGuard.submitOrClose(
            process = { throw IllegalStateException("scanner closed") },
            closeFrame = { closed++ }
        )
        assertFalse(submitted)
        assertEquals(1, closed)
    }

    @Test
    fun f4SubmittedFrameIsClosedByTaskCompletionOnly() {
        var closed = 0
        val submitted = ScanProcessGuard.submitOrClose(
            process = { /* 模拟 MLKit Task 已提交，完成回调负责 close */ },
            closeFrame = { closed++ }
        )
        assertTrue(submitted)
        assertEquals(0, closed)
    }
}
