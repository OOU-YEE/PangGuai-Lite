package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

enum class PointsDeductMode {
    /** 未登录 / limitRule 失败 / integralTotal<=0：整行隐藏（GONE），由调用方决定是否插入。 */
    HIDDEN,

    /** isUserIntegral=false：仅显示门槛文案，无开关。 */
    GATE_ONLY,

    /** 默认关闭。 */
    DEFAULT_OFF,

    /** 风控检查中：开关 CHECKING 禁点，文案可读。 */
    CHECKING,

    /** 风控通过且已开启。 */
    ENABLED_ON,

    /** 风控拦截：开关强制回关 OFF，显示行内拦截提示（fail-closed）。 */
    BLOCKED
}

data class PointsDeductSpec(
    val mode: PointsDeductMode = PointsDeductMode.DEFAULT_OFF,
    val integralTotalText: String = "0",
    val integralAmountText: String = "0.00",
    val minThresholdText: String = "",
    val titleText: String = "积分抵扣",
    val onToggleRequest: ((Boolean) -> Unit)? = null
)

private fun mediumTypeface(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
private fun semiboldTypeface(): Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

private fun makeText(ctx: Context, sp: Float, lineHeightDp: Float, weight: Int = 0, maxLines: Int = 0): AppCompatTextView =
    AppCompatTextView(ctx).apply {
        textSize = sp
        typeface = when (weight) {
            2 -> Typeface.DEFAULT_BOLD
            1 -> semiboldTypeface()
            else -> mediumTypeface()
        }
        includeFontPadding = false
        if (maxLines > 0) this.maxLines = maxLines
        TextViewCompat.setLineHeight(this, ctx.dp(lineHeightDp * ctx.resources.configuration.fontScale))
    }

/**
 * Comp/PointsCard（母版 37:2244）：358 宽、HUG 最小高 165、r20 p.surface、padH 20 / padV 16。
 * 顶部眉标+compact 状态胶囊，中部 28sp Bold 积分+约合金额，底部 1dp 分割线+签到行（28 圆底 check + 文案 + BtnCapsule）。
 * CTA 文案/类型与回调全部参数化；首页实例可传「查看明细 ›」覆盖 CTA，仍复用同一组件。
 */
class PointsCardView(context: Context) : LinearLayout(context) {
    val statusPill: StatusPillView = StatusWidgets.compactPill(context, StatusTone.SAGE, "今日已签到") { it.textBody }
    val balanceView: AppCompatTextView = makeText(context, DesignTokens.POINTS_NUMBER_TEXT_SIZE, DesignTokens.POINTS_NUMBER_LINE_HEIGHT)
    val amountView: AppCompatTextView = makeText(context, DesignTokens.POINTS_AMOUNT_TEXT_SIZE, DesignTokens.POINTS_AMOUNT_LINE_HEIGHT).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
    }
    val dividerView: View = View(context)
    val signIconView: CircleIconView = CircleIconView(context, DesignTokens.CIRCLE_ICON_SIZE_SMALL).setIcon(BasicIconType.CHECK)
    val signTitleView: AppCompatTextView = makeText(context, DesignTokens.POINTS_ROW_TITLE_TEXT_SIZE, DesignTokens.POINTS_ROW_TITLE_LINE_HEIGHT)
    val signSubtitleView: AppCompatTextView = makeText(context, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val ctaButton: UiBtnCapsuleView
    val tomorrowPill: StatusPillView
    private val topRow: LinearLayout
    private val signTextGroup: LinearLayout
    private val ctaSlot: android.widget.FrameLayout

    init {
        orientation = VERTICAL
        val padH = context.dp(DesignTokens.POINTS_CARD_PADDING_H)
        val padV = context.dp(DesignTokens.POINTS_CARD_PADDING_V)
        setPadding(padH, padV, padH, padV)
        minimumHeight = context.dp(DesignTokens.POINTS_CARD_MIN_HEIGHT)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        val eyebrow = makeText(context, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION).apply {
            text = "我的积分"
            typeface = mediumTypeface()
            tag = "points_eyebrow"
            bindPalette { p -> setTextColor(p.textMuted) }
        }
        topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(DesignTokens.POINTS_CARD_TOP_ROW_MIN_HEIGHT)
            addView(eyebrow, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(statusPill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(topRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val balanceRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(DesignTokens.POINTS_CARD_BALANCE_ROW_MIN_HEIGHT)
            addView(balanceView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(amountView, LayoutParams(context.dp(DesignTokens.POINTS_CARD_AMOUNT_WIDTH), LayoutParams.WRAP_CONTENT))
        }
        addView(balanceRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.POINTS_CARD_SECTION_GAP)
        })

        addView(dividerView, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(1)).apply {
            topMargin = context.dp(DesignTokens.POINTS_CARD_SECTION_GAP)
        })

        signTitleView.text = "每日签到"
        signSubtitleView.text = "已连续签到 0 天"
        signTextGroup = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(signTitleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(signSubtitleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.POINTS_CARD_TITLE_GAP)
            })
        }
        ctaButton = UiButtons.capsule(context, BtnCapsuleType.SUBTLE, "立即签到")
        tomorrowPill = StatusWidgets.compactPill(context, StatusTone.SAGE, "明日再来") { it.textBody }.apply {
            setOnClickListener(null)
            isClickable = false
            isFocusable = false
            visibility = View.GONE
        }
        ctaSlot = android.widget.FrameLayout(context)
        val capsuleSlotHeight = if (resources.configuration.fontScale <= 1f) {
            context.dp(DesignTokens.BTN_CAPSULE_HEIGHT)
        } else {
            LayoutParams.WRAP_CONTENT
        }
        ctaSlot.addView(ctaButton, android.widget.FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, capsuleSlotHeight, Gravity.CENTER_VERTICAL))
        ctaSlot.addView(tomorrowPill, android.widget.FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        val stackForLargeFont = resources.configuration.fontScale > 1.3f
        if (stackForLargeFont) {
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = context.dp(DesignTokens.POINTS_CARD_SIGN_ROW_MIN_HEIGHT)
                addView(signIconView, LayoutParams(context.dp(DesignTokens.CIRCLE_ICON_SIZE_SMALL), context.dp(DesignTokens.CIRCLE_ICON_SIZE_SMALL)))
                addView(signTextGroup, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = context.dp(DesignTokens.SPACING_NOTE_TEXT)
                })
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.POINTS_CARD_SECTION_GAP)
            })
            addView(ctaSlot, LayoutParams(LayoutParams.WRAP_CONTENT, context.dp(DesignTokens.BTN_CAPSULE_HEIGHT)).apply {
                topMargin = context.dp(DesignTokens.POINTS_CARD_TITLE_GAP)
            })
        } else {
            addView(LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = context.dp(DesignTokens.POINTS_CARD_SIGN_ROW_MIN_HEIGHT)
                addView(signIconView, LayoutParams(context.dp(DesignTokens.CIRCLE_ICON_SIZE_SMALL), context.dp(DesignTokens.CIRCLE_ICON_SIZE_SMALL)))
                addView(signTextGroup, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = context.dp(DesignTokens.SPACING_NOTE_TEXT)
                })
                addView(ctaSlot, LayoutParams(LayoutParams.WRAP_CONTENT, capsuleSlotHeight).apply {
                    marginStart = context.dp(DesignTokens.POINTS_CARD_TEXT_TO_CTA_GAP)
                })
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.POINTS_CARD_SECTION_GAP)
            })
        }

        bindPalette { p ->
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.RADIUS_CARD).toFloat()
                setColor(p.surface)
            }
            balanceView.setTextColor(p.textPrimary)
            amountView.setTextColor(p.textBody)
            dividerView.setBackgroundColor(p.border)
            signTitleView.setTextColor(p.textPrimary)
            signSubtitleView.setTextColor(p.textBody)
        }
    }

    fun setContent(
        signedToday: Boolean,
        pointsText: CharSequence,
        approxAmountText: CharSequence,
        statusText: CharSequence,
        signTitle: CharSequence = "每日签到",
        signSubtitle: CharSequence,
        ctaText: CharSequence? = null,
        ctaType: BtnCapsuleType? = null,
        onCardClick: (() -> Unit)? = null,
        onCtaClick: (() -> Unit)? = null
    ): PointsCardView {
        statusPill.setStatus(if (signedToday) StatusTone.SAGE else StatusTone.WARNING, statusText)
        balanceView.text = pointsText
        amountView.text = approxAmountText
        signTitleView.text = signTitle
        signSubtitleView.text = signSubtitle
        val useTomorrowPill = signedToday && ctaText == null && ctaType == null
        if (useTomorrowPill) {
            tomorrowPill.setStatus(StatusTone.SAGE, "明日再来")
            tomorrowPill.setOnClickListener(null)
            tomorrowPill.isClickable = false
            tomorrowPill.isFocusable = false
            tomorrowPill.visibility = View.VISIBLE
            ctaButton.visibility = View.GONE
        } else {
            tomorrowPill.visibility = View.GONE
            ctaButton.visibility = View.VISIBLE
            ctaButton.configureCapsule(
                ctaText ?: if (signedToday) "明日再来" else "立即签到",
                ctaType ?: if (signedToday) BtnCapsuleType.SUBTLE else BtnCapsuleType.PRIMARY
            )
            ctaButton.setOnClickListener { onCtaClick?.invoke() }
            val lp = ctaButton.layoutParams as android.widget.FrameLayout.LayoutParams
            lp.width = if (resources.configuration.fontScale <= 1f) context.dp(DesignTokens.BTN_CAPSULE_WIDTH) else LayoutParams.WRAP_CONTENT
            lp.height = if (resources.configuration.fontScale <= 1f) context.dp(DesignTokens.BTN_CAPSULE_HEIGHT) else LayoutParams.WRAP_CONTENT
            ctaButton.layoutParams = lp
        }
        setOnClickListener { onCardClick?.invoke() }
        isClickable = onCardClick != null
        isFocusable = onCardClick != null
        return this
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val specMode = View.MeasureSpec.getMode(widthMeasureSpec)
        val specSize = View.MeasureSpec.getSize(widthMeasureSpec)
        val availablePx = if (specMode == View.MeasureSpec.UNSPECIFIED) 0 else specSize
        val targetW = AdaptiveWidthLogic.targetWidthPx(
            desiredDp = DesignTokens.POINTS_CARD_WIDTH,
            availablePx = availablePx,
            density = resources.displayMetrics.density
        )
        super.onMeasure(
            View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val minH = context.dp(DesignTokens.POINTS_CARD_MIN_HEIGHT)
        setMeasuredDimension(targetW, measuredHeight.coerceAtLeast(minH))
    }
}

