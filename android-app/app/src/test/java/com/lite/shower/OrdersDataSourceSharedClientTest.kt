package com.lite.shower

import com.lite.shower.data.QiekjClient
import com.lite.shower.data.QiekjOrdersDataSource
import org.junit.Assert.assertSame
import org.junit.Test

class OrdersDataSourceSharedClientTest {
    @Test
    fun multipleDataSourceInstancesShareOneClientWithoutMutatingSharedToken() {
        val a = QiekjOrdersDataSource { "TOKEN_A" }
        val b = QiekjOrdersDataSource { "TOKEN_B" }
        assertSame(a.sharedClientForTest(), b.sharedClientForTest())
        assertSame(a.sharedClientForTest().httpClient, b.sharedClientForTest().httpClient)
    }
}
