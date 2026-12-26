package com.lite.shower.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.PathInterpolator
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

enum class SwitchState { OFF, ON, CHECKING, DISABLED }

/**
 * 公共开关基础控件（母版 37:1438）：视觉轨道 46×28、圆角 14、1dp borderStrong 描边，
 * 滑块 24×24 恒绑 onDarkPrimary（暗色 mode 下的浅主色 #F2F1ED，两主题恒浅）+ 1dp borderStrong 描边。
 * 外层触控热区 >= 48×48dp；默认 OFF，不持久化、不记忆。
 * 组件只暴露 setChecked / setChecking / setDisabled 与 onToggleRequest，风控 fail-closed 由调用层决定。
 */
class UiSwitchView(context: Context) : View(context) {
    var switchState: SwitchState = SwitchState.OFF
        private set
    var onToggleRequest: ((Boolean) -> Unit)? = null

    private var checkedValue: Boolean = false
    private var animProgress: Float = 0f
    private var animator: ValueAnimator? = null
    private var currentPalette: ThemePalette? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackRect = RectF()
    private val thumbRect = RectF()

    val isChecked: Boolean get() = checkedValue
    val trackWidthForSelfCheck: Int get() = trackRect.width().toInt()
    val trackHeightForSelfCheck: Int get() = trackRect.height().toInt()
    val thumbWidthForSelfCheck: Int get() = thumbRect.width().toInt()
    val thumbHeightForSelfCheck: Int get() = thumbRect.height().toInt()
    val trackCornerRadiusForSelfCheck: Float get() = context.dp(DesignTokens.SWITCH_TRACK_RADIUS).toFloat()
    val strokeWidthForSelfCheck: Float get() = context.dp(DesignTokens.SWITCH_STROKE).toFloat()

    init {
        val touch = context.dp(DesignTokens.SWITCH_TOUCH_TARGET)
        minimumWidth = touch
        minimumHeight = touch
        isFocusable = true
        contentDescription = "使用积分抵扣"
        layoutParams = android.view.ViewGroup.LayoutParams(touch, touch)
        super.setOnClickListener {
            if (switchState == SwitchState.OFF || switchState == SwitchState.ON) {
                onToggleRequest?.invoke(!checkedValue)
            }
        }
        bindPalette { p ->
            currentPalette = p
            invalidate()
        }
        refreshInteractionState()
    }

    override fun setOnClickListener(l: OnClickListener?) {
        super.setOnClickListener {
            if (switchState == SwitchState.OFF || switchState == SwitchState.ON) {
                if (l != null) l.onClick(this) else onToggleRequest?.invoke(!checkedValue)
            }
        }
    }

    fun setChecked(checked: Boolean, animate: Boolean = true): UiSwitchView {
        checkedValue = checked
        switchState = if (checked) SwitchState.ON else SwitchState.OFF
        refreshInteractionState()
        startProgressAnimation(if (checked) 1f else 0f, animate)
        return this
    }

    fun setChecking(): UiSwitchView {
        cancelAnimator()
        switchState = SwitchState.CHECKING
        refreshInteractionState()
        invalidate()
        return this
    }

    fun setDisabled(): UiSwitchView {
        cancelAnimator()
        switchState = SwitchState.DISABLED
        refreshInteractionState()
        invalidate()
        return this
    }

    private fun refreshInteractionState() {
        val interactive = switchState == SwitchState.OFF || switchState == SwitchState.ON
        super.setClickable(interactive)
        isEnabled = interactive
        isFocusable = interactive
    }

    override fun setClickable(clickable: Boolean) {
        super.setClickable(if (switchState == SwitchState.OFF || switchState == SwitchState.ON) clickable else false)
    }

    private fun startProgressAnimation(target: Float, animate: Boolean) {
        cancelAnimator()
        if (!animate || !isAttachedToWindow) {
            animProgress = target
            invalidate()
            return
        }
        val av = ValueAnimator.ofFloat(animProgress, target).apply {
            duration = DesignTokens.SWITCH_ANIM_DURATION_MS
            interpolator = PathInterpolator(
                DesignTokens.CONTROL_BAR_INTERPOLATOR_X1,
                DesignTokens.CONTROL_BAR_INTERPOLATOR_Y1,
                DesignTokens.CONTROL_BAR_INTERPOLATOR_X2,
                DesignTokens.CONTROL_BAR_INTERPOLATOR_Y2
            )
            addUpdateListener {
                animProgress = it.animatedValue as Float
                invalidate()
            }
        }
        animator = av
        av.start()
    }

    private fun cancelAnimator() {
        animator?.cancel()
        animator = null
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val touch = context.dp(DesignTokens.SWITCH_TOUCH_TARGET)
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else {
            touch
        }
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            touch
        }
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = currentPalette ?: return
        val trackW = context.dp(DesignTokens.SWITCH_TRACK_WIDTH).toFloat()
        val trackH = context.dp(DesignTokens.SWITCH_TRACK_HEIGHT).toFloat()
        val left = (width - trackW) / 2f
        val top = (height - trackH) / 2f
        trackRect.set(left, top, left + trackW, top + trackH)
        val trackRadius = context.dp(DesignTokens.SWITCH_TRACK_RADIUS).toFloat()

        trackPaint.style = Paint.Style.FILL
        trackPaint.color = if (checkedValue) p.brand else p.surfaceSubtle
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackPaint)
        strokePaint.color = p.borderStrong
        strokePaint.strokeWidth = context.dp(DesignTokens.SWITCH_STROKE).toFloat()
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, strokePaint)

        val thumbSize = context.dp(DesignTokens.SWITCH_THUMB_SIZE).toFloat()
        val inset = context.dp(DesignTokens.SWITCH_THUMB_INSET).toFloat()
        val minX = left + inset
        val maxX = left + trackW - thumbSize - inset
        val thumbLeft = minX + (maxX - minX) * animProgress
        thumbRect.set(thumbLeft, top + inset, thumbLeft + thumbSize, top + inset + thumbSize)
        val thumbRadius = thumbSize / 2f
        thumbPaint.color = p.onDarkPrimary
        canvas.drawRoundRect(thumbRect, thumbRadius, thumbRadius, thumbPaint)
        canvas.drawRoundRect(thumbRect, thumbRadius, thumbRadius, strokePaint)
    }

    override fun onDetachedFromWindow() {
        cancelAnimator()
        super.onDetachedFromWindow()
    }
}
