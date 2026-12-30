package com.lite.shower.ui.shell

import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.nav.AppRoute

enum class ShellBarMode { HIDDEN, IDLE, TRANSITION, RUNNING, RESULT }

data class ControlBarUi(
    val mode: ShellBarMode,
    val stageText: String = "",
    val leftText: String = "",
    val rightText: String = "",
    val leftWidthDp: Int = 120,
    val rightWidthDp: Int = 226
)

/**
 * ControlBar 只出现在启动/运行主链；09、11A/11/10/12/13、27A、恢复页与二级页一律隐藏。
 * D2/D4/17 弹窗打开期间轨道保持可见，右下「结束热水」由弹窗遮罩下方露出且恒可点。
 */
object ControlBarState {
    fun forState(
        state: SessionState,
        route: AppRoute,
        hasDefaultDevice: Boolean,
        secondaryPageOpen: Boolean
    ): ControlBarUi {
        if (secondaryPageOpen) return ControlBarUi(ShellBarMode.HIDDEN)
        return when (route) {
            AppRoute.HOME -> if (hasDefaultDevice) ControlBarUi(ShellBarMode.IDLE) else ControlBarUi(ShellBarMode.HIDDEN)
            AppRoute.CHECKING -> when {
                state.mode != FlowMode.NORMAL_START -> ControlBarUi(ShellBarMode.HIDDEN)
                state.stage == SessionStage.D2_PENDING ->
                    ControlBarUi(ShellBarMode.TRANSITION, stageText = "检查已通过 · 待确认出水口")
                else -> ControlBarUi(ShellBarMode.TRANSITION, stageText = "正在检查设备与定位")
            }
            AppRoute.CONFIRMING -> {
                val text = when (state.stage) {
                    SessionStage.UNLOCKING -> "正在提交启动指令"
                    SessionStage.UNLOCK_FAILED -> "启动未成功"
                    else -> if (state.confirmAttempt > 0) {
                        "等待出水确认 ${state.confirmAttempt}/15"
                    } else {
                        "等待出水确认"
                    }
                }
                ControlBarUi(ShellBarMode.TRANSITION, stageText = text)
            }
            AppRoute.RUNNING,
            AppRoute.SYNC_LOST,
            AppRoute.DEVICE_ERROR,
            AppRoute.END_FAILED -> ControlBarUi(ShellBarMode.RUNNING)
            AppRoute.TIMEOUT -> ControlBarUi(ShellBarMode.TRANSITION, stageText = "未确认出水，请检查现场")
            AppRoute.ENDED -> ControlBarUi(
                ShellBarMode.RESULT,
                leftText = "返回主页",
                rightText = "再次启动",
                leftWidthDp = 120,
                rightWidthDp = 226
            )
            AppRoute.REMOTE_END_ACCEPTED -> ControlBarUi(
                ShellBarMode.RESULT,
                leftText = "查看处理说明",
                rightText = "返回主页",
                leftWidthDp = 120,
                rightWidthDp = 226
            )
            AppRoute.PRECHECK_PASS,
            AppRoute.PRECHECK_WARNING,
            AppRoute.PRECHECK_BLOCKED,
            AppRoute.LOCATION_TIMEOUT,
            AppRoute.LOCATION_DENIED,
            AppRoute.STOP_CONFIRM,
            AppRoute.RECOVERY_VERIFYING,
            AppRoute.RECOVERY_UNCONFIRMED,
            AppRoute.ADD_PASS,
            AppRoute.SETTINGS,
            AppRoute.ACCOUNT,
            AppRoute.APPEARANCE,
            AppRoute.GUIDE,
            AppRoute.ABOUT,
            AppRoute.DEVICES,
            AppRoute.DEVICE_DETAIL,
            AppRoute.SN_INPUT_START,
            AppRoute.SN_INPUT_ADD,
            AppRoute.POINTS_CENTER,
            AppRoute.ORDER_LIST,
            AppRoute.ORDER_DETAIL,
            AppRoute.COUPON_CENTER -> ControlBarUi(ShellBarMode.HIDDEN)
        }
    }
}
