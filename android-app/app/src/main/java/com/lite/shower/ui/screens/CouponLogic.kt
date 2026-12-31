package com.lite.shower.ui.screens

import com.lite.shower.data.CouponDataSource
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponGroup
import com.lite.shower.data.CouponIdentityResult
import com.lite.shower.data.CouponItem
import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.CouponSelection
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.SavedDevice
import com.lite.shower.ui.components.CouponItemMode
import com.lite.shower.ui.components.CouponItemSpec
import com.lite.shower.ui.components.CouponRowSpec
import com.lite.shower.ui.components.CouponRowState
import com.lite.shower.ui.components.CouponSelectorSpec
import com.lite.shower.ui.components.CouponTileSpec
import com.lite.shower.ui.components.CouponTileState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class CouponTileAction { OPEN_CENTER, RETRY, NONE }

data class CouponTileModel(
    val state: CouponTileState,
    val numberText: String,
    val subText: String,
    val linkText: String?,
    val action: CouponTileAction
)

sealed class CouponCenterUiState {
    object Loading : CouponCenterUiState()
    object NotLoggedIn : CouponCenterUiState()
    object Empty : CouponCenterUiState()
    data class Failed(val message: String) : CouponCenterUiState()
    data class Content(val groups: List<CouponGroup>) : CouponCenterUiState()
}

/** 优惠券 UI 纯逻辑（无 Android View/Context 依赖，供 JVM 直测）。所有优惠券文案集中于此。 */
object CouponLogic {
    const val TILE_TITLE = "优惠券"
    const val TILE_LINK_DETAIL = "查看明细 ›"
    const val TILE_SUB_AVAILABLE = "张可用"
    const val TILE_NO_COUPON = "暂无可用优惠券"
    const val TILE_NOT_LOGGED_IN = "登录后查看"
    const val TILE_FAILED = "暂不可用 · 点击重试"
    const val TILE_LOADING = "加载中…"
    const val ROW_TITLE = "优惠券"
    const val ROW_LINK_SELECT = "去选择 ›"
    const val ROW_LINK_CHANGE = "更换 ›"
    const val ROW_SUB_SELECTED_PREFIX = "已选："
    const val ROW_HINT_DEFAULT = "默认不使用 · 优惠金额以结算为准"
    const val ROW_HINT_SETTLE = "优惠金额以结算为准"
    const val SELECTOR_TITLE = "选择优惠券"
    const val SELECTOR_NONE_TITLE = "不使用优惠券"
    const val SELECTOR_NONE_SUB = "默认不使用"
    const val SELECTOR_HINT = "默认不使用优惠券 · 优惠金额以结算为准"
    const val SELECTOR_CANCEL = "取消"
    const val SELECTOR_CONFIRM = "确定"
    const val UNAVAILABLE_STATUS = "不可用"
    const val CENTER_TITLE = "我的优惠券"
    const val CENTER_LOADING = "加载中…"
    const val CENTER_EMPTY = "暂无可用优惠券"
    const val CENTER_NOT_LOGGED_IN = "登录后查看我的优惠券"
    const val CENTER_GO_LOGIN = "去登录"
    const val CENTER_RETRY = "重试"
    const val CENTER_FAILED_TITLE = "加载失败"
    const val CENTER_FOOTER = "优惠券使用规则以商家为准，抵扣金额以结算为准"
    const val CENTER_DEFAULT_ERROR = QiekjClient.COUPON_IDENTITY_FORMAT_ERROR
    const val NETWORK_ERROR = QiekjClient.COUPON_IDENTITY_NETWORK_ERROR

