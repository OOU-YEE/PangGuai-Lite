package com.lite.shower

import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.QiekjCouponDataSource
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicInteger

class CouponDataSourceTest {
    private class CapturedRequest(val method: String, val url: String, val authorization: String, val body: String)

    private fun interceptorField(client: com.lite.shower.data.QiekjClient): Field =
        client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }

    private fun installStub(
        client: com.lite.shower.data.QiekjClient,
        responseBody: () -> String,
        captured: MutableList<CapturedRequest>,
        counter: AtomicInteger
    ): Pair<Field, Any?> {
        val field = interceptorField(client)
        val original = field.get(client.httpClient)
        val stub = Interceptor { chain ->
            counter.incrementAndGet()
            val req = chain.request()
            val buf = Buffer()
            req.body?.writeTo(buf)
            captured.add(
                CapturedRequest(
                    method = req.method,
                    url = req.url.toString(),
                    authorization = req.header("Authorization").orEmpty(),
                    body = buf.readUtf8()
                )
            )
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(responseBody().toResponseBody("application/json".toMediaType()))
                .build()
        }
        field.set(client.httpClient, listOf(stub))
        return Pair(field, original)
    }

    private fun restore(client: com.lite.shower.data.QiekjClient, field: Field, original: Any?) {
        field.set(client.httpClient, original)
    }

    @Test
    fun missingIdentityReturnsMissingInFixedOrderWithoutDispatch() = runTest {
        val source = QiekjCouponDataSource { "TOKEN_1" }
        val client = source.sharedClientForTest()
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val (field, original) = installStub(client, { "{\"code\":0,\"msg\":\"ok\",\"data\":[]}" }, captured, calls)
        try {
            val r = source.fetchCoupons("", "  ", "null")
            assertTrue(r is CouponFetchResult.MissingIdentity)
            assertEquals(listOf("orgId", "categoryCode", "goodsId"), (r as CouponFetchResult.MissingIdentity).missing)

            val r2 = source.fetchCoupons("200062473", "", "1100790958")
            assertEquals(listOf("categoryCode"), (r2 as CouponFetchResult.MissingIdentity).missing)

            val r3 = source.fetchCoupons("null", "08", "1100790958")
            assertEquals(listOf("orgId"), (r3 as CouponFetchResult.MissingIdentity).missing)

            assertEquals(0, calls.get())
            assertTrue(captured.isEmpty())
        } finally {
            restore(client, field, original)
        }
    }

    @Test
    fun notLoggedInIsCheckedBeforeMissingIdentityWithoutDispatch() = runTest {
        val source = QiekjCouponDataSource { "   " }
        val client = source.sharedClientForTest()
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val (field, original) = installStub(client, { "{\"code\":0,\"msg\":\"ok\",\"data\":[]}" }, captured, calls)
        try {
            assertEquals(CouponFetchResult.NotLoggedIn, source.fetchCoupons("200062473", "08", "1100790958"))
            assertEquals(CouponFetchResult.NotLoggedIn, source.fetchCoupons("", "", ""))
            assertEquals(0, calls.get())
            assertTrue(captured.isEmpty())
        } finally {
            restore(client, field, original)
        }
    }

    @Test
    fun emptyArrayIsSuccessAndRequestShapeMatchesProtocol() = runTest {
        val source = QiekjCouponDataSource { "TOK_OVR" }
        val client = source.sharedClientForTest()
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val (field, original) = installStub(client, { "{\"code\":0,\"msg\":\"成功\",\"data\":[]}" }, captured, calls)
        try {
            val r = source.fetchCoupons("200062473", "08", "1100790958")
            assertEquals(CouponFetchResult.Success(emptyList()), r)
            assertEquals(1, calls.get())
            val req = captured.single()
            assertEquals("POST", req.method)
            assertEquals("https://userapi.qiekj.com/activation/userVoucherCoupon", req.url)
            assertEquals("TOK_OVR", req.authorization)
            assertEquals("shopId=200062473&categoryCode=08&goodsId=1100790958&token=TOK_OVR", req.body)
        } finally {
            restore(client, field, original)
        }
    }

    @Test
    fun nonEmptySampleIsParsedIntoGroupsInServerOrder() = runTest {
        val source = QiekjCouponDataSource { "TOK_SAMPLE" }
        val client = source.sharedClientForTest()
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val sample = """
            {"code":0,"msg":"成功","data":[
              {"promotionType":6,"isAvailable":true,"isUsed":false,"remark":"商家券备注","options":[
                {"promotionId":"P1","oldPromotionId":"OLD1","orgId":"ORG1","assetId":"A1","promotionType":6,"isAvailable":true,"isUsed":false,
                 "promotionDetail":{"couponType":1,"shopName":"示例门店","orderReachPrice":"20.00","reduce":"3","startDate":"2026-12-01","endDate":"2026-12-31"}}
              ]},
              {"promotionType":8,"isAvailable":true,"options":[{"promotionId":"P_INT","promotionType":8,"isAvailable":true}]},
              {"promotionType":7,"isAvailable":true,"options":[
                {"promotionId":"P2","oldPromotionId":"","orgId":"ORG2","assetId":"A2","promotionType":7,"isAvailable":true,"isUsed":true,
                 "promotionDetail":{"couponType":4,"isFree":true,"needPay":"0","orderItemBenefit":{"isFree":true,"needPay":"0","reduce":""}}}
              ]}
            ]}
        """.trimIndent()
        val (field, original) = installStub(client, { sample }, captured, calls)
        try {
            val r = source.fetchCoupons("200062473", "08", "1100790958")
            assertTrue(r is CouponFetchResult.Success)
            val groups = (r as CouponFetchResult.Success).groups
            assertEquals(listOf(6, 7), groups.map { it.promotionType })
            assertEquals("商家券备注", groups[0].remark)
            val p1 = groups[0].items.single()
            assertEquals("P1", p1.promotionId)
            assertEquals("OLD1", p1.oldPromotionId)
            assertEquals("ORG1", p1.orgId)
            assertEquals("A1", p1.assetId)
            assertEquals(6, p1.promotionType)
            assertTrue(p1.isAvailable)
            assertEquals("示例门店", p1.detail!!.shopName)
            assertEquals("20.00", p1.detail!!.orderReachPrice)
            val p2 = groups[1].items.single()
            assertEquals("P2", p2.promotionId)
            assertEquals(7, p2.promotionType)
            assertTrue(p2.isAvailable)
            assertTrue(p2.isUsed)
        } finally {
            restore(client, field, original)
        }
    }

    @Test
    fun failuresPassThroughServerMessageAndRejectNonArrayData() = runTest {
        val source = QiekjCouponDataSource { "TOK_FAIL" }
        val client = source.sharedClientForTest()
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val response = arrayOf("{\"code\":500,\"msg\":\"服务异常，请稍后重试\",\"data\":null}")
        val (field, original) = installStub(client, { response[0] }, captured, calls)
        try {
            val r = source.fetchCoupons("200062473", "08", "1100790958")
            assertEquals(CouponFetchResult.Failure("服务异常，请稍后重试", 500), r)

            response[0] = "{\"code\":0,\"msg\":\"成功\",\"data\":null}"
            assertEquals(CouponFetchResult.Failure("优惠券数据格式异常", 0), source.fetchCoupons("200062473", "08", "1100790958"))

            response[0] = "{\"code\":0,\"msg\":\"成功\",\"data\":{}}"
            assertEquals(CouponFetchResult.Failure("优惠券数据格式异常", 0), source.fetchCoupons("200062473", "08", "1100790958"))
        } finally {
            restore(client, field, original)
        }
    }

    @Test
    fun sharedClientTokenIsNotOverwrittenByCouponReads() = runTest {
        val sourceA = QiekjCouponDataSource { "TOKEN_READ_A" }
        val sourceB = QiekjCouponDataSource { "TOKEN_READ_B" }
        val client = sourceA.sharedClientForTest()
        assertSame(client, sourceB.sharedClientForTest())
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val originalToken = client.token
        val (field, original) = installStub(client, { "{\"code\":0,\"msg\":\"ok\",\"data\":[]}" }, captured, calls)
        try {
            client.setToken("SHARED_PRESET_TOKEN")
            sourceA.fetchCoupons("200062473", "08", "1100790958")
            sourceB.fetchCoupons("200062474", "08", "1100790959")
            assertEquals("SHARED_PRESET_TOKEN", client.token)
            assertEquals(listOf("TOKEN_READ_A", "TOKEN_READ_B"), captured.map { it.authorization })
        } finally {
            restore(client, field, original)
            client.setToken(originalToken)
        }
    }

    @Test
    fun couponWhitelistIsExactAndRejectsOtherActivationPaths() = runTest {
        val source = QiekjCouponDataSource { "TOK_WL" }
        val client = source.sharedClientForTest()
        val captured = mutableListOf<CapturedRequest>()
        val calls = AtomicInteger(0)
        val (field, original) = installStub(client, { "{\"code\":0,\"msg\":\"ok\",\"data\":[]}" }, captured, calls)
        try {
            val badPaths = listOf("/activation/userVoucherCoupon/extra", "/activation/issue", "/coupon/issue")
            for (path in badPaths) {
                var threw = false
                try {
                    client.callApi(path, mapOf("a" to "b"), tokenOverride = "TOK_WL")
                } catch (_: IllegalStateException) {
                    threw = true
                }
                assertTrue("应拦截未在白名单的路径：$path", threw)
            }
            assertEquals(0, calls.get())
            assertTrue(captured.isEmpty())

            // 精确路径本身可用
            val ok = client.callApi("/activation/userVoucherCoupon", mapOf("shopId" to "200062473"), tokenOverride = "TOK_WL")
            assertTrue(ok.isCodeOk)
            assertEquals(1, calls.get())
        } finally {
            restore(client, field, original)
        }
    }
}
