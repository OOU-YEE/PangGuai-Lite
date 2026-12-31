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

    // ---- contentBottomPaddingPx（T9-2：无底部按钮页滚动内容底 = base + nav，旧系统 nav=0 零变化）----

    @Test
    fun contentBottomPaddingKeepsBaseWhenNavZero() {
        // nav=0 时严格等于页面自有 base：24dp/32dp/110dp/120dp（density 3 → 72/96/330/360px）
        assertEquals(72, SafeAreaLogic.contentBottomPaddingPx(basePx = 72, navBottomPx = 0))
        assertEquals(96, SafeAreaLogic.contentBottomPaddingPx(basePx = 96, navBottomPx = 0))
        assertEquals(330, SafeAreaLogic.contentBottomPaddingPx(basePx = 330, navBottomPx = 0))
        assertEquals(360, SafeAreaLogic.contentBottomPaddingPx(basePx = 360, navBottomPx = 0))
        assertEquals(0, SafeAreaLogic.contentBottomPaddingPx(basePx = 0, navBottomPx = 0))
    }

    @Test
    fun contentBottomPaddingAddsNavInset() {
        // base + nav：72+144=216、360+144=504、96+48=144、330+96=426
        assertEquals(216, SafeAreaLogic.contentBottomPaddingPx(basePx = 72, navBottomPx = 144))
        assertEquals(504, SafeAreaLogic.contentBottomPaddingPx(basePx = 360, navBottomPx = 144))
        assertEquals(144, SafeAreaLogic.contentBottomPaddingPx(basePx = 96, navBottomPx = 48))
        assertEquals(426, SafeAreaLogic.contentBottomPaddingPx(basePx = 330, navBottomPx = 96))
    }

    @Test
    fun contentBottomPaddingClampsNegativeInputs() {
        // 负 nav 钳制为 0：72 + (-8) = 72
        assertEquals(72, SafeAreaLogic.contentBottomPaddingPx(basePx = 72, navBottomPx = -8))
        // 负 base 钳制为 0：(-24) 钳为 0，再 + 48 = 48（按 §1.2.1 推荐实现「base 与 nav 各自非负钳制」）
        assertEquals(48, SafeAreaLogic.contentBottomPaddingPx(basePx = -24, navBottomPx = 48))
        // 两者皆负 → 0
        assertEquals(0, SafeAreaLogic.contentBottomPaddingPx(basePx = -72, navBottomPx = -8))
        assertEquals(0, SafeAreaLogic.contentBottomPaddingPx(basePx = 0, navBottomPx = -48))
    }

    @Test
    fun contentBottomPaddingCoversAllPageBasePaddings() {
        // 23 处无按钮页的 base 档位（24/32/110/120dp → 72/96/330/360px）在 3 键 nav=144px 下统一 +144
        assertEquals(216, SafeAreaLogic.contentBottomPaddingPx(basePx = 72, navBottomPx = 144))
        assertEquals(240, SafeAreaLogic.contentBottomPaddingPx(basePx = 96, navBottomPx = 144))
        assertEquals(474, SafeAreaLogic.contentBottomPaddingPx(basePx = 330, navBottomPx = 144))
        assertEquals(504, SafeAreaLogic.contentBottomPaddingPx(basePx = 360, navBottomPx = 144))
    }

    @Test
    fun contentBottomPaddingMatchesBottomInsetComposition() {
        // 与既有 bottomInsetPx 组合一致：base + bottomInsetPx(nav)（含负 nav 钳制）
        val bases = intArrayOf(0, 72, 96, 330, 360)
        val navs = intArrayOf(-8, 0, 48, 96, 144)
        for (base in bases) {
            for (nav in navs) {
                assertEquals(
                    base + SafeAreaLogic.bottomInsetPx(nav),
                    SafeAreaLogic.contentBottomPaddingPx(basePx = base, navBottomPx = nav)
                )
            }
        }
    }
}
