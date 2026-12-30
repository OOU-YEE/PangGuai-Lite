package com.lite.shower.ui.shell

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.ControlBarView
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 底部悬浮控制栏宿主（图层位于 Overlay 之上）。
 * tag="dock_layer" 供 ModalController 精确定位轨道顶缘，保证遮罩止于轨道上方。
 */
class ControlBarHost(context: Context) {
    val dockLayer: FrameLayout = FrameLayout(context).apply {
        tag = "dock_layer"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }
    val bar: ControlBarView = ControlBarView(context)

    private val padH = context.dp(DesignTokens.SPACING_PAGE_X)
    private val padTop = context.dp(8)
    private val padBottom = context.dp(16)
    private var lastMode: ShellBarMode? = null
    private var lastResultKey: String = ""
    /** T12：主页右滑进设置跟手会话进行中（会话级触摸锁，与 progress 无关）。 */
    private var dragFollowActive: Boolean = false
    /** T12：跟手期间覆盖在 bar 之上的透明触摸屏蔽层；会话结束即移除。 */
    private var dragBlocker: View? = null

    init {
        dockLayer.setPadding(padH, padTop, padH, padBottom)
        dockLayer.addView(
            bar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        ViewCompat.setOnApplyWindowInsetsListener(dockLayer) { v, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(padH, padTop, padH, padBottom + navBottom)
            insets
        }
    }

    /**
     * T12：拖拽跟手开始。置 active、取消可能仍在运行的 FADE_IN 动画、安装触摸屏蔽层（幂等）。
     * 屏蔽层只随会话生命周期安装/移除，不按 progress 判定；不改 dockLayer 可见性/布局。
     */
    fun startDragFollow() {
        dockLayer.animate().cancel()
        dragFollowActive = true
        installDragBlocker()
    }

    /**
     * T12：跟手帧更新。alpha = 1 - p（线性钳制）；仅在最后渲染模式为 IDLE 且层可见时写 alpha，
     * HIDDEN（09 无设备，层 GONE）不写可见性、不把 GONE 改回 VISIBLE。未 start 时自动 start。
     */
    fun updateDragFollow(progress: Float) {
        if (!dragFollowActive) startDragFollow()
        dockLayer.animate().cancel()
        if (lastMode == ShellBarMode.IDLE && dockLayer.isVisible) {
            dockLayer.alpha = ControlBarRevealPolicy.dragFollowAlpha(progress)
        }
    }

    /**
     * T12：跟手结束（commit / abort / 中断）。移除屏蔽层、取消动画、alpha 复位 1、translationX 复位 0；
     * 无 active 时 no-op，不改 visibility。幂等。
     */
    fun endDragFollow() {
        if (!dragFollowActive) return
        dragFollowActive = false
        removeDragBlocker()
        dockLayer.animate().cancel()
        dockLayer.alpha = 1f
        dockLayer.translationX = 0f
    }

    private fun installDragBlocker() {
        if (dragBlocker != null) return
        // 高度取 bar 实测高度而非 MATCH_PARENT：dockLayer 为 WRAP_CONTENT，
        // FrameLayout 首轮测量会把 MATCH_PARENT 子 View 的 AT_MOST 实测高计入父高（R10），撑高轨道宿主。
        val ctx = bar.context
        val blockerHeight = if (bar.height > 0) bar.height else ctx.dp(DesignTokens.CONTROL_BAR_HEIGHT)
        val blocker = View(ctx).apply {
            isClickable = true
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        dockLayer.addView(
            blocker,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, blockerHeight)
        )
        dragBlocker = blocker
    }

    private fun removeDragBlocker() {
        val blocker = dragBlocker ?: return
        dragBlocker = null
        dockLayer.removeView(blocker)
    }

    fun render(ui: ControlBarUi, state: SessionState) {
        // T12 A4：进入非 IDLE（且非 HIDDEN）模式时以 render 状态机为准并结束 drag-follow，
        // 不得把拖拽 alpha / 触摸锁带入 D2/D4/17 或运行态。
        if (dragFollowActive && ui.mode != ShellBarMode.IDLE && ui.mode != ShellBarMode.HIDDEN) {
            endDragFollow()
        }
        when (ControlBarRevealPolicy.actionFor(lastMode, ui.mode)) {
            ControlBarRevealAction.HIDE_CANCEL_RESET -> {
                // T12 A4：隐藏时同时清除 drag-follow 状态（移屏蔽、解除锁、alpha 复位）。
                endDragFollow()
                dockLayer.animate().cancel()
                dockLayer.alpha = 1f
                dockLayer.visibility = View.GONE
                lastMode = ShellBarMode.HIDDEN
                return
            }
            ControlBarRevealAction.FADE_IN -> {
                if (dragFollowActive) {
                    // T12 A4：跟手中取消淡入并保持当前 drag alpha，不起 FADE_IN 动画覆盖。
                    dockLayer.animate().cancel()
                    dockLayer.visibility = View.VISIBLE
                } else {
                    dockLayer.animate().cancel()
                    dockLayer.alpha = 0f
                    dockLayer.visibility = View.VISIBLE
                    dockLayer.animate()
                        .alpha(1f)
                        .setDuration(ControlBarRevealPolicy.FADE_IN_DURATION_MS)
                        .setInterpolator(
                            PathInterpolator(
                                ControlBarRevealPolicy.CURVE_X1,
                                ControlBarRevealPolicy.CURVE_Y1,
                                ControlBarRevealPolicy.CURVE_X2,
                                ControlBarRevealPolicy.CURVE_Y2
                            )
                        )
                        .start()
                }
            }
            ControlBarRevealAction.SHOW -> {
                dockLayer.visibility = View.VISIBLE
            }
        }
        val hadMode = lastMode != null && lastMode != ShellBarMode.HIDDEN
        when (ui.mode) {
            ShellBarMode.IDLE -> {
                bar.setIdleState(hasDevice = true, animate = hadMode && lastMode != ShellBarMode.IDLE)
            }
            ShellBarMode.TRANSITION -> {
                val animate = hadMode && lastMode != ShellBarMode.TRANSITION
                bar.showTransition(ui.stageText, animate = animate)
            }
            ShellBarMode.RUNNING -> {
                if (lastMode == ShellBarMode.RUNNING) {
                    bar.updateTimer(state.elapsedMs ?: 0L)
                } else {
                    bar.showRunning(state.elapsedMs ?: 0L, animate = hadMode && lastMode != ShellBarMode.RUNNING)
                }
            }
            ShellBarMode.RESULT -> {
                val key = ui.leftText + "|" + ui.rightText + "|" + ui.leftWidthDp + "|" + ui.rightWidthDp
                if (lastMode != ShellBarMode.RESULT || lastResultKey != key) {
                    bar.showResult(
                        leftText = ui.leftText,
                        rightText = ui.rightText,
                        leftWidthDp = ui.leftWidthDp,
                        rightWidthDp = ui.rightWidthDp,
                        animate = false
                    )
                    lastResultKey = key
                }
            }
            ShellBarMode.HIDDEN -> Unit
        }
        lastMode = ui.mode
    }
}
