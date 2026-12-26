package com.lite.shower.ui.screens

import android.content.Context
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.bindPalette

/**
 * Phase 4 二级页占位：明确告知功能将在后续阶段接入，避免死点无提示。
 */
class PlaceholderScreen(
    private val context: Context,
    private val title: String,
    private val message: String,
    private val onBack: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "placeholder_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    init {
        val header = PageHeaders.subPage(context, title) { onBack() }
        val scaffold = context.buildPageScaffold(
            header = header,
            bottomButton = null,
            contentTopPaddingDp = 16,
            contentBottomPaddingDp = 32
        )
        scaffold.content.addView(
            UiCards.textCard(context, title, message),
            context.uiVlp(0)
        )
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}
