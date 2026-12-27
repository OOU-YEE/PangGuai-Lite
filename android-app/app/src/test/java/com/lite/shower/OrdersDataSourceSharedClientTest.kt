package com.lite.shower

import com.lite.shower.data.QiekjClient
import com.lite.shower.data.QiekjOrdersDataSource
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Field

class OrdersDataSourceSharedClientTest {
    @Test
    fun multipleDataSourceInstancesShareOneClientWithoutMutatingSharedToken() {
        val a = QiekjOrdersDataSource { "TOKEN_A" }
        val b = QiekjOrdersDataSource { "TOKEN_B" }
        assertSame(a.sharedClientForTest(), b.sharedClientForTest())
        assertSame(a.sharedClientForTest().httpClient, b.sharedClientForTest().httpClient)
    }

    @Test
    fun orderReadOperationsDoNotRewriteSharedClientToken() = runTest {
        val sourceA = QiekjOrdersDataSource { "TOKEN_READ_A" }
        val sourceB = QiekjOrdersDataSource { "TOKEN_READ_B" }
        val client = sourceA.sharedClientForTest()
        assertSame(client, sourceB.sharedClientForTest())
        val originalToken = client.token
        val interceptorField: Field = client.httpClient.javaClass.getDeclaredField("interceptors").apply { isAccessible = true }
        val originalInterceptors = interceptorField.get(client.httpClient)
        val seenHeaders = mutableListOf<String>()
        val stubInterceptor = Interceptor { chain ->
            val req = chain.request()
            seenHeaders.add(req.header("Authorization").orEmpty())
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("{\"code\":0,\"msg\":\"ok\",\"data\":{\"items\":[],\"total\":0}}".toResponseBody("application/json".toMediaType()))
                .build()
        }
        try {
            interceptorField.set(client.httpClient, listOf(stubInterceptor))
            client.setToken("SHARED_PRESET_TOKEN")
            sourceA.orderList(page = 1)
            sourceB.orderDetail(orderId = "ord_1")
            assertEquals("shared client token must not be overwritten by order reads", "SHARED_PRESET_TOKEN", client.token)
            assertEquals("order reads should pass per-call tokenOverride", listOf("TOKEN_READ_A", "TOKEN_READ_B"), seenHeaders)
        } finally {
            interceptorField.set(client.httpClient, originalInterceptors)
            client.setToken(originalToken)
        }
    }
}
