package com.lite.shower.ui.components

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * Comp/OrderListRow（design-system §7.1 定稿）：
 * 卡内内容区高 64dp HUG（配合分组卡 pad 20 即 318 宽母版行），左 32 圆底 bg/subtle + 20 水滴线性图标（tint textBody），
 * 文字起点 x=44，标题 14sp Medium textPrimary、时间 12sp textMuted；右侧「实付」12sp textMuted + 金额 14sp SemiBold textPrimary 同行，
 * 状态 12sp textMuted（待支付/未支付状态文字绑 textBody，严禁 warning/dot 或 danger 作文字色）；
 * 分割线自文字起点（相对行内容左缘 +44，含行 padding 20 即卡内 x=64）起、末行隐藏；整行可点，无箭头、无行内按钮。
 */
class OrderListRowView(context: Context) : LinearLayout(context) {
    private val iconCircle: FrameLayout = FrameLayout(context)
    val titleView: AppCompatTextView = AppCompatTextView(context)
    val timeView: AppCompatTextView = AppCompatTextView(context)
    val amountPrefixView: AppCompatTextView = AppCompatTextView(context)
    val amountView: AppCompatTextView = AppCompatTextView(context)
    val statusView: AppCompatTextView = AppCompatTextView(context)
    val dividerView: View = View(context)
    private val amountRow: LinearLayout = LinearLayout(context)
    private var emphasizeStatus: Boolean = false

    init {
        orientation = VERTICAL
        val padX = context.dp(DesignTokens.ORDER_ROW_PADDING_X)
        setPadding(padX, 0, padX, 0)
        minimumHeight = context.dp(DesignTokens.ORDER_ROW_MIN_HEIGHT)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        val contentRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(DesignTokens.ORDER_ROW_MIN_HEIGHT)
        }
        iconCircle.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ThemeManager.current.surfaceSubtle)
        }
        val icon = RowIcons.create(context, BasicIconType.DROPLET)
        icon.setGlyphScaleType(ImageView.ScaleType.FIT_CENTER)
        icon.setTintOverride(ThemeManager.current.textBody)
        val glyphSize = context.dp(DesignTokens.ORDER_ROW_ICON_CIRCLE_SIZE * 0.625f)
        iconCircle.addView(icon, FrameLayout.LayoutParams(glyphSize, glyphSize, Gravity.CENTER))
        contentRow.addView(iconCircle, LayoutParams(context.dp(DesignTokens.ORDER_ROW_ICON_CIRCLE_SIZE), context.dp(DesignTokens.ORDER_ROW_ICON_CIRCLE_SIZE)))

        val textGroup = LinearLayout(context).apply { orientation = VERTICAL }
        titleView.apply {
            textSize = DesignTokens.ORDER_ROW_TITLE_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ORDER_ROW_TITLE_LINE_HEIGHT * resources.configuration.fontScale))
        }
        timeView.apply {
            textSize = DesignTokens.ORDER_ROW_TIME_TEXT_SIZE
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ORDER_ROW_TIME_LINE_HEIGHT * resources.configuration.fontScale))
        }
        textGroup.addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        textGroup.addView(timeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.ORDER_ROW_TIME_GAP)
        })
        contentRow.addView(textGroup, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(DesignTokens.ORDER_ROW_ICON_TEXT_GAP)
            marginEnd = context.dp(DesignTokens.ORDER_ROW_TEXT_END_MARGIN)
        })

        val rightGroup = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.END
        }
        amountRow.orientation = if (resources.configuration.fontScale >= 1.5f) VERTICAL else HORIZONTAL
        amountRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        amountPrefixView.apply {
            textSize = DesignTokens.ORDER_ROW_TIME_TEXT_SIZE
            includeFontPadding = false
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ORDER_ROW_TIME_LINE_HEIGHT * resources.configuration.fontScale))
        }
        amountView.apply {
            textSize = DesignTokens.ORDER_ROW_TITLE_TEXT_SIZE
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            includeFontPadding = false
            maxLines = 1
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ORDER_ROW_TITLE_LINE_HEIGHT * resources.configuration.fontScale))
        }
        amountRow.addView(amountPrefixView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        amountRow.addView(amountView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = if (resources.configuration.fontScale >= 1.5f) 0 else context.dp(4)
        })
        statusView.apply {
            textSize = DesignTokens.ORDER_ROW_TIME_TEXT_SIZE
            includeFontPadding = false
            gravity = Gravity.END
            maxLines = 1
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.ORDER_ROW_TIME_LINE_HEIGHT * resources.configuration.fontScale))
        }
        rightGroup.addView(amountRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        rightGroup.addView(statusView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        contentRow.addView(rightGroup, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        addView(contentRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        dividerView.tag = "order_row_divider"
        addView(dividerView, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.ROW_DIVIDER_HEIGHT)).apply {
            marginStart = context.dp(DesignTokens.ORDER_ROW_TEXT_START_IN_CONTENT)
        })
        isClickable = true
        isFocusable = true
        bindPalette { p ->
            iconCircle.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.surfaceSubtle)
            }
            (iconCircle.getChildAt(0) as? TintedVectorImageView)?.setTintOverride(p.textBody)
            titleView.setTextColor(p.textPrimary)
            timeView.setTextColor(p.textMuted)
            amountPrefixView.setTextColor(p.textMuted)
            amountView.setTextColor(p.textPrimary)
            statusView.setTextColor(if (emphasizeStatus) p.textBody else p.textMuted)
            dividerView.setBackgroundColor(p.border)
        }
    }

    fun setContent(
        title: CharSequence,
        timeText: CharSequence,
        amountText: CharSequence,
        amountPrefix: CharSequence = "实付",
        statusText: CharSequence,
        emphasizeStatus: Boolean = false,
        showDivider: Boolean = true,
        onRowClick: (() -> Unit)? = null
    ): OrderListRowView {
        titleView.text = title
        timeView.text = timeText
        amountPrefixView.text = amountPrefix
        amountPrefixView.visibility = if (amountPrefix.isNotBlank()) View.VISIBLE else View.GONE
        amountView.text = amountText
        statusView.text = statusText
        this.emphasizeStatus = emphasizeStatus
        statusView.setTextColor(if (emphasizeStatus) ThemeManager.current.textBody else ThemeManager.current.textMuted)
        dividerView.visibility = if (showDivider) View.VISIBLE else View.GONE
        setOnClickListener { onRowClick?.invoke() }
        isClickable = onRowClick != null
        isFocusable = onRowClick != null
        val contentBg = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(Color.TRANSPARENT) }
        val mask = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(Color.WHITE) }
        background = RippleDrawable(ColorStateList.valueOf(ThemeManager.current.brandSoft), contentBg, mask)
        return this
    }
}

