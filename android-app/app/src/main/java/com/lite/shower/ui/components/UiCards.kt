package com.lite.shower.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * 公共分组卡片（Comp/Card 8:1408）：bg/surface 底、圆角 20、默认无边框、padding 20、itemSpacing 8、高度 WRAP_CONTENT。
 */
open class UiCardView(context: Context) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        val pad = context.dp(DesignTokens.PADDING_CARD)
        setPadding(pad, pad, pad, pad)
        clipToOutline = true
        layoutParams = MarginLayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        bindPalette { p -> applyPalette(p) }
    }

    open fun applyPalette(p: ThemePalette) {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dp(DesignTokens.RADIUS_CARD).toFloat()
            setColor(p.surface)
            setStroke(0, Color.TRANSPARENT)
        }
        ViewCompat.setBackground(this, bg)
    }
}

/**
 * 卡片内纯文字内容卡：标题 15sp Bold / 正文 13sp Regular，绑 Palette 文字槽位。
 */
class UiTextCardView(context: Context) : UiCardView(context) {
    val titleView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_CARD_TITLE
        setTypeface(Typeface.DEFAULT_BOLD)
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_CARD_TITLE * resources.configuration.fontScale))
        includeFontPadding = false
        maxLines = 2
    }
    val bodyView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_CARD_BODY
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BODY * resources.configuration.fontScale))
        includeFontPadding = false
    }

    init {
        addView(titleView)
        val bodyLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.SPACING_CARD_INNER)
        }
        addView(bodyView, bodyLp)
        bindPalette { p ->
            titleView.setTextColor(p.textPrimary)
            bodyView.setTextColor(p.textBody)
        }
    }

    fun setContent(title: CharSequence, body: CharSequence): UiTextCardView {
        titleView.text = title
        bodyView.text = body
        return this
    }
}

/**
 * 外置分组小标题（Comp/SectionHeader 9:4406）：高 22dp、paddingL/R 4dp、14sp Bold、textPrimary。
 */
class SectionHeaderView(context: Context) : AppCompatTextView(context) {
    init {
        gravity = Gravity.CENTER_VERTICAL
        textSize = DesignTokens.TEXT_SIZE_SECTION_HEADER
        setTypeface(Typeface.DEFAULT_BOLD)
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_SECTION_HEADER * resources.configuration.fontScale))
        includeFontPadding = false
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        val padX = context.dp(DesignTokens.PADDING_SECTION_HEADER_X)
        setPadding(padX, 0, padX, 0)
        layoutParams = android.view.ViewGroup.MarginLayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(DesignTokens.HEIGHT_SECTION_HEADER)
        )
        bindPalette { p -> setTextColor(p.textPrimary) }
    }
}

/**
 * 左侧 3px 竖条 + 多行说明文本（R7 去灰盒说明构件，基础卡片内可复用）。
 */
class AccentNoteBlockView(context: Context) : LinearLayout(context) {
    val accentBarView: android.view.View = android.view.View(context)
    private val noteTextView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_BODY
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_BODY * resources.configuration.fontScale))
        gravity = Gravity.TOP
        includeFontPadding = false
    }
    private var accentColorSlot: ((ThemePalette) -> Int)? = null
    var appliedAccentColor: Int = 0
        private set

    val textViewForSelfCheck: AppCompatTextView get() = noteTextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.TOP
        addView(accentBarView, LayoutParams(context.dp(DesignTokens.WIDTH_NOTE_ACCENT_BAR), LayoutParams.MATCH_PARENT))
        val textLp = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.dp(DesignTokens.SPACING_NOTE_TEXT)
        }
        addView(noteTextView, textLp)
        bindPalette { p ->
            renderAccentBar(p)
            noteTextView.setTextColor(p.textBody)
        }
    }

    fun setAccentColorSlot(slot: ((ThemePalette) -> Int)?): AccentNoteBlockView {
        accentColorSlot = slot
        renderAccentBar(ThemeManager.current)
        return this
    }

    private fun renderAccentBar(p: ThemePalette) {
        val color = accentColorSlot?.invoke(p) ?: p.brand
        appliedAccentColor = color
        accentBarView.background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = context.dp(DesignTokens.WIDTH_NOTE_ACCENT_BAR / 2).toFloat()
        }
    }

    fun setNoteText(text: CharSequence) {
        noteTextView.text = text
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        val barW = context.dp(DesignTokens.WIDTH_NOTE_ACCENT_BAR)
        accentBarView.layout(paddingLeft, noteTextView.top, paddingLeft + barW, noteTextView.bottom)
    }
}

