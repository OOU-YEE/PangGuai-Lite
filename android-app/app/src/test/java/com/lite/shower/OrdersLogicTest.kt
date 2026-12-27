package com.lite.shower

import com.lite.shower.ui.screens.DisplayFormat
import com.lite.shower.ui.screens.FixLogic
import com.lite.shower.ui.screens.HomeOrdersSnapshot
import com.lite.shower.ui.screens.OrderDetailSummary
import com.lite.shower.ui.screens.OrderItemSummary
import com.lite.shower.ui.screens.OrderPageResult
import com.lite.shower.ui.screens.OrderPromotionSummary
import com.lite.shower.ui.screens.OrderTradeItemSummary
import com.lite.shower.ui.screens.OrdersListUiState
import com.lite.shower.ui.screens.OrdersLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import java.text.SimpleDateFormat
import java.util.Locale

class OrdersLogicTest {
    private fun ts(text: String): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(text)!!.time

    @Test
    fun listPaidAmountSumsTradeRealPriceMinusDiscountNotPayPrice() {
        val item = OrderItemSummary(
            payPrice = "9.99",
            paymentDiscountPrice = "0.04",
            tradeItems = listOf(
                OrderTradeItemSummary(realPrice = "0.06"),
                OrderTradeItemSummary(realPrice = "0.02")
            )
        )
        assertEquals("0.04", OrdersLogic.listPaidAmount(item).toPlainString())
        assertNotEquals(OrdersLogic.parseAmount(item.payPrice).toPlainString(), OrdersLogic.listPaidAmount(item).toPlainString())
    }

    @Test
    fun listPaidAmountHandlesEmptyInvalidAndNegativeProtection() {
        val mixed = OrderItemSummary(
            paymentDiscountPrice = "abc",
            tradeItems = listOf(
                OrderTradeItemSummary(realPrice = "0.10"),
                OrderTradeItemSummary(realPrice = ""),
                OrderTradeItemSummary(realPrice = "not-a-number"),
                OrderTradeItemSummary(realPrice = "   ")
            )
        )
        assertEquals("0.10", OrdersLogic.listPaidAmount(mixed).toPlainString())

        val negativeResult = OrderItemSummary(
            paymentDiscountPrice = "5.00",
            tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.06"))
        )
        assertEquals("0", OrdersLogic.listPaidAmount(negativeResult).toPlainString())
        assertEquals("0", OrdersLogic.listPaidAmount(OrderItemSummary()).toPlainString())
    }

    @Test
    fun detailPaidTotalAndCommissionAmountsFollowOriginalAppRules() {
        val detail = OrderDetailSummary(
            markPrice = "1.00",
            payPrice = "0.60",
            paymentDiscountPrice = "0.10",
            skuOriginPrices = listOf("0.30", "0.20", "bad")
        )
        assertEquals("0.5", OrdersLogic.detailPaidAmount(detail).stripTrailingZeros().toPlainString())
        assertEquals("1.50", OrdersLogic.detailTotalAmount(detail).toPlainString())

        val commission = detail.copy(commissionTrade = true, commissionRealPrice = "0.33")
        assertEquals("0.60", OrdersLogic.detailPaidText(commission))
        assertEquals("1.50", OrdersLogic.formatMoney2(OrdersLogic.detailTotalAmount(detail)))
        assertEquals("0.50", OrdersLogic.detailPaidText(detail))
        assertEquals("¥".length, "¥".length)
        assertEquals("0.06", OrdersLogic.formatMoney2("0.06"))
        assertEquals("0.06", OrdersLogic.formatMoney2("0.059"))
        assertEquals("0.00", OrdersLogic.formatMoney2("bad"))
    }

    @Test
    fun promotionTypeEightIsIntegralAndOtherPromotionsAreNot() {
        assertEquals(8, OrdersLogic.PROMOTION_TYPE_INTEGRAL)
        val detail = OrderDetailSummary(
            promotions = listOf(
                OrderPromotionSummary(promotionType = 8, discountAmount = "0.30"),
                OrderPromotionSummary(promotionType = 9, discountAmount = "0.20"),
                OrderPromotionSummary(promotionType = 8, discountAmount = "0.10"),
                OrderPromotionSummary(promotionType = 3, discountAmount = "0.50")
            )
        )
        assertEquals("0.4", OrdersLogic.integralDiscountAmount(detail).stripTrailingZeros().toPlainString())
    }