/**
 * Comp/PointsDetailRow（母版 37:1442）：318 宽、64dp 最小高（HUG），左 32 圆底 +/−，文字起点 x=44，
 * 右积分值 14sp SemiBold（正 p.textPrimary，负 p.dangerText + p.dangerSoft 圆底），分割线 x=44 且末行隐藏。
 */
class PointsDetailRowView(context: Context) : LinearLayout(context) {
    val symbolCircle: CircleIconView = CircleIconView(context, DesignTokens.CIRCLE_ICON_SIZE_LARGE)
    val titleView: AppCompatTextView = makeText(context, DesignTokens.POINTS_ROW_TITLE_TEXT_SIZE, DesignTokens.POINTS_ROW_TITLE_LINE_HEIGHT)
    val timeView: AppCompatTextView = makeText(context, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val valueView: AppCompatTextView = makeText(context, DesignTokens.POINTS_SEMIBOLD_TEXT_SIZE, DesignTokens.POINTS_SEMIBOLD_LINE_HEIGHT, weight = 1)
    val dividerView: View = View(context)
    private var negativeValue: Boolean = false
    private val valueContainer: LinearLayout = LinearLayout(context)
    private val contentRow: LinearLayout

    init {
        orientation = VERTICAL
        minimumHeight = context.dp(DesignTokens.POINTS_DETAIL_ROW_HEIGHT)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        contentRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(DesignTokens.POINTS_DETAIL_ROW_HEIGHT)
            val textGroup = LinearLayout(context).apply {
                orientation = VERTICAL
                addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                addView(timeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    topMargin = context.dp(DesignTokens.POINTS_DETAIL_TIME_GAP)
                })
            }
            addView(symbolCircle, LayoutParams(context.dp(DesignTokens.CIRCLE_ICON_SIZE_LARGE), context.dp(DesignTokens.CIRCLE_ICON_SIZE_LARGE)))
            addView(textGroup, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = context.dp(DesignTokens.POINTS_DETAIL_TEXT_X - DesignTokens.CIRCLE_ICON_SIZE_LARGE)
                marginEnd = context.dp(DesignTokens.POINTS_DETAIL_TEXT_END_MARGIN)
            })
            valueContainer.orientation = HORIZONTAL
            valueContainer.addView(valueView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            addView(valueContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(contentRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(dividerView, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.POINTS_DETAIL_DIVIDER_HEIGHT)).apply {
            marginStart = context.dp(DesignTokens.POINTS_DETAIL_DIVIDER_INDENT)
        })

        bindPalette { p ->
            titleView.setTextColor(p.textPrimary)
            timeView.setTextColor(p.textMuted)
            dividerView.setBackgroundColor(p.border)
            renderValueStyle(p)
        }
    }

