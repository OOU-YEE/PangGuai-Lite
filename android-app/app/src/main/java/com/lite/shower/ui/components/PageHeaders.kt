package com.lite.shower.ui.components

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat
import com.lite.shower.R
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 40×40 全透明无底无框返回按钮（Comp/BackButton 9:3472），内嵌 < 线性箭头，染 p.textPrimary。
 */
class BackButtonView(context: Context) : LinearLayout(context) {
    private val iconView: TintedVectorImageView = TintedVectorImageView(context, BasicIconType.BACK)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        contentDescription = context.getString(R.string.action_back)
        isClickable = true
        isFocusable = true
        val iconPx = context.dp(DesignTokens.SIZE_HEADER_ICON)
        addView(iconView, LayoutParams(iconPx, iconPx))
        val btnSize = context.dp(DesignTokens.SIZE_BACK_BUTTON)
        minimumWidth = btnSize
        layoutParams = LayoutParams(btnSize, btnSize)

        bindPalette { p ->
            iconView.setTintOverride(p.textPrimary)
            background = rippleCircle(p.textPrimary)
        }
    }

    private fun rippleCircle(color: Int): RippleDrawable {
        val mask = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
        val ripple = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT) }
        val alphaColor = Color.argb(24, Color.red(color), Color.green(color), Color.blue(color))
        return RippleDrawable(ColorStateList.valueOf(alphaColor), ripple, mask)
    }
}

/**
 * 38×38 圆角 19 bg/subtle 底齿轮按钮（HomeTopBar 设置入口）。
 */
class SettingsCircleButtonView(context: Context) : LinearLayout(context) {
    private val iconView: TintedVectorImageView = TintedVectorImageView(context, BasicIconType.SETTINGS)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        contentDescription = context.getString(R.string.action_settings)
        isClickable = true
        isFocusable = true
        val iconPx = context.dp(DesignTokens.SIZE_HEADER_ICON)
        addView(iconView, LayoutParams(iconPx, iconPx))
        val size = context.dp(DesignTokens.SIZE_SETTINGS_BUTTON)
        minimumWidth = size
        layoutParams = LayoutParams(size, size)

        bindPalette { p ->
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.RADIUS_SETTINGS_BUTTON).toFloat()
                setColor(p.surfaceSubtle)
            }
        }
    }
}

/**
 * SubPageHeader：高 56，左 x=12 40×40 透明返回钮，标题水平居中 18sp Bold、textPrimary。
 */
class SubPageHeaderView(context: Context) : FrameLayout(context) {
    val backButton: BackButtonView = BackButtonView(context)
    val titleView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_HEADER_TITLE
        setTypeface(Typeface.DEFAULT_BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_HEADER_TITLE.toFloat() * resources.configuration.fontScale))
    }

    init {
        val h = context.dp(DesignTokens.HEIGHT_HEADER)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, h)
        val backSize = context.dp(DesignTokens.SIZE_BACK_BUTTON)
        val backLp = LayoutParams(backSize, backSize).apply {
            leftMargin = context.dp(DesignTokens.X_BACK_BUTTON)
            topMargin = (h - backSize) / 2
        }
        addView(backButton, backLp)

        val sideMargin = context.dp(DesignTokens.HEADER_SIDE_MARGIN)
        val titleLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = sideMargin
            rightMargin = sideMargin
            gravity = Gravity.CENTER
        }
        addView(titleView, titleLp)
        bindPalette { p ->
            setBackgroundColor(p.pageBg)
            titleView.setTextColor(p.textPrimary)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, measuredHeight.coerceAtLeast(context.dp(DesignTokens.HEIGHT_HEADER)))
    }

    fun configure(titleText: CharSequence, onBack: (() -> Unit)? = null): SubPageHeaderView {
        titleView.text = titleText
        backButton.setOnClickListener { onBack?.invoke() }
        return this
    }
}

/**
 * HomeTopBar：高 56，左齿轮 + 「月半Lite」18sp Bold，右状态胶囊圆角 14。
 */
