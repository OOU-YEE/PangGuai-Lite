package com.lite.shower.ui.nav

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import com.lite.shower.ui.screens.Screen
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.dp

/**
 * 纯 View 返回栈：
 * - setBase：主链路页面由 SessionState 驱动，原地替换栈底视图（200ms 淡入）。
 * - push / pop：二级页按入口属性（Entry.transition）左/右滑入滑出（260ms OUT_CUBIC），返回原路退回。
 */
class ScreenRouter(private val container: FrameLayout) {
    private data class Entry(
        val route: AppRoute?,
        val tag: String?,
        val screen: Screen,
        val transition: NavTransition = NavTransition.SLIDE_RIGHT
    )

    private val stack = mutableListOf<Entry>()
    var onStackChanged: (() -> Unit)? = null
    var onChromeChanged: (() -> Unit)? = null
    private var revealGeneration: Int = 0

    val depth: Int get() = stack.size
    val baseRoute: AppRoute? get() = stack.firstOrNull()?.route
    val topRoute: AppRoute? get() = stack.lastOrNull()?.route
    val topTag: String? get() = stack.lastOrNull()?.tag
    val topScreen: Screen? get() = stack.lastOrNull()?.screen
    val topTransition: NavTransition? get() = stack.lastOrNull()?.transition
    /** 栈顶紧邻下一层的 Screen（跟手返回判定落点用）；depth < 2 时为 null。 */
    val belowTopScreen: Screen? get() = stack.getOrNull(stack.size - 2)?.screen
    val tags: List<String?> get() = stack.map { it.tag }

    fun setBase(route: AppRoute, screen: Screen) {
        if (stack.isEmpty()) {
            revealGeneration++
            stack.add(Entry(route, BASE_TAG, screen))
            container.addView(screen.rootView, matchParent())
            onStackChanged?.invoke()
            return
        }
        val old = stack[0]
        if (old.route == route && old.screen === screen) return
        revealGeneration++
        stack[0] = Entry(route, BASE_TAG, screen)
        old.screen.onDispose()
        val oldView = old.screen.rootView
        oldView.animate().cancel()
        container.removeView(oldView)
        val newView = screen.rootView
        newView.animate().cancel()
        newView.alpha = 0f
        container.addView(newView, 0, matchParent())
        newView.animate().alpha(1f).setDuration(FADE_MS).start()
        onStackChanged?.invoke()
    }

    fun push(
        route: AppRoute?,
        screen: Screen,
        tag: String? = null,
        transition: NavTransition = NavTransition.SLIDE_RIGHT
    ) {
        revealGeneration++
        val view = screen.rootView
        val width = containerWidth()
        view.animate().cancel()
        view.alpha = 1f
        view.translationX = NavDirectionPolicy.slideStartOffsetPx(transition, width)
        container.addView(view, matchParent())
        stack.add(Entry(route, tag, screen, transition))
        view.animate()
            .translationX(0f)
            .setDuration(SLIDE_MS)
            .setInterpolator(EASE_OUT_CUBIC)
            .start()
        onStackChanged?.invoke()
    }

    fun replaceTop(route: AppRoute?, tag: String?, screen: Screen) {
        if (stack.isEmpty()) {
            setBase(route ?: AppRoute.HOME, screen)
            return
        }
        val index = stack.lastIndex
        val old = stack[index]
        if (old.tag == tag && old.screen === screen) {
            onStackChanged?.invoke()
            return
        }
        revealGeneration++
        old.screen.rootView.animate().cancel()
        old.screen.onDispose()
        container.removeView(old.screen.rootView)
        val view = screen.rootView
        view.animate().cancel()
        view.translationX = 0f
        view.alpha = 1f
        container.addView(view, index.coerceAtMost(container.childCount), matchParent())
        stack[index] = Entry(route, tag, screen)
        onStackChanged?.invoke()
        screen.onShown()
        screen.onRefresh()
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        revealGeneration++
        val entry = stack.removeAt(stack.lastIndex)
        entry.screen.onDispose()
        val view = entry.screen.rootView
        blockSlidingTouches(view)
        val width = containerWidth()
        view.animate().cancel()
        slideOut(view, entry.transition, width)
        revealLower(RevealTrigger.BACK_POP)
        return true
    }

    fun finishFlowToTag(targetTag: String?): Boolean {
        val index = stack.indexOfLast { it.tag == targetTag }
        if (index < 0 || index >= stack.size - 1) return false
        revealGeneration++
        val removedEntries = mutableListOf<Entry>()
        while (stack.size - 1 > index) {
            val removed = stack.removeAt(stack.lastIndex)
            removed.screen.onDispose()
            removedEntries.add(removed)
        }
        val width = containerWidth()
        removedEntries.asReversed().forEach { entry ->
            val view = entry.screen.rootView
            blockSlidingTouches(view)
            view.animate().cancel()
            slideOut(view, entry.transition, width)
        }
        revealLower(RevealTrigger.BACK_FINISH_FLOW)
        return true
    }

