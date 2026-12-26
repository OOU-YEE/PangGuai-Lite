package com.lite.shower.ui.components

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import android.graphics.Typeface
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

enum class BtnType { PRIMARY, SECONDARY, DANGER, DANGER_SOFT }
enum class BtnState { DEFAULT, LOADING, DISABLED }

enum class BtnSmallType { SOFT, NEUTRAL, DISABLED }
enum class BtnCapsuleType { PRIMARY, SUBTLE }

/**
 * BtnCapsule 96×32（母版 37:2257，实测 cornerRadius=16）：12sp Medium，12% 波纹，LOADING 防重。
 * fontScale > 1 时宽度允许自适应撑大、高度按行高保底，避免大字号下「签到日历 ›」截断。
 */
class UiBtnCapsuleView(context: Context) : androidx.appcompat.widget.AppCompatButton(context) {
    private var capsuleType: BtnCapsuleType = BtnCapsuleType.SUBTLE
    private var btnState: BtnState = BtnState.DEFAULT
    private var actionListener: (() -> Unit)? = null
    var appliedCornerRadiusPx: Int = 0
        private set
    var appliedBgColor: Int = 0
        private set

    init {
        isAllCaps = false
        gravity = Gravity.CENTER
        textAlignment = TEXT_ALIGNMENT_CENTER
        textSize = DesignTokens.BTN_CAPSULE_TEXT_SIZE
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.BTN_CAPSULE_LINE_HEIGHT * resources.configuration.fontScale))
        if (resources.configuration.fontScale > 1f) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this,
                context.dp(10),
                context.dp(DesignTokens.BTN_CAPSULE_TEXT_SIZE.toInt()),
                context.dp(1),
                android.util.TypedValue.COMPLEX_UNIT_PX
            )
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.BTN_CAPSULE_LINE_HEIGHT))
        }
        includeFontPadding = false
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        setLines(1)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        stateListAnimator = null
        elevation = 0f
        translationZ = 0f
        val padH = context.dp(DesignTokens.BTN_CAPSULE_PADDING_X)
        setPadding(padH, 0, padH, 0)
        super.setOnClickListener { if (btnState != BtnState.LOADING) actionListener?.invoke() }
        layoutParams = android.view.ViewGroup.MarginLayoutParams(
            context.dp(DesignTokens.BTN_CAPSULE_WIDTH),
            context.dp(DesignTokens.BTN_CAPSULE_HEIGHT)
        )
        bindPalette { p -> applyCapsulePalette(p) }
    }

    fun configureCapsule(
        label: CharSequence,
        type: BtnCapsuleType = capsuleType,
        state: BtnState = btnState,
        onClick: (() -> Unit)? = actionListener
    ): UiBtnCapsuleView {
        text = label
        capsuleType = type
        btnState = state
        actionListener = onClick
        applyCapsulePalette(com.lite.shower.ui.theme.ThemeManager.current)
        return this
    }

    fun setCapsuleState(state: BtnState) {
        btnState = state
        applyCapsulePalette(com.lite.shower.ui.theme.ThemeManager.current)
    }

    override fun setOnClickListener(l: View.OnClickListener?) {
        actionListener = if (l == null) null else ({ l.onClick(this) })
    }

    fun applyCapsulePalette(p: ThemePalette) {
        val bgColor: Int
        val fgColor: Int
        when {
            btnState == BtnState.DISABLED -> { bgColor = p.surfaceSubtle; fgColor = p.textDisabled }
            capsuleType == BtnCapsuleType.PRIMARY -> { bgColor = p.brand; fgColor = p.onBrand }
            else -> { bgColor = p.surfaceSubtle; fgColor = p.textPrimary }
        }
        setTextColor(fgColor)
        appliedBgColor = bgColor
        isEnabled = true
        isClickable = btnState != BtnState.DISABLED
        isFocusable = btnState != BtnState.DISABLED
        val radius = context.dp(DesignTokens.BTN_CAPSULE_RADIUS).toFloat()
        appliedCornerRadiusPx = radius.toInt()
        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(bgColor)
        }
        val rippleColor = if (capsuleType == BtnCapsuleType.PRIMARY) p.brandPressed else p.brand
        val rippleAlpha = if (btnState == BtnState.DEFAULT) 0.12f else 0.06f
        val rippleTint = Color.argb(
            (rippleAlpha * 255).toInt().coerceIn(0, 255),
            Color.red(rippleColor), Color.green(rippleColor), Color.blue(rippleColor)
        )
        ViewCompat.setBackground(this, RippleDrawable(ColorStateList.valueOf(rippleTint), content, null))
    }

    override fun setBackground(drawable: android.graphics.drawable.Drawable?) {
        super.setBackground(drawable)
        val padH = context.dp(DesignTokens.BTN_CAPSULE_PADDING_X)
        super.setPadding(padH, 0, padH, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minH = context.dp(DesignTokens.BTN_CAPSULE_HEIGHT)
        val minW = context.dp(DesignTokens.BTN_CAPSULE_WIDTH)
        val targetH = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(minH)
            else -> measuredHeight.coerceAtLeast(minH)
        }
        val targetW = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY && resources.configuration.fontScale <= 1f) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else {
            val specW = MeasureSpec.getSize(widthMeasureSpec)
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.AT_MOST && specW > 0 && resources.configuration.fontScale <= 1f) {
                specW.coerceAtMost(measuredWidth.coerceAtLeast(minW)).coerceAtLeast(minW)
            } else {
                measuredWidth.coerceAtLeast(minW)
            }
        }
        if (targetW != measuredWidth || targetH != measuredHeight) setMeasuredDimension(targetW, targetH)
    }
}

