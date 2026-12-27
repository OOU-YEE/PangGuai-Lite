package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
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

/**
 * Comp/HomeTile（Pixso P5 定稿，design-system §6.2 第 4 条）：
 * 172×172 最小高 HUG、圆角 radius/card 20、填充 bg/surface、无边框、padding/tile=16。
 * 槽位：顶部 28 无底色线性 RowIcon + 12sp Medium 标题 → 28sp Bold 主数字 → 13sp Medium 副文案 →
 * 底部槽位（24 高 compact StatusPill 或 12sp 文字链接）。整卡可点，无内部独立按钮。
 * 宽由外层 weight 等分（(358−14)/2=172），窄屏随容器收缩不溢出；fontScale>=1.5 时高度 HUG 自适应。
 */
class HomeTileView(context: Context) : LinearLayout(context) {
    private val iconHolder: FrameLayout = FrameLayout(context)
    val titleView: AppCompatTextView = AppCompatTextView(context)
    val numberView: AppCompatTextView = AppCompatTextView(context)
    val subTextView: AppCompatTextView = AppCompatTextView(context)
    val bottomSlot: FrameLayout = FrameLayout(context)
    val statusPill: StatusPillView = StatusWidgets.compactPill(context, StatusTone.NEUTRAL, "") { it.textBody }
    val linkView: AppCompatTextView = AppCompatTextView(context)
    private val numberSubRow: LinearLayout = LinearLayout(context)
    var appliedCornerRadiusPx: Int = 0
        private set
    private var pillMode: Boolean = false
    private var bottomText: CharSequence = ""
    private var bottomTone: StatusTone = StatusTone.NEUTRAL
    private var pillColorSlot: ((ThemePalette) -> Int)? = null

    init {
        orientation = VERTICAL
        minimumHeight = context.dp(DesignTokens.HOME_TILE_MIN_HEIGHT)
        val pad = context.dp(DesignTokens.PADDING_TILE)
        setPadding(pad, pad, pad, pad)
        clipToOutline = true
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(DesignTokens.HOME_TILE_ICON_SIZE)
        }
        iconHolder.addView(RowIcons.create(context, BasicIconType.STAR), iconParams())
        topRow.addView(iconHolder, LayoutParams(context.dp(DesignTokens.HOME_TILE_ICON_SIZE), context.dp(DesignTokens.HOME_TILE_ICON_SIZE)))
        titleView.apply {
            textSize = DesignTokens.HOME_TILE_TEXT_SIZE_TITLE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.HOME_TILE_LINE_HEIGHT_TITLE * resources.configuration.fontScale))
        }
        topRow.addView(titleView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(DesignTokens.HOME_TILE_ICON_TEXT_GAP)
        })
        addView(topRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        numberSubRow.orientation = VERTICAL
        numberView.apply {
            textSize = DesignTokens.HOME_TILE_NUMBER_TEXT_SIZE
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            maxLines = 1
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.HOME_TILE_NUMBER_LINE_HEIGHT * resources.configuration.fontScale))
        }
        subTextView.apply {
            textSize = DesignTokens.HOME_TILE_SUB_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = if (resources.configuration.fontScale >= 1.5f) Int.MAX_VALUE else 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.HOME_TILE_SUB_LINE_HEIGHT * resources.configuration.fontScale))
        }
        numberSubRow.addView(numberView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        numberSubRow.addView(subTextView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.HOME_TILE_NUMBER_TO_SUB_GAP)
            gravity = if (resources.configuration.fontScale >= 1.5f) Gravity.START else Gravity.END
        })
        addView(numberSubRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.HOME_TILE_TITLE_TO_NUMBER_GAP)
        })

        statusPill.labelColorSlot = { it.textBody }
        statusPill.visibility = View.GONE
        bottomSlot.addView(statusPill, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        linkView.apply {
            textSize = DesignTokens.HOME_TILE_LINK_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(DesignTokens.HOME_TILE_BOTTOM_MIN_HEIGHT)
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.HOME_TILE_LINK_LINE_HEIGHT * resources.configuration.fontScale))
        }
        bottomSlot.addView(linkView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        addView(bottomSlot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.HOME_TILE_SUB_TO_BOTTOM_GAP)
        })

        isClickable = true
        isFocusable = true
        bindPalette { p -> applyPalette(p) }
    }

    private fun iconParams(): FrameLayout.LayoutParams {
        val s = context.dp(DesignTokens.HOME_TILE_ICON_SIZE)
        return FrameLayout.LayoutParams(s, s, Gravity.CENTER)
    }

    fun setContent(
        iconType: BasicIconType,
        title: CharSequence,
        numberText: CharSequence,
        subText: CharSequence,
        bottom: View?,
        onTileClick: (() -> Unit)? = null
    ): HomeTileView {
        iconHolder.removeAllViews()
        iconHolder.addView(RowIcons.create(context, iconType), iconParams())
        titleView.text = title
        numberView.text = numberText
        subTextView.text = subText
        bottomSlot.removeAllViews()
        if (bottom != null) {
            pillMode = bottom is StatusPillView
            bottom.visibility = View.VISIBLE
            bottomSlot.addView(bottom, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        } else {
            pillMode = false
        }
        setOnClickListener { onTileClick?.invoke() }
        isClickable = onTileClick != null
        isFocusable = onTileClick != null
        applyPalette(ThemeManager.current)
        return this
    }

    fun setBottomLink(text: CharSequence): HomeTileView {
        pillMode = false
        bottomText = text
        bottomSlot.removeAllViews()
        linkView.visibility = View.VISIBLE
        linkView.text = text
        bottomSlot.addView(linkView, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        applyPalette(ThemeManager.current)
        return this
    }

    fun setBottomPill(tone: StatusTone, text: CharSequence): HomeTileView {
        pillMode = true
        bottomTone = tone
        bottomText = text
        bottomSlot.removeAllViews()
        statusPill.visibility = View.VISIBLE
        statusPill.setStatus(tone, text)
        statusPill.minimumHeight = context.dp(DesignTokens.HOME_TILE_BOTTOM_MIN_HEIGHT)
        bottomSlot.addView(statusPill, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        applyPalette(ThemeManager.current)
        return this
    }

    fun setBottomEmpty(): HomeTileView {
        bottomText = ""
        bottomSlot.removeAllViews()
        return this
    }

    fun applyPalette(p: ThemePalette) {
        appliedCornerRadiusPx = context.dp(DesignTokens.RADIUS_CARD)
        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = appliedCornerRadiusPx.toFloat()
            setColor(p.surface)
            setStroke(0, Color.TRANSPARENT)
        }
        val ripple = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(Color.WHITE) }
        background = RippleDrawable(ColorStateList.valueOf(p.brandSoft), content, ripple)
        titleView.setTextColor(p.textMuted)
        numberView.setTextColor(p.textPrimary)
        subTextView.setTextColor(p.textBody)
        linkView.setTextColor(p.textBody)
        if (pillMode) statusPill.setStatus(bottomTone, bottomText)
    }
}

object HomeTiles {
    fun create(ctx: Context): HomeTileView = HomeTileView(ctx)
}
