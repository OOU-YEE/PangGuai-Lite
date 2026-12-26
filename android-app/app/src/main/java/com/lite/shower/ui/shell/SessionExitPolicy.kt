package com.lite.shower.ui.shell

import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState

/**
 * 主链退出与恢复核实的纯策略，供壳层调用并由 JVM 单测覆盖。
 * SessionClue 只代表“设备可能仍在出水”的核实依据，不是出水凭证。
 */
object SessionExitPolicy {
    enum class RestartAction { REJECT_LOCKED, OPEN_LOGIN, ADD_DEVICE, START_PRECHECK }

    fun decideEndedRestart(hasToken: Boolean, hasDevice: Boolean, isStartLocked: Boolean, sn: String): RestartAction = when {
        isStartLocked -> RestartAction.REJECT_LOCKED
        !hasToken -> RestartAction.OPEN_LOGIN
        !hasDevice || sn.isBlank() -> RestartAction.ADD_DEVICE
        else -> RestartAction.START_PRECHECK
    }

    fun shouldClearClueOnHomeReset(state: SessionState): Boolean =
        state.mode != FlowMode.STOP_ONLY

    fun shouldRunColdStartRecovery(
        savedInstanceStatePresent: Boolean,
        hasSessionClue: Boolean,
        controllerAlreadyHandled: Boolean
    ): Boolean {
        if (!controllerAlreadyHandled) return true
        return !savedInstanceStatePresent && hasSessionClue
    }

    fun shouldRecoverOnForeground(state: SessionState, hasSessionClue: Boolean): Boolean =
        state.stage == SessionStage.HOME && hasSessionClue

    fun shouldResetHomeAfterD2Cancel(stageAfterDismiss: SessionStage): Boolean =
        stageAfterDismiss != SessionStage.TIMEOUT
}
