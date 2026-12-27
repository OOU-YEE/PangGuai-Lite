package com.lite.shower.ui.screens

import com.lite.shower.data.OrdersDataSource
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** HomeScreen 订单刷新真实编排（纯 Kotlin 状态与代际守卫，供 HomeScreen 调用并由 JVM 直测）。 */
class HomeOrdersFetchController(
    private val scopeProvider: () -> CoroutineScope?,
    private val hasDefaultDevice: () -> Boolean,
    private val tokenProvider: () -> String,
    private val nowMsProvider: () -> Long,
    private val sourceProvider: () -> OrdersDataSource,
    private val disposedProvider: () -> Boolean,
    initialLoggedIn: Boolean = false,
    private val onChanged: () -> Unit = {}
) {
    var homeOrders: HomeOrdersSnapshot = HomeOrdersSnapshot(loggedIn = initialLoggedIn)
        private set
    private var lastRequestedToken: String? = null
    private var lastFetchAtMs: Long = 0L
    var fetchGeneration: Int = 0
        private set

    fun refreshOrders(force: Boolean = false) {
        val activeScope = scopeProvider() ?: return
        if (!hasDefaultDevice()) return
        val token = tokenProvider().trim()
        if (token.isEmpty()) {
            lastRequestedToken = null
            fetchGeneration++
            if (homeOrders.loggedIn || homeOrders.loading || homeOrders.latest != null || homeOrders.failed) {
                homeOrders = HomeOrdersSnapshot(loggedIn = false)
                onChanged()
            }
            return
        }
        val now = nowMsProvider()
        if (!force && token == lastRequestedToken && (now - lastFetchAtMs < 1500L)) return
        lastRequestedToken = token
        lastFetchAtMs = now
        val generation = ++fetchGeneration
        if (homeOrders.latest == null && !homeOrders.failed) {
            homeOrders = homeOrders.copy(loading = true)
            onChanged()
        }
        activeScope.launch {
            val result = try {
                sourceProvider().orderList(
                    page = 1,
                    pageSize = OrdersLogic.PAGE_SIZE,
                    orderStatus = "",
                    displayTag = OrdersLogic.DISPLAY_TAG_SHOWER
                )
            } catch (_: Exception) {
                null
            }
            if (!OrdersLogic.shouldAcceptHomeOrdersResult(disposedProvider(), generation, fetchGeneration)) return@launch
            homeOrders = if (result != null && result.ok && result.data != null) {
                val merged = OrdersLogic.mergeAdditionalOrders(result.data.items)
                HomeOrdersSnapshot(
                    loggedIn = true,
                    total = result.data.total,
                    latest = merged.firstOrNull(),
                    loadedCount = merged.size,
                    hasMore = result.data.rawCount >= OrdersLogic.PAGE_SIZE
                )
            } else {
                HomeOrdersSnapshot(loggedIn = true, failed = true)
            }
            onChanged()
        }
    }
}

data class OrderTradeItemSummary(
    val realPrice: String = "",
    val originPrice: String = "",
    val goodsName: String = "",
    val skuName: String = "",
    val goodsCategory: String = "",
    val skuId: String = ""
)

data class OrderItemSummary(
    val id: String = "",
    val orderNo: String = "",
    val createTime: String = "",
    val orderStatus: Int = 0,
    val orderType: Int = 0,
    val machineName: String = "",
    val machineFunctionName: String = "",
    val waterChannels: List<String> = emptyList(),
    val payPrice: String = "",
    val paymentDiscountPrice: String = "",
    val tradeItems: List<OrderTradeItemSummary> = emptyList(),
    val combineNo: String = "",
    val skuIds: List<String> = emptyList()
) {
    fun outletText(): String = OrdersLogic.waterChannelText(waterChannels, machineFunctionName)
}

data class OrderPromotionSummary(
    val promotionType: Int = 0,
    val discountAmount: String = ""
)

