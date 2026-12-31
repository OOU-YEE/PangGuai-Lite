package com.lite.shower.ui.components

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.data.CouponPolicy
import com.lite.shower.ui.screens.CouponLogic
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

enum class CouponTileState { LOADING, AVAILABLE, EMPTY, NOT_LOGGED_IN, FAILED, MISSING_IDENTITY }

data class CouponTileSpec(
    val state: CouponTileState,
    val numberText: String,
    val subText: String,
    val linkText: String? = null,
    val onClick: (() -> Unit)? = null
)

enum class CouponRowState { AVAILABLE_UNSELECTED, SELECTED, NONE }

data class CouponRowSpec(
    val state: CouponRowState,
    val subtitleText: String,
    val hintText: String,
    val linkText: String? = null,
    val onClick: (() -> Unit)? = null
)

enum class CouponItemMode { DISPLAY, SELECTABLE }

data class CouponItemSpec(
    val mode: CouponItemMode = CouponItemMode.DISPLAY,
    val faceText: String,
    val titleText: String,
    val thresholdText: String,
    val validPeriodText: String = "",
    val scopeText: String = "",
    val remarkText: String = "",
    val available: Boolean = true,
    val selected: Boolean = false,
    val onClick: (() -> Unit)? = null
)

data class CouponSelectorSpec(
    val items: List<CouponItemSpec>,
    val selectedIndex: Int? = null
)

private fun couponMediumTypeface(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
private fun couponSemiboldTypeface(): Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

private fun makeCouponText(
    ctx: Context,
    sp: Float,
    lineHeightDp: Float,
    weight: Int = 0,
    maxLines: Int = 0
): AppCompatTextView = AppCompatTextView(ctx).apply {
    textSize = sp
    typeface = when (weight) {
        2 -> Typeface.DEFAULT_BOLD
        1 -> couponSemiboldTypeface()
        else -> couponMediumTypeface()
    }
    includeFontPadding = false
    if (maxLines > 0) this.maxLines = maxLines
    TextViewCompat.setLineHeight(this, ctx.dp(lineHeightDp * ctx.resources.configuration.fontScale))
}

private fun couponRoundedDrawable(color: Int, radiusPx: Float, strokePx: Int = 0, strokeColor: Int = Color.TRANSPARENT): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(color)
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

private fun couponRipple(content: GradientDrawable, rippleColor: Int, maskRadiusPx: Float): RippleDrawable {
    val mask = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = maskRadiusPx
        setColor(Color.WHITE)
    }
    return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
}

/** 单选圆标（20×20）：未选空心 borderStrong 1.5dp；已选实心 brand + onBrand CHECK 图标。 */
class CouponRadioView(context: Context) : FrameLayout(context) {
    val checkIcon: TintedVectorImageView = TintedVectorImageView(context, BasicIconType.CHECK)

    init {
        val size = context.dp(DesignTokens.COUPON_RADIO_SIZE)
        layoutParams = LayoutParams(size, size)
        minimumWidth = size
        minimumHeight = size
        clipToOutline = true
        val checkSize = context.dp(DesignTokens.COUPON_RADIO_CHECK_SIZE)
        addView(checkIcon, LayoutParams(checkSize, checkSize, Gravity.CENTER))
        checkIcon.visibility = View.GONE
    }

    fun render(selected: Boolean, p: ThemePalette) {
        if (selected) {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.brand)
            }
            checkIcon.visibility = View.VISIBLE
            checkIcon.setTintOverride(p.onBrand)
        } else {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(context.dp(DesignTokens.COUPON_RADIO_STROKE_WIDTH), p.borderStrong)
            }
            checkIcon.visibility = View.GONE
        }
    }
}

