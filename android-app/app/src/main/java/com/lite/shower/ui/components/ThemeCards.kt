package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 品牌标识（Comp/BrandMark 14:1993）：深石墨恒定底 + G1-S8 偏心切圆单色月牙负形矢量。
 * 支持 56×56（默认）、72×72（09 首启态）等尺寸；图形按徽章边长 72% 等比居中。
 */
class BrandMarkView(context: Context, sizeDp: Int = DesignTokens.SIZE_BRAND_MARK) : FrameLayout(context) {
    private val glyphView: AppCompatImageView = AppCompatImageView(context)
    private val boxSizePx = context.dp(sizeDp)
    private val cornerPx = context.dp(if (sizeDp >= DesignTokens.SIZE_BRAND_MARK_FIRST_LAUNCH) DesignTokens.RADIUS_BRAND_MARK_FIRST_LAUNCH else DesignTokens.RADIUS_BRAND_MARK)

    init {
        layoutParams = LayoutParams(boxSizePx, boxSizePx)
        minimumWidth = boxSizePx
        minimumHeight = boxSizePx
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerPx.toFloat()
        }
        val glyphPx = (boxSizePx * DesignTokens.BRAND_MARK_GLYPH_RATIO).toInt()
        addView(glyphView, LayoutParams(glyphPx, glyphPx, Gravity.CENTER))
        glyphView.setImageResource(com.lite.shower.R.drawable.ic_1a_brand_mark_fg)
        glyphView.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        glyphView.imageTintList = null
        bindPalette { p -> applyPalette(p) }
    }

    fun applyPalette(p: ThemePalette) {
        (background as? GradientDrawable)?.setColor(p.brandMarkBg)
        glyphView.setColorFilter(p.brandMarkFg)
    }
}

/**
 * 主题实时缩略预览（Comp/ThemeLivePreview 14:2474）：167×196。
 * 显式接收传入的 ThemePalette 画缩略图：暖石卡永远画暖石、墨玉卡永远画墨玉，不随当前生效主题翻转。
 */
