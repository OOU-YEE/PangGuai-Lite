package com.lite.shower.ui.nav

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.dp
import kotlin.math.abs

/** 手势判定时的页面态：由接线层从 router + 门禁计算后传入，Policy 不触碰 Android 类型。 */
enum class NavSwipePageState {
    /** 栈底主页（depth==1 且 baseRoute==HOME，且无弹窗/流程占用）。 */
    HOME_BASE,
    /** 栈顶为 SLIDE_LEFT 进入的二级页（depth>1，且无弹窗/流程占用）。 */
    SECONDARY_LEFT,
    /** 主页栈底 SLIDE_RIGHT 右入的二级页（R5-D：depth>1 且 baseRoute==HOME，接线层再以 topTag 收紧为 29 登录页）。 */
    SECONDARY_RIGHT,
    /** 其余一切状态：流程页、弹窗期、多层栈顶非对应方向页等。 */
    OTHER
}

enum class NavSwipeAction {
    NONE,
    OPEN_SETTINGS,
    BACK,
    /** 右入页右滑返回（BACK 的镜像，语义同为返回上一层）。 */
    BACK_RIGHT
}

/** Token 换算后的像素阈值。 */
data class NavSwipeConfig(
    val minDistancePx: Float,
    val dominance: Float,
    val minVelocityPxPerSec: Float,
    val edgeGuardPx: Int
)

/**
 * 双向手势导航的纯决策（生产 / JVM 单测同源）。
 * - 主页栈底向右轻扫 -> OPEN_SETTINGS；
 * - 左入二级页向左轻扫 -> BACK（由接线层等价走 handleBack()）；
 * - 主页右入二级页向右轻扫 -> BACK_RIGHT（BACK 的镜像，由接线层等价走 handleBack()）；
 * - 其余方向/页面态 -> NONE；
 * - 边缘系统手势保留区（insets + edgeGuard）内起手整次放弃；多指、CANCEL 放弃；
 * - 单次手势最多触发一次。
 */
class NavSwipePolicy(private val config: NavSwipeConfig) {
    private var gestureActive: Boolean = false
    private var abandoned: Boolean = false
    private var consumed: Boolean = false

    /** 当前手势是否已放弃/已消费（跟手捕获前检查用）。 */
    val isAbandoned: Boolean get() = !gestureActive || abandoned || consumed

    fun onDown(
        x: Float,
        widthPx: Int,
        leftInsetPx: Int,
        rightInsetPx: Int,
        pointerCount: Int = 1
    ) {
        gestureActive = true
        consumed = false
        abandoned = pointerCount > 1 ||
            isEdgeReserved(x, widthPx, leftInsetPx, rightInsetPx, config.edgeGuardPx)
    }

    fun onMultiPointer() {
        if (gestureActive) abandoned = true
    }

    fun onCancel() {
        gestureActive = false
        abandoned = true
        consumed = true
    }

    /** 跟手已捕获：本手势不再走 R5-B 抬手判定。 */
    fun onCaptured() {
        consumed = true
    }

    fun decide(
        dx: Float,
        dy: Float,
        velocityX: Float,
        pageState: NavSwipePageState
    ): NavSwipeAction {
        if (!gestureActive || abandoned || consumed) return NavSwipeAction.NONE
        val action = evaluate(dx, dy, velocityX, pageState, config)
        if (action != NavSwipeAction.NONE) consumed = true
        return action
    }

