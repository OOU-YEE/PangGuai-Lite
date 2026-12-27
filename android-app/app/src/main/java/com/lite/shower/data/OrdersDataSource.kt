package com.lite.shower.data

import com.lite.shower.BuildConfig
import com.lite.shower.ui.screens.OrderDetailSummary
import com.lite.shower.ui.screens.OrderItemSummary
import com.lite.shower.ui.screens.OrderPageResult
import com.lite.shower.ui.screens.OrderPromotionSummary
import com.lite.shower.ui.screens.OrderTradeItemSummary
import org.json.JSONArray
import org.json.JSONObject

data class OrdersFetchResult<T>(
    val ok: Boolean,
    val data: T? = null,
    val errorMessage: String = ""
)

interface OrdersDataSource {
    suspend fun orderList(
        page: Int,
        pageSize: Int = 40,
        orderStatus: String = "",
        displayTag: String = "004"
    ): OrdersFetchResult<OrderPageResult>

    suspend fun orderDetail(orderId: String, orderNo: String = ""): OrdersFetchResult<OrderDetailSummary>

    companion object {
        @Volatile
        private var debugOverride: OrdersDataSource? = null

        fun debugOverride(): OrdersDataSource? = if (BuildConfig.DEBUG) debugOverride else null

        fun setDebugOverrideForTest(source: OrdersDataSource?) {
            if (BuildConfig.DEBUG) debugOverride = source
        }
    }
}