class ThemeLivePreviewView(
    context: Context,
    previewPalette: ThemePalette,
    private val compactThumb: Boolean = false
) : FrameLayout(context) {
    private val previewP: ThemePalette = previewPalette
    val boundPalette: ThemePalette get() = previewP
    val previewRootColor: Int get() = previewP.pageBg
    private val topBarBar: View
    private val cardBox: FrameLayout
    private val hintText: AppCompatTextView
    private val bottomLeftPill: View
    private val bottomRightPill: View

    init {
        val w = context.dp(DesignTokens.THEME_LIVE_WIDTH)
        val h = context.dp(DesignTokens.THEME_LIVE_HEIGHT)
        layoutParams = LayoutParams(w, h)
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, context.dp(DesignTokens.THEME_LIVE_RADIUS).toFloat())
            }
        }
        setBackgroundColor(previewP.pageBg)

        val topBarH = if (compactThumb) 18 else 22
        val cardTop = if (compactThumb) 32 else 40
        val cardH = if (compactThumb) 76 else 94
        val hintTop = if (compactThumb) 114 else 138
        val bottomTop = if (compactThumb) 138 else 162
        val bottomH = if (compactThumb) 20 else 24

        topBarBar = View(context).apply { background = solidBar(previewP.surface, 6f) }
        addView(topBarBar, LayoutParams(context.dp(143), context.dp(topBarH)).apply { leftMargin = context.dp(12); topMargin = context.dp(10) })

        cardBox = FrameLayout(context).apply { background = solidBar(previewP.surface, 14f) }
        val cardLine1 = View(context).apply { background = solidBar(previewP.textPrimary, 4f) }
        val cardLine2 = View(context).apply { background = solidBar(previewP.textMuted, 3f) }
        val cardPill = View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(previewP.sage) }
        }
        cardBox.addView(cardLine1, LayoutParams(context.dp(64), context.dp(8)).apply { leftMargin = context.dp(12); topMargin = context.dp(18) })
        cardBox.addView(cardLine2, LayoutParams(context.dp(88), context.dp(6)).apply { leftMargin = context.dp(12); topMargin = context.dp(36) })
        cardBox.addView(cardPill, LayoutParams(context.dp(8), context.dp(8)).apply { rightMargin = context.dp(12); topMargin = context.dp(18); gravity = Gravity.TOP or Gravity.END })
        addView(cardBox, LayoutParams(context.dp(143), context.dp(cardH)).apply { leftMargin = context.dp(12); topMargin = context.dp(cardTop) })

        hintText = AppCompatTextView(context).apply {
            text = "自动检查设备与定位"
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, DesignTokens.TEXT_SIZE_CAPTION)
            maxLines = 1
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextColor(previewP.textBody)
        }
        addView(hintText, LayoutParams(context.dp(143), context.dp(20)).apply { leftMargin = context.dp(12); topMargin = context.dp(hintTop) })

        bottomLeftPill = View(context).apply { background = solidBar(previewP.surfaceSubtle, 12f) }
        bottomRightPill = View(context).apply { background = solidBar(previewP.controlTrack, 12f) }
        addView(bottomLeftPill, LayoutParams(context.dp(38), context.dp(bottomH)).apply { leftMargin = context.dp(12); topMargin = context.dp(bottomTop) })
        addView(bottomRightPill, LayoutParams(context.dp(99), context.dp(bottomH)).apply { leftMargin = context.dp(56); topMargin = context.dp(bottomTop) })
        applyResponsiveWidth(w)
    }

    private fun applyResponsiveWidth(widthPx: Int) {
        val inset = context.dp(12)
        val innerW = (widthPx - 2 * inset).coerceAtLeast(0)
        (topBarBar.layoutParams as LayoutParams).width = innerW
        (cardBox.layoutParams as LayoutParams).width = innerW
        (hintText.layoutParams as LayoutParams).width = innerW
        (bottomRightPill.layoutParams as LayoutParams).width = (widthPx - context.dp(56) - inset).coerceAtLeast(0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val specMode = MeasureSpec.getMode(widthMeasureSpec)
        val specSize = MeasureSpec.getSize(widthMeasureSpec)
        val availablePx = if (specMode == MeasureSpec.UNSPECIFIED) 0 else specSize
        val targetW = AdaptiveWidthLogic.targetWidthPx(
            desiredDp = DesignTokens.THEME_LIVE_WIDTH,
            availablePx = availablePx,
            density = resources.displayMetrics.density
        )
        applyResponsiveWidth(targetW)
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(targetW, MeasureSpec.EXACTLY),
            heightMeasureSpec
        )
    }

    private fun solidBar(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dp(radiusDp).toFloat()
            setColor(color)
        }
}

/**
 * 主题预览选择卡（Comp/ThemePreviewLight/Dark 9:4423 / 9:4437）：167×206。
 * 缩略图 167×164 圆角 22 + 下方图标与 14sp Medium 名称；选中 2.5dp brand 描边 + 右上 26×26 勾选圆标，未选 1dp border。
 */
class ThemePreviewCard(context: Context, private val cardPreviewPalette: ThemePalette) : FrameLayout(context) {
    private val thumbFrame: FrameLayout = FrameLayout(context)
    val livePreview: ThemeLivePreviewView = ThemeLivePreviewView(context, cardPreviewPalette, compactThumb = true)
    val labelRow: LinearLayout = LinearLayout(context)
    private val labelIcon: TintedVectorImageView
    val nameView: AppCompatTextView = AppCompatTextView(context)
    val checkBadge: FrameLayout = FrameLayout(context)
    private val checkIcon: TintedVectorImageView = TintedVectorImageView(context, BasicIconType.CHECK)
    private var selected: Boolean = false
    var onThemeSelected: ((ThemePalette) -> Unit)? = null

    init {
        val w = context.dp(DesignTokens.THEME_CARD_WIDTH)
        val h = context.dp(DesignTokens.THEME_CARD_HEIGHT)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, h)
        minimumWidth = 0
        minimumHeight = h
        isClickable = true
        isFocusable = true

