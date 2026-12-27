package com.lite.shower

import com.lite.shower.data.OrdersDataSource
import com.lite.shower.data.OrdersFetchResult
import com.lite.shower.ui.screens.HomeOrdersFetchController
import com.lite.shower.ui.screens.OrderDetailSummary
import com.lite.shower.ui.screens.OrderItemSummary
import com.lite.shower.ui.screens.OrderPageResult
import com.lite.shower.ui.screens.OrdersLogic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrdersR3LogicTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun realHomeRefreshOrdersLogoutBranchInvalidatesInflightOldAccountResult() = runTest {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val source = object : OrdersDataSource {
            override suspend fun orderList(
                page: Int,
                pageSize: Int,
                orderStatus: String,
                displayTag: String
            ): OrdersFetchResult<OrderPageResult> {
                started.complete(Unit)
                gate.await()
                val item = OrderItemSummary(id = "old_acct_order", orderNo = "NO_OLD", createTime = "2026-12-26 10:00:00")
                return OrdersFetchResult(true, OrderPageResult(listOf(item), 1, rawCount = 1))
            }

            override suspend fun orderDetail(orderId: String, orderNo: String): OrdersFetchResult<OrderDetailSummary> =
                OrdersFetchResult(false)
        }
        var currentToken = "TOK_OLD"
        val snapshots = mutableListOf<Boolean>()
        lateinit var controller: HomeOrdersFetchController
        controller = HomeOrdersFetchController(
            scopeProvider = { backgroundScope },
            hasDefaultDevice = { true },
            tokenProvider = { currentToken },
            nowMsProvider = { 10_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            initialLoggedIn = true,
            onChanged = { snapshots.add(controller.homeOrders.loggedIn) }
        )
        controller.refreshOrders(force = true)
        started.await()
        assertEquals(1, controller.fetchGeneration)

        currentToken = ""
        controller.refreshOrders(force = true)
        assertEquals(2, controller.fetchGeneration)
        assertFalse(controller.homeOrders.loggedIn)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(controller.homeOrders.loggedIn)
        assertNull(controller.homeOrders.latest)
        assertEquals(listOf(true, false), snapshots)
    }

    @Test
    fun dedupeKeepsAllBlankKeyItemsAndStillDedupesRealIds() {
        val a = OrderItemSummary(id = "", orderNo = "", createTime = "2026-12-26 10:00:00")
        val b = OrderItemSummary(id = "  ", orderNo = " ", createTime = "2026-12-26 10:01:00")
        val c = OrderItemSummary(id = "same", orderNo = "N1")
        val cDup = OrderItemSummary(id = "same", orderNo = "N2")
        val d = OrderItemSummary(id = "", orderNo = "N3")
        val out = OrdersLogic.dedupeOrdersById(listOf(a, b, c, cDup, d))
        assertEquals(4, out.size)
        assertTrue(out[0] === a)
        assertTrue(out[1] === b)
        assertTrue(out[2] === c)
        assertTrue(out[3] === d)
    }
}