class HomeTopBarView(context: Context) : FrameLayout(context) {
    val settingsButton: SettingsCircleButtonView = SettingsCircleButtonView(context)
    val brandTitleView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_BRAND
        setTypeface(Typeface.DEFAULT_BOLD)
        gravity = Gravity.CENTER_VERTICAL
        includeFontPadding = false
        maxLines = 1
    }
    val statusPillView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_HEADER_STATUS_PILL
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_HEADER_STATUS_PILL * resources.configuration.fontScale))
        val px = context.dp(DesignTokens.PADDING_HEADER_STATUS_PILL_X)
        val padY = context.dp((DesignTokens.HEIGHT_HEADER_STATUS_PILL - DesignTokens.LINE_HEIGHT_HEADER_STATUS_PILL) / 2)
        setPadding(px, padY, px, padY)
        minWidth = context.dp(DesignTokens.MIN_WIDTH_HEADER_STATUS_PILL)
    }

    init {
        val h = context.dp(DesignTokens.HEIGHT_HEADER)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, h)

        val settingsSize = context.dp(DesignTokens.SIZE_SETTINGS_BUTTON)
        val settingsLp = LayoutParams(settingsSize, settingsSize).apply {
            leftMargin = context.dp(DesignTokens.SPACING_PAGE_X)
            topMargin = (h - settingsSize) / 2
        }
        addView(settingsButton, settingsLp)

        val brandLp = LayoutParams(LayoutParams.WRAP_CONTENT, h).apply {
            leftMargin = context.dp(DesignTokens.SPACING_PAGE_X) + settingsSize + context.dp(DesignTokens.SPACING_HOME_LEFT_GROUP)
        }
        addView(brandTitleView, brandLp)

        val pillLp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = context.dp(DesignTokens.SPACING_PAGE_X)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        addView(statusPillView, pillLp)

        bindPalette { p ->
            setBackgroundColor(p.pageBg)
            brandTitleView.setTextColor(p.textPrimary)
            brandTitleView.text = context.getString(R.string.app_name)
            statusPillView.setTextColor(p.textBody)
            statusPillView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.RADIUS_HEADER_STATUS_PILL).toFloat()
                setColor(p.surfaceSubtle)
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, measuredHeight.coerceAtLeast(context.dp(DesignTokens.HEIGHT_HEADER)))
    }

    fun configure(statusText: CharSequence, onSettingsClick: (() -> Unit)? = null, onStatusClick: (() -> Unit)? = null): HomeTopBarView {
        statusPillView.text = statusText
        settingsButton.setOnClickListener { onSettingsClick?.invoke() }
        statusPillView.isClickable = onStatusClick != null
        statusPillView.setOnClickListener { onStatusClick?.invoke() }
        return this
    }
}

/**
 * RunningHeader：高 56，居中标题 18sp Bold，无返回箭头。
 */
class RunningHeaderView(context: Context) : FrameLayout(context) {
    val titleView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_HEADER_TITLE
        setTypeface(Typeface.DEFAULT_BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_HEADER_TITLE.toFloat() * resources.configuration.fontScale))
    }

    init {
        val h = context.dp(DesignTokens.HEIGHT_HEADER)
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, h)
        val sideMargin = context.dp(DesignTokens.HEADER_SIDE_MARGIN)
        val titleHeight = context.dp(DesignTokens.LINE_HEIGHT_HEADER_TITLE.toFloat())
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = sideMargin
            rightMargin = sideMargin
            gravity = Gravity.CENTER
        }
        addView(titleView, lp)
        bindPalette { p ->
            setBackgroundColor(p.pageBg)
            titleView.setTextColor(p.textPrimary)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, measuredHeight.coerceAtLeast(context.dp(DesignTokens.HEIGHT_HEADER)))
    }

    fun configure(titleText: CharSequence): RunningHeaderView {
        titleView.text = titleText
        return this
    }
}

object PageHeaders {
    fun subPage(ctx: Context, title: CharSequence, onBack: (() -> Unit)? = null): SubPageHeaderView =
        SubPageHeaderView(ctx).configure(title, onBack)

    fun backButton(ctx: Context, onBack: (() -> Unit)? = null): BackButtonView =
        BackButtonView(ctx).apply { setOnClickListener { onBack?.invoke() } }

    fun home(ctx: Context, statusText: CharSequence, onSettingsClick: (() -> Unit)? = null, onStatusClick: (() -> Unit)? = null): HomeTopBarView =
        HomeTopBarView(ctx).configure(statusText, onSettingsClick, onStatusClick)

    fun running(ctx: Context, title: CharSequence): RunningHeaderView =
        RunningHeaderView(ctx).configure(title)
}
