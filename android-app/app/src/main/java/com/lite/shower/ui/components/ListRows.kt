package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 设置行（Comp/SettingsRow 8:1411）：
 * 高 76dp（单行可压缩 64dp），左 x=16 28×28 无底色线性图标，文字起点 x=56（标题 15sp Bold / 副标题 12sp textBody），
 * 右侧状态文字 12sp textMuted，无右侧 > 箭头；1dp p.border 分割线从 x=56 起，组内末行隐藏。
 */
open class SettingsRowView(context: Context) : FrameLayout(context) {
    private val iconSlot: FrameLayout = FrameLayout(context)
    var iconView: TintedVectorImageView
        private set
    val titleView: AppCompatTextView = AppCompatTextView(context)
    val subtitleView: AppCompatTextView = AppCompatTextView(context)
    val statusView: AppCompatTextView = AppCompatTextView(context)
    val dividerView: View = View(context)
    val actionSlot: FrameLayout = FrameLayout(context)
    private var currentIconType: BasicIconType = BasicIconType.SETTINGS

    protected open val defaultRowHeightDp: Int get() = DesignTokens.SETTINGS_ROW_HEIGHT

    init {
        iconView = createIcon(currentIconType)
        iconSlot.addView(iconView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val iconSize = context.dp(DesignTokens.SIZE_ROW_ICON_BOX)
        addView(iconSlot, LayoutParams(iconSize, iconSize).apply {
            leftMargin = context.dp(DesignTokens.ROW_PADDING_X)
            gravity = Gravity.CENTER_VERTICAL
        })

        titleView.apply {
            textSize = DesignTokens.ROW_TITLE_TEXT_SIZE
            setTypeface(Typeface.DEFAULT_BOLD)
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ROW_TITLE_LINE_HEIGHT * resources.configuration.fontScale))
        }
        val textStart = context.dp(DesignTokens.ROW_TEXT_START_X)
        val statusW = context.dp(DesignTokens.ROW_STATUS_WIDTH)
        val textWidth = context.dp(DesignTokens.WIDTH_PAGE_CONTENT - DesignTokens.ROW_TEXT_START_X - DesignTokens.ROW_STATUS_WIDTH - DesignTokens.SPACING_CARD_INNER)
        addView(titleView, LayoutParams(textWidth, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = textStart
            topMargin = context.dp(DesignTokens.ROW_TEXT_TOP)
        })
        subtitleView.apply {
            textSize = DesignTokens.ROW_SUBTITLE_TEXT_SIZE
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ROW_SUBTITLE_LINE_HEIGHT * resources.configuration.fontScale))
        }
        addView(subtitleView, LayoutParams(textWidth, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = textStart
            topMargin = context.dp(DesignTokens.ROW_SUBTITLE_TOP)
        })
        statusView.apply {
            textSize = DesignTokens.ROW_SUBTITLE_TEXT_SIZE
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ROW_SUBTITLE_LINE_HEIGHT * resources.configuration.fontScale))
        }
        addView(statusView, LayoutParams(statusW, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            marginEnd = context.dp(DesignTokens.ROW_PADDING_X)
        })
        actionSlot.visibility = View.GONE
        addView(actionSlot, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            marginEnd = context.dp(DesignTokens.ROW_PADDING_X)
        })
        dividerView.tag = "row_divider"
        addView(dividerView, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.ROW_DIVIDER_HEIGHT)).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            marginStart = textStart
        })

        minimumHeight = context.dp(DesignTokens.SETTINGS_ROW_HEIGHT)
        isClickable = true
        isFocusable = true
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        bindPalette { p -> applyPalette(p) }
    }

    private fun createIcon(type: BasicIconType): TintedVectorImageView =
        RowIcons.create(context, type).apply { setGlyphScaleType(ImageView.ScaleType.FIT_CENTER) }

    open fun setContent(
        iconType: BasicIconType,
        title: CharSequence,
        subtitle: CharSequence?,
        statusText: CharSequence? = null,
        showDivider: Boolean = true,
        singleLine: Boolean = false
    ): SettingsRowView {
        currentIconType = iconType
        iconSlot.removeAllViews()
        iconView = createIcon(iconType)
        iconSlot.addView(iconView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        titleView.text = title
        subtitleView.text = subtitle ?: ""
        subtitleView.visibility = if (subtitle.isNullOrEmpty() || singleLine) View.GONE else View.VISIBLE
        statusView.text = statusText ?: ""
        statusView.visibility = if (statusText.isNullOrEmpty() || actionSlot.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        setShowDivider(showDivider)
        val baseH = if (singleLine && this !is InfoRowView) DesignTokens.SETTINGS_ROW_COMPACT_HEIGHT else defaultRowHeightDp
        minimumHeight = context.dp(baseH)
        applyRowVerticalLayout(singleLine)
        return this
    }

    fun setActionView(view: View?): SettingsRowView {
        actionSlot.removeAllViews()
        if (view != null) {
            actionSlot.addView(view)
            actionSlot.visibility = View.VISIBLE
            statusView.visibility = View.GONE
        } else {
            actionSlot.visibility = View.GONE
            if (!statusView.text.isNullOrEmpty()) statusView.visibility = View.VISIBLE
        }
        applyTextWidths()
        requestLayout()
        return this
    }

    private var appliedForRowSpecW: Int = 0

    private fun applyTextWidths(availableRowWidthPx: Int = 0) {
        val rightReserveDp = when {
            actionSlot.visibility == View.VISIBLE ->
                DesignTokens.WIDTH_BUTTON_SM + DesignTokens.ROW_PADDING_X
            statusView.visibility == View.VISIBLE ->
                DesignTokens.ROW_STATUS_WIDTH
            else -> DesignTokens.ROW_PADDING_X
        }
        val baseRowW = if (availableRowWidthPx > 0) availableRowWidthPx else context.dp(DesignTokens.WIDTH_PAGE_CONTENT)
        val textWidth = (baseRowW - context.dp(
            DesignTokens.ROW_TEXT_START_X + rightReserveDp + DesignTokens.SPACING_CARD_INNER
        )).coerceAtLeast(context.dp(40))
        appliedForRowSpecW = availableRowWidthPx
        (titleView.layoutParams as LayoutParams).width = textWidth
        (subtitleView.layoutParams as LayoutParams).width = textWidth
    }

    protected open fun applyRowVerticalLayout(singleLine: Boolean) {
        val titleLp = titleView.layoutParams as LayoutParams
        if (singleLine || subtitleView.visibility == View.GONE) {
            titleLp.topMargin = 0
            titleLp.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        } else {
            titleLp.gravity = Gravity.TOP or Gravity.START
            titleLp.topMargin = context.dp(DesignTokens.ROW_TEXT_TOP)
        }
        applyTextWidths()
        titleView.layoutParams = titleLp
        val subLp = subtitleView.layoutParams as LayoutParams
        subLp.topMargin = context.dp(DesignTokens.ROW_SUBTITLE_TOP)
        subtitleView.layoutParams = subLp
    }

    fun setShowDivider(show: Boolean) {
        dividerView.visibility = if (show) View.VISIBLE else View.GONE
    }

    open fun applyPalette(p: ThemePalette) {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        titleView.setTextColor(p.textPrimary)
        subtitleView.setTextColor(p.textBody)
        statusView.setTextColor(p.textMuted)
        dividerView.setBackgroundColor(p.border)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val baseSubTopMargin = if (this is InfoRowView) {
            context.dp(DesignTokens.ROW_SUBTITLE_TOP - 1)
        } else {
            context.dp(DesignTokens.ROW_SUBTITLE_TOP)
        }
        var requiredContentH = minimumHeight
        if (subtitleView.visibility == View.VISIBLE) {
            val rowSpecW = if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) MeasureSpec.getSize(widthMeasureSpec) else 0
            if (rowSpecW > 0) {
                val expectedBase = context.dp(DesignTokens.WIDTH_PAGE_CONTENT)
                val desiredKey = if (rowSpecW < expectedBase) rowSpecW else 0
                if (appliedForRowSpecW != desiredKey) {
                    applyTextWidths(desiredKey)
                }
            }
            val titleW = (titleView.layoutParams as LayoutParams).width
            val exactW = MeasureSpec.makeMeasureSpec(titleW.coerceAtLeast(1), MeasureSpec.EXACTLY)
            titleView.measure(exactW, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val titleH = titleView.measuredHeight
            val titleLp = titleView.layoutParams as LayoutParams
            val titleTop = if (titleLp.topMargin == 0) context.dp(DesignTokens.ROW_TEXT_TOP) else titleLp.topMargin
            val singleTitleH = context.dp(DesignTokens.ROW_TITLE_LINE_HEIGHT) + context.dp(2)
            if (titleH > singleTitleH) {
                subtitleView.layoutParams = (subtitleView.layoutParams as LayoutParams).apply {
                    topMargin = titleTop + titleH + context.dp(4)
                }
                subtitleView.measure(exactW, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                requiredContentH = (titleTop + titleH + context.dp(4) + subtitleView.measuredHeight +
                    context.dp(DesignTokens.ROW_TEXT_TOP)).coerceAtLeast(minimumHeight)
            } else {
                if ((subtitleView.layoutParams as LayoutParams).topMargin != baseSubTopMargin) {
                    subtitleView.layoutParams = (subtitleView.layoutParams as LayoutParams).apply {
                        topMargin = baseSubTopMargin
                    }
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minH = requiredContentH
        val targetH = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(minH)
        } else {
            measuredHeight.coerceAtLeast(minH)
        }
        setMeasuredDimension(measuredWidth, targetH)
    }
}

/**
 * 信息行（Comp/InfoRow 9:12412）：88dp 标准 / 80dp 单行 / 100dp 说明卡，同卡内统一行高不混用。
 * 分割线贴行底（x=56 起，末行隐藏）。
 */
class InfoRowView(context: Context) : SettingsRowView(context) {
    var rowHeightMode: RowHeightMode = RowHeightMode.STANDARD
        private set

    enum class RowHeightMode(val heightDp: Int) {
        STANDARD(DesignTokens.INFO_ROW_HEIGHT),
        SINGLE(DesignTokens.INFO_ROW_SINGLE_HEIGHT),
        NOTE(DesignTokens.INFO_ROW_NOTE_HEIGHT)
    }

    override val defaultRowHeightDp: Int get() = rowHeightMode.heightDp

    fun setRowHeightMode(mode: RowHeightMode) {
        rowHeightMode = mode
        minimumHeight = context.dp(mode.heightDp)
        requestLayout()
    }

    override fun setContent(
        iconType: BasicIconType,
        title: CharSequence,
        subtitle: CharSequence?,
        statusText: CharSequence?,
        showDivider: Boolean,
        singleLine: Boolean
    ): InfoRowView {
        super.setContent(iconType, title, subtitle, statusText, showDivider, singleLine || rowHeightMode == RowHeightMode.SINGLE)
        return this
    }

    override fun applyRowVerticalLayout(singleLine: Boolean) {
        super.applyRowVerticalLayout(singleLine)
        val subLp = subtitleView.layoutParams as LayoutParams
        subLp.topMargin = context.dp(DesignTokens.ROW_SUBTITLE_TOP - 1)
        subtitleView.layoutParams = subLp
    }
}

object ListRows {
    fun settings(ctx: Context, icon: BasicIconType, title: CharSequence, subtitle: CharSequence? = null, status: CharSequence? = null, showDivider: Boolean = true, onClick: (() -> Unit)? = null): SettingsRowView =
        SettingsRowView(ctx).apply {
            setContent(icon, title, subtitle, status, showDivider)
            if (onClick != null) setOnClickListener { onClick() } else {
                isClickable = false
                isFocusable = false
            }
        }

    fun info(ctx: Context, icon: BasicIconType, title: CharSequence, body: CharSequence?, showDivider: Boolean = true, mode: InfoRowView.RowHeightMode = InfoRowView.RowHeightMode.STANDARD): InfoRowView =
        InfoRowView(ctx).apply {
            setRowHeightMode(mode)
            setContent(icon, title, body, null, showDivider, body.isNullOrEmpty() || mode == InfoRowView.RowHeightMode.SINGLE)
            isClickable = false
            isFocusable = false
        }
}
