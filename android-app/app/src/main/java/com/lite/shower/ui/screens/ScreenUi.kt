package com.lite.shower.ui.screens

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.components.SafeAreaInsets
import com.lite.shower.ui.components.SafeAreaLogic
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

fun Context.uiText(
    value: CharSequence,
    sp: Float,
    bold: Boolean = false,
    lineHeightDp: Float = sp + 7f,
    gravity: Int = Gravity.START,
    colorSlot: (ThemePalette) -> Int
): AppCompatTextView = AppCompatTextView(this).apply {
    text = value
    textSize = sp
    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    includeFontPadding = false
    this.gravity = gravity
    TextViewCompat.setLineHeight(this, dp(lineHeightDp * resources.configuration.fontScale))
    bindPalette { p -> setTextColor(colorSlot(p)) }
}

fun Context.uiVlp(
    topMarginDp: Int = 0,
    width: Int = ViewGroup.LayoutParams.MATCH_PARENT,
    height: Int = ViewGroup.LayoutParams.WRAP_CONTENT
): LinearLayout.LayoutParams = LinearLayout.LayoutParams(width, height).apply {
    topMargin = dp(topMarginDp)
}

fun Context.centerVlp(topMarginDp: Int = 0): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(topMarginDp)
        gravity = Gravity.CENTER_HORIZONTAL
    }

fun Context.uiDivider(): View = View(this).apply {
    bindPalette { p -> setBackgroundColor(p.border) }
}

fun Context.uiSpacer(heightDp: Int): View = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp))
}

class PageScaffold(
    val root: FrameLayout,
    val column: LinearLayout,
    val scroll: ScrollView,
    val content: LinearLayout,
    val bottomBar: LinearLayout
)

fun Context.buildPageScaffold(
    header: View,
    bottomButton: View? = null,
    contentTopPaddingDp: Int = 8,
    contentBottomPaddingDp: Int = 24,
    centerContent: Boolean = false
): PageScaffold {
    val root = FrameLayout(this).apply {
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }
    val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    column.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(DesignTokens.HEIGHT_HEADER)))

    val scroll = ScrollView(this).apply {
        isFillViewport = true
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
    }
    val content = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        if (centerContent) gravity = Gravity.CENTER_HORIZONTAL
        val px = dp(DesignTokens.SPACING_PAGE_X)
        setPadding(px, dp(contentTopPaddingDp), px, dp(contentBottomPaddingDp))
    }
    scroll.addView(
        content,
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    )
    column.addView(
        scroll,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
    )

    val bottomBar = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        bindPalette { p -> setBackgroundColor(p.pageBg) }
        setPadding(
            dp(DesignTokens.SPACING_PAGE_X),
            dp(12),
            dp(DesignTokens.SPACING_PAGE_X),
            dp(24)
        )
    }
    // T9：带底部主按钮的页面底部安全区补偿（旧系统 insets=0 → 零变化）；页面为动态 addView，
    // 子 View 不会自动收到 insets 派发，必须在 attach 时主动 requestApplyInsets。
    val padX = dp(DesignTokens.SPACING_PAGE_X)
    val padTop = dp(12)
    val padBottom = dp(24)
    ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { v, insets ->
        v.setPadding(padX, padTop, padX, padBottom + SafeAreaInsets.navBottomPx(insets))
        insets
    }
    bottomBar.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            ViewCompat.requestApplyInsets(v)
        }

        override fun onViewDetachedFromWindow(v: View) {}
    })
    if (bottomButton != null) {
        val bottomLpHeight = if (this.resources.configuration.fontScale > 1f) {
            LinearLayout.LayoutParams.WRAP_CONTENT
        } else {
            dp(DesignTokens.HEIGHT_BUTTON)
        }
        bottomBar.addView(
            bottomButton,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, bottomLpHeight)
        )
        column.addView(bottomBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    } else {
        bottomBar.visibility = View.GONE
        column.addView(bottomBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        // T9-2：无底部主按钮页滚动内容底部 nav 补偿（所有 bottomButton == null 页统一 base + navBottom；
        // 旧系统 insets=0 → base 不变；有按钮页由 bottomBar 补偿，这里不注册以免双垫）。
        val contentPadX = dp(DesignTokens.SPACING_PAGE_X)
        val contentPadTop = dp(contentTopPaddingDp)
        val contentBaseBottom = dp(contentBottomPaddingDp)
        ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
            // 整值重算四边，禁止 += 累加；原样 return insets，兄弟层仍需收到派发
            v.setPadding(
                contentPadX,
                contentPadTop,
                contentPadX,
                SafeAreaLogic.contentBottomPaddingPx(contentBaseBottom, SafeAreaInsets.navBottomPx(insets))
            )
            insets
        }
        // 页面动态 addView / 重建时子 View 不会自动收到 insets，attach 时主动请求
        content.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewCompat.requestApplyInsets(v)
            }

            override fun onViewDetachedFromWindow(v: View) {}
        })
    }

    root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    return PageScaffold(root, column, scroll, content, bottomBar)
}

fun Context.heroTitle(value: CharSequence): AppCompatTextView = uiText(
    value,
    DesignTokens.TEXT_SIZE_DEVICE_NAME,
    bold = true,
    lineHeightDp = 34f,
    gravity = Gravity.CENTER,
    colorSlot = { it.textPrimary }
)

fun Context.heroBody(value: CharSequence): AppCompatTextView = uiText(
    value,
    DesignTokens.TEXT_SIZE_CARD_BODY,
    lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
    gravity = Gravity.CENTER,
    colorSlot = { it.textBody }
)
