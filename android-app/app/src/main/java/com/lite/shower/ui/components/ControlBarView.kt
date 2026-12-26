package com.lite.shower.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import com.lite.shower.ui.screens.FixLogic

enum class ControlBarMode { IDLE, TRANSITION, RUNNING, RESULT }

/**
 * 底部启停控制栏（Comp/ControlBar 4:33 / Transition 9:2703 / Running 9:2088）。
 * - Idle：左 96×52 浅灰胶囊「切换设备」+ 右 250×52 深轨「开始热水」，间距 12，总宽 358。
 * - Transition / Running：合并单轨 358×52（1dp dark/border 描边）+ 右段 144×44 圆角 22 砖红「结束热水」。
 * - Result：左小胶囊（默认 120）+ 右深底主胶囊（默认 226），用于 23/25 结果页。
 * 红线：合并态右段「结束热水」永远 isEnabled=true / isClickable=true，不受左段加载态影响。
 */
class ControlBarView(context: Context) : FrameLayout(context) {

    var mode: ControlBarMode = ControlBarMode.IDLE
        private set
    var hasDefaultDevice: Boolean = true
        private set

    var onSwitchDevice: (() -> Unit)? = null
    var onStartClick: (() -> Unit)? = null
    var onEndClick: (() -> Unit)? = null
    var onResultLeftClick: (() -> Unit)? = null
    var onResultRightClick: (() -> Unit)? = null

    private val dockContainer: FrameLayout = FrameLayout(context)
    private val leftSlotView: FrameLayout = FrameLayout(context)
    val leftPillView: AppCompatTextView = AppCompatTextView(context)
    val trackView: FrameLayout = FrameLayout(context)
    val trackMainLabel: AppCompatTextView = AppCompatTextView(context)
    private val leftSegmentView: FrameLayout = FrameLayout(context)
    private val statusDotView: View = View(context)
    val stageTextView: AppCompatTextView = AppCompatTextView(context)
    val timerTextView: AppCompatTextView = AppCompatTextView(context)
    val endButtonView: AppCompatTextView = AppCompatTextView(context)
    private val leftSegmentTextLp: LayoutParams by lazy {
        timerTextView.layoutParams as LayoutParams
    }

    private var transitionStageText: CharSequence = "正在检查设备与定位"
    private var endButtonLabel: CharSequence = "结束热水"
    private var resultLeftLabel: CharSequence = "查看处理说明"
    private var resultRightLabel: CharSequence = "返回主页"
    private var resultLeftWidthDp: Int = DesignTokens.CONTROL_BAR_RESULT_LEFT_WIDTH
    private var resultRightWidthDp: Int = DesignTokens.CONTROL_BAR_RESULT_RIGHT_WIDTH
    private var idleStartLabel: CharSequence = "开始热水"
    private var idleDisabledLabel: CharSequence = "请先添加设备"
    private var switchLabel: CharSequence = "切换设备"

    private var animator: ValueAnimator? = null

