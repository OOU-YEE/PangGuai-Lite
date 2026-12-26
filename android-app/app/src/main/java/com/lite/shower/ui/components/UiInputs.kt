package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Rect
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 符合 Pixso Input 母版的可复用输入框。
 * default：p.surfaceInput 底、无边框、圆角 12dp、hint 用 p.textMuted；
 * focus：1.5dp p.brand 描边；
 * disabled：p.surfaceInput 底、p.textDisabled 字，不可聚焦不可输入。
 */
class UiInputView(context: Context) : androidx.appcompat.widget.AppCompatEditText(context) {
    private var secureMode: Boolean = false
    private var revealSecure: Boolean = false
    private var baseInputType: Int = InputType.TYPE_CLASS_TEXT

    enum class InputVisualState { DEFAULT, FOCUS, DISABLED }

    init {
        gravity = Gravity.CENTER_VERTICAL
        textAlignment = TEXT_ALIGNMENT_VIEW_START
        textSize = DesignTokens.TEXT_SIZE_INPUT
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_INPUT * resources.configuration.fontScale))
        includeFontPadding = false
        maxLines = 1
        setSingleLine(true)
        ellipsize = android.text.TextUtils.TruncateAt.END
        imeOptions = EditorInfo.IME_ACTION_DONE
        minHeight = 0
        minimumHeight = 0
        setPadding(context.dp(DesignTokens.PADDING_INPUT_X), 0, context.dp(DesignTokens.PADDING_INPUT_X), 0)
        layoutParams = android.view.ViewGroup.MarginLayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(DesignTokens.HEIGHT_INPUT)
        )
        bindPalette { p -> renderPalette(p) }
    }

    fun configure(
        hintText: CharSequence,
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        enabled: Boolean = true
    ): UiInputView {
        hint = hintText
        baseInputType = inputType
        secureMode = (inputType and InputType.TYPE_TEXT_VARIATION_PASSWORD) == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            (inputType and InputType.TYPE_NUMBER_VARIATION_PASSWORD) == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        applyInputType()
        isEnabled = enabled
        if (!enabled) clearFocus()
        renderPalette(ThemeManager.current)
        return this
    }

    fun setInputEnabled(enabled: Boolean) {
        isEnabled = enabled
        if (!enabled) clearFocus()
        renderPalette(ThemeManager.current)
    }

    fun setRevealSecure(reveal: Boolean) {
        revealSecure = reveal
        applyInputType()
        renderPalette(ThemeManager.current)
    }

    private fun applyInputType() {
        if (secureMode) {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            transformationMethod = if (revealSecure) null else android.text.method.PasswordTransformationMethod.getInstance()
        } else {
            inputType = baseInputType
            transformationMethod = null
        }
    }

    fun currentVisualState(): InputVisualState = when {
        !isEnabled -> InputVisualState.DISABLED
        hasFocus() -> InputVisualState.FOCUS
        else -> InputVisualState.DEFAULT
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        renderPalette(ThemeManager.current)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val minH = context.dp(DesignTokens.HEIGHT_INPUT)
        setMeasuredDimension(measuredWidth, measuredHeight.coerceAtLeast(minH))
    }

    private fun renderPalette(p: ThemePalette) {
        val state = currentVisualState()
        val textColor = if (state == InputVisualState.DISABLED) p.textDisabled else p.textPrimary
        setTextColor(textColor)
        setHintTextColor(if (state == InputVisualState.DISABLED) p.textDisabled else p.textMuted)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textCursorDrawable = GradientDrawable().apply {
                setColor(if (state == InputVisualState.DISABLED) p.textDisabled else p.brand)
                setSize(context.dp(DesignTokens.CURSOR_WIDTH), context.dp(DesignTokens.TEXT_SIZE_INPUT * 1.3f))
            }
        }
        val strokePx = if (state == InputVisualState.FOCUS) context.dp(DesignTokens.STROKE_INPUT_FOCUS) else 0
        val strokeColor = if (state == InputVisualState.FOCUS) p.brand else Color.TRANSPARENT
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dp(DesignTokens.RADIUS_INPUT).toFloat()
            setColor(p.surfaceInput)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }
        ViewCompat.setBackground(this, bg)
        val padX = context.dp(DesignTokens.PADDING_INPUT_X)
        super.setPadding(padX, 0, padX, 0)
    }
}

/**
 * 暗色取景页输入框（06 手输 SN）：44dp、圆角 12dp、darkSurfaceMuted 底 + 1dp darkBorder。
 */
class UiDarkInputView(context: Context) : androidx.appcompat.widget.AppCompatEditText(context) {
    init {
        textSize = DesignTokens.TEXT_SIZE_INPUT
        includeFontPadding = false
        setSingleLine(true)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        imeOptions = EditorInfo.IME_ACTION_DONE
        val padH = context.dp(DesignTokens.PADDING_INPUT_X)
        setPadding(padH, 0, padH, 0)
        minHeight = context.dp(DesignTokens.HEIGHT_INPUT)
        minimumHeight = minHeight
        layoutParams = android.view.ViewGroup.MarginLayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(DesignTokens.HEIGHT_INPUT)
        )
        bindPalette { p ->
            setTextColor(p.onDarkPrimary)
            setHintTextColor(p.onDarkSecondary)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.RADIUS_INPUT).toFloat()
                setColor(p.darkSurfaceMuted)
                setStroke(context.dp(DesignTokens.SCAN_DARK_STROKE), p.darkBorder)
            }
        }
    }

    fun configure(hintText: CharSequence): UiDarkInputView {
        hint = hintText
        return this
    }
}

object UiInputs {
    fun singleLine(ctx: Context, hint: CharSequence, inputType: Int = InputType.TYPE_CLASS_TEXT): UiInputView =
        UiInputView(ctx).configure(hint, inputType)

    fun phone(ctx: Context, hint: CharSequence = "手机号"): UiInputView =
        UiInputView(ctx).configure(hint, InputType.TYPE_CLASS_PHONE)

    fun smsCode(ctx: Context, hint: CharSequence = "验证码"): UiInputView =
        UiInputView(ctx).configure(hint, InputType.TYPE_CLASS_NUMBER)

    fun token(ctx: Context, hint: CharSequence = "Token"): UiInputView =
        UiInputView(ctx).configure(hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

    fun sn(ctx: Context, hint: CharSequence = "设备 SN"): UiInputView =
        UiInputView(ctx).configure(hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)

    fun dark(ctx: Context, hint: CharSequence = "设备 SN"): UiDarkInputView =
        UiDarkInputView(ctx).configure(hint)
}
