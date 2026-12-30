package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat
import com.lite.shower.R
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 1A 基础验证需要的线性图标类型（仅实现基础验证所需图标，业务行图标在 Phase 1B 按需补齐）。
 */
enum class BasicIconType {
    BACK, SETTINGS, CLOSE, BRAND_MARK_FG,
    USER, DEVICE, PALETTE, GUIDE, INFO, SCAN, SHIELD, PIN, STOP,
    LOCK, CHECK, DOC, CLOCK, EDIT, DROPLET, SUN, MOON, STAR, COUPON
}

object RowIcons {
    fun create(context: Context, type: BasicIconType): TintedVectorImageView =
        TintedVectorImageView(context, type)

    /** 基础 BrandMark 前景图形（G1-S8 偏心切圆单色矢量），底色由外层容器或预览按 p.brandMarkBg 提供。 */
    fun brandMarkGlyph(context: Context): TintedVectorImageView =
        TintedVectorImageView(context, BasicIconType.BRAND_MARK_FG)
}

/**
 * 线性矢量图标 View：默认绑 Palette 的 textPrimary（或显式覆盖色）染色，切换主题时自动更新。
 */
class TintedVectorImageView(
    context: Context,
    private val type: BasicIconType
) : androidx.appcompat.widget.AppCompatImageView(context) {

    private var tintOverride: Int? = null
    private var scaleTypeOverride: ImageView.ScaleType? = null

    /** 调用点显式指定缩放方式；未指定时保持默认 CENTER（28dp 与 BrandMark 依赖）。 */
    fun setGlyphScaleType(type: ImageView.ScaleType?) {
        scaleTypeOverride = type
        scaleType = type ?: ImageView.ScaleType.CENTER
    }

    fun setTintOverride(color: Int?) {
        tintOverride = color
        applyPalette(ThemeManager.current)
    }

    fun applyPalette(p: ThemePalette) {
        val tint = tintOverride ?: p.textPrimary
        val resId = when (type) {
            BasicIconType.BACK -> R.drawable.ic_1a_back
            BasicIconType.SETTINGS -> R.drawable.ic_1a_settings
            BasicIconType.CLOSE -> R.drawable.ic_1a_close
            BasicIconType.BRAND_MARK_FG -> R.drawable.ic_1a_brand_mark_fg
            BasicIconType.USER -> R.drawable.ic_1b_user
            BasicIconType.DEVICE -> R.drawable.ic_1b_device
            BasicIconType.PALETTE -> R.drawable.ic_1b_palette
            BasicIconType.GUIDE -> R.drawable.ic_1b_guide
            BasicIconType.INFO -> R.drawable.ic_1b_info
            BasicIconType.SCAN -> R.drawable.ic_1b_scan
            BasicIconType.SHIELD -> R.drawable.ic_1b_shield
            BasicIconType.PIN -> R.drawable.ic_1b_pin
            BasicIconType.STOP -> R.drawable.ic_1b_stop
            BasicIconType.LOCK -> R.drawable.ic_1b_lock
            BasicIconType.CHECK -> R.drawable.ic_1b_check
            BasicIconType.DOC -> R.drawable.ic_1b_doc
            BasicIconType.CLOCK -> R.drawable.ic_1b_clock
            BasicIconType.EDIT -> R.drawable.ic_1b_edit
            BasicIconType.DROPLET -> R.drawable.ic_1b_droplet
            BasicIconType.SUN -> R.drawable.ic_1b_sun
            BasicIconType.MOON -> R.drawable.ic_1b_moon
            BasicIconType.STAR -> R.drawable.ic_1b_star
            BasicIconType.COUPON -> R.drawable.ic_1b_coupon
        }
        if (type == BasicIconType.BRAND_MARK_FG) {
            scaleType = scaleTypeOverride ?: ScaleType.CENTER
            setImageResource(resId)
            return
        }
        scaleType = scaleTypeOverride ?: ScaleType.CENTER
        setImageDrawable(
            VectorDrawableCompat.create(resources, resId, null)?.apply { setTint(tint) }
        )
    }

    init {
        scaleType = ScaleType.CENTER
        importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
        bindPalette { p -> applyPalette(p) }
    }
}

/**
 * 圆底图标容器（28/32dp，`p.surfaceSubtle` 圆形底）：内容支持 RowIcon 线性矢量或 +/− 符号文本。
 * 不修改 RowIcon / TintedVectorImageView 本体 28×28 透明无底规格。
 */
class CircleIconView(
    context: Context,
    private val boxSizeDp: Int = DesignTokens.CIRCLE_ICON_SIZE_SMALL
) : FrameLayout(context) {
    private var iconView: TintedVectorImageView? = null
    private val symbolView: AppCompatTextView = AppCompatTextView(context)
    var appliedBgColor: Int = 0
        private set

    init {
        val sizePx = context.dp(boxSizeDp)
        layoutParams = MarginLayoutParams(sizePx, sizePx)
        minimumWidth = sizePx
        minimumHeight = sizePx
        symbolView.apply {
            textSize = DesignTokens.CIRCLE_ICON_SYMBOL_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            includeFontPadding = false
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.CIRCLE_ICON_SYMBOL_LINE_HEIGHT * resources.configuration.fontScale))
            visibility = VISIBLE
        }
        addView(symbolView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        bindPalette { p -> applyCirclePalette(p) }
    }

    fun setIcon(iconType: BasicIconType): CircleIconView {
        iconView?.let { removeView(it) }
        val glyphSize = context.dp(boxSizeDp * DesignTokens.CIRCLE_ICON_GLYPH_RATIO)
        val iv = RowIcons.create(context, iconType)
        iv.setGlyphScaleType(ImageView.ScaleType.FIT_CENTER)
        iconView = iv
        symbolView.visibility = GONE
        addView(iv, LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
        return this
    }

    fun setSymbol(symbol: CharSequence): CircleIconView {
        iconView?.let { removeView(it); iconView = null }
        symbolView.text = symbol
        symbolView.visibility = VISIBLE
        return this
    }

    fun applyCirclePalette(p: ThemePalette) {
        appliedBgColor = p.surfaceSubtle
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(p.surfaceSubtle)
        }
        symbolView.setTextColor(p.textBody)
    }
}