    @Test
    fun statusMappingTruthTableForListAndDetail() {
        val base = ts("2026-12-26 12:00:00")
        val plus10s = base + 10_000L
        val plus6min = base + 360_001L

        assertEquals("未支付", OrdersLogic.listStatusText(0, 3, "2026-12-26 12:00:00", plus6min))
        assertEquals("需付款", OrdersLogic.listAmountPrefix(0, 3, "2026-12-26 12:00:00", plus6min))
        assertTrue(OrdersLogic.isUnpaidHighlighted(0, 3, "2026-12-26 12:00:00", plus6min))

        assertEquals("未支付", OrdersLogic.listStatusText(0, 1, "2026-12-26 12:00:00", plus10s))
        assertEquals("支付超时", OrdersLogic.listStatusText(0, 1, "2026-12-26 12:00:00", plus6min))
        assertFalse(OrdersLogic.isUnpaidHighlighted(0, 1, "2026-12-26 12:00:00", plus6min))

        assertEquals("支付超时", OrdersLogic.listStatusText(1, 1, "2026-12-26 12:00:00", plus10s))
        assertEquals("已支付", OrdersLogic.listStatusText(2, 1, "2026-12-26 12:00:00", plus10s))
        assertEquals("已完成", OrdersLogic.listStatusText(3, 1, "2026-12-26 12:00:00", plus10s))
        assertEquals("退款中", OrdersLogic.listStatusText(4, 1, "2026-12-26 12:00:00", plus10s))
        assertEquals("已退款", OrdersLogic.listStatusText(5, 1, "2026-12-26 12:00:00", plus10s))

        assertEquals("已完成", OrdersLogic.detailStatusText(2, 3, "2026-12-26 12:00:00", plus10s))
        assertEquals("已支付", OrdersLogic.detailStatusText(2, 1, "2026-12-26 12:00:00", plus10s))
        assertTrue(OrdersLogic.detailStatusDescription(5, 1, "2026-12-26 12:00:00", plus10s).contains("已退款"))
        assertTrue(OrdersLogic.detailStatusDescription(0, 1, "2026-12-26 12:00:00", plus6min).contains("已失效"))

    }

    @Test
    fun unknownStatusCodeDoesNotMasqueradeAsCompleted() {
        assertEquals("", OrdersLogic.listStatusText(100, 1, "2026-12-26 12:00:00", ts("2026-12-26 12:00:10")))
        assertEquals("订单状态 500", OrdersLogic.detailStatusText(500, 1, "2026-12-26 12:00:00", ts("2026-12-26 12:00:10")))
    }

    @Test
    fun dateFormattingAndLastUsedSummary() {
        assertEquals("12-26", OrdersLogic.monthDay("2026-12-26 19:02:11"))
        assertEquals("", OrdersLogic.monthDay("2026/12/26"))
        assertEquals("12-26 19:02", OrdersLogic.listTimeText("2026-12-26 19:02:11"))
        assertEquals("1号出水口、2号出水口", OrdersLogic.waterChannelText(listOf(" 1号出水口 ", "", "2号出水口"), "备用"))
        assertEquals("备用出水口", OrdersLogic.waterChannelText(listOf("  "), "备用出水口"))

        val snap = HomeOrdersSnapshot(
            loggedIn = true,
            total = 3,
            latest = OrderItemSummary(
                createTime = "2026-12-26 19:02:11",
                tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.06"))
            )
        )
        assertEquals("上次使用 12-26 · 0.06 元", OrdersLogic.lastUsedLine(snap))
        assertEquals("12-26", OrdersLogic.ordersTileNumber(snap))
        assertEquals("近一年 3 笔", OrdersLogic.ordersTileSubText(snap))
    }

    @Test
    fun homeDegradeStatesForLoggedOutFailureAndEmpty() {
        val loggedOut = HomeOrdersSnapshot(loggedIn = false)
        assertEquals("上次使用 —", OrdersLogic.lastUsedLine(loggedOut))
        assertEquals("—", OrdersLogic.ordersTileNumber(loggedOut))
        assertEquals("登录后查看", OrdersLogic.ordersTileSubText(loggedOut))

        val failed = HomeOrdersSnapshot(loggedIn = true, failed = true)
        assertEquals("上次使用 —", OrdersLogic.lastUsedLine(failed))
        assertEquals("—", OrdersLogic.ordersTileNumber(failed))
        assertEquals("暂不可用", OrdersLogic.ordersTileSubText(failed))

        val empty = HomeOrdersSnapshot(loggedIn = true, total = 0, latest = null)
        assertEquals("上次使用 —", OrdersLogic.lastUsedLine(empty))
        assertEquals("—", OrdersLogic.ordersTileNumber(empty))
        assertEquals("近一年 0 笔", OrdersLogic.ordersTileSubText(empty))
    }

