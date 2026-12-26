package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

enum class StatusTone { SAGE, WARNING, DANGER, NEUTRAL }

/**
 * 状态胶囊：圆点 + 文字；底绑 sageSoft / warningSoft / dangerSoft / surfaceSubtle，字绑 textBody / dangerText。
 * 高度 >= 28dp（徽章 >= 16dp 且文字最低 12sp 防截断）。
 */
class StatusPillView(context: Context) : LinearLayout(context) {
    val dotView: View = View(context)
    val labelView: AppCompatTextView = AppCompatTextView(context)
    private var tone: StatusTone = StatusTone.SAGE
    private var compact: Boolean = false
    var appliedCornerRadiusPx: Int = 0
        private set

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        applyCompactLayoutParams()
        val dotSize = context.dp(DesignTokens.STATUS_PILL_DOT_SIZE)
        addView(dotView, LayoutParams(dotSize, dotSize))
        labelView.apply {
            textSize = DesignTokens.STATUS_PILL_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            minimumHeight = context.dp(DesignTokens.STATUS_PILL_BADGE_MIN_HEIGHT)
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.STATUS_PILL_LINE_HEIGHT * resources.configuration.fontScale))
        }
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(DesignTokens.STATUS_PILL_DOT_GAP)
        })
        bindPalette { p -> applyPalette(p) }
    }

    fun setStatus(t: StatusTone, text: CharSequence): StatusPillView {
        tone = t
        labelView.text = text
        applyPalette(ThemeManager.current)
        return this
    }

    /** compact 变体支持文字槽位指定（如积分卡状态胶囊绑 textBody）；默认行为不变。 */
    var labelColorSlot: ((ThemePalette) -> Int)? = null
        set(value) {
            field = value
            applyPalette(ThemeManager.current)
        }

    fun setCompact(enabled: Boolean): StatusPillView {
        compact = enabled
        applyCompactLayoutParams()
        applyPalette(ThemeManager.current)
        return this
    }

    private fun applyCompactLayoutParams() {
        val px = context.dp(DesignTokens.STATUS_PILL_PAD_X)
        val padV = if (compact) context.dp(2) else context.dp(4)
        setPadding(px, padV, px, padV)
        val minH = if (compact) DesignTokens.STATUS_PILL_COMPACT_HEIGHT else DesignTokens.STATUS_PILL_MIN_HEIGHT
        minimumHeight = context.dp(minH)
        (layoutParams as? MarginLayoutParams)?.let { lp ->
            lp.height = context.dp(minH)
            layoutParams = lp
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minH = context.dp(if (compact) DesignTokens.STATUS_PILL_COMPACT_HEIGHT else DesignTokens.STATUS_PILL_MIN_HEIGHT)
        val h = measuredHeight.coerceAtLeast(minH)
        if (h != measuredHeight) setMeasuredDimension(measuredWidth, h)
    }

    fun applyPalette(p: ThemePalette) {
        val bgColor = when (tone) {
            StatusTone.SAGE -> p.sageSoft
            StatusTone.WARNING -> p.warningSoft
            StatusTone.DANGER -> p.dangerSoft
            StatusTone.NEUTRAL -> p.surfaceSubtle
        }
        val dotColor = when (tone) {
            StatusTone.SAGE -> p.sage
            StatusTone.WARNING -> p.warningDot
            StatusTone.DANGER -> p.danger
            StatusTone.NEUTRAL -> p.textMuted
        }
        val fgColor = when (tone) {
            StatusTone.DANGER -> p.dangerText
            else -> p.textBody
        }
        val radius = context.dp(if (compact) DesignTokens.STATUS_PILL_COMPACT_RADIUS else DesignTokens.STATUS_PILL_RADIUS)
        appliedCornerRadiusPx = radius
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius.toFloat()
            setColor(bgColor)
        }
        dotView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }
        labelView.setTextColor(labelColorSlot?.invoke(p) ?: fgColor)
    }
}

/**
 * 中性提示点（默认 p.textMuted，也可指定 sage 槽位）。
 */
class NeutralDotView(context: Context) : View(context) {
    private var useSage: Boolean = false

    init {
        val s = context.dp(DesignTokens.STATUS_DOT_NEUTRAL_SIZE)
        layoutParams = android.widget.LinearLayout.LayoutParams(s, s)
        minimumWidth = s
        minimumHeight = s
        bindPalette { p -> applyPalette(p) }
    }

    fun setSageStyle(sage: Boolean) {
        useSage = sage
        applyPalette(ThemeManager.current)
    }

    fun applyPalette(p: ThemePalette) {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (useSage) p.sage else p.textMuted)
        }
    }
}

/**
 * 3 步节点指示器（预检链用）：步骤圆标 22×22 + 连接线 + 下方文案。
 * 已完成：sageSoft 底 + sage 小点，文案 textBody；进行中：sage 实心，文案 textPrimary；未进行：surfaceSubtle 底，文案 textMuted。
 */
