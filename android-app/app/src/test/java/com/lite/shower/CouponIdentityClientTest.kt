package com.lite.shower

import com.lite.shower.data.CouponIdentityResult
import com.lite.shower.data.QiekjClient
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.lang.reflect.Field
import java.util.concurrent.CopyOnWriteArrayList

class CouponIdentityClientTest {
    private data class Captured(
        val method: String,
        val path: String,
        val url: String,
        val authorization: String,
        val body: String
    )

    private fun installStub(
        client: QiekjClient,
        responder: (Captured) -> String?,
        captured: MutableList<Captured>
    ): Pair<Field, Any?> {
        val field: Field = client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }
        val original = field.get(client.httpClient)
        val stub = Interceptor { chain ->
            val req = chain.request()
            val buf = Buffer()
            req.body?.writeTo(buf)
            val c = Captured(
                method = req.method,
                path = req.url.encodedPath,
                url = req.url.toString(),
                authorization = req.header("Authorization").orEmpty(),
                body = buf.readUtf8()
            )
            captured.add(c)
            val bodyText = responder(c) ?: throw IOException("simulated timeout")
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(if (bodyText.startsWith("HTTP500:")) 500 else 200)
                .message("OK")
                .body(bodyText.removePrefix("HTTP500:").toResponseBody("application/json".toMediaType()))
                .build()
        }
        field.set(client.httpClient, listOf(stub))
        return Pair(field, original)
    }

    @Test
    fun couponIdentityStringOrgIdUsesInputGoodsAndSendsDetailsRequestWithTokenOverride() = runTest {
        val client = QiekjClient()
        val captured = CopyOnWriteArrayList<Captured>()
        val (field, original) = installStub(client, {
            """{"code":0,"msg":"ok","data":{"orgId":"200062473","categoryCode":"08","goodsId":"1100790958"}}"""
        }, captured)
        try {
            val result = client.couponIdentity("1100790958", tokenOverride = "TOK_OVR")
            assertEquals(CouponIdentityResult.Resolved("200062473", "08", "1100790958"), result)
            val req = captured.single()
            assertEquals("POST", req.method)
            assertEquals("/goods/normal/details", req.path)
            assertEquals("https://userapi.qiekj.com/goods/normal/details", req.url)
            assertEquals("TOK_OVR", req.authorization)
            assertEquals("goodsId=1100790958&token=TOK_OVR", req.body)
            assertEquals("", client.token)
        } finally {
            field.set(client.httpClient, original)
        }
    }

    @Test
    fun couponIdentityNumericOrgIdAndGoodsFallbackToResponseWhenInputBlank() = runTest {
        val client = QiekjClient()
        val captured = CopyOnWriteArrayList<Captured>()
        val (field, original) = installStub(client, {
            """{"code":0,"msg":"ok","data":{"orgId":200062473,"categoryCode":"08","goodsId":"1100790958"}}"""
        }, captured)
        try {
            val fallback = client.couponIdentity("", tokenOverride = "TOK_NUM")
            assertEquals(CouponIdentityResult.Resolved("200062473", "08", "1100790958"), fallback)
            assertEquals("goodsId=&token=TOK_NUM", captured.last().body)

            val inputWins = client.couponIdentity("INPUT_G", tokenOverride = "TOK_NUM")
            assertEquals(CouponIdentityResult.Resolved("200062473", "08", "INPUT_G"), inputWins)
            assertEquals(2, captured.size)
            assertTrue(captured.all { it.path == "/goods/normal/details" })
        } finally {
            field.set(client.httpClient, original)
        }
    }

    @Test
    fun couponIdentityNullOrgAndNullStringsNormalizeToEmpty() = runTest {
        val captured = CopyOnWriteArrayList<Captured>()
        val cases = listOf(
            Triple("""{"code":0,"msg":"ok","data":{"orgId":null,"categoryCode":"08","goodsId":"1100790958"}}""", "1100790958", listOf("orgId")),
            Triple("""{"code":0,"msg":"ok","data":{"orgId":"null","categoryCode":"08","goodsId":"1100790958"}}""", "1100790958", listOf("orgId")),
            Triple("""{"code":0,"msg":"ok","data":{"orgId":"null","categoryCode":null,"goodsId":null}}""", "", listOf("orgId", "categoryCode", "goodsId"))
        )
        for ((body, inputGoods, expectedMissing) in cases) {
            val client = QiekjClient()
            val (field, original) = installStub(client, { body }, captured)
            try {
                val result = client.couponIdentity(inputGoods, tokenOverride = "TOK_N")
                assertTrue(result is CouponIdentityResult.MissingIdentity)
                assertEquals(expectedMissing, (result as CouponIdentityResult.MissingIdentity).missing)
            } finally {
                field.set(client.httpClient, original)
            }
        }
        // orgId 有效但 categoryCode 为 "null" → Resolved 中为空串，由取券数据源按缺 categoryCode 处理
        val client = QiekjClient()
        val (field, original) = installStub(client, {
            """{"code":0,"msg":"ok","data":{"orgId":"200062473","categoryCode":null}}"""
        }, captured)
        try {
            val result = client.couponIdentity("1100790958", tokenOverride = "TOK_N")
            assertEquals(CouponIdentityResult.Resolved("200062473", "", "1100790958"), result)
        } finally {
            field.set(client.httpClient, original)
        }
    }

    @Test
    fun couponIdentityCodeErrorKeepsServerMessageAndTransportOrFormatFailureIsRetryable() = runTest {
        val captured = CopyOnWriteArrayList<Captured>()
        val errClient = QiekjClient()
        val (errField, errOriginal) = installStub(errClient, {
            """{"code":500,"msg":"服务端繁忙，请稍后重试"}"""
        }, captured)
        try {
            val r = errClient.couponIdentity("1100790958", tokenOverride = "TOK_E")
            assertTrue(r is CouponIdentityResult.Failure)
            r as CouponIdentityResult.Failure
            assertEquals("服务端繁忙，请稍后重试", r.message)
            assertEquals(500, r.code)
        } finally {
            errField.set(errClient.httpClient, errOriginal)
        }

        val ioClient = QiekjClient()
        val (ioField, ioOriginal) = installStub(ioClient, { null }, captured)
        try {
            val r = ioClient.couponIdentity("1100790958", tokenOverride = "TOK_E")
            assertTrue(r is CouponIdentityResult.Failure)
            r as CouponIdentityResult.Failure
            assertEquals(QiekjClient.COUPON_IDENTITY_NETWORK_ERROR, r.message)
            assertNull(r.code)
        } finally {
            ioField.set(ioClient.httpClient, ioOriginal)
        }

        val fmtClient = QiekjClient()
        val (fmtField, fmtOriginal) = installStub(fmtClient, { """{"code":0,"msg":"ok","data":null}""" }, captured)
        try {
            val r = fmtClient.couponIdentity("1100790958", tokenOverride = "TOK_E")
            assertTrue(r is CouponIdentityResult.Failure)
            r as CouponIdentityResult.Failure
            assertEquals(QiekjClient.COUPON_IDENTITY_FORMAT_ERROR, r.message)
            assertEquals(0, r.code)
        } finally {
            fmtField.set(fmtClient.httpClient, fmtOriginal)
        }
    }

    @Test
    fun precheckNormalizesJsonNullOrgIdShopIdAndCategoryCode() = runTest {
        val captured = CopyOnWriteArrayList<Captured>()
        val details = """{"code":0,"msg":"ok","data":{
            "orgId":null,
            "shopId":null,
            "categoryCode":null,
            "name":"宿舍淋浴 1316",
            "isNeedRealName":false,
            "isCheckLocation":false,
            "skus":[{"skuId":"SKU_1","name":"1号淋浴口","feature":"1号淋浴","price":"1.50","stockState":1,"scanAvailable":true}]
        }}"""
        val client = QiekjClient()
        val (field, original) = installStub(client, { c ->
            when (c.path) {
                "/goods/scan/v2" -> """{"code":0,"msg":"ok","data":{"goodsId":"1100790958","categoryCode":"08"}}"""
                "/goods/normal/details" -> details
                "/goods/normal/skus" -> """{"code":0,"msg":"ok","data":[{"skuId":"SKU_1","name":"1号淋浴口","feature":"1号淋浴","price":"1.50","stockState":1,"scanAvailable":true}]}"""
                "/orderRisk/isCheckLocation" -> """{"code":0,"msg":"ok","data":false}"""
                else -> """{"code":0,"msg":"ok","data":false}"""
            }
        }, captured)
        try {
            val pre = client.precheck("SN1234567890123") { }
            assertEquals("", pre.orgId)
            assertEquals("", pre.shopId)
            assertEquals("08", pre.categoryCode)
            assertEquals("1100790958", pre.goodsId)
            assertTrue(pre.blockers.isEmpty())
            val paths = captured.map { it.path }
            assertFalse(paths.contains("/orderRisk/isNeedRealName"))
            assertTrue(paths.contains("/orderRisk/isCheckLocation"))
            assertFalse(captured.any { it.body.contains("null") && it.path.contains("orderRisk") })
        } finally {
            field.set(client.httpClient, original)
        }
    }

    @Test
    fun precheckExplicitEmptyOrNullStringCategoryCodeBlocksInsteadOfFallingBackToScan() = runTest {
        val captured = CopyOnWriteArrayList<Captured>()
        val cases = listOf(
            """{"code":0,"msg":"ok","data":{"orgId":"200062473","categoryCode":"","name":"宿舍淋浴 1316"}}""",
            """{"code":0,"msg":"ok","data":{"orgId":"200062473","categoryCode":"null","name":"宿舍淋浴 1316"}}"""
        )
        for (details in cases) {
            val client = QiekjClient()
            val (field, original) = installStub(client, { c ->
                when (c.path) {
                    "/goods/scan/v2" -> """{"code":0,"msg":"ok","data":{"goodsId":"1100790958","categoryCode":"08"}}"""
                    "/goods/normal/details" -> details
                    "/goods/normal/skus" -> """{"code":0,"msg":"ok","data":[{"skuId":"SKU_1","name":"1号淋浴口","feature":"1号淋浴","price":"1.50","stockState":1,"scanAvailable":true}]}"""
                    else -> """{"code":0,"msg":"ok","data":false}"""
                }
            }, captured)
            try {
                val pre = client.precheck("SN1234567890123") { }
                assertEquals("", pre.categoryCode)
                assertTrue(pre.blockers.any { it.contains("非淋浴") })
            } finally {
                field.set(client.httpClient, original)
            }
        }
    }

    @Test
    fun precheckMissingCategoryCodeKeyFallsBackToScanCategory() = runTest {
        val captured = CopyOnWriteArrayList<Captured>()
        val client = QiekjClient()
        val (field, original) = installStub(client, { c ->
            when (c.path) {
                "/goods/scan/v2" -> """{"code":0,"msg":"ok","data":{"goodsId":"1100790958","categoryCode":"08"}}"""
                "/goods/normal/details" -> """{"code":0,"msg":"ok","data":{"orgId":"200062473","name":"宿舍淋浴 1316"}}"""
                "/goods/normal/skus" -> """{"code":0,"msg":"ok","data":[{"skuId":"SKU_1","name":"1号淋浴口","feature":"1号淋浴","price":"1.50","stockState":1,"scanAvailable":true}]}"""
                else -> """{"code":0,"msg":"ok","data":false}"""
            }
        }, captured)
        try {
            val pre = client.precheck("SN1234567890123") { }
            assertEquals("08", pre.categoryCode)
            assertTrue(pre.blockers.isEmpty())
        } finally {
            field.set(client.httpClient, original)
        }
    }
}
