package com.lite.shower.ui.shell

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

    fun render(ui: ControlBarUi, state: SessionState) {
        when (ControlBarRevealPolicy.actionFor(lastMode, ui.mode)) {
            ControlBarRevealAction.HIDE_CANCEL_RESET -> {
                dockLayer.animate().cancel()
                dockLayer.alpha = 1f
                dockLayer.visibility = View.GONE
                lastMode = ShellBarMode.HIDDEN
                return
            }
            ControlBarRevealAction.FADE_IN -> {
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
