package com.lite.shower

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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field
import java.util.concurrent.CopyOnWriteArrayList

class CouponPrecheckTest {
    private fun installPathStub(
        client: QiekjClient,
        responder: (String) -> String,
        captured: MutableList<Pair<String, String>>
    ): Pair<Field, Any?> {
        val field: Field = client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }
        val original = field.get(client.httpClient)
        val stub = Interceptor { chain ->
            val req = chain.request()
            val buf = Buffer()
            req.body?.writeTo(buf)
            val path = req.url.encodedPath
            captured.add(path to buf.readUtf8())
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(responder(path).toResponseBody("application/json".toMediaType()))
                .build()
        }
        field.set(client.httpClient, listOf(stub))
        return Pair(field, original)
    }

    @Test
    fun precheckCapturesOrgIdAndShopIdWithoutChangingExistingRiskRequestRules() = runTest {
        val client = QiekjClient()
        val captured = CopyOnWriteArrayList<Pair<String, String>>()
        val (field, original) = installPathStub(client, { path ->
            when (path) {
                "/goods/scan/v2" -> """{"code":0,"msg":"ok","data":{"goodsId":"1100790958"}}"""
                "/goods/normal/details" -> """{"code":0,"msg":"ok","data":{
                    "orgId":"200062473",
                    "shopId":"202207151337080000021414087189",
                    "categoryCode":"08",
                    "name":"宿舍淋浴 1316",
                    "isNeedRealName":false,
                    "isCheckLocation":false,
                    "skus":[{"skuId":"SKU_1","name":"1号淋浴口","feature":"1号淋浴","price":"1.50","stockState":1,"scanAvailable":true}]
                }}"""
                "/goods/normal/skus" -> """{"code":0,"msg":"ok","data":[{"skuId":"SKU_1","name":"1号淋浴口","feature":"1号淋浴","price":"1.50","stockState":1,"scanAvailable":true}]}"""
                "/orderRisk/isNeedRealName" -> """{"code":0,"msg":"ok","data":false}"""
                "/orderRisk/isCheckLocation" -> """{"code":0,"msg":"ok","data":false}"""
                else -> """{"code":0,"msg":"ok","data":null}"""
            }
        }, captured)
        try {
            val pre = client.precheck("SN1234567890123") { }
            assertEquals("200062473", pre.orgId)
            assertEquals("202207151337080000021414087189", pre.shopId)
            assertEquals("宿舍淋浴 1316", pre.deviceName)
            assertEquals("1100790958", pre.goodsId)
            assertEquals("SKU_1", pre.skuId)
            assertTrue(pre.blockers.isEmpty())

            val forms = captured.toMap()
            val realNameForm = captured.first { it.first == "/orderRisk/isNeedRealName" }.second
            assertEquals("shopId=202207151337080000021414087189", realNameForm)
            val locForm = captured.first { it.first == "/orderRisk/isCheckLocation" }.second
            assertEquals(
                "categoryCode=08&imei=SN1234567890123&orgId=202207151337080000021414087189",
                locForm
            )
            assertTrue(forms.containsKey("/goods/normal/details"))
        } finally {
            field.set(client.httpClient, original)
        }
    }

    @Test
    fun precheckEarlyReturnWithoutGoodsIdLeavesOrgIdAndShopIdEmpty() = runTest {
        val client = QiekjClient()
        val captured = CopyOnWriteArrayList<Pair<String, String>>()
        val (field, original) = installPathStub(client, { path ->
            when (path) {
                "/goods/scan/v2" -> """{"code":0,"msg":"ok","data":{}}"""
                else -> """{"code":0,"msg":"ok","data":null}"""
            }
        }, captured)
        try {
            val pre = client.precheck("SN1234567890123") { }
            assertEquals("", pre.orgId)
            assertEquals("", pre.shopId)
            assertEquals("", pre.deviceName)
            assertTrue(pre.blockers.any { it.contains("未解析出 goodsId") })
            assertFalse(pre.canAttemptUnlock)
            assertEquals(listOf("/goods/scan/v2"), captured.map { it.first })
        } finally {
            field.set(client.httpClient, original)
        }
    }
}
