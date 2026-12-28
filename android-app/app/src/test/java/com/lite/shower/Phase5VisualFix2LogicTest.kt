package com.lite.shower

import com.lite.shower.ui.shell.ControlBarRevealAction
import com.lite.shower.ui.shell.ControlBarRevealPolicy
import com.lite.shower.ui.shell.ShellBarMode
import org.junit.Assert.assertEquals
import org.junit.Test

class Phase5VisualFix2LogicTest {

    @Test
    fun hiddenToIdleStartsFadeIn() {
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(ShellBarMode.HIDDEN, ShellBarMode.IDLE)
        )
    }

    @Test
    fun visibleModeChangesDoNotRestartFadeIn() {
        assertEquals(
            ControlBarRevealAction.SHOW,
            ControlBarRevealPolicy.actionFor(ShellBarMode.IDLE, ShellBarMode.IDLE)
        )
        assertEquals(
            ControlBarRevealAction.SHOW,
            ControlBarRevealPolicy.actionFor(ShellBarMode.IDLE, ShellBarMode.TRANSITION)
        )
        assertEquals(
            ControlBarRevealAction.SHOW,
            ControlBarRevealPolicy.actionFor(ShellBarMode.TRANSITION, ShellBarMode.RUNNING)
        )
        assertEquals(
            ControlBarRevealAction.SHOW,
            ControlBarRevealPolicy.actionFor(ShellBarMode.RUNNING, ShellBarMode.RESULT)
        )
    }

    @Test
    fun firstDisplayFromNullAlsoFadesIn() {
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(null, ShellBarMode.IDLE)
        )
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(null, ShellBarMode.RUNNING)
        )
    }

    @Test
    fun hiddenToRunningAndResultFadeIn() {
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(ShellBarMode.HIDDEN, ShellBarMode.TRANSITION)
        )
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(ShellBarMode.HIDDEN, ShellBarMode.RUNNING)
        )
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(ShellBarMode.HIDDEN, ShellBarMode.RESULT)
        )
    }

    @Test
    fun hideDuringFadeInCancelsAndResetsAlpha() {
        var lastMode: ShellBarMode? = ShellBarMode.HIDDEN
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(lastMode, ShellBarMode.IDLE)
        )
        lastMode = ShellBarMode.IDLE
        assertEquals(
            ControlBarRevealAction.HIDE_CANCEL_RESET,
            ControlBarRevealPolicy.actionFor(lastMode, ShellBarMode.HIDDEN)
        )
        lastMode = ShellBarMode.HIDDEN
        assertEquals(
            ControlBarRevealAction.FADE_IN,
            ControlBarRevealPolicy.actionFor(lastMode, ShellBarMode.IDLE)
        )
    }

    @Test
    fun fadeInTimingMatchesNavigationFadeFamily() {
        assertEquals(200L, ControlBarRevealPolicy.FADE_IN_DURATION_MS)
        assertEquals(0.215f, ControlBarRevealPolicy.CURVE_X1, 0.0001f)
        assertEquals(0.61f, ControlBarRevealPolicy.CURVE_Y1, 0.0001f)
        assertEquals(0.355f, ControlBarRevealPolicy.CURVE_X2, 0.0001f)
        assertEquals(1f, ControlBarRevealPolicy.CURVE_Y2, 0.0001f)
    }
}