class QiekjOrdersDataSource(
    private val tokenProvider: () -> String
) : OrdersDataSource {
    private val client: QiekjClient get() = sharedClient

    private companion object {
        val sharedClient = QiekjClient()
    }

    internal fun sharedClientForTest(): QiekjClient = sharedClient

    override suspend fun orderList(
        page: Int,
        pageSize: Int,
        orderStatus: String,
        displayTag: String
    ): OrdersFetchResult<OrderPageResult> {
        val params = mutableMapOf(
            "page" to page.toString(),
            "pageSize" to pageSize.toString(),
            "orderStatus" to orderStatus
        )
        if (displayTag.isNotBlank() && displayTag != "0") {
            params["displayTag"] = displayTag
        }
        val result = client.callApi("/order/list", params, tokenOverride = tokenProvider())
        if (!result.isCodeOk) {
            return OrdersFetchResult(false, errorMessage = result.msg.ifBlank { result.transportError.orEmpty().ifBlank { "请求失败" } })
        }
        val root = result.dataObj ?: return OrdersFetchResult(true, OrderPageResult(emptyList(), 0))
        val arr = root.optJSONArray("items") ?: JSONArray()
        val items = mutableListOf<OrderItemSummary>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            items.add(parseOrderItem(obj))
        }
        val total = if (root.has("total")) root.optInt("total", items.size) else items.size
        return OrdersFetchResult(true, OrderPageResult(items, total.coerceAtLeast(0), rawCount = arr.length()))
    }

    override suspend fun orderDetail(orderId: String, orderNo: String): OrdersFetchResult<OrderDetailSummary> {
        val params = mutableMapOf<String, String>()
        if (orderId.isNotBlank()) {
            params["orderId"] = orderId
        } else if (orderNo.isNotBlank()) {
            params["orderNo"] = orderNo
        }
        val result = client.callApi("/order/detail", params, tokenOverride = tokenProvider())
        if (!result.isCodeOk) {
            return OrdersFetchResult(false, errorMessage = result.msg.ifBlank { result.transportError.orEmpty().ifBlank { "请求失败" } })
        }
        val obj = result.dataObj ?: return OrdersFetchResult(false, errorMessage = "订单详情为空")
        return OrdersFetchResult(true, parseOrderDetail(obj))
    }

    private fun optNonNullString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").takeIf { it != "null" }.orEmpty()
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "")
            if (v.isNotBlank() && v != "null") out.add(v)
        }
        return out
    }

    private fun parseOrderItem(obj: JSONObject): OrderItemSummary {
        val tradesArr = obj.optJSONArray("tradeOrderItem") ?: JSONArray()
        val trades = mutableListOf<OrderTradeItemSummary>()
        for (i in 0 until tradesArr.length()) {
            val t = tradesArr.optJSONObject(i) ?: continue
            trades.add(
                OrderTradeItemSummary(
                    realPrice = optNonNullString(t, "realPrice"),
                    originPrice = optNonNullString(t, "originPrice"),
                    goodsName = optNonNullString(t, "goodsName"),
                    skuName = optNonNullString(t, "skuName"),
                    goodsCategory = optNonNullString(t, "goodsCategory"),
                    skuId = optNonNullString(t, "skuId")
                )
            )
        }
        val lineArr = obj.optJSONArray("lineItems") ?: JSONArray()
        val lineSkuIds = mutableListOf<String>()
        for (i in 0 until lineArr.length()) {
            val l = lineArr.optJSONObject(i) ?: continue
            val sid = optNonNullString(l, "skuId")
            if (sid.isNotBlank()) lineSkuIds.add(sid)
        }
        return OrderItemSummary(
            id = optNonNullString(obj, "id"),
            orderNo = optNonNullString(obj, "orderNo"),
            createTime = optNonNullString(obj, "createTime"),
            orderStatus = obj.optInt("orderStatus", 0),
            orderType = obj.optInt("orderType", 0),
            machineName = optNonNullString(obj, "machineName"),
            machineFunctionName = optNonNullString(obj, "machineFunctionName"),
            waterChannels = stringList(obj.optJSONArray("waterChannels")),
            payPrice = optNonNullString(obj, "payPrice"),
            paymentDiscountPrice = optNonNullString(obj, "paymentDiscountPrice"),
            tradeItems = trades,
            combineNo = optNonNullString(obj, "combineNo"),
            skuIds = lineSkuIds
        )
    }

    private fun parseOrderDetail(obj: JSONObject): OrderDetailSummary {
        val skusArr = obj.optJSONArray("skus") ?: JSONArray()
        val skuOrigins = mutableListOf<String>()
        val skuIds = mutableListOf<String>()
        for (i in 0 until skusArr.length()) {
            val s = skusArr.optJSONObject(i) ?: continue
            skuOrigins.add(optNonNullString(s, "originPrice"))
            skuIds.add(optNonNullString(s, "skuId"))
        }
        val promoArr = obj.optJSONArray("promotionList") ?: JSONArray()
        val promos = mutableListOf<OrderPromotionSummary>()
        for (i in 0 until promoArr.length()) {
            val p = promoArr.optJSONObject(i) ?: continue
            promos.add(OrderPromotionSummary(p.optInt("promotionType", 0), optNonNullString(p, "discountAmount")))
        }
        val waterUse = obj.optJSONObject("waterUse")
        val commissionVo = obj.optJSONObject("orderCommissionVO")
        val lineArr = obj.optJSONArray("lineItems") ?: JSONArray()
        val lineSkuIds = mutableListOf<String>()
        for (i in 0 until lineArr.length()) {
            val l = lineArr.optJSONObject(i) ?: continue
            val sid = optNonNullString(l, "skuId")
            if (sid.isNotBlank()) lineSkuIds.add(sid)
        }
        return OrderDetailSummary(
            orderNo = optNonNullString(obj, "orderNo"),
            orderStatus = obj.optInt("orderStatus", 0),
            orderType = obj.optInt("orderType", 0),
            createTime = optNonNullString(obj, "createTime"),
            beginTime = optNonNullString(obj, "beginTime"),
            finishTime = optNonNullString(obj, "finishTime"),
            completeTime = optNonNullString(obj, "completeTime"),
            actualWaterUseTime = optNonNullString(obj, "actualWaterUseTime"),
            machineName = optNonNullString(obj, "machineName"),
            machineFunctionName = optNonNullString(obj, "machineFunctionName"),
            waterChannels = stringList(obj.optJSONArray("waterChannels")),
            imei = optNonNullString(obj, "imei"),
            markPrice = optNonNullString(obj, "markPrice"),
            payPrice = optNonNullString(obj, "payPrice"),
            paymentDiscountPrice = optNonNullString(obj, "paymentDiscountPrice"),
            discountPrice = optNonNullString(obj, "discountPrice"),
            payTypeName = optNonNullString(obj, "payTypeName"),
            payTime = optNonNullString(obj, "payTime"),
            refundTime = optNonNullString(obj, "refundTime"),
            skuOriginPrices = skuOrigins,
            skuIds = skuIds.filter { it.isNotBlank() },
            lineSkuIds = lineSkuIds,
            promotions = promos,
            waterUseType = waterUse?.optInt("waterUseType", 0) ?: 0,
            waterUseValueDesc = waterUse?.let { optNonNullString(it, "waterUseValueDesc") }.orEmpty(),
            commissionTrade = obj.optBoolean("commissionTrade", false),
            commissionRealPrice = commissionVo?.let { optNonNullString(it, "realPrice") }.orEmpty()
        )
    }
}