/**
 * Comp/CouponTile（Pixso 43:1997）：与 HomeTileView 同规格（172 最小高、r20、p.surface、pad 16）。
 * 顶部 28dp 券形图标 + 12sp 标题 → 28sp Bold 主数字 → 13sp Medium 副文案 → 底部 12sp 文字链接（无则整槽 GONE）。
 * 整卡点击（无内嵌按钮）；onClick == null 时无 ripple、不可点、无热区。
 */
class CouponTileView(context: Context) : LinearLayout(context) {
    val iconView: TintedVectorImageView = RowIcons.create(context, BasicIconType.COUPON)
    val titleView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.HOME_TILE_TEXT_SIZE_TITLE,
        DesignTokens.HOME_TILE_LINE_HEIGHT_TITLE,
        maxLines = 1
    )
    val numberView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.HOME_TILE_NUMBER_TEXT_SIZE,
        DesignTokens.HOME_TILE_NUMBER_LINE_HEIGHT,
        weight = 2,
        maxLines = 1
    )
    val subTextView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.HOME_TILE_SUB_TEXT_SIZE,
        DesignTokens.HOME_TILE_SUB_LINE_HEIGHT,
        maxLines = if (context.resources.configuration.fontScale >= 1.5f) Int.MAX_VALUE else 2
    )
    val bottomSlot: FrameLayout = FrameLayout(context)
    val linkView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.HOME_TILE_LINK_TEXT_SIZE,
        DesignTokens.HOME_TILE_LINK_LINE_HEIGHT,
        maxLines = 1
    ).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(DesignTokens.HOME_TILE_BOTTOM_MIN_HEIGHT)
    }
    var appliedCornerRadiusPx: Int = 0
        private set
    var appliedBgColor: Int = 0
        private set
    private var currentSpec: CouponTileSpec? = null

    init {
        orientation = VERTICAL
        minimumHeight = context.dp(DesignTokens.HOME_TILE_MIN_HEIGHT)
        val pad = context.dp(DesignTokens.PADDING_TILE)
        setPadding(pad, pad, pad, pad)
        clipToOutline = true
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        titleView.text = CouponLogic.TILE_TITLE
        val iconSize = context.dp(DesignTokens.HOME_TILE_ICON_SIZE)
        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = iconSize
        }
        topRow.addView(iconView, LayoutParams(iconSize, iconSize))
        topRow.addView(titleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(DesignTokens.HOME_TILE_ICON_TEXT_GAP)
        })
        addView(topRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(numberView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.HOME_TILE_TITLE_TO_NUMBER_GAP)
        })
        addView(subTextView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.HOME_TILE_NUMBER_TO_SUB_GAP)
        })

        linkView.visibility = View.GONE
        bottomSlot.addView(linkView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        addView(bottomSlot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.HOME_TILE_SUB_TO_BOTTOM_GAP)
        })

        bindPalette { p -> applyPalette(p) }
    }

    fun bindSpec(spec: CouponTileSpec): CouponTileView {
        currentSpec = spec
        titleView.text = CouponLogic.TILE_TITLE
        numberView.text = spec.numberText
        subTextView.text = spec.subText
        val link = spec.linkText
        if (link == null) {
            bottomSlot.visibility = View.GONE
            linkView.visibility = View.GONE
            linkView.text = ""
        } else {
            bottomSlot.visibility = View.VISIBLE
            linkView.visibility = View.VISIBLE
            linkView.text = link
        }
        val click = spec.onClick
        if (click != null) {
            isClickable = true
            isFocusable = true
            setOnClickListener { click.invoke() }
        } else {
            setOnClickListener(null)
            isClickable = false
            isFocusable = false
        }
        applyPalette(ThemeManager.current)
        return this
    }

    fun applyPalette(p: ThemePalette) {
        appliedCornerRadiusPx = context.dp(DesignTokens.RADIUS_CARD)
        appliedBgColor = p.surface
        val content = couponRoundedDrawable(p.surface, appliedCornerRadiusPx.toFloat(), 0)
        background = if (isClickable) {
            couponRipple(content, p.brandSoft, appliedCornerRadiusPx.toFloat())
        } else {
            content
        }
        titleView.setTextColor(p.textMuted)
        numberView.setTextColor(p.textPrimary)
        subTextView.setTextColor(p.textBody)
        linkView.setTextColor(p.textBody)
    }
}