    fun tileModel(loggedIn: Boolean, loading: Boolean, result: CouponFetchResult?): CouponTileModel {
        if (!loggedIn) {
            return CouponTileModel(CouponTileState.NOT_LOGGED_IN, "—", TILE_NOT_LOGGED_IN, TILE_LINK_DETAIL, CouponTileAction.OPEN_CENTER)
        }
        if (loading || result == null) {
            return CouponTileModel(CouponTileState.LOADING, "—", TILE_LOADING, TILE_LINK_DETAIL, CouponTileAction.OPEN_CENTER)
        }
        return when (result) {
            is CouponFetchResult.NotLoggedIn ->
                CouponTileModel(CouponTileState.NOT_LOGGED_IN, "—", TILE_NOT_LOGGED_IN, TILE_LINK_DETAIL, CouponTileAction.OPEN_CENTER)
            is CouponFetchResult.MissingIdentity ->
                CouponTileModel(CouponTileState.MISSING_IDENTITY, "—", TILE_NO_COUPON, null, CouponTileAction.NONE)
            is CouponFetchResult.Failure ->
                CouponTileModel(CouponTileState.FAILED, "—", TILE_FAILED, null, CouponTileAction.RETRY)
            is CouponFetchResult.Success -> {
                val n = CouponPolicy.availableCount(result.groups)
                if (n > 0) {
                    CouponTileModel(CouponTileState.AVAILABLE, n.toString(), TILE_SUB_AVAILABLE, TILE_LINK_DETAIL, CouponTileAction.OPEN_CENTER)
                } else {
                    CouponTileModel(CouponTileState.EMPTY, "0", TILE_NO_COUPON, TILE_LINK_DETAIL, CouponTileAction.OPEN_CENTER)
                }
            }
        }
    }

    fun d2RowSpec(
        fetched: Boolean,
        items: List<CouponItem>,
        selected: CouponItem?,
        onClick: (() -> Unit)? = null
    ): CouponRowSpec {
        val avail = items.filter { it.isAvailable }
        if (!fetched || avail.isEmpty()) {
            return CouponRowSpec(
                state = CouponRowState.NONE,
                subtitleText = TILE_NO_COUPON,
                hintText = ROW_HINT_SETTLE,
                linkText = null,
                onClick = null
            )
        }
        val active = selected?.takeIf { s -> avail.any { it.promotionId == s.promotionId } }
        return if (active != null) {
            CouponRowSpec(
                state = CouponRowState.SELECTED,
                subtitleText = ROW_SUB_SELECTED_PREFIX + CouponPolicy.summaryText(active),
                hintText = ROW_HINT_SETTLE,
                linkText = ROW_LINK_CHANGE,
                onClick = onClick
            )
        } else {
            CouponRowSpec(
                state = CouponRowState.AVAILABLE_UNSELECTED,
                subtitleText = "${avail.size} $TILE_SUB_AVAILABLE",
                hintText = ROW_HINT_DEFAULT,
                linkText = ROW_LINK_SELECT,
                onClick = onClick
            )
        }
    }

    fun centerState(result: CouponFetchResult?): CouponCenterUiState {
        return when (result) {
            null -> CouponCenterUiState.Loading
            is CouponFetchResult.NotLoggedIn -> CouponCenterUiState.NotLoggedIn
            is CouponFetchResult.MissingIdentity -> CouponCenterUiState.Empty
            is CouponFetchResult.Failure -> CouponCenterUiState.Failed(result.message.ifBlank { CENTER_DEFAULT_ERROR })
            is CouponFetchResult.Success -> {
                val visible = CouponPolicy.detailGroups(result.groups)
                if (visible.isEmpty()) CouponCenterUiState.Empty else CouponCenterUiState.Content(visible)
            }
        }
    }

    fun itemSpec(
        item: CouponItem,
        mode: CouponItemMode = CouponItemMode.DISPLAY,
        selected: Boolean = false,
        onClick: (() -> Unit)? = null
    ): CouponItemSpec = CouponItemSpec(
        mode = mode,
        faceText = CouponPolicy.faceText(item.detail),
        titleText = CouponPolicy.titleText(item),
        thresholdText = CouponPolicy.thresholdText(item.detail),
        validPeriodText = CouponPolicy.validPeriodText(item.detail),
        scopeText = CouponPolicy.scopeText(item.detail),
        remarkText = item.remark,
        available = item.isAvailable,
        selected = selected,
        onClick = onClick
    )