    /** 跟手完成 adoption：外部已把 view 拖到位，入栈但不再启动进入动画。 */
    fun adoptPush(route: AppRoute?, screen: Screen, tag: String?, transition: NavTransition) {
        revealGeneration++
        val view = screen.rootView
        view.animate().cancel()
        view.alpha = 1f
        view.translationX = 0f
        if (view.parent !== container) {
            container.addView(view, matchParent())
        } else {
            view.bringToFront()
        }
        stack.add(Entry(route, tag, screen, transition))
        onStackChanged?.invoke()
    }

    /** 跟手返回：栈操作与 pop() 完全同构（onDispose/revealLower），但跳过 slideOut，直接 removeView。 */
    fun popAdopted(): Boolean {
        if (stack.size <= 1) return false
        revealGeneration++
        val entry = stack.removeAt(stack.lastIndex)
        entry.screen.onDispose()
        val view = entry.screen.rootView
        blockSlidingTouches(view)
        view.animate().cancel()
        container.removeView(view)
        revealLower(RevealTrigger.BACK_POP)
        return true
    }

    /** 跟手 finishFlow：与 finishFlowToTag 同构，跳过 slideOut。targetTag 必须在栈内且非栈顶。 */
    fun finishFlowToTagAdopted(targetTag: String?): Boolean {
        val index = stack.indexOfLast { it.tag == targetTag }
        if (index < 0 || index >= stack.size - 1) return false
        revealGeneration++
        while (stack.size - 1 > index) {
            val removed = stack.removeAt(stack.lastIndex)
            removed.screen.onDispose()
            val view = removed.screen.rootView
            blockSlidingTouches(view)
            view.animate().cancel()
            container.removeView(view)
        }
        revealLower(RevealTrigger.BACK_FINISH_FLOW)
        return true
    }

    private fun containerWidth(): Int =
        if (container.width > 0) container.width else container.context.dp(DESIGN_WIDTH_DP)

    private fun slideOut(view: View, transition: NavTransition, width: Int) {
        view.animate()
            .translationX(NavDirectionPolicy.slideExitOffsetPx(transition, width))
            .setDuration(SLIDE_MS)
            .setInterpolator(EASE_OUT_CUBIC)
            .withEndAction { container.removeView(view) }
            .start()
    }

    private fun revealLower(trigger: RevealTrigger) {
        val lower = stack.lastOrNull()?.screen ?: return
        lower.onShown()
        val plan = BackTransitionRefreshPolicy.planFor(trigger)
        if (!plan.deferHeavyRefresh) {
            lower.onRefresh()
            onStackChanged?.invoke()
            return
        }
        if (plan.syncChrome) onChromeChanged?.invoke()
        val gen = ++revealGeneration
        container.postOnAnimation {
            container.post {
                if (!BackTransitionRefreshPolicy.shouldRunDeferredRefresh(
                        expectedGeneration = gen,
                        currentGeneration = revealGeneration,
                        lowerStillTop = stack.lastOrNull()?.screen === lower
                    )
                ) return@post
                lower.onRefresh()
                onStackChanged?.invoke()
            }
        }
    }

    private fun blockSlidingTouches(view: View) {
        view.setOnTouchListener { _, _ -> true }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) blockSlidingTouches(view.getChildAt(i))
        }
    }

    fun clearToBase(notifyStackChanged: Boolean = true) {
        if (stack.size <= 1) return
        revealGeneration++
        while (stack.size > 1) {
            val entry = stack.removeAt(stack.lastIndex)
            entry.screen.onDispose()
            entry.screen.rootView.animate().cancel()
            container.removeView(entry.screen.rootView)
        }
        if (notifyStackChanged) onStackChanged?.invoke()
    }

    fun disposeAll() {
        revealGeneration++
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Screen, Boolean>())
        stack.forEach { entry -> if (seen.add(entry.screen)) entry.screen.onDispose() }
    }

    fun resetToBase(route: AppRoute, screen: Screen) {
        revealGeneration++
        while (stack.isNotEmpty()) {
            val entry = stack.removeAt(stack.lastIndex)
            entry.screen.onDispose()
            entry.screen.rootView.animate().cancel()
            container.removeView(entry.screen.rootView)
        }
        stack.add(Entry(route, BASE_TAG, screen))
        val view = screen.rootView
        view.animate().cancel()
        view.translationX = 0f
        view.alpha = 1f
        container.addView(view, matchParent())
        screen.onShown()
        screen.onRefresh()
        onStackChanged?.invoke()
    }

    private fun matchParent(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            gravity = Gravity.TOP or Gravity.START
        }

    companion object {
        const val BASE_TAG = "__base__"
        const val SLIDE_MS: Long = DesignTokens.NAV_SLIDE_DURATION_MS
        const val FADE_MS: Long = DesignTokens.NAV_FADE_DURATION_MS
        private const val DESIGN_WIDTH_DP: Int = 390
        private val EASE_OUT_CUBIC = PathInterpolator(
            DesignTokens.NAV_EASE_X1,
            DesignTokens.NAV_EASE_Y1,
            DesignTokens.NAV_EASE_X2,
            DesignTokens.NAV_EASE_Y2
        )
    }
}