/**
 * 基础色板提示块构件（仅消费 Palette 的 surfaceSubtle / dangerSoft / warningSoft 与对应文字槽位），
 * 用于自检基础色板在块级容器上的效果；不是业务状态胶囊（StatusWidgets 在 Phase 1B 实现）。
 */
class UiNoticeBlockView(context: Context) : LinearLayout(context) {
    private val labelView: AppCompatTextView = AppCompatTextView(context).apply {
        textSize = DesignTokens.TEXT_SIZE_CARD_BODY
        TextViewCompat.setLineHeight(this, context.dp(DesignTokens.LINE_HEIGHT_CARD_BODY * resources.configuration.fontScale))
        includeFontPadding = false
    }
    private var tone: Tone = Tone.NEUTRAL

    val textViewForSelfCheck: AppCompatTextView get() = labelView

    enum class Tone { NEUTRAL, DANGER, WARNING }

    init {
        orientation = VERTICAL
        val pad = context.dp(DesignTokens.SPACING_SECTION_HEADER_TO_CARD)
        setPadding(pad, pad, pad, pad)
        addView(labelView)
        bindPalette { p -> applyPalette(p) }
    }

    fun setTone(t: Tone, text: CharSequence) {
        tone = t
        labelView.text = text
        applyPalette(ThemeManager.current)
    }

    fun applyPalette(p: ThemePalette) {
        val (bgColor, fgColor) = when (tone) {
            Tone.NEUTRAL -> Pair(p.surfaceSubtle, p.textBody)
            Tone.DANGER -> Pair(p.dangerSoft, p.dangerText)
            Tone.WARNING -> Pair(p.warningSoft, p.textBody)
        }
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dp(DesignTokens.RADIUS_INPUT).toFloat()
            setColor(bgColor)
        }
        labelView.setTextColor(fgColor)
    }
}

/**
 * 暗色取景页卡片（06 页内态）：圆角 20dp、padding 20dp、darkSurface 底 + 1dp darkBorder。
 */
class UiDarkCardView(context: Context) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        val pad = context.dp(DesignTokens.PADDING_CARD)
        setPadding(pad, pad, pad, pad)
        bindPalette { p ->
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.RADIUS_CARD).toFloat()
                setColor(p.darkSurface)
                setStroke(context.dp(DesignTokens.SCAN_DARK_STROKE), p.darkBorder)
            }
        }
    }
}

/**
 * 暗色取景框（05 / 05A）：透明底 + 2dp onDarkSecondary 描边、圆角 20dp。
 */
class UiDarkViewfinderView(context: Context) : FrameLayout(context) {
    init {
        bindPalette { p ->
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dp(DesignTokens.RADIUS_CARD).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(context.dp(DesignTokens.SCAN_VIEWFINDER_STROKE), p.onDarkSecondary)
            }
        }
    }
}

object UiCards {
    fun card(ctx: Context): UiCardView = UiCardView(ctx)

    fun group(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipToOutline = true
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        bindPalette { p ->
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.dp(DesignTokens.RADIUS_CARD).toFloat()
                setColor(p.surface)
            }
        }
    }

    fun textCard(ctx: Context, title: CharSequence, body: CharSequence): UiTextCardView =
        UiTextCardView(ctx).setContent(title, body)

    fun sectionHeader(ctx: Context, title: CharSequence): SectionHeaderView =
        SectionHeaderView(ctx).apply { text = title }

    fun accentNote(
        ctx: Context,
        text: CharSequence,
        accentColorSlot: ((ThemePalette) -> Int)? = null
    ): AccentNoteBlockView =
        AccentNoteBlockView(ctx).apply { setAccentColorSlot(accentColorSlot); setNoteText(text) }

    fun notice(ctx: Context, tone: UiNoticeBlockView.Tone, text: CharSequence): UiNoticeBlockView =
        UiNoticeBlockView(ctx).apply { setTone(tone, text) }

    fun dark(ctx: Context): UiDarkCardView = UiDarkCardView(ctx)

    fun darkViewfinder(ctx: Context): UiDarkViewfinderView = UiDarkViewfinderView(ctx)
}
