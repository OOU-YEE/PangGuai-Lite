package com.lite.shower.ui.nav

enum class RevealTrigger {
    BACK_POP,
    BACK_FINISH_FLOW,
    REPLACE_TOP,
    RESET_BASE,
    FOREGROUND,
    TOKEN_CHANGED
}

data class RevealPlan(
    val deferHeavyRefresh: Boolean,
    val syncChrome: Boolean,
    val heavyRefreshCount: Int
)

/**
 * 返回动画期间下层页的刷新策略：
 * - 滑动返回（pop / finishFlowToTag）只同步轻量状态恢复与 chrome，重活延后到滑动首帧之后；
 * - 其余展示时机立即刷新，且任何路径都只触发一次重活刷新。
 */
object BackTransitionRefreshPolicy {
    fun planFor(trigger: RevealTrigger): RevealPlan = when (trigger) {
        RevealTrigger.BACK_POP,
        RevealTrigger.BACK_FINISH_FLOW -> RevealPlan(
            deferHeavyRefresh = true,
            syncChrome = true,
            heavyRefreshCount = 1
        )
        RevealTrigger.REPLACE_TOP,
        RevealTrigger.RESET_BASE,
        RevealTrigger.FOREGROUND,
        RevealTrigger.TOKEN_CHANGED -> RevealPlan(
            deferHeavyRefresh = false,
            syncChrome = false,
            heavyRefreshCount = 1
        )
    }

    fun shouldDeferHeavyRefresh(trigger: RevealTrigger): Boolean =
        planFor(trigger).deferHeavyRefresh

    fun shouldRunDeferredRefresh(
        expectedGeneration: Int,
        currentGeneration: Int,
        lowerStillTop: Boolean
    ): Boolean = expectedGeneration == currentGeneration && lowerStillTop
}
