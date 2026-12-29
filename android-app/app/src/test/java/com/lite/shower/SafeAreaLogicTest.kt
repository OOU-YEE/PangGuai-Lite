package com.lite.shower

import com.lite.shower.ui.components.SafeAreaLogic
import org.junit.Assert.assertEquals
import org.junit.Test

class SafeAreaLogicTest {
    // ---- topInsetPx ----

    @Test
    fun topTakesStatusBarsWhenLargerThanCutout() {
        assertEquals(126, SafeAreaLogic.topInsetPx(statusBarsTop = 126, displayCutoutTop = 96))
    }

    @Test
    fun topTakesCutoutWhenLargerThanStatusBars() {
        assertEquals(132, SafeAreaLogic.topInsetPx(statusBarsTop = 126, displayCutoutTop = 132))
    }

    @Test
    fun topEqualValuesReturnSame() {
        assertEquals(126, SafeAreaLogic.topInsetPx(statusBarsTop = 126, displayCutoutTop = 126))
    }

    @Test
    fun topBothZeroReturnsZero() {
        assertEquals(0, SafeAreaLogic.topInsetPx(statusBarsTop = 0, displayCutoutTop = 0))
    }

    @Test
    fun topNegativeValuesClampToZero() {
        assertEquals(0, SafeAreaLogic.topInsetPx(statusBarsTop = -10, displayCutoutTop = -20))
        // 一方为负另一方为正时取正值
        assertEquals(60, SafeAreaLogic.topInsetPx(statusBarsTop = -10, displayCutoutTop = 60))
        assertEquals(60, SafeAreaLogic.topInsetPx(statusBarsTop = 60, displayCutoutTop = -10))
    }

    // ---- bottomInsetPx ----

    @Test
    fun bottomPositiveValueKept() {
        assertEquals(144, SafeAreaLogic.bottomInsetPx(navigationBarsBottom = 144))
    }

    @Test
    fun bottomZeroReturnsZero() {
        assertEquals(0, SafeAreaLogic.bottomInsetPx(navigationBarsBottom = 0))
    }

    @Test
    fun bottomNegativeValueClampsToZero() {
        assertEquals(0, SafeAreaLogic.bottomInsetPx(navigationBarsBottom = -8))
    }

    // ---- cutoutTopForApi（T9 修正：API<30 挖孔机双垫守卫）----

    @Test
    fun cutoutIgnoredOnApi28() {
        assertEquals(0, SafeAreaLogic.cutoutTopForApi(api = 28, displayCutoutTop = 132))
    }

    @Test
    fun cutoutIgnoredOnApi29() {
        assertEquals(0, SafeAreaLogic.cutoutTopForApi(api = 29, displayCutoutTop = 96))
    }

    @Test
    fun cutoutKeptOnApi30() {
        assertEquals(132, SafeAreaLogic.cutoutTopForApi(api = 30, displayCutoutTop = 132))
    }

    @Test
    fun cutoutKeptOnApi35() {
        assertEquals(132, SafeAreaLogic.cutoutTopForApi(api = 35, displayCutoutTop = 132))
    }

    @Test
    fun api29WithCutoutOnlyYieldsZeroTopInset() {
        // 旧系统派发 statusBars=0、root cutout=132 时不得双垫
        assertEquals(
            0,
            SafeAreaLogic.topInsetPx(
                statusBarsTop = 0,
                displayCutoutTop = SafeAreaLogic.cutoutTopForApi(29, 132)
            )
        )
    }

    @Test
    fun api29WithStatusBarsIgnoresRootCutout() {
        // 旧系统 statusBars=126 仍按 statusBars 取顶部，不被 root cutout 抬到 132
        assertEquals(
            126,
            SafeAreaLogic.topInsetPx(
                statusBarsTop = 126,
                displayCutoutTop = SafeAreaLogic.cutoutTopForApi(29, 132)
            )
        )
    }
}
