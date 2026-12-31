package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.CouponDataSource
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.QiekjCouponDataSource
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.CouponWidgets
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 38 我的优惠券（只读二级页）：SubPageHeader + 分组卡（商家券 / 企鹅券）+ 12sp 脚注。
 * 只读红线：除未登录态「去登录」与失败态「重试」外不出现任何按钮；无底部 ControlBar。
 */
class CouponCenterScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val tokenProvider: () -> String,
    private val scope: CoroutineScope,
    private val onBack: () -> Unit,
    private val onOpenLogin: () -> Unit,
    private val couponSource: CouponDataSource? = null
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "coupon_center_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val sourceProvider: () -> CouponDataSource = {
        CouponDataSource.debugOverride() ?: couponSource ?: QiekjCouponDataSource(tokenProvider)
    }
    private var uiState: CouponCenterUiState? = null
    private var lastLoadKey: String? = null
    private var generation: Int = 0
    private var disposed: Boolean = false

    override fun onShown() {
        disposed = false
        load(force = false)
    }

    override fun onRefresh() {
        load(force = true)
    }

    override fun onDispose() {
        disposed = true
        generation++
    }

    override fun render(state: SessionState) {
        disposed = false
        load(force = false)
    }

    fun load(force: Boolean = false) {
        val token = tokenProvider().trim()
        val device = deviceStore.defaultDevice()
        val org = CouponLogic.normalizeCouponIdentity(device?.orgId)
        val cat = CouponLogic.normalizeCouponIdentity(device?.categoryCode)
        val goods = CouponLogic.normalizeCouponIdentity(device?.goodsId)
        val key = "$token|$org|$cat|$goods"
        if (token.isEmpty()) {
            if (lastLoadKey == key && uiState == CouponCenterUiState.NotLoggedIn) return
            lastLoadKey = key
            generation++
            uiState = CouponCenterUiState.NotLoggedIn
            rebuild()
            return
        }
        if (!force && uiState == CouponCenterUiState.Loading && key == lastLoadKey) return
        if (!force && key == lastLoadKey && uiState != null && uiState != CouponCenterUiState.Loading) return
        lastLoadKey = key
        val gen = ++generation
        uiState = CouponCenterUiState.Loading
        rebuild()
        scope.launch {
            val result: CouponFetchResult = try {
                sourceProvider().fetchCoupons(org, cat, goods)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                CouponFetchResult.Failure(CouponLogic.NETWORK_ERROR)
            }
            if (disposed || gen != generation) return@launch
            uiState = CouponLogic.centerState(result)
            rebuild()
        }
    }

    private fun rebuild() {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, CouponLogic.CENTER_TITLE, onBack))
        val content = scaffold.content
        when (val state = uiState ?: CouponCenterUiState.Loading) {
            is CouponCenterUiState.Loading -> {
                val card = UiCards.card(context).apply { tag = "coupon_state_card" }
                card.addView(
                    context.uiText(
                        CouponLogic.CENTER_LOADING,
                        DesignTokens.TEXT_SIZE_BODY + 1f,
                        lineHeightDp = 21f,
                        gravity = Gravity.CENTER,
                        colorSlot = { it.textMuted }
                    ),
                    context.uiVlp(24)
                )
                card.addView(context.uiSpacer(24))
                content.addView(card, context.uiVlp(8))
            }
            is CouponCenterUiState.NotLoggedIn -> {
                val card = UiCards.card(context).apply { tag = "coupon_state_card" }
                card.addView(
                    context.uiText(
                        CouponLogic.CENTER_NOT_LOGGED_IN,
                        DesignTokens.TEXT_SIZE_BODY + 1f,
                        lineHeightDp = 21f,
                        gravity = Gravity.CENTER,
                        colorSlot = { it.textMuted }
                    ),
                    context.uiVlp(24)
                )
                card.addView(context.uiSpacer(24))
                content.addView(card, context.uiVlp(8))
                val btn = UiButtons.primary(context, CouponLogic.CENTER_GO_LOGIN) { onOpenLogin() }
                btn.tag = "coupon_go_login_btn"
                content.addView(btn, context.uiVlp(12))
            }
            is CouponCenterUiState.Empty -> {
                val card = UiCards.card(context).apply { tag = "coupon_state_card" }
                card.addView(
                    context.uiText(
                        CouponLogic.CENTER_EMPTY,
                        DesignTokens.TEXT_SIZE_BODY + 1f,
                        lineHeightDp = 21f,
                        gravity = Gravity.CENTER,
                        colorSlot = { it.textMuted }
                    ),
                    context.uiVlp(24)
                )
                card.addView(context.uiSpacer(24))
                content.addView(card, context.uiVlp(8))
            }
            is CouponCenterUiState.Failed -> {
                val card = UiCards.card(context).apply { tag = "coupon_state_card" }
                card.addView(
                    context.uiText(
                        CouponLogic.CENTER_FAILED_TITLE,
                        DesignTokens.TEXT_SIZE_CARD_TITLE,
                        bold = true,
                        lineHeightDp = 22f,
                        gravity = Gravity.CENTER,
                        colorSlot = { it.textPrimary }
                    )
                )
                val msg = context.uiText(
                    state.message,
                    DesignTokens.TEXT_SIZE_BODY,
                    lineHeightDp = 21f,
                    colorSlot = { it.textBody }
                ).apply {
                    tag = "coupon_error_message"
                    maxLines = Int.MAX_VALUE
                    ellipsize = null
                }
                card.addView(msg, context.uiVlp(8))
                content.addView(card, context.uiVlp(8))
                val btn = UiButtons.secondary(context, CouponLogic.CENTER_RETRY) { load(force = true) }
                btn.tag = "coupon_retry_btn"
                content.addView(btn, context.uiVlp(12))
            }
            is CouponCenterUiState.Content -> {
                state.groups.forEachIndexed { groupIndex, group ->
                    val header = UiCards.sectionHeader(context, CouponPolicy.groupTitle(group.promotionType)).apply {
                        tag = "coupon_group_header_${group.promotionType}"
                    }
                    content.addView(header, context.uiVlp(if (groupIndex == 0) 18 else 24))
                    val card = UiCards.group(context).apply {
                        tag = "coupon_group_card_${group.promotionType}"
                        val pad = context.dp(DesignTokens.PADDING_CARD)
                        setPadding(pad, pad, pad, pad)
                    }
                    group.items.forEachIndexed { itemIndex, item ->
                        val itemView = CouponWidgets.item(context, CouponLogic.itemSpec(item)).apply {
                            tag = "coupon_item_${item.promotionId}"
                        }
                        card.addView(
                            itemView,
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                topMargin = if (itemIndex == 0) 0 else context.dp(DesignTokens.COUPON_ITEM_LIST_GAP)
                            }
                        )
                    }
                    content.addView(card, context.uiVlp(8))
                }
                val footer = context.uiText(
                    CouponLogic.CENTER_FOOTER,
                    DesignTokens.TEXT_SIZE_CAPTION,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                    colorSlot = { it.textMuted }
                ).apply {
                    tag = "coupon_footer_note"
                }
                content.addView(footer, context.uiVlp(14))
            }
        }
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}
