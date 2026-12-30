package com.lite.shower.data

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

/** 券面详情（PromotionsDetail 子集，仅解析 Lite 展示/选择所需字段；null/缺失一律收敛为空串/默认值）。 */
data class CouponDetail(
    val couponType: Int = 0,
    val shopName: String = "",
    val shopNames: List<String> = emptyList(),
    val organizationType: String = "",
    val blockedOrgIds: List<String> = emptyList(),
    val orderReachPrice: String = "",
    val reduce: String = "",
    val percentage: String = "",
    val maxDiscountPrice: String = "",
    val needPay: String = "",
    val isFree: Boolean = false,
    val benefitReduce: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val startAt: String = "",
    val endAt: String = ""
)

data class CouponItem(
    val groupPromotionType: Int,
    val promotionId: String,
    val oldPromotionId: String,
    val orgId: String,
    val assetId: String,
    val promotionType: Int,
    val isAvailable: Boolean,
    val isUsed: Boolean,
    val remark: String,
    val detail: CouponDetail? = null
)

data class CouponGroup(
    val promotionType: Int,
    val isAvailable: Boolean,
    val isUsed: Boolean,
    val remark: String,
    val items: List<CouponItem>
)

data class CouponSelection(
    val promotionId: String,
    val promotionType: Int,
    val assetId: String = "",
    val oldPromotionId: String = "",
    val orgId: String = ""
) {
    val isValid: Boolean
        get() = promotionId.isNotBlank() && (promotionType == TYPE_MERCHANT_COUPON || promotionType == TYPE_QIE_COUPON)

    private companion object {
        const val TYPE_MERCHANT_COUPON = 6
        const val TYPE_QIE_COUPON = 7
    }
}

/**
 * 优惠券领域策略（纯逻辑，无 Android View/Context/SharedPreferences 依赖）。
 * 解析 fail-closed：缺字段/缺详情/类型非 6/7 一律不可选，不发送畸形真实券。
 */
object CouponPolicy {
    const val TYPE_MERCHANT_COUPON = 6
    const val TYPE_QIE_COUPON = 7
    const val FACE_FALLBACK = "优惠券"
    const val NO_THRESHOLD_TEXT = "无门槛"
    const val SETTLE_NOTE = "以结算为准"

    fun groupTitle(promotionType: Int): String = when (promotionType) {
        TYPE_MERCHANT_COUPON -> "商家券"
        TYPE_QIE_COUPON -> "企鹅券"
        else -> ""
    }

    fun parseGroups(arr: JSONArray): List<CouponGroup> {
        val out = mutableListOf<CouponGroup>()
        for (i in 0 until arr.length()) {
            val g = arr.optJSONObject(i) ?: continue
            val groupType = g.optInt("promotionType", 0)
            if (groupType != TYPE_MERCHANT_COUPON && groupType != TYPE_QIE_COUPON) continue
            val groupAvailable = g.optBoolean("isAvailable", false)
            val groupUsed = g.optBoolean("isUsed", false)
            val remark = optString(g, "remark")
            val options = g.optJSONArray("options")
            val items = mutableListOf<CouponItem>()
            if (options != null) {
                for (j in 0 until options.length()) {
                    val o = options.optJSONObject(j) ?: continue
                    val promotionId = optString(o, "promotionId")
                    val itemType = o.optInt("promotionType", 0)
                    val rawAvailable = o.optBoolean("isAvailable", false)
                    val detail = o.optJSONObject("promotionDetail")?.let { parseDetail(it) }
                    val effectiveAvailable = groupAvailable &&
                        rawAvailable &&
                        promotionId.isNotBlank() &&
                        (itemType == TYPE_MERCHANT_COUPON || itemType == TYPE_QIE_COUPON) &&
                        detail != null
                    items.add(
                        CouponItem(
                            groupPromotionType = groupType,
                            promotionId = promotionId,
                            oldPromotionId = optString(o, "oldPromotionId"),
                            orgId = optString(o, "orgId"),
                            assetId = optString(o, "assetId"),
                            promotionType = itemType,
                            isAvailable = effectiveAvailable,
                            isUsed = o.optBoolean("isUsed", false),
                            remark = remark,
                            detail = detail
                        )
                    )
                }
            }
            out.add(
                CouponGroup(
                    promotionType = groupType,
                    isAvailable = groupAvailable,
                    isUsed = groupUsed,
                    remark = remark,
                    items = items
                )
            )
        }
        return out
    }

