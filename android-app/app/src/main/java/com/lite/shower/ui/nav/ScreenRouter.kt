package com.lite.shower.ui.nav

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import com.lite.shower.ui.screens.Screen
import com.lite.shower.ui.theme.dp

/**
 * 纯 View 返回栈：
 * - setBase：主链路页面由 SessionState 驱动，原地替换栈底视图（200ms 淡入）。
 * - push / pop：二级占位页从右滑入 260ms，返回向右滑出 260ms（OUT_CUBIC）。
 */
class ScreenRouter(private val container: FrameLayout) {
    private data class Entry(val route: AppRoute?, val tag: String?, val screen: Screen)

    private val stack = mutableListOf<Entry>()
    var onStackChanged: (() -> Unit)? = null
    var onChromeChanged: (() -> Unit)? = null
    private var revealGeneration: Int = 0

    val depth: Int get() = stack.size
    val baseRoute: AppRoute? get() = stack.firstOrNull()?.route
    val topRoute: AppRoute? get() = stack.lastOrNull()?.route
    val topTag: String? get() = stack.lastOrNull()?.tag
    val topScreen: Screen? get() = stack.lastOrNull()?.screen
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

    fun push(route: AppRoute?, screen: Screen, tag: String? = null) {
        revealGeneration++
        val view = screen.rootView
        val width = if (container.width > 0) container.width else container.context.dp(DESIGN_WIDTH_DP)
        view.animate().cancel()
        view.translationX = width.toFloat()
        container.addView(view, matchParent())
        stack.add(Entry(route, tag, screen))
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
        val width = if (container.width > 0) container.width else container.context.dp(DESIGN_WIDTH_DP)
        view.animate().cancel()
        view.animate()
            .translationX(width.toFloat())
            .setDuration(SLIDE_MS)
            .setInterpolator(EASE_OUT_CUBIC)
            .withEndAction { container.removeView(view) }
            .start()
        revealLower(RevealTrigger.BACK_POP)
        return true
    }

    fun finishFlowToTag(targetTag: String?): Boolean {
        val index = stack.indexOfLast { it.tag == targetTag }
        if (index < 0 || index >= stack.size - 1) return false
        revealGeneration++
        val removedViews = mutableListOf<View>()
        while (stack.size - 1 > index) {
            val removed = stack.removeAt(stack.lastIndex)
            removed.screen.onDispose()
            removedViews.add(removed.screen.rootView)
        }
        val width = if (container.width > 0) container.width else container.context.dp(DESIGN_WIDTH_DP)
        removedViews.asReversed().forEach { view ->
            blockSlidingTouches(view)
            view.animate().cancel()
            view.animate()
                .translationX(width.toFloat())
                .setDuration(SLIDE_MS)
                .setInterpolator(EASE_OUT_CUBIC)
                .withEndAction { container.removeView(view) }
                .start()
        }
        revealLower(RevealTrigger.BACK_FINISH_FLOW)
        return true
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
        stack.forEach { entry ->
            if (seen.add(entry.screen)) entry.screen.onDispose()
        }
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
        const val SLIDE_MS: Long = 260L
        const val FADE_MS: Long = 200L
        private const val DESIGN_WIDTH_DP: Int = 390
        private val EASE_OUT_CUBIC = PathInterpolator(0.215f, 0.61f, 0.355f, 1f)
    }
}