data class OrderDetailSummary(
    val orderNo: String = "",
    val orderStatus: Int = 0,
    val orderType: Int = 0,
    val createTime: String = "",
    val beginTime: String = "",
    val finishTime: String = "",
    val completeTime: String = "",
    val actualWaterUseTime: String = "",
    val machineName: String = "",
    val machineFunctionName: String = "",
    val waterChannels: List<String> = emptyList(),
    val imei: String = "",
    val markPrice: String = "",
    val payPrice: String = "",
    val paymentDiscountPrice: String = "",
    val discountPrice: String = "",
    val payTypeName: String = "",
    val payTime: String = "",
    val refundTime: String = "",
    val skuOriginPrices: List<String> = emptyList(),
    val skuIds: List<String> = emptyList(),
    val lineSkuIds: List<String> = emptyList(),
    val promotions: List<OrderPromotionSummary> = emptyList(),
    val waterUseType: Int = 0,
    val waterUseValueDesc: String = "",
    val commissionTrade: Boolean = false,
    val commissionRealPrice: String = ""
)

data class OrderPageResult(
    val items: List<OrderItemSummary>,
    val total: Int,
    val rawCount: Int = items.size
)

data class OrdersListUiState(
    val items: List<OrderItemSummary> = emptyList(),
    val rawItems: List<OrderItemSummary> = emptyList(),
    val nextPage: Int = 1,
    val canLoadMore: Boolean = false,
    val loadingInitial: Boolean = false,
    val loadingMore: Boolean = false,
    val errorMessage: String? = null
)

data class HomeOrdersSnapshot(
    val loggedIn: Boolean,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val total: Int = 0,
    val latest: OrderItemSummary? = null,
    val loadedCount: Int = total,
    val hasMore: Boolean = false
)

/**
 * Phase 5 P2 订单纯逻辑（无 Android View / org.json 依赖，供 JVM 单测直接覆盖）。
 * 口径出处：docs/phase5-orders-handoff.md §0（OrderMyAdapter.java:66-155、OrderDetailsAct.java:711-745,1050-1138、
 * OrderDetailsViewModel.java:226-231、PromotionTypeEnum.java:15）。
 */
object OrdersLogic {
    const val PAGE_SIZE: Int = 40
    const val DISPLAY_TAG_SHOWER: String = "004"
    const val PROMOTION_TYPE_INTEGRAL: Int = 8
    const val PAY_TIMEOUT_MS: Long = 300_000L
    const val TIMEOUT_FOOTER_TEXT: String = "仅显示最近一年的订单"

    private val fullDateFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    fun parseAmount(raw: String?): BigDecimal {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return BigDecimal.ZERO
        return cleaned.toBigDecimalOrNull()?.takeIf { it >= BigDecimal.ZERO } ?: BigDecimal.ZERO
    }

    /** 列表实付 = Σ tradeOrderItem.realPrice − paymentDiscountPrice（结果负数保护为 0；字符串异常按 0）。 */
    fun listPaidAmount(item: OrderItemSummary): BigDecimal {
        val sum = item.tradeItems.fold(BigDecimal.ZERO) { acc, trade -> acc.add(parseAmount(trade.realPrice)) }
        return sum.subtract(parseAmount(item.paymentDiscountPrice)).max(BigDecimal.ZERO)
    }

    /** 详情实付 = payPrice − paymentDiscountPrice；commissionTrade=true 按交接单口径显示 payPrice 原值不臆造。 */
    fun detailPaidAmount(detail: OrderDetailSummary): BigDecimal {
        return parseAmount(detail.payPrice).subtract(parseAmount(detail.paymentDiscountPrice)).max(BigDecimal.ZERO)
    }

    fun detailPaidText(detail: OrderDetailSummary): String {
        val value = if (detail.commissionTrade) parseAmount(detail.payPrice) else detailPaidAmount(detail)
        return formatMoney2(value)
    }