/**
 * 符合 Pixso Btn 母版的可复用按钮（AppCompatButton 子类）。
 * 样式只依赖 DesignTokens 尺寸与 ThemePalette 槽位；切换 Palette 时原地重绘，不改 View 树。
 */
class UiBtnView(context: Context) : androidx.appcompat.widget.AppCompatButton(context) {
    private var btnType: BtnType = BtnType.PRIMARY
    private var btnState: BtnState = BtnState.DEFAULT
    private var actionListener: (() -> Unit)? = null
    var appliedCornerRadiusPx: Int = 0
        private set
    var appliedBgColor: Int = 0
        private set

    init {
        isAllCaps = false
        gravity = Gravity.CENTER
        textAlignment = TEXT_ALIGNMENT_CENTER
        textSize = DesignTokens.TEXT_SIZE_BUTTON
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON * resources.configuration.fontScale))
        if (resources.configuration.fontScale > 1f) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this,
                context.dp(11),
                context.dp(DesignTokens.TEXT_SIZE_BUTTON.toInt()),
                context.dp(1),
                android.util.TypedValue.COMPLEX_UNIT_PX
            )
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON))
        }
        includeFontPadding = false
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        // 保证单行文字框横向铺满并垂直居中（对齐 Pixso textAutoResize=NONE + STRETCH）
        setLines(1)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        stateListAnimator = null
        elevation = 0f
        translationZ = 0f
        val padH = context.dp(DesignTokens.PADDING_BUTTON_X)
        setPadding(padH, 0, padH, 0)
        super.setOnClickListener {
            if (btnState != BtnState.LOADING) actionListener?.invoke()
        }

        layoutParams = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(DesignTokens.HEIGHT_BUTTON)
        )

        bindPalette { p -> applyPalette(p) }
    }

    fun configure(
        label: CharSequence,
        type: BtnType = btnType,
        state: BtnState = btnState,
        onClick: (() -> Unit)? = actionListener
    ): UiBtnView {
        text = label
        btnType = type
        btnState = state
        actionListener = onClick
        applyPalette(com.lite.shower.ui.theme.ThemeManager.current)
        return this
    }

    fun setBtnState(state: BtnState) {
        btnState = state
        applyPalette(com.lite.shower.ui.theme.ThemeManager.current)
    }

    fun getBtnState(): BtnState = btnState

    /**
     * 覆写外部 setOnClickListener：外部传入的监听同样经过 LOADING 守卫，
     * 避免页面直接 btn.setOnClickListener{} 绕过 UNLOCKING/CONFIRMING 防重复启动红线。
     */
    override fun setOnClickListener(l: View.OnClickListener?) {
        actionListener = if (l == null) null else ({ l.onClick(this) })
    }

    fun applyPalette(p: ThemePalette) {
        val bgColor: Int
        val fgColor: Int
        when (btnState) {
            BtnState.DISABLED -> {
                bgColor = p.surfaceSubtle
                fgColor = p.textDisabled
            }
            else -> {
                when (btnType) {
                    BtnType.PRIMARY -> { bgColor = p.brand; fgColor = p.onBrand }
                    BtnType.SECONDARY -> { bgColor = p.surfaceSubtle; fgColor = p.textPrimary }
                    BtnType.DANGER -> { bgColor = p.danger; fgColor = p.onDanger }
                    BtnType.DANGER_SOFT -> { bgColor = p.dangerSoft; fgColor = p.dangerText }
                }
            }
        }

        setTextColor(fgColor)
        appliedBgColor = bgColor
        isEnabled = true
        isClickable = btnState != BtnState.DISABLED
        isFocusable = btnState != BtnState.DISABLED
        val blocked = btnState == BtnState.LOADING || btnState == BtnState.DISABLED
        contentDescription = if (blocked && btnState == BtnState.LOADING) "$text，处理中" else null
        ViewCompat.setBackground(this, buildButtonBackground(p, bgColor, btnType, btnState))
    }

    private fun buildButtonBackground(p: ThemePalette, color: Int, type: BtnType, state: BtnState): RippleDrawable {
        val radius = context.dp(DesignTokens.RADIUS_BUTTON).toFloat()
        appliedCornerRadiusPx = radius.toInt()
        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(color)
        }
        val rippleColor = when (type) {
            BtnType.PRIMARY -> p.brandPressed
            else -> p.brand
        }
        val rippleAlpha = if (state == BtnState.DEFAULT) 0.12f else 0.06f
        val rippleTint = Color.argb(
            (rippleAlpha * 255).toInt().coerceIn(0, 255),
            Color.red(rippleColor), Color.green(rippleColor), Color.blue(rippleColor)
        )
        return RippleDrawable(ColorStateList.valueOf(rippleTint), content, null)
    }

    override fun setBackground(drawable: android.graphics.drawable.Drawable?) {
        super.setBackground(drawable)
        val padH = context.dp(DesignTokens.PADDING_BUTTON_X)
        super.setPadding(padH, 0, padH, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minH = context.dp(DesignTokens.HEIGHT_BUTTON)
        val targetH = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(minH)
            else -> measuredHeight.coerceAtLeast(minH)
        }
        if (targetH != measuredHeight) {
            setMeasuredDimension(measuredWidth, targetH)
        }
    }
}

