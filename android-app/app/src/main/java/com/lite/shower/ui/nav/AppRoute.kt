package com.lite.shower.ui.nav

import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState

/**
 * 主链路页面路由：完全由 SessionState 推导，Activity 重建后按当前状态恢复。
 * 二级占位页（设置/积分/设备管理/登录/说明）由 ScreenRouter 栈承载，不在此枚举。
 */
enum class AppRoute {
    HOME,
    CHECKING,
    PRECHECK_PASS,
    PRECHECK_WARNING,
    PRECHECK_BLOCKED,
    LOCATION_TIMEOUT,
    LOCATION_DENIED,
    CONFIRMING,
    RUNNING,
    SYNC_LOST,
    DEVICE_ERROR,
    TIMEOUT,
    ENDED,
    REMOTE_END_ACCEPTED,
    END_FAILED,
    STOP_CONFIRM,
    RECOVERY_VERIFYING,
    RECOVERY_UNCONFIRMED,
    ADD_PASS,
    SETTINGS,
    ACCOUNT,
    APPEARANCE,
    GUIDE,
    ABOUT,
    DEVICES,
    DEVICE_DETAIL,
    SN_INPUT_START,
    SN_INPUT_ADD,
    POINTS_CENTER,
    ORDER_LIST,
    ORDER_DETAIL,
    COUPON_CENTER
}

object StageRouteMapper {
    fun map(state: SessionState): AppRoute = when (state.stage) {
        SessionStage.HOME -> AppRoute.HOME
        SessionStage.PRECHECKING -> AppRoute.CHECKING
        SessionStage.PRECHECK_PASSED -> if (state.mode == FlowMode.ADD_DEVICE) {
            AppRoute.ADD_PASS
        } else {
            AppRoute.PRECHECK_PASS
        }
        SessionStage.PRECHECK_WARNING -> if (state.mode == FlowMode.ADD_DEVICE) {
            AppRoute.ADD_PASS
        } else {
            AppRoute.PRECHECK_WARNING
        }
        SessionStage.PRECHECK_BLOCKED -> AppRoute.PRECHECK_BLOCKED
        SessionStage.LOCATION_DENIED -> AppRoute.LOCATION_DENIED
        SessionStage.LOCATION_TIMEOUT -> AppRoute.LOCATION_TIMEOUT
        SessionStage.D2_PENDING -> AppRoute.CHECKING
        SessionStage.UNLOCKING,
        SessionStage.CONFIRMING,
        SessionStage.UNLOCK_FAILED -> AppRoute.CONFIRMING
        SessionStage.RUNNING -> AppRoute.RUNNING
        SessionStage.SYNC_LOST -> AppRoute.SYNC_LOST
        SessionStage.DEVICE_ERROR -> AppRoute.DEVICE_ERROR
        SessionStage.TIMEOUT -> AppRoute.TIMEOUT
        SessionStage.ENDED -> if (state.remoteEndAccepted) AppRoute.REMOTE_END_ACCEPTED else AppRoute.ENDED
        SessionStage.END_FAILED -> AppRoute.END_FAILED
        SessionStage.STOP_CONFIRM -> AppRoute.STOP_CONFIRM
        SessionStage.RECOVERY_VERIFYING -> AppRoute.RECOVERY_VERIFYING
        SessionStage.RECOVERY_UNCONFIRMED -> AppRoute.RECOVERY_UNCONFIRMED
    }
}