    fun selectorSpec(items: List<CouponItem>, selected: CouponItem?): CouponSelectorSpec {
        val avail = items.filter { it.isAvailable }
        val selectedIndex = selected?.let { s ->
            avail.indexOfFirst { it.promotionId == s.promotionId }.takeIf { it >= 0 }
        }
        return CouponSelectorSpec(
            items = avail.map { itemSpec(it, mode = CouponItemMode.SELECTABLE) },
            selectedIndex = selectedIndex
        )
    }

    fun selectionFor(chosen: CouponItem?): CouponSelection? = chosen?.let { CouponPolicy.selectionOf(it) }

    /**
     * 优惠券身份字段归一（orgId/categoryCode/goodsId 共用）：
     * trim 后字面量 "null" 视为空串，其余保留 trim 结果；与主页 P4 归一、CouponDataSource 口径一致。
     */
    fun normalizeCouponIdentity(raw: String?): String {
        val trimmed = raw.orEmpty().trim()
        return if (trimmed == "null") "" else trimmed
    }
}

data class HomeCouponSnapshot(
    val loggedIn: Boolean = false,
    val loading: Boolean = false,
    val result: CouponFetchResult? = null,
    val identityKey: String = ""
)

/** HomeScreen 优惠券张数刷新编排（镜像 HomeOrdersFetchController：节流 + 身份 key + 代际守卫）。 */
class HomeCouponFetchController(
    private val scopeProvider: () -> CoroutineScope?,
    private val hasDefaultDevice: () -> Boolean,
    private val deviceProvider: () -> SavedDevice?,
    private val tokenProvider: () -> String,
    private val nowMsProvider: () -> Long,
    private val sourceProvider: () -> CouponDataSource,
    private val disposedProvider: () -> Boolean,
    initialLoggedIn: Boolean = false,
    private val onChanged: () -> Unit = {},
    private val identityResolver: (suspend (goodsId: String, token: String) -> CouponIdentityResult)? = null,
    private val onIdentityResolved: (sn: String, identity: CouponIdentityResult.Resolved) -> Unit = { _, _ -> },
    private val debugOverrideActive: () -> Boolean = { CouponDataSource.debugOverride() != null }
) {
    var homeCoupon: HomeCouponSnapshot = HomeCouponSnapshot(loggedIn = initialLoggedIn)
        private set
    private var lastRequestedKey: String? = null
    private var lastFetchAtMs: Long = 0L
    private var resolvedEchoKey: String? = null

    // 显式在途标记：登记当前正在解析/取券的 generation 与其 requestKey。
    // 不得用 homeCoupon.loading 推断「请求仍在途」（守卫丢弃后可能残留 loading=true）。
    private var pendingRequestKey: String? = null
    private var pendingGeneration: Int = 0
    var fetchGeneration: Int = 0
        private set

    private fun normalizeIdentity(raw: String?): String = CouponLogic.normalizeCouponIdentity(raw)

    private fun hasPending(key: String): Boolean =
        pendingRequestKey == key && pendingGeneration == fetchGeneration

    private fun clearPending(generation: Int) {
        if (pendingGeneration == generation) {
            pendingGeneration = 0
            pendingRequestKey = null
        }
    }

    /** 守卫丢弃在途请求时清理：仅清理本代际的在途标记；若本代际仍是当前代际，同时清 echo 并放行节流以便下次刷新恢复。 */
    private fun discardPending(generation: Int, echoKey: String?) {
        clearPending(generation)
        if (generation != fetchGeneration) return
        if (echoKey != null && resolvedEchoKey == echoKey) resolvedEchoKey = null
        lastRequestedKey = null
    }

    fun refreshCoupons(force: Boolean = false) {
        val activeScope = scopeProvider() ?: return
        if (!hasDefaultDevice()) return
        val token = tokenProvider().trim()
        if (token.isEmpty()) {
            lastRequestedKey = null
            resolvedEchoKey = null
            pendingRequestKey = null
            pendingGeneration = 0
            fetchGeneration++
            val snap = homeCoupon
            if (snap.loggedIn || snap.loading || snap.result != null) {
                homeCoupon = HomeCouponSnapshot(loggedIn = false, loading = false, result = null, identityKey = "")
                onChanged()
            }
            return
        }
        val device = deviceProvider()
        val sn = device?.sn.orEmpty()
        val org = normalizeIdentity(device?.orgId)
        val cat = normalizeIdentity(device?.categoryCode)
        val goods = normalizeIdentity(device?.goodsId)
        val identityKey = "$org|$cat|$goods"
        val requestKey = "$token|$identityKey"
        val echoKey = resolvedEchoKey
        if (echoKey != null && echoKey != requestKey) resolvedEchoKey = null
        if (echoKey != null && echoKey == requestKey) {
            // 身份回写导致 HomeScreen key 变化重建时，同一 requestKey 若仍有在途请求或已完成 Success，
            // 不重复发券请求、不丢结果；若无在途请求且无已完成结果（被 disposed/generation 守卫丢弃），
            // 残留 echo/loading 不得卡死，清理后允许重新发起取券。
            if (hasPending(requestKey)) return
            if (homeCoupon.result is CouponFetchResult.Success) {
                resolvedEchoKey = null
                return
            }
            resolvedEchoKey = null
            if (homeCoupon.loading) homeCoupon = homeCoupon.copy(loading = false)
            lastRequestedKey = null
        }
        val now = nowMsProvider()
        if (!force && requestKey == lastRequestedKey && now - lastFetchAtMs < 1500L) return

        val debugOverride = debugOverrideActive()
        if (!debugOverride && org.isEmpty() && goods.isEmpty()) {
            lastRequestedKey = requestKey
            lastFetchAtMs = now
            fetchGeneration++
            val missing = mutableListOf<String>().apply {
                add("orgId")
                if (cat.isEmpty()) add("categoryCode")
                add("goodsId")
            }
            val result = CouponFetchResult.MissingIdentity(missing)
            if (homeCoupon.identityKey != identityKey || homeCoupon.result != result ||
                homeCoupon.loading || !homeCoupon.loggedIn
            ) {
                homeCoupon = HomeCouponSnapshot(loggedIn = true, loading = false, result = result, identityKey = identityKey)
                onChanged()
            }
            return
        }

        val needResolve = !debugOverride && org.isEmpty() && goods.isNotEmpty() && identityResolver != null
        lastRequestedKey = requestKey
        lastFetchAtMs = now
        val generation = ++fetchGeneration
        pendingGeneration = generation
        pendingRequestKey = requestKey
        if (needResolve) {
            homeCoupon = HomeCouponSnapshot(loggedIn = true, loading = true, result = null, identityKey = identityKey)
            onChanged()
        } else if (identityKey != homeCoupon.identityKey) {
            homeCoupon = HomeCouponSnapshot(loggedIn = true, loading = true, result = null, identityKey = identityKey)
            onChanged()
        } else if (homeCoupon.result == null && !homeCoupon.loading) {
            homeCoupon = homeCoupon.copy(loggedIn = true, loading = true)
            onChanged()
        }

        activeScope.launch {
            try {
                if (needResolve) {
                    val resolver = identityResolver ?: return@launch
                    val identity: CouponIdentityResult = try {
                        resolver(goods, token)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        CouponIdentityResult.Failure(CouponLogic.NETWORK_ERROR)
                    }
                    if (disposedProvider() || generation != fetchGeneration) {
                        discardPending(generation, null)
                        return@launch
                    }
                    if (tokenProvider().trim() != token || deviceProvider()?.sn.orEmpty() != sn) {
                        discardPending(generation, null)
                        return@launch
                    }
                    when (identity) {
                        is CouponIdentityResult.Failure -> {
                            val result = CouponFetchResult.Failure(
                                identity.message.ifBlank { CouponLogic.NETWORK_ERROR },
                                identity.code
                            )
                            homeCoupon = HomeCouponSnapshot(loggedIn = true, loading = false, result = result, identityKey = identityKey)
                            clearPending(generation)
                            onChanged()
                            return@launch
                        }
                        is CouponIdentityResult.MissingIdentity -> {
                            val result = CouponFetchResult.MissingIdentity(identity.missing)
                            homeCoupon = HomeCouponSnapshot(loggedIn = true, loading = false, result = result, identityKey = identityKey)
                            clearPending(generation)
                            onChanged()
                            return@launch
                        }
                        is CouponIdentityResult.Resolved -> {
                            // 解析结果与已保存值合并为有效身份：解析缺失的子字段回退已保存值
                            val effOrg = normalizeIdentity(identity.orgId)
                            val effCat = normalizeIdentity(identity.categoryCode).ifEmpty { cat }
                            val effGoods = normalizeIdentity(identity.goodsId).ifEmpty { goods }
                            val effectiveKey = "$effOrg|$effCat|$effGoods"
                            val effectiveRequestKey = "$token|$effectiveKey"
                            val effectiveIdentity = CouponIdentityResult.Resolved(effOrg, effCat, effGoods)
                            lastRequestedKey = effectiveRequestKey
                            lastFetchAtMs = nowMsProvider()
                            if (pendingGeneration == generation) pendingRequestKey = effectiveRequestKey
                            resolvedEchoKey = effectiveRequestKey
                            homeCoupon = HomeCouponSnapshot(loggedIn = true, loading = true, result = null, identityKey = effectiveKey)
                            onChanged()
                            try {
                                onIdentityResolved(sn, effectiveIdentity)
                            } catch (_: Exception) {
                                // 回写失败不阻断取券
                            }
                            if (disposedProvider() || generation != fetchGeneration) {
                                discardPending(generation, effectiveRequestKey)
                                return@launch
                            }
                            if (tokenProvider().trim() != token || deviceProvider()?.sn.orEmpty() != sn) {
                                discardPending(generation, effectiveRequestKey)
                                return@launch
                            }
                            val result: CouponFetchResult = try {
                                sourceProvider().fetchCoupons(effOrg, effCat, effGoods)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                CouponFetchResult.Failure(CouponLogic.NETWORK_ERROR)
                            }
                            if (disposedProvider() || generation != fetchGeneration) {
                                discardPending(generation, effectiveRequestKey)
                                return@launch
                            }
                            if (tokenProvider().trim() != token || deviceProvider()?.sn.orEmpty() != sn) {
                                discardPending(generation, effectiveRequestKey)
                                return@launch
                            }
                            homeCoupon = if (result is CouponFetchResult.NotLoggedIn) {
                                HomeCouponSnapshot(loggedIn = false, loading = false, result = null, identityKey = effectiveKey)
                            } else {
                                HomeCouponSnapshot(loggedIn = true, loading = false, result = result, identityKey = effectiveKey)
                            }
                            clearPending(generation)
                            onChanged()
                            return@launch
                        }
                    }
                }
                val result: CouponFetchResult = try {
                    sourceProvider().fetchCoupons(org, cat, goods)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    CouponFetchResult.Failure(CouponLogic.NETWORK_ERROR)
                }
                if (disposedProvider() || generation != fetchGeneration) {
                    discardPending(generation, null)
                    return@launch
                }
                if (tokenProvider().trim() != token || deviceProvider()?.sn.orEmpty() != sn) {
                    discardPending(generation, null)
                    return@launch
                }
                homeCoupon = if (result is CouponFetchResult.NotLoggedIn) {
                    HomeCouponSnapshot(loggedIn = false, loading = false, result = null, identityKey = identityKey)
                } else {
                    HomeCouponSnapshot(loggedIn = true, loading = false, result = result, identityKey = identityKey)
                }
                clearPending(generation)
                onChanged()
            } finally {
                clearPending(generation)
            }
        }
    }
}