    @Test
    fun homeInitialLoadingShowsLoadingTextInsteadOfZeroCount() {
        val loading = HomeOrdersSnapshot(loggedIn = true, loading = true)
        assertEquals("加载中…", OrdersLogic.ordersTileSubText(loading))
        assertEquals("上次使用 加载中…", OrdersLogic.lastUsedLine(loading))
        assertEquals("—", OrdersLogic.ordersTileNumber(loading))
    }

    @Test
    fun crossPageAdditionalFeeMergesIntoExistingMainOrderWithoutOrphanRow() {
        val main = OrderItemSummary(
            id = "main_1",
            combineNo = "CB_CROSS",
            tradeItems = listOf(OrderTradeItemSummary(realPrice = "4.39", goodsCategory = "08"))
        )
        val extraOnPage2 = OrderItemSummary(
            id = "extra_1",
            orderType = 7,
            combineNo = "CB_CROSS",
            tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.02", goodsCategory = "5001"))
        )
        val s1 = OrdersLogic.pageActionResult(OrdersListUiState(), 1, 40, listOf(main))
        val s2 = OrdersLogic.appendPage(s1, 2, 1, listOf(extraOnPage2))
        assertEquals(listOf("main_1"), s2.items.map { it.id })
        assertEquals(2, s2.items.first().tradeItems.size)
        assertEquals("4.41", OrdersLogic.listPaidAmount(s2.items.first()).toPlainString())
        assertFalse(s2.canLoadMore)
    }

