package com.lite.shower

import com.lite.shower.ui.shell.ControlBarRevealPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T12：主页右滑进设置跟手期间底部轨道随进度淡出（ControlBarRevealPolicy.dragFollowAlpha）。
 */
class ControlBarDragPolicyTest {

    @Test
    fun dragFollowAlphaEndpointsAndMidpoints() {
        assertEquals(1f, ControlBarRevealPolicy.dragFollowAlpha(0f), 1e-4f)
        assertEquals(0f, ControlBarRevealPolicy.dragFollowAlpha(1f), 1e-4f)
        assertEquals(0.5f, ControlBarRevealPolicy.dragFollowAlpha(0.5f), 1e-4f)
        assertEquals(0.75f, ControlBarRevealPolicy.dragFollowAlpha(0.25f), 1e-4f)
    }

    @Test
    fun dragFollowAlphaFirstCaptureFrameIsSoftNotHardCut() {
        // 捕获首帧 p≈0.06：alpha 应接近 1（约 0.94），不得直接跳 0/隐藏。
        val alpha = ControlBarRevealPolicy.dragFollowAlpha(0.0615f)
        assertEquals(0.9385f, alpha, 1e-4f)
        assertTrue(alpha > 0.9f)
    }

    @Test
    fun dragFollowAlphaClampsOutOfRangeProgress() {
        assertEquals(1f, ControlBarRevealPolicy.dragFollowAlpha(-0.2f), 1e-4f)
        assertEquals(1f, ControlBarRevealPolicy.dragFollowAlpha(-0.0001f), 1e-4f)
        assertEquals(0f, ControlBarRevealPolicy.dragFollowAlpha(1.5f), 1e-4f)
        assertEquals(0f, ControlBarRevealPolicy.dragFollowAlpha(1.0001f), 1e-4f)
    }

    @Test
    fun dragFollowAlphaIsLinearAcrossSweep() {
        var i = 0
        while (i <= 20) {
            val p = i / 20f
            assertEquals(1f - p, ControlBarRevealPolicy.dragFollowAlpha(p), 1e-4f)
            i++
        }
    }

    @Test
    fun dragFollowAlphaMonotonicNonIncreasing() {
        var previous = ControlBarRevealPolicy.dragFollowAlpha(0f)
        var i = 1
        while (i <= 100) {
            val current = ControlBarRevealPolicy.dragFollowAlpha(i / 100f)
            assertTrue("alpha must not increase as progress grows", current <= previous)
            previous = current
            i++
        }
        assertEquals(0f, previous, 1e-4f)
    }
}