/**
 * BtnSmall：高 36dp、宽 112dp、圆角 10dp、13sp Medium、行高 20dp、上下 padding=0、左右 14dp。
 */
class UiBtnSmallView(context: Context) : androidx.appcompat.widget.AppCompatButton(context) {
    private var smallType: BtnSmallType = BtnSmallType.SOFT
    private var actionListener: (() -> Unit)? = null

    init {
        isAllCaps = false
        gravity = Gravity.CENTER
        textAlignment = TEXT_ALIGNMENT_CENTER
        textSize = DesignTokens.TEXT_SIZE_BUTTON_SM
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON_SM * resources.configuration.fontScale))
        if (resources.configuration.fontScale > 1f) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                this,
                context.dp(9),
                context.dp(DesignTokens.TEXT_SIZE_BUTTON_SM.toInt()),
                context.dp(1),
                android.util.TypedValue.COMPLEX_UNIT_PX
            )
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BUTTON_SM))
        }
        includeFontPadding = false
        setLineSpacing(0f, 1f)
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        setLines(1)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        stateListAnimator = null
        elevation = 0f
        translationZ = 0f
        val padH = context.dp(DesignTokens.PADDING_BUTTON_SM_X)
        setPadding(padH, 0, padH, 0)
        super.setOnClickListener { actionListener?.invoke() }

        layoutParams = android.view.ViewGroup.MarginLayoutParams(
            context.dp(DesignTokens.WIDTH_BUTTON_SM),
            context.dp(DesignTokens.HEIGHT_BUTTON_SM)
        )

        bindPalette { p -> applyPalette(p) }
    }

    fun configure(
        label: CharSequence,
        type: BtnSmallType = smallType,
        onClick: (() -> Unit)? = actionListener
    ): UiBtnSmallView {
        text = label
        smallType = type
        actionListener = onClick
        applyPalette(com.lite.shower.ui.theme.ThemeManager.current)
        return this
    }

    fun applyPalette(p: ThemePalette) {
        val bgColor = p.surfaceSubtle
        val fgColor = when (smallType) {
            BtnSmallType.SOFT -> p.brand
            BtnSmallType.NEUTRAL -> p.textPrimary
            BtnSmallType.DISABLED -> p.textDisabled
        }
        setTextColor(fgColor)
        isEnabled = smallType != BtnSmallType.DISABLED
        isClickable = smallType != BtnSmallType.DISABLED
        isFocusable = smallType != BtnSmallType.DISABLED
        val r = context.dp(DesignTokens.RADIUS_BUTTON_SM).toFloat()
        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(bgColor)
        }
        val rippleColor = p.brand
        val rippleAlpha = 0.12f
        val rippleTint = Color.argb(
            (rippleAlpha * 255).toInt().coerceIn(0, 255),
            Color.red(rippleColor), Color.green(rippleColor), Color.blue(rippleColor)
        )
        ViewCompat.setBackground(this, RippleDrawable(ColorStateList.valueOf(rippleTint), content, null))
    }

    override fun setBackground(drawable: android.graphics.drawable.Drawable?) {
        super.setBackground(drawable)
        val padH = context.dp(DesignTokens.PADDING_BUTTON_SM_X)
        super.setPadding(padH, 0, padH, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minW = context.dp(DesignTokens.WIDTH_BUTTON_SM)
        val minH = context.dp(DesignTokens.HEIGHT_BUTTON_SM)
        val targetH = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(minH)
            else -> measuredHeight.coerceAtLeast(minH)
        }
        val targetW = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY && resources.configuration.fontScale <= 1f) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else {
            measuredWidth.coerceAtLeast(minW)
        }
        if (targetW != measuredWidth || targetH != measuredHeight) {
            setMeasuredDimension(targetW, targetH)
        }
    }
}