    fun detailGroups(groups: List<CouponGroup>): List<CouponGroup> = groups.filter { it.items.isNotEmpty() }

    fun availableItems(groups: List<CouponGroup>): List<CouponItem> =
        groups.flatMap { g -> g.items.filter { it.isAvailable } }

    fun availableCount(groups: List<CouponGroup>): Int = availableItems(groups).size

    fun selectionOf(item: CouponItem): CouponSelection? {
        if (!item.isAvailable) return null
        return CouponSelection(
            promotionId = item.promotionId,
            promotionType = item.promotionType,
            assetId = item.assetId,
            oldPromotionId = item.oldPromotionId,
            orgId = item.orgId
        )
    }

    fun buildPromotionsJson(useIntegral: Boolean, selectedCoupon: CouponSelection?): String {
        if (selectedCoupon == null || !selectedCoupon.isValid) {
            return QiekjClient.defaultPromotionsJson(useIntegral)
        }
        val arr = JSONArray()
        arr.put(JSONObject().apply {
            put("assetId", selectedCoupon.assetId)
            put("oldPromotionId", selectedCoupon.oldPromotionId)
            put("orgId", selectedCoupon.orgId)
            put("promotionId", selectedCoupon.promotionId)
            put("promotionType", selectedCoupon.promotionType.toString())
        })
        val placeholderType = if (selectedCoupon.promotionType == TYPE_MERCHANT_COUPON) {
            "-7"
        } else {
            "-6"
        }
        arr.put(placeholder(placeholderType))
        arr.put(JSONObject().apply {
            put("assetId", "0")
            put("oldPromotionId", "0")
            put("orgId", "0")
            put("promotionId", "0")
            put("promotionType", if (useIntegral) "8" else "-8")
        })
        return arr.toString()
    }

    fun faceText(detail: CouponDetail?): String {
        if (detail == null) return FACE_FALLBACK
        return when (detail.couponType) {
            1 -> if (detail.reduce.isNotEmpty()) "-￥${detail.reduce}" else "满减券"
            3 -> if (detail.percentage.isNotEmpty()) "本单 ${detail.percentage} 折" else "折扣券"
            4 -> when {
                detail.isFree && needPayNumber(detail.needPay) > 0f -> "兑换券"
                detail.isFree -> "全额减免"
                detail.benefitReduce.ifEmpty { detail.reduce }.isNotEmpty() -> "-￥${detail.benefitReduce.ifEmpty { detail.reduce }}"
                else -> "兑换券"
            }
            else -> FACE_FALLBACK
        }
    }

    fun typeName(detail: CouponDetail?): String {
        if (detail == null) return FACE_FALLBACK
        return when (detail.couponType) {
            1 -> "满减券"
            3 -> "折扣券"
            4 -> if (detail.isFree && needPayNumber(detail.needPay) <= 0f) "全额减免券" else "兑换券"
            else -> FACE_FALLBACK
        }
    }

    fun titleText(item: CouponItem): String {
        val detail = item.detail
        val prefix = when {
            detail != null && detail.shopName.isNotEmpty() -> detail.shopName
            detail != null && detail.shopNames.isNotEmpty() -> detail.shopNames.firstOrNull { it.isNotBlank() }.orEmpty()
            item.groupPromotionType == TYPE_QIE_COUPON -> groupTitle(TYPE_QIE_COUPON)
            else -> ""
        }
        val title = "$prefix ${typeName(detail)}".trim()
        return title.ifEmpty { FACE_FALLBACK }
    }