/**
 * Comp/CouponRow（Pixso 43:2012）：与 PointsDeductRowView 同外框（318 宽、最小高 84、r12、p.surfaceInput、无边框）。
 * 标题行「优惠券」+ 右侧普通 TextView 链接（不单独可点）；副标题与提示 maxLines 2；整行点击，NONE 无热区。
 */
class CouponRowView(context: Context) : LinearLayout(context) {
    val titleView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.COUPON_ROW_TITLE_TEXT_SIZE,
        DesignTokens.COUPON_ROW_TITLE_LINE_HEIGHT,
        weight = 1,
        maxLines = 1
    )
    val linkView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 1
    )
    val subtitleView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 2
    )
    val hintView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 2
    )
    var appliedCornerRadiusPx: Int = 0
        private set
    var appliedBgColor: Int = 0
        private set
    private var currentSpec: CouponRowSpec? = null

    init {
        orientation = VERTICAL
        val ph = context.dp(DesignTokens.POINTS_DEDUCT_PADDING_H)
        val pv = context.dp(DesignTokens.POINTS_DEDUCT_PADDING_V)
        setPadding(ph, pv, ph, pv)
        minimumHeight = context.dp(DesignTokens.DEDUCT_ROW_MIN_HEIGHT)
        layoutParams = MarginLayoutParams(context.dp(DesignTokens.POINTS_DEDUCT_WIDTH), LayoutParams.WRAP_CONTENT)

        titleView.text = CouponLogic.ROW_TITLE
        val titleRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(titleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(linkView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(DesignTokens.COUPON_ROW_LINK_GAP)
        })
        addView(titleRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(subtitleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.COUPON_ROW_LINE_GAP)
        })
        addView(hintView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.COUPON_ROW_LINE_GAP)
        })

        bindPalette { p -> applyPalette(p) }
    }

    fun bindSpec(spec: CouponRowSpec): CouponRowView {
        currentSpec = spec
        titleView.text = CouponLogic.ROW_TITLE
        subtitleView.text = spec.subtitleText
        hintView.text = spec.hintText
        val link = spec.linkText
        if (link == null) {
            linkView.visibility = View.GONE
            linkView.text = ""
        } else {
            linkView.visibility = View.VISIBLE
            linkView.text = link
        }
        val click = spec.onClick
        if (spec.state != CouponRowState.NONE && click != null) {
            isClickable = true
            isFocusable = true
            setOnClickListener { click.invoke() }
        } else {
            setOnClickListener(null)
            isClickable = false
            isFocusable = false
        }
        applyPalette(ThemeManager.current)
        return this
    }

    fun applyPalette(p: ThemePalette) {
        appliedCornerRadiusPx = context.dp(DesignTokens.RADIUS_INPUT)
        appliedBgColor = p.surfaceInput
        val content = couponRoundedDrawable(p.surfaceInput, appliedCornerRadiusPx.toFloat(), 0)
        background = if (isClickable) {
            couponRipple(content, p.brandSoft, appliedCornerRadiusPx.toFloat())
        } else {
            content
        }
        titleView.setTextColor(p.textPrimary)
        linkView.setTextColor(p.textBody)
        subtitleView.setTextColor(p.textBody)
        hintView.setTextColor(p.textMuted)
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

/**
 * Comp/CouponItem（Pixso 43:2018）：设计规格 318 宽上限 HUG、r12、p.surfaceInput、pad 16，只读无任何业务 CTA。
 * 宽度随父容器可用宽自适应（318dp 为上限，窄屏收缩），高度始终 HUG。
 * SELECTABLE 模式左侧 20dp 单选圆标；DISPLAY 不创建圆标不留占位；DISPLAY 一律不可点。
 */
class CouponItemView(context: Context) : LinearLayout(context) {
    val faceView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.COUPON_ITEM_FACE_TEXT_SIZE,
        DesignTokens.COUPON_ITEM_FACE_LINE_HEIGHT,
        weight = 2,
        maxLines = 1
    )
    val settleNoteView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 1
    ).apply { text = CouponPolicy.SETTLE_NOTE }
    val titleView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.COUPON_ITEM_TITLE_TEXT_SIZE,
        DesignTokens.COUPON_ITEM_TITLE_LINE_HEIGHT,
        weight = 1,
        maxLines = 2
    )
    val statusView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 1
    ).apply { text = CouponLogic.UNAVAILABLE_STATUS }
    val thresholdView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 2
    )
    val validPeriodView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 2
    )
    val scopeView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 2
    )
    val remarkView: AppCompatTextView = makeCouponText(
        context,
        DesignTokens.TEXT_SIZE_CAPTION,
        DesignTokens.LINE_HEIGHT_CAPTION,
        maxLines = 2
    )
    val radioView: CouponRadioView = CouponRadioView(context)
    var appliedCornerRadiusPx: Int = 0
        private set
    var appliedBgColor: Int = 0
        private set
    private var currentSpec: CouponItemSpec? = null
    private val infoColumn: LinearLayout
    private val titleRow: LinearLayout

    init {
        orientation = HORIZONTAL
        gravity = Gravity.TOP
        val pad = context.dp(DesignTokens.COUPON_ITEM_PADDING)
        setPadding(pad, pad, pad, pad)
        clipToOutline = true
        // 宽度以设计规格 318dp 为上限、由 onMeasure 随父可用宽收缩；父容器决定权威可用宽度。
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        val faceColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(faceView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            addView(settleNoteView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.COUPON_ITEM_FACE_NOTE_GAP)
            })
        }
        infoColumn = LinearLayout(context).apply { orientation = VERTICAL }
        titleRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.TOP
        }
        titleRow.addView(titleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(statusView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(8)
        })
        infoColumn.addView(titleRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        infoColumn.addView(thresholdView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.COUPON_ITEM_LINE_GAP)
        })
        infoColumn.addView(validPeriodView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.COUPON_ITEM_LINE_GAP)
        })
        infoColumn.addView(scopeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.COUPON_ITEM_LINE_GAP)
        })
        infoColumn.addView(remarkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.COUPON_ITEM_LINE_GAP)
        })

        addView(faceColumn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = context.dp(DesignTokens.COUPON_ITEM_FACE_TO_INFO_GAP)
        })
        addView(infoColumn, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        bindPalette { p -> applyPalette(p) }
    }

    fun bindSpec(spec: CouponItemSpec): CouponItemView {
        currentSpec = spec
        val selectable = spec.mode == CouponItemMode.SELECTABLE
        if (selectable) {
            if (radioView.parent == null) {
                val size = context.dp(DesignTokens.COUPON_RADIO_SIZE)
                addView(radioView, 0, LayoutParams(size, size).apply {
                    marginEnd = context.dp(DesignTokens.COUPON_RADIO_GAP)
                })
            }
        } else {
            if (radioView.parent != null) removeView(radioView)
        }
        faceView.text = spec.faceText
        titleView.text = spec.titleText
        thresholdView.text = spec.thresholdText
        validPeriodView.text = spec.validPeriodText
        validPeriodView.visibility = if (spec.validPeriodText.isEmpty()) View.GONE else View.VISIBLE
        scopeView.text = spec.scopeText
        scopeView.visibility = if (spec.scopeText.isEmpty()) View.GONE else View.VISIBLE
        remarkView.text = spec.remarkText
        remarkView.visibility = if (spec.remarkText.isEmpty()) View.GONE else View.VISIBLE
        statusView.visibility = if (!selectable && !spec.available) View.VISIBLE else View.GONE

        val click = spec.onClick
        if (selectable && click != null) {
            isClickable = true
            isFocusable = true
            setOnClickListener { click.invoke() }
        } else {
            setOnClickListener(null)
            isClickable = false
            isFocusable = false
        }
        applyPalette(ThemeManager.current)
        return this
    }

    fun applyPalette(p: ThemePalette) {
        appliedCornerRadiusPx = context.dp(DesignTokens.RADIUS_INPUT)
        appliedBgColor = p.surfaceInput
        val content = couponRoundedDrawable(p.surfaceInput, appliedCornerRadiusPx.toFloat(), 0)
        background = if (isClickable) {
            couponRipple(content, p.brandSoft, appliedCornerRadiusPx.toFloat())
        } else {
            content
        }
        val spec = currentSpec
        val mutedAll = spec != null && spec.mode == CouponItemMode.DISPLAY && !spec.available
        val primaryColor = if (mutedAll) p.textMuted else p.textPrimary
        val bodyColor = if (mutedAll) p.textMuted else p.textBody
        faceView.setTextColor(primaryColor)
        settleNoteView.setTextColor(p.textMuted)
        titleView.setTextColor(primaryColor)
        thresholdView.setTextColor(bodyColor)
        validPeriodView.setTextColor(p.textMuted)
        scopeView.setTextColor(p.textMuted)
        remarkView.setTextColor(p.textMuted)
        statusView.setTextColor(p.textMuted)
        if (spec != null && spec.mode == CouponItemMode.SELECTABLE) {
            radioView.render(spec.selected, p)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val specMode = View.MeasureSpec.getMode(widthMeasureSpec)
        val specSize = View.MeasureSpec.getSize(widthMeasureSpec)
        val availablePx = if (specMode == View.MeasureSpec.UNSPECIFIED) 0 else specSize
        val targetW = AdaptiveWidthLogic.targetWidthPx(
            desiredDp = DesignTokens.POINTS_DEDUCT_WIDTH,
            availablePx = availablePx,
            density = resources.displayMetrics.density
        )
        super.onMeasure(
            View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
    }
}

/** 选券层列表滚动容器：高度 HUG，但内容超过 340dp 时钳制为 340dp 可滚动。 */
internal class CouponSelectorScrollView(context: Context) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val maxH = context.dp(DesignTokens.COUPON_SELECTOR_LIST_MAX_HEIGHT)
        val clamped = measuredHeight.coerceAtMost(maxH)
        setMeasuredDimension(measuredWidth, clamped)
    }
}