/**
 * 订单详情金额明细行：左标签 14sp textBody、右数值 14sp Medium textPrimary，最小高 28dp 紧凑 HUG。
 */
class OrderAmountRowView(context: Context) : LinearLayout(context) {
    val labelView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.POINTS_ROW_TITLE_TEXT_SIZE
        includeFontPadding = false
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.POINTS_ROW_TITLE_LINE_HEIGHT * resources.configuration.fontScale))
    }
    val valueView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.POINTS_SEMIBOLD_TEXT_SIZE
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        includeFontPadding = false
        gravity = Gravity.END
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.POINTS_SEMIBOLD_LINE_HEIGHT * resources.configuration.fontScale))
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(DesignTokens.ORDER_AMOUNT_ROW_MIN_HEIGHT)
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(valueView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(DesignTokens.SPACING_CARD_INNER)
        })
        bindPalette { p ->
            labelView.setTextColor(p.textBody)
            valueView.setTextColor(p.textPrimary)
        }
    }

    fun setContent(label: CharSequence, value: CharSequence): OrderAmountRowView {
        labelView.text = label
        valueView.text = value
        return this
    }
}

object OrderWidgets {
    fun row(ctx: Context): OrderListRowView = OrderListRowView(ctx)
    fun amountRow(ctx: Context, label: CharSequence, value: CharSequence): OrderAmountRowView =
        OrderAmountRowView(ctx).setContent(label, value)
}