    companion object {
        /** DOWN 落在左/右系统手势保留区（insets + edgeGuard）内 -> true。insets 缺失按 0，edgeGuard 仍生效。 */
        fun isEdgeReserved(
            downX: Float,
            widthPx: Int,
            leftInsetPx: Int,
            rightInsetPx: Int,
            edgeGuardPx: Int
        ): Boolean {
            if (widthPx <= 0) return false
            val leftReserved = leftInsetPx.coerceAtLeast(0) + edgeGuardPx
            val rightReserved = rightInsetPx.coerceAtLeast(0) + edgeGuardPx
            return downX < leftReserved || downX > widthPx - rightReserved
        }

        /** 单次判定的纯函数：位移/方向占优/速度三项门槛 + 方向与页面态分派。 */
        fun evaluate(
            dx: Float,
            dy: Float,
            velocityX: Float,
            pageState: NavSwipePageState,
            config: NavSwipeConfig
        ): NavSwipeAction {
            val absDx = abs(dx)
            val absDy = abs(dy)
            if (absDx < config.minDistancePx) return NavSwipeAction.NONE
            if (absDx <= absDy * config.dominance) return NavSwipeAction.NONE
            if (abs(velocityX) < config.minVelocityPxPerSec) return NavSwipeAction.NONE
            return when {
                dx > 0f && pageState == NavSwipePageState.HOME_BASE -> NavSwipeAction.OPEN_SETTINGS
                dx < 0f && pageState == NavSwipePageState.SECONDARY_LEFT -> NavSwipeAction.BACK
                dx > 0f && pageState == NavSwipePageState.SECONDARY_RIGHT -> NavSwipeAction.BACK_RIGHT
                else -> NavSwipeAction.NONE
            }
        }
    }
}

// ---- 跟手拖拽（R5-C）----

enum class NavDragDirection { OPEN_SETTINGS, BACK, /** 右入页右滑返回：BACK 的镜像（top 向右滑出、lower 自左视差归位）。 */ BACK_RIGHT }

/** 跟手拖拽 Token 换算后的配置。 */
data class NavDragConfig(
    val captureDistancePx: Float,
    val dominance: Float,
    val commitFraction: Float,
    val flingMinFraction: Float,
    val minVelocityPxPerSec: Float,
    val parallax: Float,
    val slideDurationMs: Long,
    val settleMinMs: Long
)

/** 拖拽帧：两层视图的纯 translationX 目标值（无缩放、无快照、无 clip；alpha 恒 1 防多层栈透底）。 */
data class DragFrame(
    val topTx: Float,
    val lowerTx: Float,
    val progress: Float
)

/** 松手裁决：commit=true 补完导航；否则弹回。remainingFraction 为完成剩余 / 弹回已拖比例。 */
data class Release(
    val commit: Boolean,
    val remainingFraction: Float
)

/**
 * 双向跟手拖拽的纯决策（生产 / JVM 单测同源）。
 * 层序恒定「新页在上、旧页在下」（与点按导航一致）：
 * - OPEN_SETTINGS：主页右滑，28（上层）自左拖入盖住主页，主页（下层）视差右移退让；
 * - BACK：左入二级页左滑，当前页（上层）跟手向左滑出，下层页自右视差归位（原路退回，与 R5-A 左出同向）；
 * - BACK_RIGHT：右入二级页右滑，当前页（上层）跟手向右滑出，下层页自左视差归位（原路退回，与 R5-A 右出同向）。
 * 下层页不做 alpha 提亮（多层栈会透出更底层内容），仅视差平移。
 */
object NavDragPolicy {
    /** 横向位移 >= 捕获阈值、横向占优、方向与页面态匹配 -> 捕获方向；否则 null（继续观测 / 降级）。 */
    fun captureDirection(
        dx: Float,
        dy: Float,
        pageState: NavSwipePageState,
        config: NavDragConfig
    ): NavDragDirection? {
        val absDx = abs(dx)
        val absDy = abs(dy)
        if (absDx < config.captureDistancePx) return null
        if (absDx <= absDy * config.dominance) return null
        return when {
            dx > 0f && pageState == NavSwipePageState.HOME_BASE -> NavDragDirection.OPEN_SETTINGS
            dx < 0f && pageState == NavSwipePageState.SECONDARY_LEFT -> NavDragDirection.BACK
            dx > 0f && pageState == NavSwipePageState.SECONDARY_RIGHT -> NavDragDirection.BACK_RIGHT
            else -> null
        }
    }