/**
 * 暗色取景页专用按钮（05 / 05A / 06）：52dp、圆角 14dp、15sp Medium。
 * 常态 darkSurfaceMuted + darkBorder；active（如手电筒开启）时 onDarkPrimary 底、darkBg 字。
 */
class UiDarkButtonView(context: Context) : androidx.appcompat.widget.AppCompatButton(context) {
    private var activeState: Boolean = false
    private var actionListener: (() -> Unit)? = null

    init {
        isAllCaps = false
        gravity = Gravity.CENTER
        textAlignment = TEXT_ALIGNMENT_CENTER
        textSize = DesignTokens.TEXT_SIZE_BUTTON
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        includeFontPadding = false
        TextViewCompat.setLineHeight(
            this,
            context.dp(DesignTokens.LINE_HEIGHT_BUTTON * resources.configuration.fontScale)
        )
        setLines(1)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        stateListAnimator = null
        elevation = 0f
        translationZ = 0f
        val padH = context.dp(DesignTokens.PADDING_BUTTON_X)
        setPadding(padH, 0, padH, 0)
        minHeight = context.dp(DesignTokens.HEIGHT_BUTTON)
        minimumHeight = minHeight
        layoutParams = android.view.ViewGroup.MarginLayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(DesignTokens.HEIGHT_BUTTON)
        )
        super.setOnClickListener { actionListener?.invoke() }
        bindPalette { p -> applyDarkPalette(p) }
    }

    fun configure(
        label: CharSequence,
        active: Boolean = false,
        onClick: (() -> Unit)? = actionListener
    ): UiDarkButtonView {
        text = label
        activeState = active
        actionListener = onClick
        applyDarkPalette(com.lite.shower.ui.theme.ThemeManager.current)
        return this
    }

    fun setActive(active: Boolean) {
        activeState = active
        applyDarkPalette(com.lite.shower.ui.theme.ThemeManager.current)
    }

    private fun applyDarkPalette(p: ThemePalette) {
        setTextColor(if (activeState) p.darkBg else p.onDarkPrimary)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dp(DesignTokens.RADIUS_BUTTON).toFloat()
            setColor(if (activeState) p.onDarkPrimary else p.darkSurfaceMuted)
            if (!activeState) setStroke(context.dp(DesignTokens.SCAN_DARK_STROKE), p.darkBorder)
        }
    }
}

object UiButtons {
    fun primary(ctx: Context, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnView =
        UiBtnView(ctx).configure(text, BtnType.PRIMARY, BtnState.DEFAULT, onClick)

    fun secondary(ctx: Context, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnView =
        UiBtnView(ctx).configure(text, BtnType.SECONDARY, BtnState.DEFAULT, onClick)

    fun danger(ctx: Context, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnView =
        UiBtnView(ctx).configure(text, BtnType.DANGER, BtnState.DEFAULT, onClick)

    fun dangerSoft(ctx: Context, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnView =
        UiBtnView(ctx).configure(text, BtnType.DANGER_SOFT, BtnState.DEFAULT, onClick)

    fun btn(ctx: Context, type: BtnType, state: BtnState = BtnState.DEFAULT, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnView =
        UiBtnView(ctx).configure(text, type, state, onClick)

    fun softSmall(ctx: Context, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnSmallView =
        UiBtnSmallView(ctx).configure(text, BtnSmallType.SOFT, onClick)

    fun neutralSmall(ctx: Context, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnSmallView =
        UiBtnSmallView(ctx).configure(text, BtnSmallType.NEUTRAL, onClick)

    fun disabledSmall(ctx: Context, text: CharSequence): UiBtnSmallView =
        UiBtnSmallView(ctx).configure(text, BtnSmallType.DISABLED, null)

    fun small(ctx: Context, type: BtnSmallType, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnSmallView =
        UiBtnSmallView(ctx).configure(text, type, onClick)

    fun capsule(ctx: Context, type: BtnCapsuleType, text: CharSequence, onClick: (() -> Unit)? = null): UiBtnCapsuleView =
        UiBtnCapsuleView(ctx).configureCapsule(text, type, BtnState.DEFAULT, onClick)

    fun dark(
        ctx: Context,
        text: CharSequence,
        active: Boolean = false,
        onClick: (() -> Unit)? = null
    ): UiDarkButtonView =
        UiDarkButtonView(ctx).configure(text, active, onClick)
}