        livePreview.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.THEME_CARD_THUMB_HEIGHT))
        thumbFrame.addView(livePreview)
        addView(thumbFrame, LayoutParams(w, context.dp(DesignTokens.THEME_CARD_THUMB_HEIGHT)))

        labelIcon = TintedVectorImageView(
            context,
            if (cardPreviewPalette.id == ThemeManager.INK_DARK_ID) BasicIconType.MOON else BasicIconType.SUN
        ).apply { setGlyphScaleType(android.widget.ImageView.ScaleType.FIT_CENTER) }
        checkIcon.setGlyphScaleType(android.widget.ImageView.ScaleType.FIT_CENTER)
        labelRow.orientation = LinearLayout.HORIZONTAL
        labelRow.gravity = Gravity.CENTER
        val iconPx = context.dp(DesignTokens.THEME_CARD_LABEL_ICON_SIZE)
        labelRow.addView(labelIcon, LinearLayout.LayoutParams(iconPx, iconPx))
        nameView.apply {
            text = cardPreviewPalette.displayName
            textSize = DesignTokens.THEME_CARD_LABEL_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.THEME_CARD_LABEL_LINE_HEIGHT * resources.configuration.fontScale))
        }
        labelRow.addView(nameView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = context.dp(DesignTokens.SPACING_CARD_INNER)
        })
        addView(labelRow, LayoutParams(w, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP
            topMargin = context.dp(DesignTokens.THEME_CARD_LABEL_TOP - 8)
        })

        val cs = context.dp(DesignTokens.THEME_CARD_CHECK_ICON_SIZE)
        checkBadge.addView(checkIcon, LayoutParams(cs, cs, Gravity.CENTER))
        val badgeSize = context.dp(DesignTokens.THEME_CARD_CHECK_SIZE)
        addView(checkBadge, LayoutParams(badgeSize, badgeSize).apply {
            gravity = Gravity.TOP or Gravity.END
            rightMargin = context.dp(DesignTokens.THEME_CARD_CHECK_MARGIN_TOP)
            topMargin = context.dp(DesignTokens.THEME_CARD_CHECK_MARGIN_TOP)
        })

        setOnClickListener { onThemeSelected?.invoke(cardPreviewPalette) }
        bindPalette { p -> renderPalette(p) }
    }

    fun setSelectedState(isSelected: Boolean) {
        selected = isSelected
        renderPalette(ThemeManager.current)
    }

    fun isSelectedTheme(): Boolean = selected

    fun renderPalette(p: ThemePalette) {
        val r = context.dp(DesignTokens.THEME_CARD_THUMB_RADIUS).toFloat()
        val strokePx = context.dp(if (selected) DesignTokens.THEME_CARD_SELECTED_STROKE else DesignTokens.THEME_CARD_UNSELECTED_STROKE)
        thumbFrame.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            if (selected) setStroke(strokePx, p.brand) else setStroke(strokePx, p.border)
        }
        thumbFrame.clipToOutline = true
        thumbFrame.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, r)
            }
        }
        nameView.setTextColor(p.textPrimary)
        labelIcon.setTintOverride(p.textPrimary)
        checkBadge.visibility = if (selected) View.VISIBLE else View.GONE
        checkBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(p.brand)
        }
        checkIcon.setTintOverride(p.onBrand)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val specMode = MeasureSpec.getMode(widthMeasureSpec)
        val specSize = MeasureSpec.getSize(widthMeasureSpec)
        val availablePx = if (specMode == MeasureSpec.UNSPECIFIED) 0 else specSize
        val targetW = AdaptiveWidthLogic.targetWidthPx(
            desiredDp = DesignTokens.THEME_CARD_WIDTH,
            availablePx = availablePx,
            density = resources.displayMetrics.density
        )
        (thumbFrame.layoutParams as LayoutParams).width = targetW
        (labelRow.layoutParams as LayoutParams).width = targetW
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(targetW, MeasureSpec.EXACTLY),
            heightMeasureSpec
        )
        val minH = context.dp(DesignTokens.THEME_CARD_HEIGHT)
        val labelH = labelRow.measuredHeight
        val neededH = (context.dp(DesignTokens.THEME_CARD_LABEL_TOP - 8) + labelH + context.dp(8)).coerceAtLeast(minH)
        setMeasuredDimension(targetW, maxOf(minH, neededH, measuredHeight))
    }
}

object ThemeCards {
    fun previewCard(ctx: Context, palette: ThemePalette, selected: Boolean, onSelect: ((ThemePalette) -> Unit)? = null): ThemePreviewCard =
        ThemePreviewCard(ctx, palette).apply {
            onThemeSelected = onSelect
            setSelectedState(selected)
        }

    fun livePreview(ctx: Context, palette: ThemePalette): ThemeLivePreviewView = ThemeLivePreviewView(ctx, palette)

    fun brandMark(ctx: Context, sizeDp: Int = DesignTokens.SIZE_BRAND_MARK): BrandMarkView = BrandMarkView(ctx, sizeDp)
}