    /** 按位移 dx 求帧：拖拽距离钳制到 [0, width]。 */
    fun frame(dx: Float, widthPx: Int, direction: NavDragDirection, config: NavDragConfig): DragFrame {
        val w = widthPx.coerceAtLeast(1).toFloat()
        val dragX = when (direction) {
            NavDragDirection.OPEN_SETTINGS, NavDragDirection.BACK_RIGHT -> dx
            NavDragDirection.BACK -> -dx
        }.coerceIn(0f, w)
        return frameAt(dragX / w, widthPx, direction, config)
    }

    /** 按进度 p（钳制 [0,1]）求帧。top=上层页（视觉在前），lower=下层页。 */
    fun frameAt(progress: Float, widthPx: Int, direction: NavDragDirection, config: NavDragConfig): DragFrame {
        val w = widthPx.coerceAtLeast(1).toFloat()
        val p = progress.coerceIn(0f, 1f)
        val dragX = p * w
        return when (direction) {
            // 28（top）自左盖入：-w -> 0；主页（lower）视差右移：0 -> w*parallax
            NavDragDirection.OPEN_SETTINGS -> DragFrame(
                topTx = -w + dragX,
                lowerTx = dragX * config.parallax,
                progress = p
            )
            // 当前页（top）向左滑出：0 -> -w（与 R5-A 左出同向）；下层（lower）自右视差归位：w*parallax -> 0
            NavDragDirection.BACK -> DragFrame(
                topTx = -dragX,
                lowerTx = w * config.parallax * (1f - p),
                progress = p
            )
            // 右入页（top）向右滑出：0 -> +w（与 R5-A 右出同向）；下层（lower）自左视差归位：-w*parallax -> 0
            NavDragDirection.BACK_RIGHT -> DragFrame(
                topTx = dragX,
                lowerTx = -w * config.parallax * (1f - p),
                progress = p
            )
        }
    }

    /** 松手裁决：p >= commitFraction，或同向甩速 >= 门槛且 p >= flingMinFraction。 */
    fun release(
        progress: Float,
        velocityX: Float,
        direction: NavDragDirection,
        config: NavDragConfig
    ): Release {
        val p = progress.coerceIn(0f, 1f)
        val flingSameDirection = when (direction) {
            NavDragDirection.OPEN_SETTINGS -> velocityX >= config.minVelocityPxPerSec
            NavDragDirection.BACK -> velocityX <= -config.minVelocityPxPerSec
            NavDragDirection.BACK_RIGHT -> velocityX >= config.minVelocityPxPerSec
        }
        val commit = p >= config.commitFraction ||
            (flingSameDirection && p >= config.flingMinFraction)
        return Release(commit = commit, remainingFraction = if (commit) 1f - p else p)
    }

    /** 完成补完时长：剩余比例 × NAV_SLIDE_DURATION_MS（p=1 时为 0）。 */
    fun commitDurationMs(progress: Float, config: NavDragConfig): Long =
        ((1f - progress.coerceIn(0f, 1f)) * config.slideDurationMs).toLong()

    /** 弹回时长：已拖比例 × NAV_SLIDE_DURATION_MS，下限 NAV_DRAG_SETTLE_MIN_MS。 */
    fun abortDurationMs(progress: Float, config: NavDragConfig): Long =
        (progress.coerceIn(0f, 1f) * config.slideDurationMs).toLong().coerceAtLeast(config.settleMinMs)
}

/**
 * 一次跟手会话：持有真实 top/lower 两个 View 与完成/放弃回调。
 * 视图只做 translationX 变化（alpha 恒 1），文字全程 1:1 渲染。
 * onProgress（T12）：每帧按 DragFrame.progress 回调（含 settle 补完/弹回帧与 abort 归零帧），
 * 供接线层驱动 dock 跟手淡出；BACK / BACK_RIGHT 不传（默认 null）。
 */