object CouponWidgets {
    fun tile(ctx: Context, spec: CouponTileSpec): CouponTileView =
        CouponTileView(ctx).bindSpec(spec)

    fun row(ctx: Context, spec: CouponRowSpec): CouponRowView =
        CouponRowView(ctx).bindSpec(spec)

    fun item(ctx: Context, spec: CouponItemSpec): CouponItemView =
        CouponItemView(ctx).bindSpec(spec)

    /** 返回绑定「选择优惠券」标题/关闭叉/选项列表/提示/取消+确定 的 ModalShellView；onConfirm(null)=不使用优惠券。 */
    fun selector(
        ctx: Context,
        spec: CouponSelectorSpec,
        onCancel: () -> Unit,
        onConfirm: (Int?) -> Unit
    ): ModalShellView {
        val shell = ModalShellView(ctx).configureShell(CouponLogic.SELECTOR_TITLE, showCloseButton = true, onCloseClick = onCancel)
        shell.tag = "coupon_selector_shell"
        val items = spec.items
        var selectedIndex: Int? = spec.selectedIndex?.takeIf { it in items.indices }

        val options = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            tag = "coupon_selector_options"
        }
        val scroll = CouponSelectorScrollView(ctx).apply {
            tag = "coupon_selector_list"
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(options, FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        val noneRadio = CouponRadioView(ctx)
        val noneTitle = makeCouponText(ctx, DesignTokens.COUPON_ROW_TITLE_TEXT_SIZE, DesignTokens.COUPON_ROW_TITLE_LINE_HEIGHT, maxLines = 1).apply {
            text = CouponLogic.SELECTOR_NONE_TITLE
        }
        val noneSub = makeCouponText(ctx, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION, maxLines = 1).apply {
            text = CouponLogic.SELECTOR_NONE_SUB
        }
        val noneTextColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(noneTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(noneSub, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(DesignTokens.COUPON_ROW_LINE_GAP)
            })
        }
        val noneRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "coupon_option_none"
            minimumHeight = ctx.dp(DesignTokens.COUPON_SELECTOR_OPTION_MIN_HEIGHT)
            val pad = ctx.dp(DesignTokens.COUPON_SELECTOR_OPTION_PADDING)
            setPadding(pad, pad, pad, pad)
            clipToOutline = true
            isClickable = true
            isFocusable = true
            addView(noneRadio, LinearLayout.LayoutParams(noneRadio.layoutParams.width, noneRadio.layoutParams.height).apply {
                marginEnd = ctx.dp(DesignTokens.COUPON_RADIO_GAP)
            })
            addView(noneTextColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            bindPalette { p ->
                val content = couponRoundedDrawable(p.surfaceInput, ctx.dp(DesignTokens.RADIUS_INPUT).toFloat(), 0)
                background = couponRipple(content, p.brandSoft, ctx.dp(DesignTokens.RADIUS_INPUT).toFloat())
                noneTitle.setTextColor(p.textPrimary)
                noneSub.setTextColor(p.textMuted)
                noneRadio.render(selectedIndex == null, p)
            }
        }
        options.addView(noneRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        lateinit var refreshSelection: () -> Unit
        val itemViews = ArrayList<CouponItemView>(items.size)
        items.forEachIndexed { index, itemSpec ->
            val view = CouponItemView(ctx).apply { tag = "coupon_option_$index" }
            view.bindSpec(
                itemSpec.copy(
                    mode = CouponItemMode.SELECTABLE,
                    selected = index == selectedIndex,
                    onClick = {
                        selectedIndex = index
                        refreshSelection()
                    }
                )
            )
            itemViews.add(view)
            options.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(DesignTokens.COUPON_SELECTOR_OPTION_GAP)
            })
        }

