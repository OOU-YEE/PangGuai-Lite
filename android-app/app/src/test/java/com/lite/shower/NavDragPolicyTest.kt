package com.lite.shower

import com.lite.shower.ui.nav.NavDragConfig
import com.lite.shower.ui.nav.NavDragDirection
import com.lite.shower.ui.nav.NavDragPolicy
import com.lite.shower.ui.nav.NavSwipePageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavDragPolicyTest {
    // 1170px 宽（390dp @ 3x）：24dp=72px、400dp/s=1200px/s
    private val config = NavDragConfig(
        captureDistancePx = 72f,
        dominance = 1.5f,
        commitFraction = 0.35f,
        flingMinFraction = 0.12f,
        minVelocityPxPerSec = 1200f,
        parallax = 0.25f,
        slideDurationMs = 260L,
        settleMinMs = 80L
    )
    private val width = 1170

    // ---- 捕获阈值边界 ----

    @Test
    fun captureBelow24dpDoesNotCapture() {
        // 23dp = 69px < 72px
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 69f, dy = 0f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
        assertNull(
            NavDragPolicy.captureDirection(
                dx = -69f, dy = 0f, pageState = NavSwipePageState.SECONDARY_LEFT, config = config
            )
        )
    }

    @Test
    fun captureAtExact24dpCaptures() {
        assertEquals(
            NavDragDirection.OPEN_SETTINGS,
            NavDragPolicy.captureDirection(
                dx = 72f, dy = 0f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
        assertEquals(
            NavDragDirection.BACK,
            NavDragPolicy.captureDirection(
                dx = -72f, dy = 0f, pageState = NavSwipePageState.SECONDARY_LEFT, config = config
            )
        )
    }

    @Test
    fun captureRequiresHorizontalDominance() {
        // |dx|=300 不大于 |dy|*1.5=450
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 300f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
        // 恰好等于占优边界（300 <= 300）同样不捕获
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 200f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
        // 略高于占优边界则捕获
        assertEquals(
            NavDragDirection.OPEN_SETTINGS,
            NavDragPolicy.captureDirection(
                dx = 301f, dy = 200f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
    }

    @Test
    fun captureRequiresMatchingDirectionAndPageState() {
        // 主页左滑永不捕获
        assertNull(
            NavDragPolicy.captureDirection(
                dx = -300f, dy = 0f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
        // 左入二级页右滑不捕获
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 0f, pageState = NavSwipePageState.SECONDARY_LEFT, config = config
            )
        )
        // OTHER 态两方向都不捕获
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 0f, pageState = NavSwipePageState.OTHER, config = config
            )
        )
        assertNull(
            NavDragPolicy.captureDirection(
                dx = -300f, dy = 0f, pageState = NavSwipePageState.OTHER, config = config
            )
        )
    }

    // ---- 帧映射：进度钳位与视差公式（top=上层页在前，lower=下层页；alpha 恒 1）----

    @Test
    fun frameProgressClampedToUnitRange() {
        // 主页右滑超宽 -> 进度钳到 1，设置页（top）完全就位
        val over = NavDragPolicy.frame(dx = 2000f, widthPx = width, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertEquals(1f, over.progress, 0f)
        assertEquals(0f, over.topTx, 0f)

        // 反向位移（主页右滑方向收到负 dx）-> 进度钳到 0
        val under = NavDragPolicy.frame(dx = -500f, widthPx = width, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertEquals(0f, under.progress, 0f)
        assertEquals(-width.toFloat(), under.topTx, 0f)
        assertEquals(0f, under.lowerTx, 0f)

        // BACK 方向以 -dx 折算拖拽距离，右移（dx>0）钳到 0
        val backUnder = NavDragPolicy.frame(dx = 100f, widthPx = width, direction = NavDragDirection.BACK, config = config)
        assertEquals(0f, backUnder.progress, 0f)
        assertEquals(0f, backUnder.topTx, 0f)

        // frameAt 的越界进度同样钳位
        assertEquals(1f, NavDragPolicy.frameAt(1.5f, width, NavDragDirection.BACK, config).progress, 0f)
        assertEquals(0f, NavDragPolicy.frameAt(-0.2f, width, NavDragDirection.BACK, config).progress, 0f)
    }

    @Test
    fun openSettingsFrameParallaxFormula() {
        val half = NavDragPolicy.frameAt(0.5f, width, NavDragDirection.OPEN_SETTINGS, config)
        // dragX = 585；设置页（top）自左盖入 topTx = -1170 + 585 = -585；主页（lower）视差右移 585 * 0.25
        assertEquals(-585f, half.topTx, 0.001f)
        assertEquals(585f * 0.25f, half.lowerTx, 0.001f)
        assertEquals(0.5f, half.progress, 0f)

        val start = NavDragPolicy.frameAt(0f, width, NavDragDirection.OPEN_SETTINGS, config)
        assertEquals(-width.toFloat(), start.topTx, 0f)
        assertEquals(0f, start.lowerTx, 0f)

        val end = NavDragPolicy.frameAt(1f, width, NavDragDirection.OPEN_SETTINGS, config)
        assertEquals(0f, end.topTx, 0f)
        assertEquals(width * 0.25f, end.lowerTx, 0.001f)
    }

    @Test
    fun backFrameParallaxFormula() {
        val p = 0.4f
        val frame = NavDragPolicy.frameAt(p, width, NavDragDirection.BACK, config)
        // dragX = 468；当前页（top）向左滑出 topTx = -468（与 R5-A 左出同向）；下层（lower）自右视差归位 1170*0.25*0.6
        assertEquals(-468f, frame.topTx, 0.001f)
        assertEquals(width * 0.25f * 0.6f, frame.lowerTx, 0.001f)
        assertEquals(0.4f, frame.progress, 0f)

        val start = NavDragPolicy.frameAt(0f, width, NavDragDirection.BACK, config)
        assertEquals(0f, start.topTx, 0f)
        assertEquals(width * 0.25f, start.lowerTx, 0.001f)

        val end = NavDragPolicy.frameAt(1f, width, NavDragDirection.BACK, config)
        assertEquals(-width.toFloat(), end.topTx, 0f)
        assertEquals(0f, end.lowerTx, 0.001f)
    }

    // ---- 松手裁决 ----

    @Test
    fun releaseCommitsAt35PercentWithoutFling() {
        val at = NavDragPolicy.release(0.35f, velocityX = 0f, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertTrue(at.commit)
        assertEquals(0.65f, at.remainingFraction, 0.001f)

        val below = NavDragPolicy.release(0.34f, velocityX = 0f, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertFalse(below.commit)
        assertEquals(0.34f, below.remainingFraction, 0.001f)
    }

    @Test
    fun releaseFlingCommitsWhenProgressAtLeast12Percent() {
        val open = NavDragPolicy.release(0.12f, velocityX = 1200f, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertTrue(open.commit)
        assertEquals(0.88f, open.remainingFraction, 0.001f)

        val back = NavDragPolicy.release(0.12f, velocityX = -1200f, direction = NavDragDirection.BACK, config = config)
        assertTrue(back.commit)
        assertEquals(0.88f, back.remainingFraction, 0.001f)
    }

    @Test
    fun releaseBelow12PercentFlingStillAborts() {
        val open = NavDragPolicy.release(0.11f, velocityX = 5000f, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertFalse(open.commit)
        assertEquals(0.11f, open.remainingFraction, 0.001f)

        val back = NavDragPolicy.release(0.119f, velocityX = -5000f, direction = NavDragDirection.BACK, config = config)
        assertFalse(back.commit)
        assertEquals(0.119f, back.remainingFraction, 0.001f)
    }

    @Test
    fun releaseInsufficientFlingAt20PercentAborts() {
        val open = NavDragPolicy.release(0.2f, velocityX = 1199f, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertFalse(open.commit)
        assertEquals(0.2f, open.remainingFraction, 0.001f)

        val back = NavDragPolicy.release(0.2f, velocityX = -1199f, direction = NavDragDirection.BACK, config = config)
        assertFalse(back.commit)
        assertEquals(0.2f, back.remainingFraction, 0.001f)
    }

    @Test
    fun releaseReverseFlingAborts() {
        // 拖右（OPEN_SETTINGS）却向左甩 -> 弹回
        val openReverse = NavDragPolicy.release(0.2f, velocityX = -3000f, direction = NavDragDirection.OPEN_SETTINGS, config = config)
        assertFalse(openReverse.commit)
        assertEquals(0.2f, openReverse.remainingFraction, 0.001f)

        // 拖左（BACK）却向右甩 -> 弹回
        val backReverse = NavDragPolicy.release(0.2f, velocityX = 3000f, direction = NavDragDirection.BACK, config = config)
        assertFalse(backReverse.commit)
        assertEquals(0.2f, backReverse.remainingFraction, 0.001f)
    }

    // ---- 时长公式与下限 ----

    @Test
    fun commitDurationFollowsRemainingFraction() {
        assertEquals(260L, NavDragPolicy.commitDurationMs(0f, config))
        assertEquals(195L, NavDragPolicy.commitDurationMs(0.25f, config))
        assertEquals(130L, NavDragPolicy.commitDurationMs(0.5f, config))
        assertEquals(0L, NavDragPolicy.commitDurationMs(1f, config))
    }

    @Test
    fun abortDurationFollowsDraggedFractionWithMinimum() {
        assertEquals(130L, NavDragPolicy.abortDurationMs(0.5f, config))
        // 0.25*260=65 -> 下限 80
        assertEquals(80L, NavDragPolicy.abortDurationMs(0.25f, config))
        assertEquals(80L, NavDragPolicy.abortDurationMs(0.1f, config))
        assertEquals(80L, NavDragPolicy.abortDurationMs(0f, config))
    }

    // ---- R5-D 右入页右滑返回：BACK_RIGHT（BACK 的镜像）----

    @Test
    fun captureBackRightOnlyOnSecondaryRightRightSwipe() {
        // 右入页向右达到 24dp -> BACK_RIGHT
        assertEquals(
            NavDragDirection.BACK_RIGHT,
            NavDragPolicy.captureDirection(
                dx = 72f, dy = 0f, pageState = NavSwipePageState.SECONDARY_RIGHT, config = config
            )
        )
        // 右入页向左永不捕获（右入页不绑左滑）
        assertNull(
            NavDragPolicy.captureDirection(
                dx = -300f, dy = 0f, pageState = NavSwipePageState.SECONDARY_RIGHT, config = config
            )
        )
        // 左入页右滑仍不捕获
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 0f, pageState = NavSwipePageState.SECONDARY_LEFT, config = config
            )
        )
        // OTHER 右滑不捕获
        assertNull(
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 0f, pageState = NavSwipePageState.OTHER, config = config
            )
        )
        // 主页右滑仍为 OPEN_SETTINGS（不被新态污染）
        assertEquals(
            NavDragDirection.OPEN_SETTINGS,
            NavDragPolicy.captureDirection(
                dx = 300f, dy = 0f, pageState = NavSwipePageState.HOME_BASE, config = config
            )
        )
    }

    @Test
    fun backRightFrameMirrorsBackFormula() {
        val p = 0.4f
        val frame = NavDragPolicy.frameAt(p, width, NavDragDirection.BACK_RIGHT, config)
        // dragX = 468；当前页（top）向右滑出 topTx = +468；下层（lower）自左视差归位 -1170*0.25*0.6
        assertEquals(468f, frame.topTx, 0.001f)
        assertEquals(-width * 0.25f * 0.6f, frame.lowerTx, 0.001f)
        assertEquals(0.4f, frame.progress, 0f)

        val start = NavDragPolicy.frameAt(0f, width, NavDragDirection.BACK_RIGHT, config)
        assertEquals(0f, start.topTx, 0f)
        assertEquals(-width * 0.25f, start.lowerTx, 0.001f)

        val end = NavDragPolicy.frameAt(1f, width, NavDragDirection.BACK_RIGHT, config)
        assertEquals(width.toFloat(), end.topTx, 0f)
        assertEquals(0f, end.lowerTx, 0.001f)
    }

    @Test
    fun backRightFrameClampsProgressAndUsesPositiveDx() {
        // 超宽右拖 -> 进度钳到 1，29 完全右移出屏
        val over = NavDragPolicy.frame(dx = 2000f, widthPx = width, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertEquals(1f, over.progress, 0f)
        assertEquals(width.toFloat(), over.topTx, 0f)
        assertEquals(0f, over.lowerTx, 0.001f)

        // 反向位移（右入页收到负 dx）-> 进度钳到 0，下层保持左视差初始位
        val under = NavDragPolicy.frame(dx = -500f, widthPx = width, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertEquals(0f, under.progress, 0f)
        assertEquals(0f, under.topTx, 0f)
        assertEquals(-width * 0.25f, under.lowerTx, 0.001f)

        // frameAt 越界进度同样钳位
        assertEquals(1f, NavDragPolicy.frameAt(1.5f, width, NavDragDirection.BACK_RIGHT, config).progress, 0f)
        assertEquals(0f, NavDragPolicy.frameAt(-0.2f, width, NavDragDirection.BACK_RIGHT, config).progress, 0f)
        assertEquals(width.toFloat(), NavDragPolicy.frameAt(1.5f, width, NavDragDirection.BACK_RIGHT, config).topTx, 0f)
    }

    @Test
    fun backRightReleaseFlingSameDirectionCommitsAndReverseAborts() {
        // 同向（正）甩速 >= 1200 且 p >= 0.12 -> 完成
        val same = NavDragPolicy.release(0.12f, velocityX = 1200f, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertTrue(same.commit)
        assertEquals(0.88f, same.remainingFraction, 0.001f)

        // 反向（负）甩速 -> 弹回
        val reverse = NavDragPolicy.release(0.2f, velocityX = -3000f, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertFalse(reverse.commit)
        assertEquals(0.2f, reverse.remainingFraction, 0.001f)

        // 正甩速不足（1199 < 1200）-> 弹回
        val weak = NavDragPolicy.release(0.2f, velocityX = 1199f, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertFalse(weak.commit)
        assertEquals(0.2f, weak.remainingFraction, 0.001f)

        // 进度不足 0.12，甩速再高仍弹回
        val below = NavDragPolicy.release(0.11f, velocityX = 5000f, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertFalse(below.commit)
        assertEquals(0.11f, below.remainingFraction, 0.001f)
    }

    @Test
    fun backRightReleaseCommitsAt35PercentWithoutFling() {
        val at = NavDragPolicy.release(0.35f, velocityX = 0f, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertTrue(at.commit)
        assertEquals(0.65f, at.remainingFraction, 0.001f)

        val below = NavDragPolicy.release(0.34f, velocityX = 0f, direction = NavDragDirection.BACK_RIGHT, config = config)
        assertFalse(below.commit)
        assertEquals(0.34f, below.remainingFraction, 0.001f)
    }
}