class DragSession(
    val topView: View,
    val lowerView: View,
    private val onCommitAction: () -> Unit,
    private val onAbortAction: () -> Unit,
    private val onProgress: ((Float) -> Unit)? = null
) {
    internal fun applyFrame(frame: DragFrame) {
        topView.translationX = frame.topTx
        lowerView.translationX = frame.lowerTx
        onProgress?.invoke(frame.progress)
    }

    internal fun commit() = onCommitAction()

    internal fun abort() = onAbortAction()
}

/**
 * 观测/跟手宿主：原位替换 screenContainer。
 * - 观测期：只在 dispatchTouchEvent 中旁路观测，绝不拦截、绝不消费；
 * - 捕获期：横向位移达到捕获阈值且接线层返回 DragSession 后，onInterceptTouchEvent 返回 true 进入拖拽；
 *   拖拽期只更新两层真实 View 的 translationX（alpha 恒 1），松手用 ValueAnimator 补完或弹回；
 * - 竖滚优先：子视图 requestDisallowInterceptTouchEvent 后框架跳过 onInterceptTouchEvent，本轮不捕获；
 * - 动画期：新手势 DOWN 直接忽略；abortActiveGesture() 供 onPause 等中断路径立即复位。
 */
class NavSwipeContainer(
    context: Context,
    private val pageStateProvider: () -> NavSwipePageState,
    private val onNavSwipe: (NavSwipeAction) -> Unit,
    private val onDragStart: (NavDragDirection) -> DragSession?
) : FrameLayout(context) {

    private enum class DragState { IDLE, OBSERVING, DRAGGING, SETTLING }

    private val density: Float = resources.displayMetrics.density
    private val policy = NavSwipePolicy(
        NavSwipeConfig(
            minDistancePx = context.dp(DesignTokens.NAV_SWIPE_MIN_DISTANCE_DP).toFloat(),
            dominance = DesignTokens.NAV_SWIPE_DOMINANCE,
            minVelocityPxPerSec = DesignTokens.NAV_SWIPE_MIN_VELOCITY_DP_S * density,
            edgeGuardPx = context.dp(DesignTokens.NAV_SWIPE_EDGE_GUARD_DP)
        )
    )
    private val dragConfig = NavDragConfig(
        captureDistancePx = context.dp(DesignTokens.NAV_DRAG_CAPTURE_DP).toFloat(),
        dominance = DesignTokens.NAV_SWIPE_DOMINANCE,
        commitFraction = DesignTokens.NAV_DRAG_COMMIT_FRACTION,
        flingMinFraction = DesignTokens.NAV_DRAG_FLING_MIN_FRACTION,
        minVelocityPxPerSec = DesignTokens.NAV_SWIPE_MIN_VELOCITY_DP_S * density,
        parallax = DesignTokens.NAV_DRAG_PARALLAX,
        slideDurationMs = DesignTokens.NAV_SLIDE_DURATION_MS,
        settleMinMs = DesignTokens.NAV_DRAG_SETTLE_MIN_MS
    )

    private var state: DragState = DragState.IDLE
    private var velocityTracker: VelocityTracker? = null
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var gestureLeftInsetPx: Int = 0
    private var gestureRightInsetPx: Int = 0
    private var dragUnavailable: Boolean = false
    private var activeSession: DragSession? = null
    private var activeDirection: NavDragDirection? = null
    private var currentProgress: Float = 0f
    private var settlingAnimator: ValueAnimator? = null
    private var swallowGesture: Boolean = false

    /** 自定义 View 工具链构造约定；业务接线使用主构造传入页面态求值、动作回调与跟手回调。 */
    constructor(context: Context) : this(context, { NavSwipePageState.OTHER }, {}, { null })

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val gesture = insets.getInsets(WindowInsetsCompat.Type.systemGestures())
            gestureLeftInsetPx = gesture.left
            gestureRightInsetPx = gesture.right
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    override fun onDetachedFromWindow() {
        settlingAnimator?.cancel()
        settlingAnimator = null
        activeSession = null
        activeDirection = null
        currentProgress = 0f
        state = DragState.IDLE
        swallowGesture = false
        velocityTracker?.recycle()
        velocityTracker = null
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val action = ev.actionMasked
        if (state == DragState.SETTLING || swallowGesture) {
            if (action == MotionEvent.ACTION_DOWN) swallowGesture = true
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) swallowGesture = false
            return true
        }
        if (state == DragState.DRAGGING) {
            handleDragEvent(ev)
            return true
        }
        observeTouch(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (state == DragState.DRAGGING) return true
        if (state != DragState.OBSERVING) return false
        if (ev.actionMasked != MotionEvent.ACTION_MOVE) return false
        if (ev.pointerCount > 1) return false
        return tryStartDrag(ev.x - downX, ev.y - downY)
    }

    // 容器自身不处理点击（点击始终由子视图消费），此方法仅用于无子视图消费 DOWN 时尝试捕获跟手拖拽。
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (state == DragState.DRAGGING) return true
        if (state == DragState.OBSERVING) {
            // 无子视图消费 DOWN 时由容器自身承接后续 MOVE，在此尝试捕获。
            if (event.actionMasked == MotionEvent.ACTION_MOVE && event.pointerCount == 1) {
                tryStartDrag(event.x - downX, event.y - downY)
            }
            return true
        }
        return false
    }

    /** 中断安全（onPause 等）：立即按放弃复位，不留半开状态。 */
    fun abortActiveGesture() {
        val session = activeSession
        val direction = activeDirection
        settlingAnimator?.cancel()
        settlingAnimator = null
        if (session != null && direction != null) {
            session.applyFrame(NavDragPolicy.frameAt(0f, effectiveWidth(), direction, dragConfig))
        }
        activeSession = null
        activeDirection = null
        currentProgress = 0f
        state = DragState.IDLE
        swallowGesture = false
        dragUnavailable = false
        velocityTracker?.recycle()
        velocityTracker = null
        policy.onCancel()
        if (session != null) session.abort()
    }

    private fun effectiveWidth(): Int =
        if (width > 0) width else context.dp(DESIGN_WIDTH_DP)

    private fun observeTouch(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().also { it.addMovement(ev) }
                policy.onDown(
                    x = ev.x,
                    widthPx = effectiveWidth(),
                    leftInsetPx = gestureLeftInsetPx,
                    rightInsetPx = gestureRightInsetPx,
                    pointerCount = ev.pointerCount
                )
                dragUnavailable = false
                state = DragState.OBSERVING
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                velocityTracker?.addMovement(ev)
                policy.onMultiPointer()
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                if (ev.pointerCount > 1) policy.onMultiPointer()
            }
            MotionEvent.ACTION_UP -> {
                val velocityX = computeVelocityX(ev)
                val action = policy.decide(
                    dx = ev.x - downX,
                    dy = ev.y - downY,
                    velocityX = velocityX,
                    pageState = pageStateProvider()
                )
                state = DragState.IDLE
                if (action != NavSwipeAction.NONE) onNavSwipe(action)
            }
            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                policy.onCancel()
                state = DragState.IDLE
            }
        }
    }

    private fun tryStartDrag(dx: Float, dy: Float): Boolean {
        if (dragUnavailable || policy.isAbandoned) return false
        val direction = NavDragPolicy.captureDirection(dx, dy, pageStateProvider(), dragConfig) ?: return false
        val session = onDragStart(direction)
        if (session == null) {
            dragUnavailable = true
            return false
        }
        activeSession = session
        activeDirection = direction
        state = DragState.DRAGGING
        policy.onCaptured()
        applyDragFrame(dx)
        return true
    }

    private fun handleDragEvent(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                if (ev.pointerCount > 1) {
                    startSettle(commit = false)
                } else {
                    applyDragFrame(ev.x - downX)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                velocityTracker?.addMovement(ev)
                startSettle(commit = false)
            }
            MotionEvent.ACTION_UP -> {
                val velocityX = computeVelocityX(ev)
                val direction = activeDirection
                if (direction == null || activeSession == null) {
                    resetDragState()
                    return
                }
                val release = NavDragPolicy.release(currentProgress, velocityX, direction, dragConfig)
                startSettle(release.commit)
            }
            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                startSettle(commit = false)
            }
            else -> Unit
        }
    }

    private fun applyDragFrame(dx: Float) {
        val session = activeSession ?: return
        val direction = activeDirection ?: return
        val frame = NavDragPolicy.frame(dx, effectiveWidth(), direction, dragConfig)
        currentProgress = frame.progress
        session.applyFrame(frame)
    }

    private fun applyProgress(progress: Float) {
        val session = activeSession ?: return
        val direction = activeDirection ?: return
        val frame = NavDragPolicy.frameAt(progress, effectiveWidth(), direction, dragConfig)
        currentProgress = frame.progress
        session.applyFrame(frame)
    }

    private fun computeVelocityX(ev: MotionEvent): Float {
        val tracker = velocityTracker ?: return 0f
        velocityTracker = null
        tracker.addMovement(ev)
        tracker.computeCurrentVelocity(VELOCITY_UNITS_PER_SECOND)
        val vx = tracker.getXVelocity()
        tracker.recycle()
        return vx
    }

    private fun startSettle(commit: Boolean) {
        if (activeSession == null || activeDirection == null) {
            resetDragState()
            return
        }
        val start = currentProgress
        val target = if (commit) 1f else 0f
        val duration = if (commit) {
            NavDragPolicy.commitDurationMs(start, dragConfig)
        } else {
            NavDragPolicy.abortDurationMs(start, dragConfig)
        }
        state = DragState.SETTLING
        if (duration <= 0L) {
            applyProgress(target)
            finishSettle(commit)
            return
        }
        val animator = ValueAnimator.ofFloat(start, target)
        animator.duration = duration
        animator.interpolator = EASE_OUT_CUBIC
        animator.addUpdateListener { anim ->
            if (state == DragState.SETTLING) applyProgress(anim.animatedValue as Float)
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            private var handled = false
            override fun onAnimationEnd(animation: Animator) {
                if (handled) return
                handled = true
                if (state == DragState.SETTLING && settlingAnimator === animation) {
                    finishSettle(commit)
                }
            }
            override fun onAnimationCancel(animation: Animator) {
                handled = true
            }
        })
        settlingAnimator = animator
        animator.start()
    }

    private fun finishSettle(commit: Boolean) {
        val session = activeSession
        settlingAnimator = null
        if (session == null) {
            resetDragState()
            return
        }
        applyProgress(if (commit) 1f else 0f)
        activeSession = null
        activeDirection = null
        currentProgress = 0f
        state = DragState.IDLE
        if (commit) session.commit() else session.abort()
    }

    private fun resetDragState() {
        settlingAnimator?.cancel()
        settlingAnimator = null
        activeSession = null
        activeDirection = null
        currentProgress = 0f
        state = DragState.IDLE
    }

    companion object {
        private const val VELOCITY_UNITS_PER_SECOND = 1000
        private const val DESIGN_WIDTH_DP = 390
        private val EASE_OUT_CUBIC = PathInterpolator(
            DesignTokens.NAV_EASE_X1,
            DesignTokens.NAV_EASE_Y1,
            DesignTokens.NAV_EASE_X2,
            DesignTokens.NAV_EASE_Y2
        )
    }
}