class StepIndicatorView(context: Context) : LinearLayout(context) {
    private var steps: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var completedThrough: Int = -1
    private var renderedLabels: List<AppCompatTextView> = emptyList()
    private var renderedConnectors: List<View> = emptyList()
    private var renderedCircles: List<View> = emptyList()
    private var renderedDots: List<View> = emptyList()

    init {
        orientation = HORIZONTAL
        gravity = Gravity.TOP
        bindPalette { p -> renderPalette(p) }
    }

    fun setSteps(labels: List<String>, activeIndex: Int, completedCount: Int = activeIndex): StepIndicatorView {
        steps = labels
        currentIndex = activeIndex
        completedThrough = completedCount - 1
        rebuild()
        applyCurrentPalette()
        return this
    }

    private fun rebuild() {
        removeAllViews()
        val labels = mutableListOf<AppCompatTextView>()
        val connectors = mutableListOf<View>()
        val circles = mutableListOf<View>()
        val dots = mutableListOf<View>()
        steps.forEachIndexed { idx, label ->
            val item = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            val circleSize = context.dp(DesignTokens.STEP_NODE_SIZE)
            val circleFrame = FrameLayout(context)
            val dotSize = context.dp(DesignTokens.STEP_NODE_DOT_SIZE)
            val dotView = View(context)
            circleFrame.addView(dotView, FrameLayout.LayoutParams(dotSize, dotSize, Gravity.CENTER))
            circles.add(circleFrame)
            dots.add(dotView)
            item.addView(circleFrame, LinearLayout.LayoutParams(circleSize, circleSize))

            val tv = AppCompatTextView(context).apply {
                text = label
                textSize = DesignTokens.STEP_LABEL_TEXT_SIZE
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 2
                TextViewCompat.setLineHeight(this, context.dp(DesignTokens.STEP_LABEL_LINE_HEIGHT * resources.configuration.fontScale))
            }
            labels.add(tv)
            item.addView(tv, LinearLayout.LayoutParams(context.dp(STEP_ITEM_TEXT_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.STEP_ITEM_GAP)
            })
            addView(item, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            if (idx < steps.lastIndex) {
                val conn = View(context)
                connectors.add(conn)
                addView(conn, LinearLayout.LayoutParams(context.dp(DesignTokens.STEP_CONNECTOR_MIN_WIDTH), context.dp(DesignTokens.STEP_CONNECTOR_HEIGHT)).apply {
                    topMargin = context.dp(DesignTokens.STEP_NODE_SIZE / 2 - 1)
                    marginStart = context.dp(4)
                    marginEnd = context.dp(4)
                })
            }
        }
        renderedLabels = labels
        renderedConnectors = connectors
        renderedCircles = circles
        renderedDots = dots
    }

    private fun applyCurrentPalette() {
        renderPalette(ThemeManager.current)
    }

    private fun renderPalette(p: ThemePalette) {
        renderedLabels.forEachIndexed { idx, tv ->
            tv.setTextColor(when {
                idx == currentIndex -> p.textPrimary
                idx <= completedThrough -> p.textBody
                else -> p.textMuted
            })
        }
        renderedCircles.forEachIndexed { idx, c ->
            c.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                when {
                    idx <= completedThrough -> {
                        setColor(p.sageSoft)
                        setStroke(context.dp(1), p.sage)
                    }
                    idx == currentIndex -> setColor(p.sage)
                    else -> setColor(p.surfaceSubtle)
                }
            }
        }
        renderedDots.forEachIndexed { idx, d ->
            d.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (idx == currentIndex) p.sageSoft else p.sage)
            }
            d.visibility = if (idx <= completedThrough || idx == currentIndex) View.VISIBLE else View.INVISIBLE
        }
        renderedConnectors.forEachIndexed { idx, conn ->
            conn.setBackgroundColor(if (idx < completedThrough || (idx <= completedThrough && idx < currentIndex)) p.sage else p.border)
        }
    }

    companion object {
        private const val STEP_ITEM_TEXT_WIDTH_DP: Int = 96
    }
}

object StatusWidgets {
    fun pill(ctx: Context, tone: StatusTone, text: CharSequence): StatusPillView =
        StatusPillView(ctx).setStatus(tone, text)

    fun compactPill(ctx: Context, tone: StatusTone, text: CharSequence, labelSlot: ((ThemePalette) -> Int)? = null): StatusPillView =
        StatusPillView(ctx).setCompact(true).apply { labelColorSlot = labelSlot }.setStatus(tone, text)

    fun dot(ctx: Context, sage: Boolean = false): NeutralDotView =
        NeutralDotView(ctx).apply { setSageStyle(sage) }

    fun steps(ctx: Context, labels: List<String>, activeIndex: Int, completedCount: Int = activeIndex): StepIndicatorView =
        StepIndicatorView(ctx).setSteps(labels, activeIndex, completedCount)
}
