package com.lite.shower

import com.lite.shower.data.CouponDataSource
import com.lite.shower.data.CouponDetail
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponGroup
import com.lite.shower.data.CouponIdentityResult
import com.lite.shower.data.CouponItem
import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.CouponSelection
import com.lite.shower.data.SavedDevice
import com.lite.shower.ui.components.CouponItemMode
import com.lite.shower.ui.components.CouponRowState
import com.lite.shower.ui.components.CouponTileState
import com.lite.shower.ui.screens.CouponCenterUiState
import com.lite.shower.ui.screens.CouponLogic
import com.lite.shower.ui.screens.CouponTileAction
import com.lite.shower.ui.screens.FixLogic
import com.lite.shower.ui.screens.HomeCouponFetchController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CouponUiLogicTest {
    private fun m1() = CouponItem(
        groupPromotionType = 6,
        promotionId = "SAMPLE_M6_1",
        oldPromotionId = "",
        orgId = "200062473",
        assetId = "SAMPLE_ASSET_1",
        promotionType = 6,
        isAvailable = true,
        isUsed = false,
        remark = "",
        detail = CouponDetail(
            couponType = 1,
            shopName = "示例门店",
            orderReachPrice = "20.00",
            reduce = "3",
            startDate = "2026-12-01",
            endDate = "2026-12-31",
            organizationType = "1"
        )
    )

    private fun m2() = CouponItem(
        groupPromotionType = 6,
        promotionId = "SAMPLE_M6_2",
        oldPromotionId = "",
        orgId = "200062473",
        assetId = "SAMPLE_ASSET_2",
        promotionType = 6,
        isAvailable = true,
        isUsed = true,
        remark = "",
        detail = CouponDetail(
            couponType = 3,
            shopName = "示例门店",
            percentage = "8",
            orderReachPrice = "50.00",
            startDate = "2026-12-01",
            endDate = "2026-12-31",
            organizationType = "1"
        )
    )

    private fun m3() = CouponItem(
        groupPromotionType = 6,
        promotionId = "SAMPLE_M6_3",
        oldPromotionId = "",
        orgId = "200062473",
        assetId = "SAMPLE_ASSET_4",
        promotionType = 6,
        isAvailable = true,
        isUsed = false,
        remark = "",
        detail = CouponDetail(
            couponType = 1,
            shopName = "示例门店",
            orderReachPrice = "30.00",
            reduce = "5",
            startDate = "2026-12-01",
            endDate = "2026-12-31",
            organizationType = "1"
        )
    )

    private fun q7() = CouponItem(
        groupPromotionType = 7,
        promotionId = "SAMPLE_Q7_1",
        oldPromotionId = "",
        orgId = "200062473",
        assetId = "SAMPLE_ASSET_3",
        promotionType = 7,
        isAvailable = false,
        isUsed = false,
        remark = "",
        detail = CouponDetail(
            couponType = 4,
            isFree = true,
            needPay = "0",
            orderReachPrice = "0",
            shopName = "",
            startDate = "2026-12-01",
            endDate = "2026-12-31"
        )
    )

    private fun sampleGroups(): List<CouponGroup> = listOf(
        CouponGroup(6, true, false, "", listOf(m1(), m2())),
        CouponGroup(7, true, false, "", listOf(q7()))
    )

    private fun device(org: String, cat: String = "08", goods: String = "G1"): SavedDevice =
        SavedDevice(sn = "869108060000001", name = "宿舍淋浴 01", skuId = "SKU_10023", goodsId = goods, categoryCode = cat, orgId = org)

    private class CountingSource(private val result: () -> CouponFetchResult) : CouponDataSource {
        var calls = 0
            private set
        val args = mutableListOf<Triple<String, String, String>>()
        override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
            calls++
            args.add(Triple(orgId, categoryCode, goodsId))
            return result()
        }
    }

    // ---------- F1: CouponLogic 映射 ----------

    @Test
    fun tileNotLoggedInTakesPriority() {
        val m = CouponLogic.tileModel(false, false, CouponFetchResult.Success(sampleGroups()))
        assertEquals(CouponTileState.NOT_LOGGED_IN, m.state)
        assertEquals("—", m.numberText)
        assertEquals("登录后查看", m.subText)
        assertEquals("查看明细 ›", m.linkText)
        assertEquals(CouponTileAction.OPEN_CENTER, m.action)
    }

    @Test
    fun tileLoadingWhenResultNullOrLoadingFlag() {
        val loading = CouponLogic.tileModel(true, true, null)
        assertEquals(CouponTileState.LOADING, loading.state)
        assertEquals("—", loading.numberText)
        assertEquals("加载中…", loading.subText)
        assertEquals("查看明细 ›", loading.linkText)
        assertEquals(CouponTileAction.OPEN_CENTER, loading.action)

        val nullResult = CouponLogic.tileModel(true, false, null)
        assertEquals(CouponTileState.LOADING, nullResult.state)
        assertEquals("加载中…", nullResult.subText)
    }

    @Test
    fun tileResultNotLoggedInMapsToNotLoggedIn() {
        val m = CouponLogic.tileModel(true, false, CouponFetchResult.NotLoggedIn)
        assertEquals(CouponTileState.NOT_LOGGED_IN, m.state)
        assertEquals("—", m.numberText)
        assertEquals("登录后查看", m.subText)
        assertEquals("查看明细 ›", m.linkText)
        assertEquals(CouponTileAction.OPEN_CENTER, m.action)
    }

    @Test
    fun tileMissingIdentityHasNoLinkAndNoAction() {
        val m = CouponLogic.tileModel(true, false, CouponFetchResult.MissingIdentity(listOf("orgId")))
        assertEquals(CouponTileState.MISSING_IDENTITY, m.state)
        assertEquals("—", m.numberText)
        assertEquals("暂无可用优惠券", m.subText)
        assertNull(m.linkText)
        assertEquals(CouponTileAction.NONE, m.action)
    }

    @Test
    fun tileFailureShowsRetryWithNoLink() {
        val m = CouponLogic.tileModel(true, false, CouponFetchResult.Failure("boom"))
        assertEquals(CouponTileState.FAILED, m.state)
        assertEquals("—", m.numberText)
        assertEquals("暂不可用 · 点击重试", m.subText)
        assertNull(m.linkText)
        assertEquals(CouponTileAction.RETRY, m.action)
    }

    @Test
    fun tileAvailableCountsOnlyAvailableItems() {
        val m = CouponLogic.tileModel(true, false, CouponFetchResult.Success(sampleGroups()))
        assertEquals(CouponTileState.AVAILABLE, m.state)
        assertEquals("2", m.numberText)
        assertEquals("张可用", m.subText)
        assertEquals("查看明细 ›", m.linkText)
        assertEquals(CouponTileAction.OPEN_CENTER, m.action)
    }

    @Test
    fun tileEmptyWhenNoAvailableIncludingUnavailableOnly() {
        val empty = CouponLogic.tileModel(true, false, CouponFetchResult.Success(emptyList()))
        assertEquals(CouponTileState.EMPTY, empty.state)
        assertEquals("0", empty.numberText)
        assertEquals("暂无可用优惠券", empty.subText)
        assertEquals("查看明细 ›", empty.linkText)
        assertEquals(CouponTileAction.OPEN_CENTER, empty.action)

        val onlyUnavailable = CouponLogic.tileModel(
            true, false, CouponFetchResult.Success(listOf(CouponGroup(7, true, false, "", listOf(q7()))))
        )
        assertEquals(CouponTileState.EMPTY, onlyUnavailable.state)
        assertEquals("0", onlyUnavailable.numberText)
    }

    @Test
    fun d2RowSpecNotFetchedOrEmptyForcesNoneAndNullClick() {
        var clicked = 0
        val notFetched = CouponLogic.d2RowSpec(false, sampleGroups().flatMap { it.items }, null, onClick = { clicked++ })
        assertEquals(CouponRowState.NONE, notFetched.state)
        assertEquals("暂无可用优惠券", notFetched.subtitleText)
        assertEquals("优惠金额以结算为准", notFetched.hintText)
        assertNull(notFetched.linkText)
        assertNull(notFetched.onClick)

        val empty = CouponLogic.d2RowSpec(true, emptyList(), null, onClick = { clicked++ })
        assertEquals(CouponRowState.NONE, empty.state)
        assertNull(empty.onClick)
        assertEquals(0, clicked)
    }

    @Test
    fun d2RowSpecUnselectedPassesClickThrough() {
        var clicked = 0
        val spec = CouponLogic.d2RowSpec(true, CouponPolicy.availableItems(sampleGroups()), null, onClick = { clicked++ })
        assertEquals(CouponRowState.AVAILABLE_UNSELECTED, spec.state)
        assertEquals("2 张可用", spec.subtitleText)
        assertEquals("默认不使用 · 优惠金额以结算为准", spec.hintText)
        assertEquals("去选择 ›", spec.linkText)
        assertNotNull(spec.onClick)
        spec.onClick?.invoke()
        assertEquals(1, clicked)
    }

    @Test
    fun d2RowSpecSelectedShowsSummary() {
        val spec = CouponLogic.d2RowSpec(true, CouponPolicy.availableItems(sampleGroups()), m1(), onClick = {})
        assertEquals(CouponRowState.SELECTED, spec.state)
        assertEquals("已选：-￥3（满 20 元可用）", spec.subtitleText)
        assertEquals("优惠金额以结算为准", spec.hintText)
        assertEquals("更换 ›", spec.linkText)
    }

    @Test
    fun d2RowSpecStaleSelectedFallsBackToUnselected() {
        val staleNotInList = m3()
        val spec1 = CouponLogic.d2RowSpec(true, listOf(m1(), m2()), staleNotInList, onClick = {})
        assertEquals(CouponRowState.AVAILABLE_UNSELECTED, spec1.state)
        assertEquals("2 张可用", spec1.subtitleText)

        val staleUnavailable = q7()
        val spec2 = CouponLogic.d2RowSpec(true, listOf(m1(), m2()), staleUnavailable, onClick = {})
        assertEquals(CouponRowState.AVAILABLE_UNSELECTED, spec2.state)
        assertEquals("去选择 ›", spec2.linkText)
    }

    @Test
    fun d2RowSpecFiltersUnavailableAndDoesNotPreselectUsed() {
        val items = listOf(m1(), q7())
        val spec = CouponLogic.d2RowSpec(true, items, null, onClick = {})
        assertEquals(CouponRowState.AVAILABLE_UNSELECTED, spec.state)
        assertEquals("1 张可用", spec.subtitleText)

        val usedSelected = CouponLogic.d2RowSpec(true, listOf(m1(), m2()), null, onClick = {})
        assertEquals(CouponRowState.AVAILABLE_UNSELECTED, usedSelected.state)
        assertEquals("2 张可用", usedSelected.subtitleText)

        val unavailableSelected = CouponLogic.d2RowSpec(true, items, q7(), onClick = {})
        assertEquals(CouponRowState.AVAILABLE_UNSELECTED, unavailableSelected.state)
        assertEquals("1 张可用", unavailableSelected.subtitleText)
    }

    @Test
    fun centerStateLoadingNotLoggedInAndMissingIdentity() {
        assertEquals(CouponCenterUiState.Loading, CouponLogic.centerState(null))
        assertEquals(CouponCenterUiState.NotLoggedIn, CouponLogic.centerState(CouponFetchResult.NotLoggedIn))
        assertEquals(CouponCenterUiState.Empty, CouponLogic.centerState(CouponFetchResult.MissingIdentity(listOf("orgId"))))
    }

    @Test
    fun centerStateFailureKeepsMultilineAndDefaultsBlankMessage() {
        val raw = "模拟服务端原文：优惠券服务暂不可用\n请稍后重试"
        val failed = CouponLogic.centerState(CouponFetchResult.Failure(raw, code = 500))
        assertTrue(failed is CouponCenterUiState.Failed)
        assertEquals(raw, (failed as CouponCenterUiState.Failed).message)

        val blank = CouponLogic.centerState(CouponFetchResult.Failure("   "))
        assertEquals(CouponCenterUiState.Failed("加载失败，请稍后重试"), blank)
        val empty = CouponLogic.centerState(CouponFetchResult.Failure(""))
        assertEquals(CouponCenterUiState.Failed("加载失败，请稍后重试"), empty)
    }

    @Test
    fun centerStateSuccessEmptyVsUnavailableOnlyAndTitles() {
        assertEquals(CouponCenterUiState.Empty, CouponLogic.centerState(CouponFetchResult.Success(emptyList())))

        val unavailableOnly = CouponLogic.centerState(
            CouponFetchResult.Success(listOf(CouponGroup(7, true, false, "", listOf(q7()))))
        )
        assertTrue(unavailableOnly is CouponCenterUiState.Content)
        assertEquals(1, (unavailableOnly as CouponCenterUiState.Content).groups.size)

        val withEmptyGroup = CouponLogic.centerState(
            CouponFetchResult.Success(listOf(CouponGroup(6, true, false, "", emptyList()), CouponGroup(7, true, false, "", listOf(q7()))))
        )
        assertTrue(withEmptyGroup is CouponCenterUiState.Content)
        assertEquals(listOf(7), (withEmptyGroup as CouponCenterUiState.Content).groups.map { it.promotionType })

        val allEmptyGroups = CouponLogic.centerState(
            CouponFetchResult.Success(listOf(CouponGroup(6, true, false, "", emptyList())))
        )
        assertEquals(CouponCenterUiState.Empty, allEmptyGroups)

        assertEquals("商家券", CouponPolicy.groupTitle(6))
        assertEquals("企鹅券", CouponPolicy.groupTitle(7))
        val content = CouponLogic.centerState(CouponFetchResult.Success(sampleGroups())) as CouponCenterUiState.Content
        assertEquals(listOf(6, 7), content.groups.map { it.promotionType })
    }

    @Test
    fun itemSpecMapsAllDisplayFields() {
        val s1 = CouponLogic.itemSpec(m1())
        assertEquals(CouponItemMode.DISPLAY, s1.mode)
        assertEquals("-￥3", s1.faceText)
        assertEquals("示例门店 满减券", s1.titleText)
        assertEquals("满 20 元可用", s1.thresholdText)
        assertEquals("2026-12-01 至 2026-12-31", s1.validPeriodText)
        assertEquals("适用：示例门店", s1.scopeText)
        assertEquals("", s1.remarkText)
        assertTrue(s1.available)

        val s2 = CouponLogic.itemSpec(m2())
        assertEquals("本单 8 折", s2.faceText)
        assertEquals("示例门店 折扣券", s2.titleText)
        assertEquals("满 50 元可用", s2.thresholdText)

        val s3 = CouponLogic.itemSpec(q7())
        assertFalse(s3.available)
        assertEquals("全额减免", s3.faceText)
        assertEquals("企鹅券 全额减免券", s3.titleText)
        assertEquals("无门槛", s3.thresholdText)
        assertEquals("适用：部分店铺", s3.scopeText)

        var clicks = 0
        val sel = CouponLogic.itemSpec(m1(), CouponItemMode.SELECTABLE, selected = true, onClick = { clicks++ })
        assertEquals(CouponItemMode.SELECTABLE, sel.mode)
        assertTrue(sel.selected)
        sel.onClick?.invoke()
        assertEquals(1, clicks)
    }

    @Test
    fun selectorSpecKeepsAvailableOrderAndDefaultsNoneEvenIfUsed() {
        val items = listOf(m1(), m2(), q7(), m3())
        val spec = CouponLogic.selectorSpec(items, null)
        assertEquals(listOf("-￥3", "本单 8 折", "-￥5"), spec.items.map { it.faceText })
        assertEquals(listOf("示例门店 满减券", "示例门店 折扣券", "示例门店 满减券"), spec.items.map { it.titleText })
        assertNull(spec.selectedIndex)
        assertTrue(spec.items.all { it.mode == CouponItemMode.SELECTABLE })
        assertTrue(spec.items.none { it.selected })
        assertTrue(spec.items.none { it.faceText.contains("全额减免") })
    }

    @Test
    fun selectorSpecEchoesSelectedAndFallsBackForStale() {
        val items = listOf(m1(), m2(), q7(), m3())
        val echo = CouponLogic.selectorSpec(items, m2())
        assertEquals(1, echo.selectedIndex)
        assertEquals("本单 8 折", echo.items[1].faceText)
        assertTrue(echo.items.none { it.selected })

        val unavailable = CouponLogic.selectorSpec(items, q7())
        assertNull(unavailable.selectedIndex)
        val notInList = CouponLogic.selectorSpec(items, CouponItem(6, "X", "", "", "", 6, true, false, "", m1().detail))
        assertNull(notInList.selectedIndex)
    }

    @Test
    fun selectionForReturnsNullForNullOrUnavailable() {
        assertNull(CouponLogic.selectionFor(null))
        assertNull(CouponLogic.selectionFor(q7()))
        assertEquals(CouponPolicy.selectionOf(m1()), CouponLogic.selectionFor(m1()))
        assertEquals(CouponPolicy.selectionOf(m2()), CouponLogic.selectionFor(m2()))
        val sel = CouponLogic.selectionFor(m1())
        assertNotNull(sel)
        assertEquals(CouponSelection("SAMPLE_M6_1", 6, "SAMPLE_ASSET_1", "", "200062473"), sel)
    }

    @Test
    fun selectionForReturnsSelectionForAvailableType7Coupon() {
        val item7 = q7().copy(isAvailable = true)
        val sel = CouponLogic.selectionFor(item7)
        assertNotNull(sel)
        assertEquals(CouponPolicy.selectionOf(item7), sel)
        assertEquals(7, sel!!.promotionType)
        assertEquals("SAMPLE_Q7_1", sel.promotionId)
        assertEquals("SAMPLE_ASSET_3", sel.assetId)
        assertEquals("200062473", sel.orgId)
        assertEquals(CouponSelection("SAMPLE_Q7_1", 7, "SAMPLE_ASSET_3", "", "200062473"), sel)
    }

    @Test
    fun allLogicTextsAvoidForbiddenWords() {
        val forbidden = listOf("立减", "省", "预计", "实付", "需支付", "优惠后合计", "最高抵扣", "领取", "领券", "立即使用", "去使用", "去下单", "购买", "删除")
        val texts = mutableListOf<String>()
        texts.addAll(
            listOf(
                CouponLogic.TILE_TITLE, CouponLogic.TILE_LINK_DETAIL, CouponLogic.TILE_SUB_AVAILABLE,
                CouponLogic.TILE_NO_COUPON, CouponLogic.TILE_NOT_LOGGED_IN, CouponLogic.TILE_FAILED,
                CouponLogic.TILE_LOADING, CouponLogic.ROW_TITLE, CouponLogic.ROW_LINK_SELECT,
                CouponLogic.ROW_LINK_CHANGE, CouponLogic.ROW_SUB_SELECTED_PREFIX, CouponLogic.ROW_HINT_DEFAULT,
                CouponLogic.ROW_HINT_SETTLE, CouponLogic.SELECTOR_TITLE, CouponLogic.SELECTOR_NONE_TITLE,
                CouponLogic.SELECTOR_NONE_SUB, CouponLogic.SELECTOR_HINT, CouponLogic.SELECTOR_CANCEL,
                CouponLogic.SELECTOR_CONFIRM, CouponLogic.UNAVAILABLE_STATUS, CouponLogic.CENTER_TITLE,
                CouponLogic.CENTER_LOADING, CouponLogic.CENTER_EMPTY, CouponLogic.CENTER_NOT_LOGGED_IN,
                CouponLogic.CENTER_GO_LOGIN, CouponLogic.CENTER_RETRY, CouponLogic.CENTER_FAILED_TITLE,
                CouponLogic.CENTER_FOOTER, CouponLogic.CENTER_DEFAULT_ERROR, CouponLogic.NETWORK_ERROR
            )
        )
        val tileInputs = listOf(
            CouponLogic.tileModel(false, false, null),
            CouponLogic.tileModel(true, true, null),
            CouponLogic.tileModel(true, false, CouponFetchResult.NotLoggedIn),
            CouponLogic.tileModel(true, false, CouponFetchResult.MissingIdentity(listOf("orgId"))),
            CouponLogic.tileModel(true, false, CouponFetchResult.Failure("x")),
            CouponLogic.tileModel(true, false, CouponFetchResult.Success(sampleGroups())),
            CouponLogic.tileModel(true, false, CouponFetchResult.Success(emptyList()))
        )
        for (t in tileInputs) {
            texts.add(t.numberText); texts.add(t.subText); t.linkText?.let { texts.add(it) }
        }
        val avail = CouponPolicy.availableItems(sampleGroups())
        for (sel in listOf<CouponItem?>(null, m1())) {
            val r = CouponLogic.d2RowSpec(true, avail, sel, onClick = {})
            texts.add(r.subtitleText); texts.add(r.hintText); r.linkText?.let { texts.add(it) }
        }
        val none = CouponLogic.d2RowSpec(false, emptyList(), null, onClick = null)
        texts.add(none.subtitleText); texts.add(none.hintText)
        for (item in avail + q7()) {
            val s = CouponLogic.itemSpec(item)
            texts.addAll(listOf(s.faceText, s.titleText, s.thresholdText, s.validPeriodText, s.scopeText, s.remarkText))
        }
        texts.add((CouponLogic.centerState(CouponFetchResult.Failure("msg")) as CouponCenterUiState.Failed).message)
        texts.add((CouponLogic.centerState(CouponFetchResult.Success(sampleGroups())) as CouponCenterUiState.Content).groups.joinToString { CouponPolicy.groupTitle(it.promotionType) })
        for (t in texts) {
            for (w in forbidden) {
                assertFalse("文案不得含禁词「$w」：$t", t.contains(w))
            }
        }
    }

    // ---------- F2: HomeCouponFetchController ----------

    @Test
    fun noDefaultDeviceMakesNoRequestAndKeepsSnapshot() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var changes = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { false },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            initialLoggedIn = true,
            onChanged = { changes++ }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(0, source.calls)
        assertEquals(0, changes)
        assertEquals(0, controller.fetchGeneration)
        assertTrue(controller.homeCoupon.loggedIn)
        assertNull(controller.homeCoupon.result)
    }

    @Test
    fun emptyTokenMakesNoRequestAndNotifiesOnce() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var changes = 0
        lateinit var controller: HomeCouponFetchController
        controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "   " },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            initialLoggedIn = true,
            onChanged = { changes++ }
        )
        controller.refreshCoupons(force = true)
        assertEquals(1, controller.fetchGeneration)
        assertFalse(controller.homeCoupon.loggedIn)
        assertFalse(controller.homeCoupon.loading)
        assertNull(controller.homeCoupon.result)
        assertEquals(1, changes)
        controller.refreshCoupons(force = true)
        assertEquals(2, controller.fetchGeneration)
        assertEquals(1, changes)
        assertEquals(0, source.calls)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.NOT_LOGGED_IN, tile.state)
    }

    @Test
    fun successUpdatesSnapshotAndNotifies() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var changes = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            onChanged = { changes++ }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, source.calls)
        assertTrue(controller.homeCoupon.loggedIn)
        assertFalse(controller.homeCoupon.loading)
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Success)
        assertTrue(changes >= 1)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
        assertEquals(Triple("ORG1", "08", "G1"), source.args.first())
    }

    @Test
    fun throttleWithinWindowForceBypassesAndKeepsOldResult() = runTest {
        var now = 1_000L
        var calls = 0
        val gate = CompletableDeferred<Unit>()
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                calls++
                if (calls == 2) gate.await()
                return CouponFetchResult.Success(sampleGroups())
            }
        }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "T1" },
            nowMsProvider = { now },
            sourceProvider = { source },
            disposedProvider = { false }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, calls)

        now = 2_000L
        controller.refreshCoupons(force = false)
        advanceUntilIdle()
        assertEquals(1, calls)

        now = 2_600L
        controller.refreshCoupons(force = false)
        advanceUntilIdle()
        assertEquals(2, calls)
        // 同身份请求在途时保留旧结果，不置回 LOADING
        assertFalse(controller.homeCoupon.loading)
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Success)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, calls)

        now = 2_700L
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(3, calls)
    }

    @Test
    fun identityChangeClearsOldResultAndLoadsNew() = runTest {
        var currentDevice = device("1")
        var calls = 0
        val gate = CompletableDeferred<Unit>()
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                calls++
                if (calls == 2) gate.await()
                return CouponFetchResult.Success(sampleGroups())
            }
        }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { currentDevice },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(CouponTileState.AVAILABLE, CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).state)

        currentDevice = device("2")
        controller.refreshCoupons(force = false)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertTrue(controller.homeCoupon.loading)
        assertNull(controller.homeCoupon.result)
        assertTrue(controller.homeCoupon.loggedIn)
        assertEquals(CouponTileState.LOADING, CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).state)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(controller.homeCoupon.loading)
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Success)
    }

    @Test
    fun tokenChangeWithinThrottleWindowRequestsAgain() = runTest {
        var token = "T1"
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { token },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false }
        )
        controller.refreshCoupons(force = false)
        advanceUntilIdle()
        assertEquals(1, source.calls)

        token = "T2"
        controller.refreshCoupons(force = false)
        advanceUntilIdle()
        assertEquals(2, source.calls)
        assertEquals(2, controller.fetchGeneration)
    }

    @Test
    fun logoutDropsInflightResult() = runTest {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                started.complete(Unit)
                gate.await()
                return CouponFetchResult.Success(sampleGroups())
            }
        }
        var token = "T1"
        val snapshots = mutableListOf<Boolean>()
        lateinit var controller: HomeCouponFetchController
        controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { token },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            initialLoggedIn = true,
            onChanged = { snapshots.add(controller.homeCoupon.loggedIn) }
        )
        controller.refreshCoupons(force = true)
        started.await()
        assertEquals(1, controller.fetchGeneration)

        token = ""
        controller.refreshCoupons(force = true)
        assertEquals(2, controller.fetchGeneration)
        assertFalse(controller.homeCoupon.loggedIn)
        assertFalse(controller.homeCoupon.loading)
        assertNull(controller.homeCoupon.result)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(controller.homeCoupon.loggedIn)
        assertNull(controller.homeCoupon.result)
        assertEquals(listOf(true, false), snapshots)
    }

    @Test
    fun exceptionMapsToNetworkFailure() = runTest {
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                throw RuntimeException("boom")
            }
        }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertTrue(controller.homeCoupon.loggedIn)
        assertFalse(controller.homeCoupon.loading)
        val result = controller.homeCoupon.result
        assertTrue(result is CouponFetchResult.Failure)
        assertEquals("网络异常，请稍后重试", (result as CouponFetchResult.Failure).message)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.FAILED, tile.state)
    }

    @Test
    fun failureThenForceRetrySucceeds() = runTest {
        var calls = 0
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                calls++
                return if (calls == 1) CouponFetchResult.Failure("服务暂不可用") else CouponFetchResult.Success(sampleGroups())
            }
        }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Failure)

        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Success)
        assertEquals("2", CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).numberText)
    }

    @Test
    fun outOfOrderOldResultIsDroppedByGeneration() = runTest {
        val gate1 = CompletableDeferred<Unit>()
        val gate2 = CompletableDeferred<Unit>()
        var calls = 0
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                calls++
                return if (calls == 1) {
                    gate1.await()
                    CouponFetchResult.Success(emptyList())
                } else {
                    gate2.await()
                    CouponFetchResult.Success(sampleGroups())
                }
            }
        }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { device("ORG1") },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false }
        )
        controller.refreshCoupons(force = true)
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(2, controller.fetchGeneration)

        gate2.complete(Unit)
        advanceUntilIdle()
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Success)
        assertEquals("2", CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).numberText)

        gate1.complete(Unit)
        advanceUntilIdle()
        // 旧请求（空列表）晚返回被代际守卫丢弃
        assertTrue(controller.homeCoupon.result is CouponFetchResult.Success)
        assertEquals("2", CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).numberText)
    }

    // ---------- F2-2: HomeCouponFetchController 旧设备身份按需解析（P4 修正） ----------

    private fun legacyDevice(goods: String = "1100790958", cat: String = "08", sn: String = "SN_OLD_1"): SavedDevice =
        SavedDevice(sn = sn, name = "宿舍淋浴 1316", skuId = "SKU_1", goodsId = goods, categoryCode = cat, orgId = "")

    @Test
    fun legacyDeviceResolvesIdentityThenFetchesAndWritesBackOnce() = runTest {
        var current = legacyDevice()
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var resolverCalls = 0
        val resolverArgs = mutableListOf<Pair<String, String>>()
        val writeBacks = mutableListOf<Pair<String, String>>()
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, token ->
                resolverCalls++
                resolverArgs.add(goods to token)
                CouponIdentityResult.Resolved("200062473", "08", goods)
            },
            onIdentityResolved = { sn, identity ->
                writeBacks.add(sn to identity.orgId)
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, resolverCalls)
        assertEquals(listOf("1100790958" to "T1"), resolverArgs)
        assertEquals(1, source.calls)
        assertEquals(Triple("200062473", "08", "1100790958"), source.args.single())
        assertEquals(listOf("SN_OLD_1" to "200062473"), writeBacks)
        assertEquals("200062473", current.orgId)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
        assertEquals("200062473|08|1100790958", controller.homeCoupon.identityKey)
        assertEquals(1, controller.fetchGeneration)
    }

    @Test
    fun resolutionFailureShowsRetryableFailureAndRetryResolvesAgain() = runTest {
        var current = legacyDevice()
        var answer: CouponIdentityResult = CouponIdentityResult.Failure("服务暂时不可用", 503)
        var resolverCalls = 0
        var resolvedCalls = 0
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ ->
                resolverCalls++
                answer
            },
            onIdentityResolved = { _, identity ->
                resolvedCalls++
                current = current.copy(orgId = identity.orgId)
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, resolverCalls)
        assertEquals(0, source.calls)
        assertEquals(0, resolvedCalls)
        val failed = controller.homeCoupon.result as CouponFetchResult.Failure
        assertEquals("服务暂时不可用", failed.message)
        assertEquals(503, failed.code)
        val failedTile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.FAILED, failedTile.state)
        assertEquals(CouponTileAction.RETRY, failedTile.action)

        answer = CouponIdentityResult.Resolved("ORG_RETRY", "08", "1100790958")
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(1, resolvedCalls)
        val okTile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, okTile.state)
        assertEquals("2", okTile.numberText)
        assertEquals("ORG_RETRY", current.orgId)
    }

    @Test
    fun resolverExceptionMapsToNetworkFailure() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { _, _ -> throw RuntimeException("boom") }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(0, source.calls)
        val failed = controller.homeCoupon.result as CouponFetchResult.Failure
        assertEquals(CouponLogic.NETWORK_ERROR, failed.message)
        assertNull(failed.code)
        assertEquals(
            CouponTileState.FAILED,
            CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).state
        )
    }

    @Test
    fun resolutionWithEmptyOrgShowsMissingIdentityWithoutFetch() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var writeBacks = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { _, _ -> CouponIdentityResult.MissingIdentity(listOf("orgId")) },
            onIdentityResolved = { _, _ -> writeBacks++ }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(0, source.calls)
        assertEquals(0, writeBacks)
        assertTrue(controller.homeCoupon.result is CouponFetchResult.MissingIdentity)
        assertFalse(controller.homeCoupon.loading)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.MISSING_IDENTITY, tile.state)
        assertNull(tile.linkText)
        assertEquals(CouponTileAction.NONE, tile.action)
    }

    @Test
    fun emptyOrgAndGoodsSkipsResolverAndFetch() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice(goods = "") },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { _, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("ORG_X", "08", "G")
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(0, resolverCalls)
        assertEquals(0, source.calls)
        val result = controller.homeCoupon.result as CouponFetchResult.MissingIdentity
        assertEquals(listOf("orgId", "goodsId"), result.missing)
        assertFalse(controller.homeCoupon.loading)
        assertEquals(
            CouponTileState.MISSING_IDENTITY,
            CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).state
        )
    }

    @Test
    fun blankTokenSkipsResolverAndFetchEvenForLegacyDevice() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { "   " },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { _, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("ORG_X", "08", "1100790958")
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(0, resolverCalls)
        assertEquals(0, source.calls)
        assertFalse(controller.homeCoupon.loggedIn)
        assertEquals(1, controller.fetchGeneration)
        assertEquals(
            CouponTileState.NOT_LOGGED_IN,
            CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).state
        )
    }

    @Test
    fun resolutionResultDroppedWhenTokenChangesDuringResolve() = runTest {
        val gate = CompletableDeferred<CouponIdentityResult>()
        var token = "T1"
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val writeBacks = mutableListOf<String>()
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { token },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ ->
                resolverCalls++
                if (resolverCalls == 1) gate.await() else CouponIdentityResult.Resolved("ORG_T2", "08", goods)
            },
            onIdentityResolved = { _, identity -> writeBacks.add(identity.orgId) }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        assertEquals(1, resolverCalls)

        token = "T2"
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(Triple("ORG_T2", "08", "1100790958"), source.args.single())
        assertEquals(listOf("ORG_T2"), writeBacks)

        gate.complete(CouponIdentityResult.Resolved("ORG_T1", "08", "1100790958"))
        advanceUntilIdle()
        assertEquals(listOf("ORG_T2"), writeBacks)
        assertEquals(1, source.calls)
        assertEquals("ORG_T2|08|1100790958", controller.homeCoupon.identityKey)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
    }

    @Test
    fun resolutionResultDroppedWhenDeviceSwitchesDuringResolve() = runTest {
        val gate = CompletableDeferred<CouponIdentityResult>()
        var current = legacyDevice(goods = "G1", sn = "SN_A")
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val writeBacks = mutableListOf<Pair<String, String>>()
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ ->
                resolverCalls++
                if (goods == "G1") gate.await() else CouponIdentityResult.Resolved("ORG_B", "08", goods)
            },
            onIdentityResolved = { sn, identity -> writeBacks.add(sn to identity.orgId) }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        assertEquals(1, resolverCalls)

        current = legacyDevice(goods = "G2", sn = "SN_B")
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(Triple("ORG_B", "08", "G2"), source.args.single())
        assertEquals(listOf("SN_B" to "ORG_B"), writeBacks)

        gate.complete(CouponIdentityResult.Resolved("ORG_A", "08", "G1"))
        advanceUntilIdle()
        assertEquals(listOf("SN_B" to "ORG_B"), writeBacks)
        assertEquals(1, source.calls)
        assertEquals("ORG_B|08|G2", controller.homeCoupon.identityKey)
    }

    @Test
    fun resolutionResultDroppedWhenDisposedDuringResolve() = runTest {
        val gate = CompletableDeferred<CouponIdentityResult>()
        var disposed = false
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var writeBacks = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { disposed },
            identityResolver = { _, _ -> gate.await() },
            onIdentityResolved = { _, _ -> writeBacks++ }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        disposed = true
        gate.complete(CouponIdentityResult.Resolved("ORG_X", "08", "1100790958"))
        advanceUntilIdle()
        assertEquals(0, writeBacks)
        assertEquals(0, source.calls)
        assertTrue(controller.homeCoupon.loading)
        assertNull(controller.homeCoupon.result)
        assertEquals("|08|1100790958", controller.homeCoupon.identityKey)
    }

    @Test
    fun writeBackRebuildWithSameRequestKeyDoesNotRefetchOrDropResult() = runTest {
        var current = legacyDevice()
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("200062473", "08", goods)
            },
            onIdentityResolved = { _, identity ->
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, source.calls)
        assertEquals(1, resolverCalls)
        val completed = controller.homeCoupon.result
        assertTrue(completed is CouponFetchResult.Success)

        // 回写后 HomeScreen key 变化重建，force=true 且 requestKey 已等于解析后身份：不重复请求、不丢结果
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, source.calls)
        assertEquals(1, resolverCalls)
        assertSame(completed, controller.homeCoupon.result)
        assertEquals("2", CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).numberText)

        // 回显被消费后，用户再次显式刷新可正常重新请求（直接走已解析身份，不再调用解析器）
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, source.calls)
        assertEquals(1, resolverCalls)
        assertEquals(Triple("200062473", "08", "1100790958"), source.args.last())
    }

    @Test
    fun writeBackFailureDoesNotBlockCouponFetch() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ -> CouponIdentityResult.Resolved("200062473", "08", goods) },
            onIdentityResolved = { _, _ -> throw IllegalStateException("store write failed") }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, source.calls)
        assertEquals(
            CouponTileState.AVAILABLE,
            CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result).state
        )
    }

    @Test
    fun debugOverrideSkipsRealResolutionAndUsesSourceScenario() = runTest {
        val source = CountingSource { CouponFetchResult.MissingIdentity(listOf("orgId")) }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { legacyDevice() },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { _, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("200062473", "08", "1100790958")
            },
            debugOverrideActive = { true }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(0, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(Triple("", "08", "1100790958"), source.args.single())
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.MISSING_IDENTITY, tile.state)
    }

    // ---------- F2-3: P4 v2 在途标记 / 守卫恢复 / 身份合并 ----------

    @Test
    fun disposedDuringFetchAfterResolutionRecoversOnNextForceRefresh() = runTest {
        var current = legacyDevice()
        var disposed = false
        val fetchGate = CompletableDeferred<CouponFetchResult>()
        var fetchCalls = 0
        val fetchArgs = mutableListOf<Triple<String, String, String>>()
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                fetchCalls++
                fetchArgs.add(Triple(orgId, categoryCode, goodsId))
                return if (fetchCalls == 1) fetchGate.await() else CouponFetchResult.Success(sampleGroups())
            }
        }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { disposed },
            identityResolver = { goods, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("200062473", "08", goods)
            },
            onIdentityResolved = { sn, identity ->
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        assertEquals(1, resolverCalls)
        assertEquals(1, fetchCalls)
        assertEquals("200062473", current.orgId)
        assertTrue(controller.homeCoupon.loading)

        // 取券在途时 HomeScreen 被销毁，随后取券返回被 disposed 守卫丢弃
        disposed = true
        fetchGate.complete(CouponFetchResult.Success(sampleGroups()))
        runCurrent()
        assertNull(controller.homeCoupon.result)

        // 返回主页后刷新：不被残留 loading/echo 卡死，重新发起取券（解析器不再调用）
        disposed = false
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, fetchCalls)
        assertEquals(1, resolverCalls)
        assertEquals(Triple("200062473", "08", "1100790958"), fetchArgs[1])
        assertFalse(controller.homeCoupon.loading)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
    }

    @Test
    fun disposedDuringFetchRecoversOnNonForceRefreshWithoutBeingThrottled() = runTest {
        var current = legacyDevice()
        var disposed = false
        val fetchGate = CompletableDeferred<CouponFetchResult>()
        var fetchCalls = 0
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                fetchCalls++
                return if (fetchCalls == 1) fetchGate.await() else CouponFetchResult.Success(sampleGroups())
            }
        }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { disposed },
            identityResolver = { goods, _ -> CouponIdentityResult.Resolved("200062473", "08", goods) },
            onIdentityResolved = { _, identity ->
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        disposed = true
        fetchGate.complete(CouponFetchResult.Success(sampleGroups()))
        runCurrent()
        assertEquals(1, fetchCalls)

        disposed = false
        // 同一 nowMs（未过 1500ms 节流窗口）且 force=false：丢弃后首次刷新仍必须能恢复
        controller.refreshCoupons(force = false)
        advanceUntilIdle()
        assertEquals(2, fetchCalls)
        assertFalse(controller.homeCoupon.loading)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
    }

    @Test
    fun inFlightFetchRebuildWithSameRequestKeyDoesNotRefetchOrDropResult() = runTest {
        var current = legacyDevice()
        val fetchGate = CompletableDeferred<CouponFetchResult>()
        var fetchCalls = 0
        val source = object : CouponDataSource {
            override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
                fetchCalls++
                return if (fetchCalls == 1) fetchGate.await() else CouponFetchResult.Success(sampleGroups())
            }
        }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("200062473", "08", goods)
            },
            onIdentityResolved = { _, identity ->
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        assertEquals(1, resolverCalls)
        assertEquals(1, fetchCalls)

        // 回写后同一 requestKey 重建刷新：取券仍在途 → 不重复取券、不丢在途结果
        controller.refreshCoupons(force = true)
        runCurrent()
        assertEquals(1, fetchCalls)
        assertTrue(controller.homeCoupon.loading)

        fetchGate.complete(CouponFetchResult.Success(sampleGroups()))
        advanceUntilIdle()
        assertEquals(1, fetchCalls)
        assertFalse(controller.homeCoupon.loading)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
    }

    @Test
    fun resolutionDroppedWhenDisposedThenNextRefreshResolvesAgainAndFetches() = runTest {
        var current = legacyDevice()
        var disposed = false
        var resolverCalls = 0
        val gate = CompletableDeferred<CouponIdentityResult>()
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { disposed },
            identityResolver = { goods, _ ->
                resolverCalls++
                if (resolverCalls == 1) gate.await() else CouponIdentityResult.Resolved("200062473", "08", goods)
            },
            onIdentityResolved = { _, identity ->
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        runCurrent()
        disposed = true
        gate.complete(CouponIdentityResult.Resolved("ORG_DROP", "08", "1100790958"))
        advanceUntilIdle()
        assertEquals(0, source.calls)
        assertEquals(0, source.args.size)
        assertTrue(controller.homeCoupon.loading)
        assertEquals("", current.orgId)

        disposed = false
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(2, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(Triple("200062473", "08", "1100790958"), source.args.single())
        assertFalse(controller.homeCoupon.loading)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
    }

    @Test
    fun nullStringOrgIdOnLegacyDeviceTriggersResolutionAndRecovers() = runTest {
        var current = legacyDevice().copy(orgId = "null")
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { goods, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("200062473", "08", goods)
            },
            onIdentityResolved = { _, identity ->
                current = current.copy(orgId = identity.orgId, categoryCode = identity.categoryCode, goodsId = identity.goodsId)
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(Triple("200062473", "08", "1100790958"), source.args.single())
        assertEquals("200062473", current.orgId)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
    }

    @Test
    fun resolvedEmptyCategoryAndGoodsFallBackToSavedValues() = runTest {
        var current = legacyDevice(goods = "G", cat = "08")
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        var resolverCalls = 0
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = { current },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            identityResolver = { _, _ ->
                resolverCalls++
                CouponIdentityResult.Resolved("ORG", "", "")
            },
            onIdentityResolved = { _, identity ->
                current = current.copy(
                    orgId = identity.orgId.ifEmpty { current.orgId },
                    categoryCode = identity.categoryCode.ifEmpty { current.categoryCode },
                    goodsId = identity.goodsId.ifEmpty { current.goodsId }
                )
            }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(1, resolverCalls)
        assertEquals(1, source.calls)
        assertEquals(Triple("ORG", "08", "G"), source.args.single())
        assertEquals("ORG|08|G", controller.homeCoupon.identityKey)
        assertEquals("ORG", current.orgId)
        assertEquals("08", current.categoryCode)
        assertEquals("G", current.goodsId)
        val tile = CouponLogic.tileModel(controller.homeCoupon.loggedIn, controller.homeCoupon.loading, controller.homeCoupon.result)
        assertEquals(CouponTileState.AVAILABLE, tile.state)
        assertEquals("2", tile.numberText)
    }

    // ---------- F3-1: 优惠券身份字段归一（批次 1） ----------

    @Test
    fun normalizeCouponIdentityTreatsBlankAndLiteralNullAsEmpty() {
        assertEquals("", CouponLogic.normalizeCouponIdentity(null))
        assertEquals("", CouponLogic.normalizeCouponIdentity(""))
        assertEquals("", CouponLogic.normalizeCouponIdentity("   "))
        assertEquals("", CouponLogic.normalizeCouponIdentity("null"))
        assertEquals("", CouponLogic.normalizeCouponIdentity(" null "))
        assertEquals("", CouponLogic.normalizeCouponIdentity("\t null \n"))
        // 字面量 "null" 与空串等价（trim 后）
        assertEquals(
            CouponLogic.normalizeCouponIdentity(""),
            CouponLogic.normalizeCouponIdentity("null")
        )
        // 正常值保持 trim 结果；大小写敏感口径与既有 P4 归一一致
        assertEquals("200062473", CouponLogic.normalizeCouponIdentity(" 200062473 "))
        assertEquals("08", CouponLogic.normalizeCouponIdentity("08"))
        assertEquals("1100790958", CouponLogic.normalizeCouponIdentity("1100790958"))
        assertEquals("NULL", CouponLogic.normalizeCouponIdentity("NULL"))
    }

    @Test
    fun whitespaceWrappedNullIdentityFieldsAreNormalizedBeforeFetch() = runTest {
        val source = CountingSource { CouponFetchResult.Success(sampleGroups()) }
        val controller = HomeCouponFetchController(
            scopeProvider = { this },
            hasDefaultDevice = { true },
            deviceProvider = {
                legacyDevice(goods = " 1100790958 ").copy(orgId = " null ", categoryCode = " null ")
            },
            tokenProvider = { "T1" },
            nowMsProvider = { 1_000L },
            sourceProvider = { source },
            disposedProvider = { false },
            debugOverrideActive = { true }
        )
        controller.refreshCoupons(force = true)
        advanceUntilIdle()
        assertEquals(Triple("", "", "1100790958"), source.args.single())
        assertEquals("||1100790958", controller.homeCoupon.identityKey)
    }

    // ---------- F3: FixLogic 前缀 ----------

    @Test
    fun fixLogicTreatsPage38CouponsAsNonFlowSecondary() {
        assertTrue(FixLogic.isNonFlowSecondaryTag("page_38_coupons"))
        assertTrue(FixLogic.isNonFlowSecondaryTag("page_38"))
        assertFalse(FixLogic.isNonFlowSecondaryTag("page_380"))
        assertTrue(FixLogic.isNonFlowSecondaryTag("page_35"))
        assertTrue(FixLogic.isNonFlowSecondaryTag("page_36_orders"))
        assertTrue(FixLogic.isNonFlowSecondaryTag("page_37_order"))
        assertFalse(FixLogic.isNonFlowSecondaryTag("page_01"))
    }

}
