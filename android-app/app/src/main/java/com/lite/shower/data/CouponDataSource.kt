package com.lite.shower.data

import com.lite.shower.BuildConfig
import org.json.JSONArray

sealed class CouponFetchResult {
    data class Success(val groups: List<CouponGroup>) : CouponFetchResult()
    data class Failure(val message: String, val code: Int? = null) : CouponFetchResult()
    object NotLoggedIn : CouponFetchResult()
    data class MissingIdentity(val missing: List<String>) : CouponFetchResult()
}

/** 旧设备缺 orgId 时按需解析优惠券身份的结果（只读 details 查询，不涉及券数据与写接口）。 */
sealed class CouponIdentityResult {
    data class Resolved(val orgId: String, val categoryCode: String, val goodsId: String) : CouponIdentityResult()
    data class MissingIdentity(val missing: List<String>) : CouponIdentityResult()
    data class Failure(val message: String, val code: Int? = null) : CouponIdentityResult()
}

interface CouponDataSource {
    suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult

    companion object {
        @Volatile
        private var debugOverride: CouponDataSource? = null

        fun debugOverride(): CouponDataSource? = if (BuildConfig.DEBUG) debugOverride else null

        fun setDebugOverrideForTest(source: CouponDataSource?) {
            if (BuildConfig.DEBUG) debugOverride = source
        }
    }
}

class QiekjCouponDataSource(
    private val tokenProvider: () -> String
) : CouponDataSource {
    private val client: QiekjClient get() = sharedClient

    private companion object {
        val sharedClient = QiekjClient()
    }

    internal fun sharedClientForTest(): QiekjClient = sharedClient

    override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
        val token = tokenProvider().trim()
        if (token.isEmpty()) return CouponFetchResult.NotLoggedIn

        val org = normalizeIdentity(orgId)
        val category = normalizeIdentity(categoryCode)
        val goods = normalizeIdentity(goodsId)
        val missing = mutableListOf<String>()
        if (org.isEmpty()) missing.add("orgId")
        if (category.isEmpty()) missing.add("categoryCode")
        if (goods.isEmpty()) missing.add("goodsId")
        if (missing.isNotEmpty()) return CouponFetchResult.MissingIdentity(missing)

        val result = client.userVoucherCoupon(org, category, goods, tokenOverride = token)
        if (!result.isCodeOk) {
            val message = result.msg.ifBlank {
                result.transportError.orEmpty().ifBlank { "请求失败，请稍后重试" }
            }
            return CouponFetchResult.Failure(message = message, code = result.code)
        }
        val arr = result.data as? JSONArray
            ?: return CouponFetchResult.Failure("优惠券数据格式异常", result.code)
        return CouponFetchResult.Success(CouponPolicy.parseGroups(arr))
    }

    private fun normalizeIdentity(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed == "null") "" else trimmed
    }
}