        refreshSelection = {
            val p = ThemeManager.current
            noneRadio.render(selectedIndex == null, p)
            itemViews.forEachIndexed { index, view ->
                view.bindSpec(
                    items[index].copy(
                        mode = CouponItemMode.SELECTABLE,
                        selected = index == selectedIndex,
                        onClick = {
                            selectedIndex = index
                            refreshSelection()
                        }
                    )
                )
            }
        }

        noneRow.setOnClickListener {
            selectedIndex = null
            refreshSelection()
        }

        shell.addSlotView(scroll, DesignTokens.MODAL_ITEM_SPACING)
        val hint = makeCouponText(ctx, DesignTokens.TEXT_SIZE_CAPTION, DesignTokens.LINE_HEIGHT_CAPTION).apply {
            text = CouponLogic.SELECTOR_HINT
            tag = "coupon_selector_hint"
            bindPalette { p -> setTextColor(p.textMuted) }
        }
        shell.addSlotView(hint, DesignTokens.MODAL_ITEM_SPACING)
        shell.setButtons(CouponLogic.SELECTOR_CANCEL, CouponLogic.SELECTOR_CONFIRM, onCancel, { onConfirm(selectedIndex) }, rightType = BtnType.PRIMARY)
        shell.leftButton?.tag = "coupon_selector_cancel"
        shell.rightButton?.tag = "coupon_selector_confirm"
        refreshSelection()
        return shell
    }
}