    init {
        val dockH = context.dp(DesignTokens.CONTROL_BAR_HEIGHT)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dockH)
        addView(dockContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        leftPillView.apply {
            gravity = Gravity.CENTER
            textSize = DesignTokens.CONTROL_BAR_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            if (resources.configuration.fontScale > 1f) {
                TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    this, context.dp(10), context.dp(DesignTokens.CONTROL_BAR_TEXT_SIZE.toInt()), context.dp(1),
                    android.util.TypedValue.COMPLEX_UNIT_PX
                )
                TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON_SM))
            }
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON_SM * resources.configuration.fontScale))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (mode == ControlBarMode.RESULT) onResultLeftClick?.invoke() else onSwitchDevice?.invoke()
            }
        }
        leftSlotView.addView(leftPillView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        dockContainer.addView(leftSlotView, LayoutParams(context.dp(DesignTokens.CONTROL_BAR_LEFT_WIDTH), LayoutParams.MATCH_PARENT).apply {
            gravity = Gravity.CENTER_VERTICAL
        })

        trackMainLabel.apply {
            gravity = Gravity.CENTER
            textSize = DesignTokens.CONTROL_BAR_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON_SM * resources.configuration.fontScale))
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        trackView.addView(trackMainLabel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        stageTextView.apply {
            gravity = Gravity.CENTER_VERTICAL
            textSize = DesignTokens.CONTROL_BAR_STAGE_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 2
        }
        timerTextView.apply {
            gravity = Gravity.CENTER_VERTICAL
            textSize = DesignTokens.CONTROL_BAR_TIMER_TEXT_SIZE
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            maxLines = 1
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.CONTROL_BAR_TIMER_LINE_HEIGHT * resources.configuration.fontScale))
        }
        statusDotView.background = GradientDrawable().apply { shape = GradientDrawable.OVAL }

        leftSegmentView.apply {
            val dotSize = context.dp(DesignTokens.CONTROL_BAR_DOT_SIZE)
            addView(statusDotView, LayoutParams(dotSize, dotSize).apply {
                leftMargin = context.dp(DesignTokens.CONTROL_BAR_DOT_MARGIN_START)
                topMargin = (context.dp(DesignTokens.CONTROL_BAR_HEIGHT) - dotSize) / 2
            })
            val textLeft = context.dp(DesignTokens.CONTROL_BAR_DOT_MARGIN_START + DesignTokens.CONTROL_BAR_DOT_SIZE + DesignTokens.CONTROL_BAR_TEXT_GAP_DOT)
            val textW = context.dp(DesignTokens.CONTROL_BAR_LEFT_SEGMENT_WIDTH) - textLeft - context.dp(DesignTokens.SPACING_CARD_INNER)
            val lp = LayoutParams(textW, LayoutParams.WRAP_CONTENT).apply {
                leftMargin = textLeft
                gravity = Gravity.CENTER_VERTICAL
            }
            addView(timerTextView, lp)
            addView(stageTextView, lp)
        }
        trackView.addView(leftSegmentView, LayoutParams(context.dp(DesignTokens.CONTROL_BAR_LEFT_SEGMENT_WIDTH), LayoutParams.MATCH_PARENT))

        endButtonView.apply {
            gravity = Gravity.CENTER
            textSize = DesignTokens.CONTROL_BAR_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON_SM * resources.configuration.fontScale))
            isEnabled = true
            isClickable = true
            isFocusable = true
            minHeight = context.dp(DesignTokens.CONTROL_BAR_END_HEIGHT)
            minimumHeight = minHeight
            setOnClickListener { onEndClick?.invoke() }
        }
        val endSlot = FrameLayout(context)
        endSlot.addView(endButtonView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        trackView.addView(endSlot, LayoutParams(context.dp(DesignTokens.CONTROL_BAR_END_WIDTH), LayoutParams.MATCH_PARENT, Gravity.END).apply {
            marginEnd = context.dp(DesignTokens.CONTROL_BAR_END_INSET)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        })
        trackView.setOnClickListener {
            if (mode == ControlBarMode.RESULT) onResultRightClick?.invoke() else onStartClick?.invoke()
        }
        dockContainer.addView(trackView, LayoutParams(context.dp(DesignTokens.CONTROL_BAR_RIGHT_WIDTH), LayoutParams.MATCH_PARENT))

        bindPalette { p -> renderPalette(p) }
        applyModeLayout(animate = false)
    }

    fun setIdleState(
        hasDevice: Boolean = hasDefaultDevice,
        switchText: CharSequence = switchLabel,
        startText: CharSequence = idleStartLabel,
        noDeviceText: CharSequence = idleDisabledLabel,
        animate: Boolean = true
    ) {
        hasDefaultDevice = hasDevice
        switchLabel = switchText
        idleStartLabel = startText
        idleDisabledLabel = noDeviceText
        transitionTo(ControlBarMode.IDLE, animate)
    }

    fun showTransition(stageText: CharSequence, animate: Boolean = true) {
        transitionStageText = stageText
        stageTextView.text = stageText
        transitionTo(ControlBarMode.TRANSITION, animate)
    }

    fun showRunning(elapsedMs: Long, animate: Boolean = false) {
        timerTextView.text = formatElapsed(elapsedMs)
        transitionTo(ControlBarMode.RUNNING, animate)
    }

    fun showResult(
        leftText: CharSequence,
        rightText: CharSequence,
        leftWidthDp: Int = DesignTokens.CONTROL_BAR_RESULT_LEFT_WIDTH,
        rightWidthDp: Int = DesignTokens.CONTROL_BAR_RESULT_RIGHT_WIDTH,
        animate: Boolean = false
    ) {
        resultLeftLabel = leftText
        resultRightLabel = rightText
        resultLeftWidthDp = leftWidthDp
        resultRightWidthDp = rightWidthDp
        transitionTo(ControlBarMode.RESULT, animate)
    }

    fun updateTimer(elapsedMs: Long) {
        if (mode == ControlBarMode.RUNNING) { val text = formatElapsed(elapsedMs); if (timerTextView.text.toString() != text) timerTextView.text = text }
    }

    private fun transitionTo(newMode: ControlBarMode, animate: Boolean) {
        val oldMode = mode
        mode = newMode
        if (!animate || oldMode == newMode || !isAttachedToWindow) {
            applyModeLayout(animate = false)
        } else {
            animateModeChange()
        }
        renderPalette(ThemeManager.current)
    }

    private fun animateModeChange() {
        animator?.cancel()
        val fromLeftW = leftPillView.layoutParams.width.toFloat()
        val fromLeftAlpha = leftPillView.alpha
        val fromTrackLeft = (trackView.layoutParams as LayoutParams).leftMargin.toFloat()
        val fromTrackW = trackView.layoutParams.width.toFloat()

        val toLeftW = targetLeftWidthPx().toFloat()
        val toLeftAlpha = if (mode == ControlBarMode.IDLE || mode == ControlBarMode.RESULT) 1f else 0f
        val toTrackLeft = targetTrackLeftPx().toFloat()
        val toTrackW = targetTrackWidthPx().toFloat()

        val av = ValueAnimator.ofFloat(0f, 1f)
        av.duration = DesignTokens.CONTROL_BAR_ANIM_DURATION_MS
        av.interpolator = PathInterpolator(
            DesignTokens.CONTROL_BAR_INTERPOLATOR_X1,
            DesignTokens.CONTROL_BAR_INTERPOLATOR_Y1,
            DesignTokens.CONTROL_BAR_INTERPOLATOR_X2,
            DesignTokens.CONTROL_BAR_INTERPOLATOR_Y2
        )
        av.addUpdateListener { anim ->
            val t = anim.animatedValue as Float
            applyCapsuleGeometry(
                leftW = (fromLeftW + (toLeftW - fromLeftW) * t).toInt(),
                leftAlpha = fromLeftAlpha + (toLeftAlpha - fromLeftAlpha) * t,
                trackLeft = (fromTrackLeft + (toTrackLeft - fromTrackLeft) * t).toInt(),
                trackW = (fromTrackW + (toTrackW - fromTrackW) * t).toInt()
            )
        }
        animator = av
        av.start()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (animator?.isRunning != true) {
            val geo = currentGeometry()
            val alpha = if (mode == ControlBarMode.IDLE || mode == ControlBarMode.RESULT) 1f else 0f
            applyCapsuleGeometry(geo.leftWidthPx, alpha, geo.trackLeftPx, geo.trackWidthPx)
        }
    }

    private fun dockContentWidthPx(): Int {
        if (dockContainer.width > 0) return dockContainer.width
        if (width > 0) return width
        val parentView = parent as? View
        if (parentView != null && parentView.width > 0) return parentView.width
        return context.dp(DesignTokens.WIDTH_PAGE_CONTENT)
    }

    private fun currentGeometry(): FixLogic.ControlBarGeometry = FixLogic.controlBarGeometry(
        containerWidthPx = dockContentWidthPx(),
        mode = mode,
        density = resources.displayMetrics.density,
        resultLeftWidthDp = resultLeftWidthDp,
        resultRightWidthDp = resultRightWidthDp
    )

    private fun targetLeftWidthPx(): Int = currentGeometry().leftWidthPx

    private fun targetTrackLeftPx(): Int = currentGeometry().trackLeftPx

    private fun targetTrackWidthPx(): Int = currentGeometry().trackWidthPx

    private fun applyLeftSegmentWidth(trackW: Int) {
        val maxSegW = (trackW - context.dp(DesignTokens.CONTROL_BAR_END_WIDTH + DesignTokens.CONTROL_BAR_END_INSET)).coerceAtLeast(0)
        val segW = context.dp(DesignTokens.CONTROL_BAR_LEFT_SEGMENT_WIDTH).coerceAtMost(maxSegW)
        val segLp = leftSegmentView.layoutParams as LayoutParams
        if (segLp.width != segW) {
            segLp.width = segW
            leftSegmentView.layoutParams = segLp
        }
        val textLeft = context.dp(DesignTokens.CONTROL_BAR_DOT_MARGIN_START + DesignTokens.CONTROL_BAR_DOT_SIZE + DesignTokens.CONTROL_BAR_TEXT_GAP_DOT)
        val textW = (segW - textLeft - context.dp(DesignTokens.SPACING_CARD_INNER)).coerceAtLeast(0)
        if (leftSegmentTextLp.width != textW) {
            leftSegmentTextLp.width = textW
            timerTextView.layoutParams = leftSegmentTextLp
            stageTextView.layoutParams = leftSegmentTextLp
        }
    }

    private fun applyModeLayout(animate: Boolean) {
        animator?.cancel()
        animator = null
        leftPillView.text = if (mode == ControlBarMode.RESULT) resultLeftLabel else switchLabel
        trackMainLabel.text = when {
            mode == ControlBarMode.RESULT -> resultRightLabel
            !hasDefaultDevice -> idleDisabledLabel
            else -> idleStartLabel
        }
        endButtonView.text = endButtonLabel
        applyCapsuleGeometry(targetLeftWidthPx(), if (mode == ControlBarMode.TRANSITION || mode == ControlBarMode.RUNNING) 0f else 1f, targetTrackLeftPx(), targetTrackWidthPx())
    }

    private fun applyCapsuleGeometry(leftW: Int, leftAlpha: Float, trackLeft: Int, trackW: Int) {
        val minPillH = context.dp(DesignTokens.CONTROL_BAR_HEIGHT)
        val slotLp = leftSlotView.layoutParams as LayoutParams
        if (slotLp.width != leftW) {
            slotLp.width = leftW
            leftSlotView.layoutParams = slotLp
        }
        leftSlotView.clipChildren = false
        leftPillView.minimumWidth = leftW
        leftPillView.minimumHeight = minPillH
        leftPillView.alpha = leftAlpha
        leftPillView.isClickable = isLeftPillClickable(mode, leftW, leftAlpha)
        leftSlotView.visibility = if (leftW == 0) View.GONE else View.VISIBLE

        val tlp = trackView.layoutParams as LayoutParams
        if (tlp.width != trackW || tlp.leftMargin != trackLeft || tlp.height != LayoutParams.WRAP_CONTENT) {
            tlp.width = trackW
            tlp.height = LayoutParams.WRAP_CONTENT
            tlp.leftMargin = trackLeft
            trackView.layoutParams = tlp
        }
        trackView.minimumHeight = minPillH
        applyLeftSegmentWidth(trackW)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minH = context.dp(DesignTokens.CONTROL_BAR_HEIGHT)
        val targetH = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(minH)
        } else {
            measuredHeight.coerceAtLeast(minH)
        }
        setMeasuredDimension(measuredWidth, targetH)
    }

    private fun ensureEndAlwaysAvailable() {
        endButtonView.isEnabled = true
        endButtonView.isClickable = true
        endButtonView.isFocusable = true
    }

    fun renderPalette(p: ThemePalette) {
        val radius = context.dp(DesignTokens.RADIUS_CAPSULE).toFloat()
        leftPillView.setTextColor(p.textBody)
        leftPillView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(p.surfaceSubtle)
        }

        val merged = mode == ControlBarMode.TRANSITION || mode == ControlBarMode.RUNNING
        val strokePx = if (merged) context.dp(DesignTokens.CONTROL_BAR_TRACK_STROKE) else 0
        val trackBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(p.controlTrack)
            if (strokePx > 0) setStroke(strokePx, p.darkBorder)
        }
        trackView.background = trackBg
        trackMainLabel.setTextColor(if (!hasDefaultDevice && mode == ControlBarMode.IDLE) p.textDisabled else p.onControlTrack)
        trackView.isClickable = when (mode) {
            ControlBarMode.RESULT -> true
            ControlBarMode.IDLE -> hasDefaultDevice
            else -> false
        }
        trackView.alpha = if (mode == ControlBarMode.IDLE && !hasDefaultDevice) 0.85f else 1f

        stageTextView.setTextColor(p.onControlTrack)
        timerTextView.setTextColor(p.onControlTrack)
        (statusDotView.background as? GradientDrawable)?.setColor(p.sage)
        leftSegmentView.visibility = if (merged) View.VISIBLE else View.GONE
        trackMainLabel.visibility = if (merged) View.GONE else View.VISIBLE
        timerTextView.visibility = if (mode == ControlBarMode.RUNNING) View.VISIBLE else View.GONE
        stageTextView.visibility = if (mode == ControlBarMode.TRANSITION) View.VISIBLE else View.GONE

        endButtonView.visibility = if (merged) View.VISIBLE else View.GONE
        endButtonView.setTextColor(p.onDanger)
        val endRadius = context.dp(DesignTokens.CONTROL_BAR_END_RADIUS).toFloat()
        val endContent = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = endRadius
            setColor(p.danger)
        }
        endButtonView.background = RippleDrawable(ColorStateList.valueOf(withAlpha(p.brandPressed, 0.18f)), endContent, null)
        ensureEndAlwaysAvailable()
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255f).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureEndAlwaysAvailable()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    companion object {
        internal fun isLeftPillClickable(mode: ControlBarMode, leftW: Int, leftAlpha: Float): Boolean =
            (mode == ControlBarMode.IDLE || mode == ControlBarMode.RESULT) && leftW > 0 && leftAlpha > 0.5f

        fun formatElapsed(elapsedMs: Long): String {
            val totalSec = (elapsedMs.coerceAtLeast(0L)) / 1000L
            val hours = totalSec / 3600L
            val min = (totalSec % 3600L) / 60L
            val sec = totalSec % 60L
            return if (hours > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", hours, min, sec)
            else String.format(java.util.Locale.US, "%02d:%02d", min, sec)
        }
    }
}
