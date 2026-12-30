package com.lite.shower.ui.shell

import com.lite.shower.ui.theme.DesignTokens

enum class ControlBarRevealAction { HIDE_CANCEL_RESET, FADE_IN, SHOW }

/**
 * ControlBarHost 的可见性动作决策（生产 / 单测同源）。
 * - HIDDEN -> 任意显示态（含 null 首显）：dockLayer 整体淡入。
 * - 显示态之间切换：不动 dockLayer 透明度，保持既有胶囊合并动效。
 * - 任意态 -> HIDDEN：取消进行中的淡入并复位 alpha=1，避免下次显示残留半透明。
 */
object ControlBarRevealPolicy {
    const val FADE_IN_DURATION_MS: Long = DesignTokens.NAV_FADE_DURATION_MS
    const val CURVE_X1: Float = DesignTokens.NAV_EASE_X1
    const val CURVE_Y1: Float = DesignTokens.NAV_EASE_Y1
    const val CURVE_X2: Float = DesignTokens.NAV_EASE_X2
    const val CURVE_Y2: Float = DesignTokens.NAV_EASE_Y2

    fun actionFor(previous: ShellBarMode?, next: ShellBarMode): ControlBarRevealAction = when {
        next == ShellBarMode.HIDDEN -> ControlBarRevealAction.HIDE_CANCEL_RESET
        previous == null || previous == ShellBarMode.HIDDEN -> ControlBarRevealAction.FADE_IN
        else -> ControlBarRevealAction.SHOW
    }

    /**
     * T12：主页右滑进设置跟手期间底部轨道随进度淡出（p=0→1 时 alpha=1→0），线性、钳制 [0,1]。
     * 与 NavDragPolicy.frameAt 的 progress 同源；不做 p>0 即隐藏，避免捕获首帧硬切。
     */
    fun dragFollowAlpha(progress: Float): Float = 1f - progress.coerceIn(0f, 1f)
}
