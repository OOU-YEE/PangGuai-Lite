package com.lite.shower

import com.lite.shower.ui.nav.NavSwipeAction
import com.lite.shower.ui.nav.NavSwipeConfig
import com.lite.shower.ui.nav.NavSwipePageState
import com.lite.shower.ui.nav.NavSwipePolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class NavSwipePolicyTest {
    // 1170px 宽（390dp @ 3x），64dp=192px、400dp/s=1200px/s、8dp=24px
    private val config = NavSwipeConfig(
        minDistancePx = 192f,
        dominance = 1.5f,
        minVelocityPxPerSec = 1200f,
        edgeGuardPx = 24
    )
    private val width = 1170
    private val inset = 60

    private fun policyAt(
        downX: Float = width / 2f,
        widthPx: Int = width,
        leftInsetPx: Int = inset,
        rightInsetPx: Int = inset,
        pointerCount: Int = 1
    ): NavSwipePolicy = NavSwipePolicy(config).also {
        it.onDown(downX, widthPx, leftInsetPx, rightInsetPx, pointerCount)
    }

    @Test
    fun homeRightSwipeOpensSettings() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            p.decide(dx = 300f, dy = 20f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun homeLeftSwipeDoesNothing() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = -300f, dy = 20f, velocityX = -2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun secondaryLeftPageLeftSwipeGoesBack() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.BACK,
            p.decide(dx = -300f, dy = 20f, velocityX = -2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }

    @Test
    fun secondaryLeftPageRightSwipeDoesNothing() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 20f, velocityX = 2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }

    @Test
    fun slideRightPageOtherStateLeftSwipeDoesNothing() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = -300f, dy = 20f, velocityX = -2000f, pageState = NavSwipePageState.OTHER)
        )
    }

    @Test
    fun otherStateRightSwipeDoesNothing() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 20f, velocityX = 2000f, pageState = NavSwipePageState.OTHER)
        )
    }

    @Test
    fun verticalDominantDoesNotTrigger() {
        val p = policyAt()
        // |dx|=300 不大于 |dy|*1.5=450
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 300f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        // 恰好等于占优边界同样不触发（要求严格大于）
        val q = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            q.decide(dx = 300f, dy = 200f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun insufficientDistanceDoesNotTrigger() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 191f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun insufficientVelocityDoesNotTrigger() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 0f, velocityX = 1199f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun leftEdgeReservedZoneAbandonsGesture() {
        // 左保留区 = inset 60 + guard 24 = 84，起手 83 在内
        val p = policyAt(downX = 83f)
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun rightEdgeReservedZoneAbandonsGesture() {
        // 右保留区起手点 = 1170 - 84 = 1086，1087 在内
        val p = policyAt(downX = 1087f)
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = -300f, dy = 0f, velocityX = -2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }

    @Test
    fun justOutsideReservedZoneTriggersNormally() {
        val left = policyAt(downX = 84f)
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            left.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        val right = policyAt(downX = 1086f)
        assertEquals(
            NavSwipeAction.BACK,
            right.decide(dx = -300f, dy = 0f, velocityX = -2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }

    @Test
    fun zeroInsetsStillAppliesEdgeGuard() {
        val inside = policyAt(downX = 23f, leftInsetPx = 0, rightInsetPx = 0)
        assertEquals(
            NavSwipeAction.NONE,
            inside.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        val outside = policyAt(downX = 24f, leftInsetPx = 0, rightInsetPx = 0)
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            outside.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        val rightInside = policyAt(downX = width - 23f, leftInsetPx = 0, rightInsetPx = 0)
        assertEquals(
            NavSwipeAction.NONE,
            rightInside.decide(dx = -300f, dy = 0f, velocityX = -2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }

    @Test
    fun multiPointerAbandonsGesture() {
        val atDown = policyAt(pointerCount = 2)
        assertEquals(
            NavSwipeAction.NONE,
            atDown.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        val later = policyAt()
        later.onMultiPointer()
        assertEquals(
            NavSwipeAction.NONE,
            later.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun cancelAbandonsGesture() {
        val p = policyAt()
        p.onCancel()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun repeatedDecisionWithinOneGestureTriggersOnlyOnce() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            p.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun newGestureAfterConsumedCanTriggerAgain() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            p.decide(dx = 300f, dy = 0f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
        p.onDown(width / 2f, width, inset, inset)
        assertEquals(
            NavSwipeAction.BACK,
            p.decide(dx = -300f, dy = 0f, velocityX = -2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }

    @Test
    fun exactThresholdBoundariesTrigger() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            p.decide(dx = 192f, dy = 0f, velocityX = 1200f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    // ---- R5-D 主页栈底右入二级页（29 登录页）右滑返回：BACK_RIGHT ----

    @Test
    fun secondaryRightPageRightSwipeGoesBackRight() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.BACK_RIGHT,
            p.decide(dx = 300f, dy = 20f, velocityX = 2000f, pageState = NavSwipePageState.SECONDARY_RIGHT)
        )
    }

    @Test
    fun secondaryRightPageLeftSwipeDoesNothing() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = -300f, dy = 20f, velocityX = -2000f, pageState = NavSwipePageState.SECONDARY_RIGHT)
        )
    }

    @Test
    fun homeBaseRightSwipeStillOpensSettingsNotPollutedBySecondaryRight() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.OPEN_SETTINGS,
            p.decide(dx = 300f, dy = 20f, velocityX = 2000f, pageState = NavSwipePageState.HOME_BASE)
        )
    }

    @Test
    fun secondaryLeftRightSwipeStillNoneNotPollutedBySecondaryRight() {
        val p = policyAt()
        assertEquals(
            NavSwipeAction.NONE,
            p.decide(dx = 300f, dy = 20f, velocityX = 2000f, pageState = NavSwipePageState.SECONDARY_LEFT)
        )
    }
}
