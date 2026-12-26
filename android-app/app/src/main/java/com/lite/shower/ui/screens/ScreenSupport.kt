package com.lite.shower.ui.screens

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.SkuInfo
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.UiCards

object DeviceDisplay {
    fun deviceName(store: DeviceStore, sn: String): String {
        if (sn.isBlank()) return "淋浴设备"
        return store.getDevice(sn)?.name?.takeIf { it.isNotBlank() }
            ?: "淋浴设备 · 尾号 ${sn.takeLast(5)}"
    }

    fun selectedSku(state: SessionState): SkuInfo? {
        val skus = state.precheckResult?.skus ?: return null
        return skus.firstOrNull { it.skuId == state.skuId } ?: skus.firstOrNull()
    }

    fun outletText(store: DeviceStore, state: SessionState): String {
        val sku = selectedSku(state)
        if (sku != null) return DisplayFormat.outletText(sku)
        val saved = store.getDevice(state.sn)
        return saved?.skuLabel?.takeIf { it.isNotBlank() } ?: "默认出水口"
    }

    fun referencePriceText(store: DeviceStore, state: SessionState): String {
        val sku = selectedSku(state)
        val price = sku?.price?.takeIf { it.isNotBlank() }
            ?: store.getDevice(state.sn)?.referencePrice.orEmpty()
        return DisplayFormat.formatPrice(price)
    }

    fun supportAppUserFinish(store: DeviceStore, state: SessionState): Boolean =
        state.supportAppUserFinish ?: store.getDevice(state.sn)?.supportAppUserFinish ?: true

    fun deviceName(store: DeviceStore, state: SessionState): String = deviceName(store, state.sn)

    fun precheck(store: DeviceStore, state: SessionState): PrecheckResult? = state.precheckResult
}

fun Context.addCardBlock(
    container: LinearLayout,
    topMarginDp: Int = 0,
    block: (LinearLayout) -> Unit
) {
    val card = UiCards.card(this)
    block(card)
    container.addView(card, uiVlp(topMarginDp))
}

fun Context.addNoticeBlock(
    container: LinearLayout,
    tone: UiNoticeTone,
    text: CharSequence,
    topMarginDp: Int = 14
): android.view.View {
    val notice = UiCards.notice(this, tone.toPublic(), text)
    container.addView(notice, uiVlp(topMarginDp))
    return notice
}

enum class UiNoticeTone {
    NEUTRAL, WARNING, DANGER;

    fun toPublic(): com.lite.shower.ui.components.UiNoticeBlockView.Tone = when (this) {
        NEUTRAL -> com.lite.shower.ui.components.UiNoticeBlockView.Tone.NEUTRAL
        WARNING -> com.lite.shower.ui.components.UiNoticeBlockView.Tone.WARNING
        DANGER -> com.lite.shower.ui.components.UiNoticeBlockView.Tone.DANGER
    }
}

fun Context.addCenteredPill(
    container: LinearLayout,
    tone: StatusTone,
    text: CharSequence,
    topMarginDp: Int = 0
): View {
    val pill = StatusWidgets.pill(this, tone, text)
    container.addView(pill, centerVlp(topMarginDp))
    return pill
}