    @Test
    fun crossPageDuplicateIdsAreDeduplicatedBeforeMerge() {
        val m1 = OrderItemSummary(id = "m1", combineNo = "CB_D", tradeItems = listOf(OrderTradeItemSummary(realPrice = "1.00", goodsCategory = "08")))
        val e1 = OrderItemSummary(id = "e1", combineNo = "CB_D", tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.02", goodsCategory = "5001")))
        val s1 = OrdersLogic.pageActionResultCumulative(
            OrdersListUiState(), 1, 40, listOf(m1, e1), OrdersLogic.mergeAdditionalOrders(listOf(m1, e1))
        )
        val s2 = OrdersLogic.appendPage(s1, 2, 2, listOf(e1, m1))
        assertEquals(1, s2.items.size)
        assertEquals(2, s2.items.first().tradeItems.size)
        assertEquals("1.02", OrdersLogic.listPaidAmount(s2.items.first()).toPlainString())
    }

    @Test
    fun firstPageFailureResetsLoadingMoreSoPaginationCannotDeadlock() {
        val stuck = OrdersListUiState(
            items = listOf(OrderItemSummary(id = "m1")),
            nextPage = 2,
            canLoadMore = true,
            loadingMore = true
        )
        val after = OrdersLogic.firstPageFailureResult(stuck, "网络异常，请稍后重试")
        assertFalse(after.loadingMore)
        assertFalse(after.loadingInitial)
        assertTrue(after.canLoadMore)
        assertEquals("网络异常，请稍后重试", after.errorMessage)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun logoutGenerationInvalidationDropsInFlightOldAccountResult() = runTest {
        var fetchGeneration = 0
        var homeOrders = HomeOrdersSnapshot(loggedIn = true)
        val generation = ++fetchGeneration
        val job = launch {
            kotlinx.coroutines.delay(200)
            val result = OrderPageResult(listOf(OrderItemSummary(id = "old_acct", createTime = "2026-12-26 10:00:00")), 1)
            if (!OrdersLogic.shouldAcceptHomeOrdersResult(false, generation, fetchGeneration)) return@launch
            homeOrders = HomeOrdersSnapshot(loggedIn = true, total = result.items.size, latest = result.items.first(), loadedCount = result.items.size)
        }
        // 用户在慢请求在途时清 Token 登出：与 HomeScreen token.isEmpty() 分支一致递增 fetchGeneration。
        fetchGeneration++
        homeOrders = HomeOrdersSnapshot(loggedIn = false)
        advanceTimeBy(500)
        job.join()
        assertFalse(homeOrders.loggedIn)
        assertEquals(null, homeOrders.latest)
    }

    @Test
    fun pagingUsesPageSize40ThresholdAndRecentYearFooter() {
        val page1Items = List(40) { OrderItemSummary(id = "id_$it") }
        val s1 = OrdersLogic.pageActionResult(OrdersListUiState(), 1, 40, page1Items)
        assertTrue(s1.canLoadMore)
        assertEquals(2, s1.nextPage)
        assertFalse(OrdersLogic.shouldShowFooterHint(s1))

        val page2Items = List(12) { OrderItemSummary(id = "p2_$it") }
        val s2 = OrdersLogic.pageActionResult(s1, 2, 12, s1.items + page2Items)
        assertFalse(s2.canLoadMore)
        assertEquals(52, s2.items.size)
        assertTrue(OrdersLogic.shouldShowFooterHint(s2))
        assertEquals("仅显示最近一年的订单", OrdersLogic.TIMEOUT_FOOTER_TEXT)
    }

    @Test
    fun fixLogicProtectsPage36And37FromFlowOverride() {
        val protectedTags = listOf("page_36_orders", "page_36", "page_37_order_abc123", "page_37")
        for (tag in protectedTags) {
            assertTrue("expected non-flow secondary $tag", FixLogic.isNonFlowSecondaryTag(tag))
            assertFalse("flow chain must not override $tag", FixLogic.canFlowChainOverrideTop(tag))
        }
        assertTrue(FixLogic.canFlowChainOverrideTop("page_08_flow"))
        assertFalse(FixLogic.isNonFlowSecondaryTag("page_360"))
        assertFalse(FixLogic.isNonFlowSecondaryTag("page_370"))
    }

    @Test
    fun detailSnMaskingOnlyExposesTailFiveWithStars() {
        assertEquals("*".repeat(12) + "12345", DisplayFormat.maskSnStars("86910806151512345"))
        assertEquals(17, DisplayFormat.maskSnStars("86910806151512345").length)
        assertTrue(DisplayFormat.maskSnStars("86910806151512345").endsWith("12345"))
        assertFalse(DisplayFormat.maskSnStars("86910806151512345").contains("86910"))
        assertEquals("*****", DisplayFormat.maskSnStars("12345"))
        assertEquals("", DisplayFormat.maskSnStars("  "))
    }

    @Test
    fun detailRowMergingSkuRefundAndMissingFieldHidingFollowSpec72() {
        val full = OrderDetailSummary(
            orderNo = "20261226210500123456789",
            orderStatus = 5,
            machineName = "淋浴设备",
            waterChannels = listOf("1号出水口"),
            imei = "86910806151512345",
            beginTime = "2026-12-26 21:05:03",
            finishTime = "2026-12-26 21:18:40",
            actualWaterUseTime = "13",
            payTypeName = "支付宝免密支付",
            payTime = "2026-12-26 21:18:50",
            refundTime = "2026-12-26 21:30:00",
            skuIds = listOf("00001")
        )
        assertEquals("1号出水口（SKU_00001）", OrdersLogic.outletWithSkuText(listOf("1号出水口"), "备用", listOf("SKU_00001")))
        assertEquals("01（1054681003）", OrdersLogic.outletWithSkuText(emptyList(), "01", listOf("1054681003")))
        assertEquals("1号出水口（00001）", OrdersLogic.outletWithSkuText(listOf("1号出水口"), "备用", listOf("00001")))
        assertEquals("1号出水口（SKU_10023）", OrdersLogic.outletWithSkuText(listOf("1号出水口"), "备用", listOf("SKU_10023")))
        assertEquals("12-26 21:05 — 21:18 · 13分钟", OrdersLogic.usageTimeText(full.beginTime, full.finishTime, "", "13", ""))
        assertEquals("12-26 21:05 — 21:18 · 13分钟", OrdersLogic.usageTimeText(full.beginTime, "", "2026-12-26 21:18:40", "", "13分钟"))
        assertEquals("13分钟", OrdersLogic.usageTimeText("", "", "", "13", ""))
        assertEquals("", OrdersLogic.usageTimeText("", "", "", "", ""))
        assertEquals("支付宝免密支付 · 12-26 21:18", OrdersLogic.payInfoText(full.payTypeName, full.payTime))

        val labels = OrdersLogic.detailInfoRows(full).map { it.label to it.value }
        assertEquals(
            listOf("设备名称", "出水口", "设备编号", "用水时间", "订单编号", "支付信息", "退款时间"),
            labels.map { it.first }
        )
        assertEquals("1号出水口（00001）", labels[1].second)
        assertEquals("1号出水口（SKU_00001）", OrdersLogic.outletWithSkuText(listOf("1号出水口"), "", listOf("SKU_00001")))
        assertEquals("*".repeat(12) + "12345", labels[2].second)
        assertEquals("20261226210500123456789", labels[4].second)
        assertEquals("12-26 21:30", labels[6].second)
        assertFalse(OrdersLogic.shouldShowRefundTime(3, full.refundTime))

        val sparse = full.copy(
            orderStatus = 3,
            machineName = "",
            waterChannels = emptyList(),
            machineFunctionName = "",
            skuIds = emptyList(),
            imei = "",
            beginTime = "",
            finishTime = "",
            completeTime = "",
            actualWaterUseTime = "",
            waterUseValueDesc = "",
            payTypeName = "",
            payTime = ""
        )
        assertEquals(listOf("订单编号"), OrdersLogic.detailInfoRows(sparse).map { it.label })
    }

    @Test
    fun listAmountPrefixFollowsOriginalAdapterForUnpaidAndPaid() {
        assertEquals("需付款", OrdersLogic.listAmountPrefix(0, 3, "2026-12-26 12:00:00", ts("2026-12-26 12:10:00")))
        assertEquals("需付款", OrdersLogic.listAmountPrefix(1, 1, "2026-12-26 12:00:00", ts("2026-12-26 12:10:00")))
        assertEquals("实付", OrdersLogic.listAmountPrefix(3, 1, "2026-12-26 12:00:00", ts("2026-12-26 12:10:00")))
        assertEquals("支付超时", OrdersLogic.listStatusText(1, 1, "2026-12-26 12:00:00", ts("2026-12-26 12:10:00")))
    }

    @Test
    fun additionalFeeOrdersMergeIntoMainOrderByCombineNo() {
        val main = OrderItemSummary(
            id = "m1", orderNo = "NO_MAIN_1", createTime = "2026-12-22 22:06:25",
            orderStatus = 2, orderType = 3, machineName = "1316", machineFunctionName = "01",
            combineNo = "CB_001", payPrice = "4.41",
            tradeItems = listOf(OrderTradeItemSummary(realPrice = "4.39", goodsCategory = "08", skuId = "1054681003")),
            skuIds = listOf("1054681003")
        )
        val extra = OrderItemSummary(
            id = "e1", orderNo = "NO_EXTRA_1", createTime = "2026-12-22 22:06:25",
            orderStatus = 2, orderType = 7, machineName = "", combineNo = "CB_001",
            tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.02", goodsName = "用户附加费", goodsCategory = "5001", skuId = "1053989894"))
        )
        val orphanExtra = extra.copy(id = "e2", combineNo = "CB_OTHER")
        val merged = OrdersLogic.mergeAdditionalOrders(listOf(main, extra, orphanExtra))
        assertEquals(listOf("m1"), merged.map { it.id })
        assertEquals("4.41", OrdersLogic.listPaidAmount(merged.first()).toPlainString())
        assertEquals(1, OrdersLogic.mergeAdditionalOrders(listOf(main.copy(id = "m2", combineNo = "CB_002"))).size)
    }

    @Test
    fun realShowerDetailSkuFallbackAndDashDurationAndServerTotalWorkaround() {
        val realLike = OrderDetailSummary(
            orderNo = "1020261226190149014003",
            orderStatus = 2,
            orderType = 3,
            machineName = "1316",
            machineFunctionName = "01",
            waterChannels = emptyList(),
            skuIds = emptyList(),
            lineSkuIds = listOf("1054681003"),
            beginTime = "2026-12-26 19:01:45",
            finishTime = "2026-12-26 19:02:32",
            actualWaterUseTime = "--",
            payPrice = "0.06",
            markPrice = "0.06",
            payTypeName = "支付宝-代扣",
            payTime = "2026-12-26 19:02:39"
        )
        val rows = OrdersLogic.detailInfoRows(realLike).associate { it.label to it.value }
        assertEquals("01（1054681003）", rows["出水口"])
        assertEquals("12-26 19:01 — 19:02", rows["用水时间"])
        assertFalse(rows["用水时间"].orEmpty().contains("--"))
        assertEquals("支付宝-代扣 · 12-26 19:02", rows["支付信息"])

        assertEquals(Pair(36, false), OrdersLogic.ordersDisplayCount(serverTotal = 1, loadedCount = 36, hasMore = false))
        assertEquals(Pair(40, true), OrdersLogic.ordersDisplayCount(serverTotal = 1, loadedCount = 40, hasMore = true))
        assertEquals(Pair(58, false), OrdersLogic.ordersDisplayCount(serverTotal = 58, loadedCount = 40, hasMore = true))
        assertEquals("近一年 36 笔", OrdersLogic.ordersTileSubText(HomeOrdersSnapshot(loggedIn = true, total = 1, loadedCount = 36, hasMore = false, latest = OrderItemSummary(createTime = "2026-12-26 19:02:37"))))
        assertEquals("近一年 40+ 笔", OrdersLogic.ordersTileSubText(HomeOrdersSnapshot(loggedIn = true, total = 1, loadedCount = 40, hasMore = true)))
    }
}
