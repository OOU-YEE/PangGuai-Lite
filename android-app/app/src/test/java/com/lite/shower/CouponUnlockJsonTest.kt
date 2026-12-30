package com.lite.shower

import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.CouponSelection
import com.lite.shower.data.QiekjClient
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList

class CouponUnlockJsonTest {
    private class StubCapture {
        val paths = CopyOnWriteArrayList<String>()
        val unlockBodies = CopyOnWriteArrayList<String>()
    }

    private fun installStub(client: QiekjClient, capture: StubCapture): Pair<Field, Any?> {
        val field: Field = client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }
        val original = field.get(client.httpClient)
        val stub = Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            capture.paths.add(path)
            val buf = Buffer()
            req.body?.writeTo(buf)
            if (path == QiekjClient.UNLOCK_PATH) capture.unlockBodies.add(buf.readUtf8())
            val body = when (path) {
                QiekjClient.UNLOCK_PATH -> """{"code":0,"msg":"ok","data":{"msgId":"M1","orderNo":"O1"}}"""
                "/payChannelRoute/addUserAfterPayChannel" -> """{"code":0,"msg":"ok","data":{}}"""
                else -> """{"code":0,"msg":"ok","data":null}"""
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        field.set(client.httpClient, listOf(stub))
        return Pair(field, original)
    }

    private fun parseForm(body: String): Map<String, String> {
        if (body.isEmpty()) return emptyMap()
        return body.split("&").associate { pair ->
            val idx = pair.indexOf('=')
            val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            k to v
        }
    }

    @Test
    fun unlockWithoutCouponSendsDefaultPromotionsByteForByte() = runTest {
        val client = QiekjClient()
        val capture = StubCapture()
        val (field, original) = installStub(client, capture)
        try {
            client.setToken("T")
            val pre = makePrecheck()

            for (useIntegral in listOf(false, true)) {
                capture.paths.clear()
                capture.unlockBodies.clear()
                val result = client.unlockOnce(
                    pre = pre,
                    skuId = "SKU_10023",
                    lat = 31.23042,
                    lng = 121.47370,
                    onLog = { },
                    useIntegral = useIntegral,
                    selectedCoupon = null
                )
                assertEquals(Pair(true, "M1|O1"), result)
                assertEquals(
                    listOf("/payChannelRoute/addUserAfterPayChannel", QiekjClient.UNLOCK_PATH),
                    capture.paths.toList()
                )
                val form = parseForm(capture.unlockBodies.single())
                assertEquals("SKU_10023", form["skuId"])
                assertEquals(QiekjClient.defaultPromotionsJson(useIntegral), form["promotions"])
                assertEquals("T", form["token"])
            }
        } finally {
            field.set(client.httpClient, original)
        }
    }

    @Test
    fun unlockWithSelectedMerchantCouponSendsRealCouponAndPlaceholders() = runTest {
        val client = QiekjClient()
        val capture = StubCapture()
        val (field, original) = installStub(client, capture)
        try {
            client.setToken("T")
            val pre = makePrecheck()
            val sel = CouponSelection("P1", 6, "A1", "OLD1", "ORG1")
            val result = client.unlockOnce(
                pre = pre,
                skuId = "SKU_10023",
                lat = 31.23042,
                lng = 121.47370,
                onLog = { },
                useIntegral = false,
                selectedCoupon = sel
            )
            assertEquals(Pair(true, "M1|O1"), result)
            assertEquals(
                listOf("/payChannelRoute/addUserAfterPayChannel", QiekjClient.UNLOCK_PATH),
                capture.paths.toList()
            )
            val form = parseForm(capture.unlockBodies.single())
            assertEquals(CouponPolicy.buildPromotionsJson(false, sel), form["promotions"])
            val arr = JSONArray(form["promotions"]!!)
            assertEquals(3, arr.length())
            assertEquals("P1", arr.getJSONObject(0).getString("promotionId"))
            assertEquals("6", arr.getJSONObject(0).getString("promotionType"))
            assertEquals("-7", arr.getJSONObject(1).getString("promotionType"))
            assertEquals("-8", arr.getJSONObject(2).getString("promotionType"))
            assertTrue(form["promotions"]!!.contains("A1"))
        } finally {
            field.set(client.httpClient, original)
        }
    }
}
