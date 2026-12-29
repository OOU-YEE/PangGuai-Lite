package com.lite.shower

import com.lite.shower.ui.nav.NavDirectionPolicy
import com.lite.shower.ui.nav.NavEntry
import com.lite.shower.ui.nav.NavTransition
import org.junit.Assert.assertEquals
import org.junit.Test

class NavDirectionPolicyTest {
    @Test
    fun homeLoginAndFlowPushSlideRight() {
        assertEquals(NavTransition.SLIDE_RIGHT, NavDirectionPolicy.transitionFor(NavEntry.HOME_LOGIN))
        assertEquals(NavTransition.SLIDE_RIGHT, NavDirectionPolicy.transitionFor(NavEntry.FLOW_PUSH))
    }

    @Test
    fun secondaryEntriesSlideLeft() {
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.HOME_GEAR_SETTINGS))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.HOME_DOCK_SWITCH_DEVICE))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.HOME_POINTS_TILE))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.HOME_ORDERS_TILE))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.SETTINGS_ROW))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.SUBPAGE_ROW))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.SESSION_GUIDE_OR_LOGIN))
        assertEquals(NavTransition.SLIDE_LEFT, NavDirectionPolicy.transitionFor(NavEntry.DEFAULT))
    }

    @Test
    fun slideStartOffsetsFollowDirectionAndWidth() {
        assertEquals(-1080f, NavDirectionPolicy.slideStartOffsetPx(NavTransition.SLIDE_LEFT, 1080), 0f)
        assertEquals(1080f, NavDirectionPolicy.slideStartOffsetPx(NavTransition.SLIDE_RIGHT, 1080), 0f)
        assertEquals(-390f, NavDirectionPolicy.slideStartOffsetPx(NavTransition.SLIDE_LEFT, 390), 0f)
        assertEquals(390f, NavDirectionPolicy.slideStartOffsetPx(NavTransition.SLIDE_RIGHT, 390), 0f)
    }

    @Test
    fun slideExitOffsetsMirrorEntryDirection() {
        assertEquals(-1080f, NavDirectionPolicy.slideExitOffsetPx(NavTransition.SLIDE_LEFT, 1080), 0f)
        assertEquals(1080f, NavDirectionPolicy.slideExitOffsetPx(NavTransition.SLIDE_RIGHT, 1080), 0f)
        assertEquals(0f, NavDirectionPolicy.slideExitOffsetPx(NavTransition.SLIDE_LEFT, 0), 0f)
    }
}