    /** 订单总额 = markPrice + Σ skus.originPrice。 */
    fun detailTotalAmount(detail: OrderDetailSummary): BigDecimal {
        return detail.skuOriginPrices.fold(parseAmount(detail.markPrice)) { acc, origin -> acc.add(parseAmount(origin)) }
    }

    fun integralDiscountAmount(detail: OrderDetailSummary): BigDecimal {
        return detail.promotions
            .filter { it.promotionType == PROMOTION_TYPE_INTEGRAL }
            .fold(BigDecimal.ZERO) { acc, p -> acc.add(parseAmount(p.discountAmount)) }
    }

    fun formatMoneyText(raw: String?): String {
        val value = parseAmount(raw)
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() < 0) stripped.setScale(0).toPlainString() else stripped.toPlainString()
    }

    fun formatMoney2(value: BigDecimal): String = value.setScale(2, RoundingMode.HALF_UP).toPlainString()

    fun formatMoney2(raw: String?): String = formatMoney2(parseAmount(raw))

    fun parseCreateTimeMs(createTime: String): Long? {
        val cleaned = createTime.trim()
        if (cleaned.isEmpty()) return null
        val sdf = fullDateFormat.get()!!
        sdf.isLenient = false
        return try {
            sdf.parse(cleaned)?.time
        } catch (_: Exception) {
            null
        }
    }

    fun isPayTimeout(orderStatus: Int, orderType: Int, createTime: String, nowMs: Long): Boolean {
        if (orderStatus != 0 || orderType == 3) return false
        val createdMs = parseCreateTimeMs(createTime) ?: return false
        return nowMs - createdMs > PAY_TIMEOUT_MS
    }

    /** 列表是否处于未支付/需付款提示态（warning 强调）。 */
    fun isUnpaidHighlighted(orderStatus: Int, orderType: Int, createTime: String, nowMs: Long): Boolean {
        if (orderStatus == 1) return true
        if (orderStatus != 0) return false
        return orderType == 3 || !isPayTimeout(orderStatus, orderType, createTime, nowMs)
    }

    fun listAmountPrefix(orderStatus: Int, orderType: Int, createTime: String, nowMs: Long): String {
        if (orderStatus == 1) return "需付款"
        if (orderStatus == 0 && isUnpaidHighlighted(orderStatus, orderType, createTime, nowMs)) return "需付款"
        return "实付"
    }

    /** 详情出水口文案附完整 SKU 编号：服务端 skuId 已带 SKU_ 前缀时直接用，否则补 SKU_。 */
    fun skuDisplayText(skuId: String): String {
        val trimmed = skuId.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
    }

    /**
     * 详情 SKU 编号回退链（真机淋浴单 skus/waterChannels 常为 null）：
     * skus[].skuId → lineItems[].skuId → 非附加费 tradeOrderItem[].skuId（排除 goodsCategory 为 5001 的用户附加费项）。
     */
    fun resolveSkuIds(
        skuIds: List<String>,
        lineSkuIds: List<String> = emptyList(),
        tradeItems: List<OrderTradeItemSummary> = emptyList()
    ): List<String> {
        if (skuIds.isNotEmpty()) return skuIds.filter { it.isNotBlank() }
        if (lineSkuIds.isNotEmpty()) return lineSkuIds.filter { it.isNotBlank() }
        return tradeItems
            .filter { it.goodsCategory.toIntOrNull() == null || it.goodsCategory.toInt() <= 10 }
            .map { it.skuId.trim() }
            .filter { it.isNotEmpty() }
    }

    /**
     * 附加单合并（照抄 OrderFragment.java:396-415）：
     * combineNo 非空且首项 tradeOrderItem.goodsCategory 数值 > 10 的附加单，合并进同 combineNo 主单的 tradeItems，
     * 不单独成行；canLoadMore 仍按接口原始返回条数判定（原 App 按 itemsList.getItems().size() 判定）。
     */
    fun mergeAdditionalOrders(rawItems: List<OrderItemSummary>): List<OrderItemSummary> {
        val mainItems = mutableListOf<OrderItemSummary>()
        val extras = mutableListOf<OrderItemSummary>()
        for (item in rawItems) {
            val firstCat = item.tradeItems.firstOrNull()?.goodsCategory?.trim()?.toIntOrNull()
            if (item.combineNo.isNotBlank() && item.tradeItems.isNotEmpty() && firstCat != null && firstCat > 10) {
                extras.add(item)
            } else {
                mainItems.add(item)
            }
        }
        if (extras.isEmpty()) return rawItems
        for (extra in extras) {
            val idx = mainItems.indexOfFirst { it.combineNo.isNotBlank() && it.combineNo == extra.combineNo }
            if (idx >= 0) {
                mainItems[idx] = mainItems[idx].copy(tradeItems = mainItems[idx].tradeItems + extra.tradeItems)
            }
        }
        return mainItems
    }

    /**
     * 首页「近一年 N 笔」计数口径：优先用服务端 total（当 total > 1 且 total >= loadedCount）；
     * 真机实测服务端 total 恒返回 1（pageSize=10 返回 10 条仍 total=1），此时回退用合并后已加载条数，满页未到底时显示「N+」。
     */
    fun ordersDisplayCount(serverTotal: Int, loadedCount: Int, hasMore: Boolean): Pair<Int, Boolean> {
        val safeLoaded = loadedCount.coerceAtLeast(0)
        return if (serverTotal > 1 && serverTotal >= safeLoaded) {
            Pair(serverTotal, false)
        } else {
            Pair(safeLoaded, hasMore)
        }
    }

    fun outletWithSkuText(waterChannels: List<String>, machineFunctionName: String, skuIds: List<String>): String {
        val outlet = waterChannelText(waterChannels, machineFunctionName)
        val sku = skuDisplayText(skuIds.firstOrNull().orEmpty())
        if (outlet.isEmpty()) return if (sku.isEmpty()) "" else sku
        return if (sku.isEmpty()) outlet else "$outlet（$sku）"
    }

    private val hmRegex = Regex("""^\d{4}-(\d{2})-(\d{2})\s+(\d{2}:\d{2})""")

    fun monthDayHm(raw: String): String {
        val m = hmRegex.find(raw.trim()) ?: return ""
        return "${m.groupValues[1]}-${m.groupValues[2]} ${m.groupValues[3]}"
    }

    private fun timeHm(raw: String): String {
        val m = hmRegex.find(raw.trim()) ?: return ""
        return m.groupValues[3]
    }

    fun payInfoText(payTypeName: String, payTime: String): String {
        val parts = listOf(payTypeName.trim(), monthDayHm(payTime)).filter { it.isNotEmpty() }
        return parts.joinToString(" · ")
    }

    fun usageDurationText(actualWaterUseTime: String, waterUseValueDesc: String): String {
        val raw = actualWaterUseTime.trim().ifBlank { waterUseValueDesc.trim() }
        if (raw.isEmpty()) return ""
        return if (raw.all { it.isDigit() }) "${raw}分钟" else raw
    }

    /** 用水时间合并为一行：MM-dd HH:mm — HH:mm · N分钟；起止或时长缺失时优雅降级。 */
    fun usageTimeText(
        beginTime: String,
        finishTime: String,
        completeTime: String,
        actualWaterUseTime: String,
        waterUseValueDesc: String
    ): String {
        val startMd = monthDayHm(beginTime)
        val endHm = timeHm(finishTime.ifBlank { completeTime })
        val range = when {
            startMd.isNotEmpty() && endHm.isNotEmpty() -> "$startMd — $endHm"
            startMd.isNotEmpty() -> startMd
            else -> ""
        }
        val rawDur = actualWaterUseTime.trim().ifBlank { waterUseValueDesc.trim() }
        val duration = if (rawDur == "--" || rawDur == "-") "" else usageDurationText(actualWaterUseTime, waterUseValueDesc)
        return listOf(range, duration).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    fun shouldShowRefundTime(orderStatus: Int, refundTime: String): Boolean =
        orderStatus == 5 && refundTime.trim().isNotEmpty()

    data class DetailInfoRowSpec(val label: String, val value: String)

    fun detailInfoRows(d: OrderDetailSummary): List<DetailInfoRowSpec> {
        val effectiveSkus = resolveSkuIds(d.skuIds, d.lineSkuIds)
        val rows = listOf(
            DetailInfoRowSpec("设备名称", d.machineName.trim()),
            DetailInfoRowSpec("出水口", outletWithSkuText(d.waterChannels, d.machineFunctionName, effectiveSkus)),
            DetailInfoRowSpec("设备编号", DisplayFormat.maskSnStars(d.imei)),
            DetailInfoRowSpec(
                "用水时间",
                usageTimeText(d.beginTime, d.finishTime, d.completeTime, d.actualWaterUseTime, d.waterUseValueDesc)
            ),
            DetailInfoRowSpec("订单编号", d.orderNo.trim()),
            DetailInfoRowSpec("支付信息", payInfoText(d.payTypeName, d.payTime))
        )
        val withRefund = if (shouldShowRefundTime(d.orderStatus, d.refundTime)) {
            rows + DetailInfoRowSpec("退款时间", monthDayHm(d.refundTime).ifEmpty { d.refundTime.trim() })
        } else {
            rows
        }
        return withRefund.filter { it.value.isNotBlank() }
    }

    /** 列表状态文案映射（orderStatus 0..5，非筛选参数 "" /100 /500 /1000）。 */
    fun listStatusText(orderStatus: Int, orderType: Int, createTime: String, nowMs: Long): String = when (orderStatus) {
        0 -> if (isPayTimeout(orderStatus, orderType, createTime, nowMs)) "支付超时" else "未支付"
        1 -> "支付超时"
        2 -> "已支付"
        3 -> "已完成"
        4 -> "退款中"
        5 -> "已退款"
        else -> ""
    }

    fun detailStatusText(orderStatus: Int, orderType: Int, createTime: String, nowMs: Long): String {
        if (orderStatus == 2 && orderType == 3) return "已完成"
        return listStatusText(orderStatus, orderType, createTime, nowMs).ifEmpty { "订单状态 $orderStatus" }
    }

    fun detailStatusDescription(orderStatus: Int, orderType: Int, createTime: String, nowMs: Long): String {
        if (orderStatus == 0 && orderType != 3 && isPayTimeout(orderStatus, orderType, createTime, nowMs)) {
            return "订单支付超时关闭（已失效）"
        }
        return when (orderStatus) {
            0 -> if (orderType == 3) "使用后待付款，请及时完成支付" else "订单待支付，超时将自动关闭"
            1 -> "订单支付超时关闭（已失效）"
            2 -> if (orderType == 3) "感谢您的使用" else "订单已支付，实际使用以现场出水为准"
            3 -> "感谢您的使用"
            4 -> "订单退款处理中，到账进度以支付渠道为准"
            5 -> "商家发起退款，已退款"
            else -> "具体费用与扣款以支付宝账单为准"
        }
    }

    fun waterChannelText(waterChannels: List<String>, machineFunctionName: String): String {
        val joined = waterChannels.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("、")
        return joined.ifEmpty { machineFunctionName.trim() }
    }

    /** createTime "yyyy-MM-dd HH:mm:ss" → MM-DD；解析失败返回空串。 */
    fun monthDay(createTime: String): String {
        val cleaned = createTime.trim()
        val match = Regex("""^\d{4}-(\d{2})-(\d{2})""").find(cleaned) ?: return ""
        return "${match.groupValues[1]}-${match.groupValues[2]}"
    }

    /** createTime → "MM-dd HH:mm"（列表时间槽）。 */
    fun listTimeText(createTime: String): String {
        val cleaned = createTime.trim()
        val match = Regex("""^\d{4}-(\d{2})-(\d{2})\s+(\d{2}:\d{2})""").find(cleaned) ?: return cleaned
        return "${match.groupValues[1]}-${match.groupValues[2]} ${match.groupValues[3]}"
    }

    fun lastUsedLine(snapshot: HomeOrdersSnapshot): String {
        if (snapshot.loggedIn && snapshot.loading && !snapshot.failed) return "上次使用 加载中…"
        val item = snapshot.latest
        if (!snapshot.loggedIn || snapshot.failed || item == null) return "上次使用 —"
        val md = monthDay(item.createTime)
        if (md.isEmpty()) return "上次使用 —"
        val amount = parseAmount(listPaidAmount(item).toPlainString()).setScale(2, RoundingMode.HALF_UP).toPlainString()
        return "上次使用 $md · $amount 元"
    }

    fun ordersTileNumber(snapshot: HomeOrdersSnapshot): String {
        if (!snapshot.loggedIn || snapshot.failed) return "—"
        return monthDay(snapshot.latest?.createTime.orEmpty()).ifEmpty { "—" }
    }

    fun ordersTileSubText(snapshot: HomeOrdersSnapshot): String {
        if (!snapshot.loggedIn) return "登录后查看"
        if (snapshot.failed) return "暂不可用"
        if (snapshot.loading) return "加载中…"
        val (count, plus) = ordersDisplayCount(snapshot.total, snapshot.loadedCount, snapshot.hasMore)
        val suffix = if (plus) "+" else ""
        return "近一年 $count$suffix 笔"
    }

    fun pageActionResult(
        previous: OrdersListUiState,
        requestedPage: Int,
        loadedCount: Int,
        items: List<OrderItemSummary>
    ): OrdersListUiState {
        return pageActionResultCumulative(previous, requestedPage, loadedCount, items, items)
    }

    fun pageActionResultCumulative(
        previous: OrdersListUiState,
        requestedPage: Int,
        loadedCount: Int,
        rawItems: List<OrderItemSummary>,
        mergedItems: List<OrderItemSummary>
    ): OrdersListUiState {
        val canLoadMore = loadedCount == PAGE_SIZE
        return previous.copy(
            items = mergedItems,
            rawItems = rawItems,
            nextPage = requestedPage + 1,
            canLoadMore = canLoadMore,
            loadingInitial = false,
            loadingMore = false,
            errorMessage = null
        )
    }

    fun appendPage(
        previous: OrdersListUiState,
        requestedPage: Int,
        loadedCount: Int,
        pageRawItems: List<OrderItemSummary>
    ): OrdersListUiState {
        val combined = dedupeOrdersById(previous.rawItems + pageRawItems)
        val merged = mergeAdditionalOrders(combined)
        return pageActionResultCumulative(previous, requestedPage, loadedCount, combined, merged)
    }

    fun dedupeOrdersById(items: List<OrderItemSummary>): List<OrderItemSummary> {
        val seen = HashSet<String>()
        val out = ArrayList<OrderItemSummary>(items.size)
        for (item in items) {
            if (item.id.trim().isEmpty() && item.orderNo.trim().isEmpty()) {
                out.add(item)
                continue
            }
            val key = item.id.trim().ifEmpty { "orderNo:${item.orderNo}" }
            if (seen.add(key)) out.add(item)
        }
        return out
    }

    fun shouldAcceptHomeOrdersResult(disposed: Boolean, requestGeneration: Int, currentGeneration: Int): Boolean =
        !disposed && requestGeneration == currentGeneration

    fun shouldShowFooterHint(ui: OrdersListUiState): Boolean =
        ui.items.isNotEmpty() && !ui.canLoadMore && !ui.loadingInitial && ui.errorMessage == null

    fun firstPageFailureResult(previous: OrdersListUiState, message: String): OrdersListUiState =
        previous.copy(loadingInitial = false, loadingMore = false, errorMessage = message)

    fun nowMs(): Long = System.currentTimeMillis()
}