    fun setContent(
        positive: Boolean,
        symbol: CharSequence = if (positive) "+" else "−",
        title: CharSequence,
        timeText: CharSequence,
        valueText: CharSequence,
        showDivider: Boolean = true
    ): PointsDetailRowView {
        symbolCircle.setSymbol(symbol)
        titleView.text = title
        timeView.text = timeText
        valueView.text = valueText
        negativeValue = !positive
        dividerView.visibility = if (showDivider) View.VISIBLE else View.GONE
        renderValueStyle(ThemeManager.current)
        return this
    }

    private fun renderValueStyle(p: ThemePalette) {
        if (negativeValue) {
            valueView.setTextColor(p.dangerText)
            valueView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.POINTS_DETAIL_BADGE_RADIUS).toFloat()
                setColor(p.dangerSoft)
            }
            val padH = context.dp(DesignTokens.POINTS_DETAIL_BADGE_PAD_X)
            valueView.setPadding(padH, 0, padH, 0)
        } else {
            valueView.setTextColor(p.textPrimary)
            valueView.background = null
            valueView.setPadding(0, 0, 0, 0)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val specMode = View.MeasureSpec.getMode(widthMeasureSpec)
        val specSize = View.MeasureSpec.getSize(widthMeasureSpec)
        val availablePx = if (specMode == View.MeasureSpec.UNSPECIFIED) 0 else specSize
        val targetW = AdaptiveWidthLogic.targetWidthPx(
            desiredDp = DesignTokens.POINTS_DETAIL_WIDTH,
            availablePx = availablePx,
            density = resources.displayMetrics.density
        )
        super.onMeasure(
            View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val minH = context.dp(DesignTokens.POINTS_DETAIL_ROW_HEIGHT)
        setMeasuredDimension(targetW, measuredHeight.coerceAtLeast(minH))
    }
}

