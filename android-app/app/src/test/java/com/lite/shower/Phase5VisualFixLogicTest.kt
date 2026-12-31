package com.lite.shower

import com.lite.shower.ui.components.AdaptiveWidthLogic
import com.lite.shower.ui.nav.BackTransitionRefreshPolicy
import com.lite.shower.ui.nav.RevealTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5VisualFixLogicTest {
    private fun px(dp: Float, density: Float): Int = (dp * density + 0.5f).toInt()

    @Test
    fun pointsWidthsStayAtSpecOn390AndShrinkOn387_7And360() {
        val density = 3.25f
        val pagePad = px(16f, density)
        val groupPad = px(20f, density)

        val screen390 = px(390f, density)
        val content390 = screen390 - 2 * pagePad
        val inner390 = content390 - 2 * groupPad
        assertEquals(1164, content390)
        assertEquals(1034, inner390)
        assertEquals(1164, AdaptiveWidthLogic.targetWidthPx(358, content390, density))
        assertEquals(1034, AdaptiveWidthLogic.targetWidthPx(318, inner390, density))

        val screen3877 = 1260
        val content3877 = screen3877 - 2 * pagePad
        val inner3877 = content3877 - 2 * groupPad
        assertEquals(1156, content3877)
        assertEquals(1026, inner3877)
        assertEquals(1156, AdaptiveWidthLogic.targetWidthPx(358, content3877, density))
        assertEquals(1026, AdaptiveWidthLogic.targetWidthPx(318, inner3877, density))

        val screen360 = px(360f, density)
        val content360 = screen360 - 2 * pagePad
        val inner360 = content360 - 2 * groupPad
        assertEquals(1066, content360)
        assertEquals(936, inner360)
        assertEquals(1066, AdaptiveWidthLogic.targetWidthPx(358, content360, density))
        assertEquals(936, AdaptiveWidthLogic.targetWidthPx(318, inner360, density))
    }

    @Test
    fun pointsWidthsKeepDesignSpecAsUpperBoundOnWideScreens() {
        val density = 3.25f
        val pagePad = px(16f, density)
        val groupPad = px(20f, density)
        val screen430 = px(430f, density)
        val content430 = screen430 - 2 * pagePad
        val inner430 = content430 - 2 * groupPad
        assertEquals(1164, AdaptiveWidthLogic.targetWidthPx(358, content430, density))
        assertEquals(1034, AdaptiveWidthLogic.targetWidthPx(318, inner430, density))
        assertEquals(1034, AdaptiveWidthLogic.targetWidthPx(318, 0, density))
    }

    @Test
    fun couponItemWidthsShrinkToCardInnerWidthOn360AndCapAt318OnWideScreens() {
        val density = 3.0f
        val pagePad = px(16f, density)
        val groupPad = px(20f, density)

        fun cardInner(screenDp: Int): Int = px(screenDp.toFloat(), density) - 2 * pagePad - 2 * groupPad

        // 360dp：卡片内宽 288dp = 864px，券项收缩到内宽
        assertEquals(864, cardInner(360))
        assertEquals(864, AdaptiveWidthLogic.targetWidthPx(318, cardInner(360), density))
        // 390dp：规格宽 318dp = 954px，券项保持 318dp
        assertEquals(954, cardInner(390))
        assertEquals(954, AdaptiveWidthLogic.targetWidthPx(318, cardInner(390), density))
        // 411dp：宽屏保持 318dp 上限，不溢出卡片
        assertEquals(1017, cardInner(411))
        assertEquals(954, AdaptiveWidthLogic.targetWidthPx(318, cardInner(411), density))
        // UNSPECIFIED（availablePx=0）回落规格宽
        assertEquals(954, AdaptiveWidthLogic.targetWidthPx(318, 0, density))
    }

    @Test
    fun themePreviewColumnsStayAtSpecOn390AndShrinkOn387_7And360() {
        val density = 3.25f
        val pagePad = px(16f, density)
        val gap = px(24f, density)

        fun columnWidth(screenPx: Int): Int = (screenPx - 2 * pagePad - gap) / 2

        val card390 = columnWidth(px(390f, density))
        val card3877 = columnWidth(1260)
        val card360 = columnWidth(px(360f, density))
        assertEquals(543, card390)
        assertEquals(539, card3877)
        assertEquals(494, card360)
        assertEquals(543, AdaptiveWidthLogic.targetWidthPx(167, card390, density))
        assertEquals(539, AdaptiveWidthLogic.targetWidthPx(167, card3877, density))
        assertEquals(494, AdaptiveWidthLogic.targetWidthPx(167, card360, density))
    }

    @Test
    fun backTransitionsDeferHeavyRefreshAndKeepSingleRefreshPerReveal() {
        for (trigger in RevealTrigger.values()) {
            assertEquals(1, BackTransitionRefreshPolicy.planFor(trigger).heavyRefreshCount)
        }
        val backPop = BackTransitionRefreshPolicy.planFor(RevealTrigger.BACK_POP)
        assertTrue(backPop.deferHeavyRefresh)
        assertTrue(backPop.syncChrome)
        assertTrue(BackTransitionRefreshPolicy.shouldDeferHeavyRefresh(RevealTrigger.BACK_POP))

        val backFinish = BackTransitionRefreshPolicy.planFor(RevealTrigger.BACK_FINISH_FLOW)
        assertTrue(backFinish.deferHeavyRefresh)
        assertTrue(backFinish.syncChrome)
        assertTrue(BackTransitionRefreshPolicy.shouldDeferHeavyRefresh(RevealTrigger.BACK_FINISH_FLOW))

        val immediateTriggers = listOf(
            RevealTrigger.REPLACE_TOP,
            RevealTrigger.RESET_BASE,
            RevealTrigger.FOREGROUND,
            RevealTrigger.TOKEN_CHANGED
        )
        for (trigger in immediateTriggers) {
            val plan = BackTransitionRefreshPolicy.planFor(trigger)
            assertFalse("$trigger should refresh immediately", plan.deferHeavyRefresh)
            assertFalse("$trigger should not duplicate chrome sync", plan.syncChrome)
            assertFalse(BackTransitionRefreshPolicy.shouldDeferHeavyRefresh(trigger))
        }
    }

    @Test
    fun deferredRefreshRunsOnlyForCurrentGenerationAndTopScreen() {
        assertTrue(BackTransitionRefreshPolicy.shouldRunDeferredRefresh(4, 4, true))
        assertFalse(BackTransitionRefreshPolicy.shouldRunDeferredRefresh(4, 5, true))
        assertFalse(BackTransitionRefreshPolicy.shouldRunDeferredRefresh(4, 4, false))
    }
}
