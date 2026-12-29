package com.lite.shower.ui.nav

enum class NavTransition { SLIDE_LEFT, SLIDE_RIGHT }

enum class NavEntry {
    HOME_GEAR_SETTINGS,
    HOME_DOCK_SWITCH_DEVICE,
    HOME_POINTS_TILE,
    HOME_ORDERS_TILE,
    HOME_LOGIN,
    SETTINGS_ROW,
    SUBPAGE_ROW,
    SESSION_GUIDE_OR_LOGIN,
    FLOW_PUSH,
    DEFAULT
}

/**
 * 方向感知导航动效的纯决策（生产 / JVM 单测同源）。
 * 主页右上角登录与启动链直推 = 右入右出；其余次级入口（含积分/使用记录卡片入口）一律左入左出。
 */
object NavDirectionPolicy {
    fun transitionFor(entry: NavEntry): NavTransition = when (entry) {
        NavEntry.HOME_LOGIN,
        NavEntry.FLOW_PUSH -> NavTransition.SLIDE_RIGHT
        NavEntry.HOME_GEAR_SETTINGS,
        NavEntry.HOME_DOCK_SWITCH_DEVICE,
        NavEntry.HOME_POINTS_TILE,
        NavEntry.HOME_ORDERS_TILE,
        NavEntry.SETTINGS_ROW,
        NavEntry.SUBPAGE_ROW,
        NavEntry.SESSION_GUIDE_OR_LOGIN,
        NavEntry.DEFAULT -> NavTransition.SLIDE_LEFT
    }

    /** SLIDE_LEFT -> -widthPx；SLIDE_RIGHT -> +widthPx */
    fun slideStartOffsetPx(transition: NavTransition, widthPx: Int): Float = when (transition) {
        NavTransition.SLIDE_LEFT -> -widthPx.toFloat()
        NavTransition.SLIDE_RIGHT -> widthPx.toFloat()
    }

    /** 退出位移符号与进入同边（原路退回） */
    fun slideExitOffsetPx(transition: NavTransition, widthPx: Int): Float =
        slideStartOffsetPx(transition, widthPx)
}