    fun thresholdText(detail: CouponDetail?): String {
        val raw = detail?.orderReachPrice.orEmpty().trim()
        if (raw.isEmpty() || raw == "null") return NO_THRESHOLD_TEXT
        val num = raw.toFloatOrNull()
        if (num != null && num <= 0.01f) return NO_THRESHOLD_TEXT
        return "满 ${clearZero(raw)} 元可用"
    }

    fun validPeriodText(detail: CouponDetail?): String {
        if (detail == null) return ""
        val start = dateOnly(detail.startDate.ifBlank { detail.startAt })
        val end = dateOnly(detail.endDate.ifBlank { detail.endAt })
        return when {
            start.isNotEmpty() && end.isNotEmpty() -> "$start 至 $end"
            end.isNotEmpty() -> "$end 到期"
            start.isNotEmpty() -> "$start 起"
            else -> ""
        }
    }

    fun scopeText(detail: CouponDetail?): String {
        if (detail == null) return "适用：部分店铺"
        return when {
            detail.shopName.isNotEmpty() -> "适用：${detail.shopName}"
            detail.shopNames.isNotEmpty() -> "适用：" + detail.shopNames.joinToString("、")
            detail.organizationType == "1" && detail.blockedOrgIds.isNotEmpty() -> "适用：全部店铺"
            else -> "适用：部分店铺"
        }
    }

    fun summaryText(item: CouponItem): String = "${faceText(item.detail)}（${thresholdText(item.detail)}）"

    private fun parseDetail(d: JSONObject): CouponDetail {
        val benefit = d.optJSONObject("orderItemBenefit")
        val detailNeedPay = optString(d, "needPay")
        val needPay = benefit?.let { optString(it, "needPay") }.orEmpty().ifBlank { detailNeedPay }
        val isFree = if (benefit != null && benefit.has("isFree") && !benefit.isNull("isFree")) {
            benefit.optBoolean("isFree", false)
        } else {
            d.optBoolean("isFree", false)
        }
        return CouponDetail(
            couponType = d.optInt("couponType", 0),
            shopName = optString(d, "shopName"),
            shopNames = stringList(d.optJSONArray("shopNames")),
            organizationType = optString(d, "organizationType"),
            blockedOrgIds = stringList(d.optJSONArray("blockedOrgIds")),
            orderReachPrice = optString(d, "orderReachPrice"),
            reduce = optString(d, "reduce"),
            percentage = optString(d, "percentage"),
            maxDiscountPrice = optString(d, "maxDiscountPrice"),
            needPay = needPay,
            isFree = isFree,
            benefitReduce = benefit?.let { optString(it, "reduce") }.orEmpty(),
            startDate = optString(d, "startDate"),
            endDate = optString(d, "endDate"),
            startAt = optString(d, "startAt"),
            endAt = optString(d, "endAt")
        )
    }

    private fun optString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key, "").trim().takeIf { it != "null" }.orEmpty()
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "").trim()
            if (v.isNotEmpty() && v != "null") out.add(v)
        }
        return out
    }

    private fun needPayNumber(raw: String): Float = raw.trim().toFloatOrNull() ?: 0f

    private fun clearZero(raw: String): String {
        val dec = try {
            BigDecimal(raw.trim())
        } catch (_: Exception) {
            return raw
        }
        return dec.stripTrailingZeros().toPlainString()
    }

    private fun dateOnly(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ""
        var cut = trimmed.length
        val space = trimmed.indexOf(' ')
        val t = trimmed.indexOf('T')
        if (space >= 0 && space < cut) cut = space
        if (t >= 0 && t < cut) cut = t
        return trimmed.substring(0, cut).trim()
    }

    private fun placeholder(promotionType: String): JSONObject = JSONObject().apply {
        put("assetId", "0")
        put("oldPromotionId", "")
        put("orgId", "0")
        put("promotionId", "0")
        put("promotionType", promotionType)
    }
}