/**
 * Comp/PointsDeductRow（母版 37:1434）：318 宽、最小高 84（HUG）、r12（RADIUS_INPUT）、底 p.surfaceInput（对应 Token bg/muted）。
 * 六态由 PointsDeductSpec.mode 参数驱动；开关状态不持久化、不记忆；不展示或承诺具体抵扣金额。
 */
class PointsDeductRowView(context: Context) : LinearLayout(context) {
    val titleView: AppCompatTextView = makeText(context, DesignTokens.POINTS_ROW_TITLE_TEXT_SIZE, DesignTokens.POINTS_ROW_TITLE_LINE_HEIGHT, weight = 1)
    val subtitleView: AppCompatTextView = makeText(context, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val hintView: AppCompatTextView = makeText(context, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val switchView: UiSwitchView = UiSwitchView(context)
    var currentMode: PointsDeductMode = PointsDeductMode.DEFAULT_OFF
        private set
    var appliedCornerRadiusPx: Int = 0
        private set
    var appliedBgColor: Int = 0
        private set
    private var toggleCallback: ((Boolean) -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val ph = context.dp(DesignTokens.POINTS_DEDUCT_PADDING_H)
        val pv = context.dp(DesignTokens.POINTS_DEDUCT_PADDING_V)
        setPadding(ph, pv, ph, pv)
        minimumHeight = context.dp(DesignTokens.DEDUCT_ROW_MIN_HEIGHT)
        layoutParams = MarginLayoutParams(context.dp(DesignTokens.POINTS_DEDUCT_WIDTH), LayoutParams.WRAP_CONTENT)

        val textColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            addView(subtitleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.POINTS_DEDUCT_LINE_GAP)
            })
            addView(hintView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.POINTS_DEDUCT_LINE_GAP)
            })
        }
        addView(textColumn, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(switchView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(DesignTokens.POINTS_DEDUCT_SWITCH_GAP)
        })

        switchView.onToggleRequest = { target -> toggleCallback?.invoke(target) }
        bindPalette { p -> renderPalette(p) }
    }

    fun bindSpec(spec: PointsDeductSpec): PointsDeductRowView {
        currentMode = spec.mode
        toggleCallback = spec.onToggleRequest
        titleView.text = spec.titleText
        subtitleView.text = when (spec.mode) {
            PointsDeductMode.GATE_ONLY -> "满 ${spec.minThresholdText} 可用积分抵扣"
            else -> "可用积分 ${spec.integralTotalText}（约 ${spec.integralAmountText} 元）"
        }
        visibility = if (spec.mode == PointsDeductMode.HIDDEN) View.GONE else View.VISIBLE

        when (spec.mode) {
            PointsDeductMode.HIDDEN -> Unit
            PointsDeductMode.GATE_ONLY -> {
                switchView.visibility = View.GONE
                hintView.text = "当前账号暂未开通积分抵扣 · 抵扣金额以结算为准"
            }
            PointsDeductMode.DEFAULT_OFF -> {
                switchView.visibility = View.VISIBLE
                switchView.setChecked(false, animate = false)
                hintView.text = "默认关闭 · 抵扣金额以结算为准"
            }
            PointsDeductMode.CHECKING -> {
                switchView.visibility = View.VISIBLE
                switchView.setChecking()
                hintView.text = "正在检查账号抵扣资格，请稍候"
            }
            PointsDeductMode.ENABLED_ON -> {
                switchView.visibility = View.VISIBLE
                switchView.setChecked(true, animate = false)
                hintView.text = "本次将使用积分抵扣（以结算为准）"
            }
            PointsDeductMode.BLOCKED -> {
                switchView.visibility = View.VISIBLE
                switchView.setChecked(false, animate = false)
                hintView.text = "当前账号需完成验证，暂不能使用积分抵扣"
            }
        }
        renderPalette(ThemeManager.current)
        return this
    }

    private fun renderPalette(p: ThemePalette) {
        appliedBgColor = p.surfaceInput
        appliedCornerRadiusPx = context.dp(DesignTokens.RADIUS_INPUT)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = appliedCornerRadiusPx.toFloat()
            setColor(p.surfaceInput)
        }
        titleView.setTextColor(p.textPrimary)
        subtitleView.setTextColor(p.textBody)
        hintView.setTextColor(if (currentMode == PointsDeductMode.BLOCKED) p.dangerText else p.textMuted)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val targetW = context.dp(DesignTokens.POINTS_DEDUCT_WIDTH)
        super.onMeasure(
            View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val minH = context.dp(DesignTokens.DEDUCT_ROW_MIN_HEIGHT)
        if (measuredHeight < minH) setMeasuredDimension(targetW, minH)
    }
}

object PointsWidgets {
    fun card(ctx: Context): PointsCardView = PointsCardView(ctx)

    fun detailRow(
        ctx: Context,
        positive: Boolean,
        title: CharSequence,
        timeText: CharSequence,
        valueText: CharSequence,
        showDivider: Boolean = true
    ): PointsDetailRowView =
        PointsDetailRowView(ctx).setContent(positive, title = title, timeText = timeText, valueText = valueText, showDivider = showDivider)

    fun deductRow(ctx: Context, spec: PointsDeductSpec): PointsDeductRowView =
        PointsDeductRowView(ctx).bindSpec(spec)
}
