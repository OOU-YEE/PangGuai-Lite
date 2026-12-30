package com.lite.shower

import com.lite.shower.data.CouponDetail
import com.lite.shower.data.CouponItem
import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.CouponSelection
import com.lite.shower.data.QiekjClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CouponPolicyTest {
    private val forbiddenWords = listOf("立减", "省", "预计", "实付", "需支付", "优惠后合计", "最高抵扣")

    private fun assertNoForbidden(vararg texts: String) {
        for (t in texts) {
            for (w in forbiddenWords) {
                assertFalse("输出不得包含禁词「$w」：$t", t.contains(w))
            }
        }
    }

    private fun types(arr: JSONArray): List<String> = (0 until arr.length()).map { arr.getJSONObject(it).getString("promotionType") }

    private fun fullItemJson(promotionId: String, promotionType: Int, available: Boolean, used: Boolean = false): JSONObject =
        JSONObject()
            .put("promotionId", promotionId)
            .put("oldPromotionId", "OLD_$promotionId")
            .put("orgId", "ORG_$promotionId")
            .put("assetId", "ASSET_$promotionId")
            .put("promotionType", promotionType)
            .put("isAvailable", available)
            .put("isUsed", used)
            .put("promotionDetail", JSONObject().put("couponType", 1).put("reduce", "3").put("orderReachPrice", "20.00").put("shopName", "示例门店"))

    @Test
    fun noCouponMatchesDefaultPromotionsJsonByteForByte() {
        for (useIntegral in listOf(false, true)) {
            val expected = QiekjClient.defaultPromotionsJson(useIntegral)
            assertEquals(expected, CouponPolicy.buildPromotionsJson(useIntegral, null))
        }

        val off = JSONArray(CouponPolicy.buildPromotionsJson(false, null))
        assertEquals(listOf("-6", "-7", "-8"), types(off))
        assertEquals(3, off.length())
        for (i in 0 until 2) {
            val o = off.getJSONObject(i)
            assertEquals("0", o.getString("assetId"))
            assertEquals("", o.getString("oldPromotionId"))
            assertEquals("0", o.getString("orgId"))
            assertEquals("0", o.getString("promotionId"))
        }
        val integralOff = off.getJSONObject(2)
        assertEquals("0", integralOff.getString("assetId"))
        assertEquals("0", integralOff.getString("oldPromotionId"))
        assertEquals("0", integralOff.getString("orgId"))
        assertEquals("0", integralOff.getString("promotionId"))

        val on = JSONArray(CouponPolicy.buildPromotionsJson(true, null))
        assertEquals(listOf("-6", "-7", "8"), types(on))
        assertEquals("0", on.getJSONObject(2).getString("oldPromotionId"))
    }

    @Test
    fun selectingMerchantCouponReplacesMinus6WithRealCouponAndKeepsMinus7() {
        val sel = CouponSelection("P1", 6, "A1", "OLD1", "ORG1")
        for (useIntegral in listOf(false, true)) {
            val arr = JSONArray(CouponPolicy.buildPromotionsJson(useIntegral, sel))
            assertEquals(3, arr.length())
            assertEquals(listOf("6", "-7", if (useIntegral) "8" else "-8"), types(arr))

            val real = arr.getJSONObject(0)
            assertEquals("A1", real.getString("assetId"))
            assertEquals("OLD1", real.getString("oldPromotionId"))
            assertEquals("ORG1", real.getString("orgId"))
            assertEquals("P1", real.getString("promotionId"))
            assertEquals("6", real.getString("promotionType"))
            // JVM 测试运行时 org.json 键序不保证（真机 Android org.json 为 LinkedHashMap 插入序）
            assertEquals(
                setOf("assetId", "oldPromotionId", "orgId", "promotionId", "promotionType"),
                real.keys().asSequence().toSet()
            )

            val placeholder = arr.getJSONObject(1)
            assertEquals("0", placeholder.getString("assetId"))
            assertEquals("", placeholder.getString("oldPromotionId"))
            assertEquals("0", placeholder.getString("orgId"))
            assertEquals("0", placeholder.getString("promotionId"))
            assertEquals("-7", placeholder.getString("promotionType"))
            assertFalse(types(arr).contains("-6"))
        }
    }

    @Test
    fun selectingQieCouponReplacesMinus7WithRealCouponAndKeepsMinus6() {
        val sel = CouponSelection("P2", 7, "A2", "OLD2", "ORG2")
        for (useIntegral in listOf(false, true)) {
            val arr = JSONArray(CouponPolicy.buildPromotionsJson(useIntegral, sel))
            assertEquals(3, arr.length())
            assertEquals(listOf("7", "-6", if (useIntegral) "8" else "-8"), types(arr))

            val real = arr.getJSONObject(0)
            assertEquals("A2", real.getString("assetId"))
            assertEquals("OLD2", real.getString("oldPromotionId"))
            assertEquals("ORG2", real.getString("orgId"))
            assertEquals("P2", real.getString("promotionId"))
            assertEquals("7", real.getString("promotionType"))

            val placeholder = arr.getJSONObject(1)
            assertEquals("0", placeholder.getString("assetId"))
            assertEquals("", placeholder.getString("oldPromotionId"))
            assertEquals("0", placeholder.getString("orgId"))
            assertEquals("0", placeholder.getString("promotionId"))
            assertEquals("-6", placeholder.getString("promotionType"))
            assertFalse(types(arr).contains("-7"))
        }
    }

    @Test
    fun invalidSelectionFallsBackToDefaultWithoutThrowing() {
        val invalid = listOf(
            CouponSelection("", 6, "A", "OLD", "ORG"),
            CouponSelection("   ", 7),
            CouponSelection("P1", 8),
            CouponSelection("P1", 0),
            CouponSelection("P1", 5)
        )
        for (sel in invalid) {
            assertFalse(sel.isValid)
            for (useIntegral in listOf(false, true)) {
                assertEquals(
                    QiekjClient.defaultPromotionsJson(useIntegral),
                    CouponPolicy.buildPromotionsJson(useIntegral, sel)
                )
            }
        }
    }

    @Test
    fun parseGroupsKeepsOnlyType6And7InServerOrderAndHidesEmptyGroups() {
        val sample = JSONArray(
            """
            [
              {"promotionType":6,"isAvailable":true,"isUsed":false,"remark":"商家券备注","options":[
                {"promotionId":"P1","oldPromotionId":"OLD1","orgId":"ORG1","assetId":"A1","promotionType":6,"isAvailable":true,"isUsed":false,
                 "promotionDetail":{"couponType":1,"shopName":"示例门店","orderReachPrice":"20.00","reduce":"3"}},
                {"promotionId":"P2","oldPromotionId":"OLD2","orgId":"ORG2","assetId":"A2","promotionType":6,"isAvailable":false,"isUsed":false,
                 "promotionDetail":{"couponType":1,"shopName":"示例门店","orderReachPrice":"0.01","reduce":"1"}}
              ]},
              {"promotionType":8,"isAvailable":true,"options":[{"promotionId":"P_INT","promotionType":8,"isAvailable":true}]},
              {"promotionType":7,"isAvailable":true,"isUsed":false,"remark":null,"options":[
                {"promotionId":"P3","oldPromotionId":"","orgId":"ORG3","assetId":"A3","promotionType":7,"isAvailable":true,"isUsed":false,
                 "promotionDetail":{"couponType":4,"isFree":true,"needPay":"0","orderItemBenefit":{"isFree":true,"needPay":"0","reduce":""}}}
              ]},
              {"promotionType":99,"isAvailable":true,"options":[]},
              {"promotionType":6,"isAvailable":true,"options":[{"promotionId":"","promotionType":6,"isAvailable":true,"promotionDetail":{}}]},
              {"promotionType":7,"isAvailable":true}
            ]
            """.trimIndent()
        )

        val groups = CouponPolicy.parseGroups(sample)
        assertEquals(listOf(6, 7, 6, 7), groups.map { it.promotionType })
        assertEquals("商家券备注", groups[0].remark)
        assertEquals("", groups[1].remark)
        assertEquals(listOf("P1", "P2"), groups[0].items.map { it.promotionId })
        assertEquals("示例门店", groups[0].items[0].detail!!.shopName)
        assertEquals("", groups[2].items.single().promotionId)
        assertTrue(groups[3].items.isEmpty())

        val details = CouponPolicy.detailGroups(groups)
        assertEquals(3, details.size)
        assertEquals(listOf(6, 7, 6), details.map { it.promotionType })

        val available = CouponPolicy.availableItems(groups)
        assertEquals(listOf("P1", "P3"), available.map { it.promotionId })
        assertEquals(2, CouponPolicy.availableCount(groups))
    }

    @Test
    fun availabilityIsFailClosedOnGroupItemIdTypeAndDetail() {
        val cases = JSONArray(
            """
            [
              {"promotionType":6,"isAvailable":false,"options":[
                {"promotionId":"P_GROUP_OFF","promotionType":6,"isAvailable":true,
                 "promotionDetail":{"couponType":1,"reduce":"3","orderReachPrice":"20"}}
              ]},
              {"promotionType":6,"isAvailable":true,"options":[
                {"promotionId":"","promotionType":6,"isAvailable":true,
                 "promotionDetail":{"couponType":1,"reduce":"3","orderReachPrice":"20"}},
                {"promotionId":"P_BAD_TYPE","promotionType":0,"isAvailable":true,
                 "promotionDetail":{"couponType":1,"reduce":"3","orderReachPrice":"20"}},
                {"promotionId":"P_NO_DETAIL","promotionType":6,"isAvailable":true},
                {"promotionId":"P_NULL_DETAIL","promotionType":6,"isAvailable":true,"promotionDetail":null}
              ]}
            ]
            """.trimIndent()
        )
        val groups = CouponPolicy.parseGroups(cases)
        val items = groups.flatMap { it.items }
        assertEquals(5, items.size)
        assertTrue(items.none { it.isAvailable })
        assertEquals(0, CouponPolicy.availableCount(groups))
        assertTrue(CouponPolicy.availableItems(groups).isEmpty())
        for (item in items) {
            assertNull(CouponPolicy.selectionOf(item))
        }
        // 组级 isAvailable=false 时即使券项自身标记可用也不可用
        assertEquals("P_GROUP_OFF", items[0].promotionId)
        assertFalse(groups[0].isAvailable)
    }

    @Test
    fun isUsedNeverPreselectsAndSelectionRequiresExplicitSelectionOf() {
        fun build(used: Boolean): JSONArray = JSONArray().put(
            JSONObject()
                .put("promotionType", 6)
                .put("isAvailable", true)
                .put("isUsed", used)
                .put("options", JSONArray().put(fullItemJson("P1", 6, true, used)))
        )

        val unusedGroups = CouponPolicy.parseGroups(build(false))
        val usedGroups = CouponPolicy.parseGroups(build(true))
        assertFalse(unusedGroups[0].isUsed)
        assertTrue(usedGroups[0].isUsed)
        assertTrue(usedGroups[0].items[0].isUsed)

        assertEquals(
            CouponPolicy.availableItems(unusedGroups).map { it.promotionId },
            CouponPolicy.availableItems(usedGroups).map { it.promotionId }
        )
        assertEquals(CouponPolicy.availableCount(unusedGroups), CouponPolicy.availableCount(usedGroups))

        val unusedSel = CouponPolicy.selectionOf(CouponPolicy.availableItems(unusedGroups)[0])
        val usedSel = CouponPolicy.selectionOf(CouponPolicy.availableItems(usedGroups)[0])
        assertNotNull(unusedSel)
        assertEquals(unusedSel, usedSel)
        assertEquals(CouponSelection("P1", 6, "ASSET_P1", "OLD_P1", "ORG_P1"), usedSel)
    }

    @Test
    fun displayTextMappingForFullReductionCoupon() {
        val detail = CouponDetail(
            couponType = 1,
            shopName = "示例门店",
            orderReachPrice = "20.00",
            reduce = "3",
            startDate = "2026-12-01",
            endDate = "2026-12-31"
        )
        val item = CouponItem(6, "P1", "OLD1", "ORG1", "A1", 6, true, false, "", detail)
        assertEquals("-￥3", CouponPolicy.faceText(detail))
        assertEquals("满减券", CouponPolicy.typeName(detail))
        assertEquals("示例门店 满减券", CouponPolicy.titleText(item))
        assertEquals("满 20 元可用", CouponPolicy.thresholdText(detail))
        assertEquals("2026-12-01 至 2026-12-31", CouponPolicy.validPeriodText(detail))
        assertEquals("适用：示例门店", CouponPolicy.scopeText(detail))
        assertEquals("-￥3（满 20 元可用）", CouponPolicy.summaryText(item))
        assertEquals("商家券", CouponPolicy.groupTitle(6))
        assertEquals("企鹅券", CouponPolicy.groupTitle(7))
        assertEquals("", CouponPolicy.groupTitle(8))

        for (raw in listOf("0", "", "0.01", "0.00")) {
            assertEquals("无门槛", CouponPolicy.thresholdText(detail.copy(orderReachPrice = raw)))
        }
        assertEquals("满 20.5 元可用", CouponPolicy.thresholdText(detail.copy(orderReachPrice = "20.50")))
        assertEquals("满 20 元可用", CouponPolicy.thresholdText(detail.copy(orderReachPrice = "20.00")))

        val dateFallback = detail.copy(startDate = "", endDate = "", startAt = "2026-12-01 00:00:00", endAt = "2026-12-31T23:59:59")
        assertEquals("2026-12-01 至 2026-12-31", CouponPolicy.validPeriodText(dateFallback))
        assertEquals("2026-12-31 到期", CouponPolicy.validPeriodText(detail.copy(startDate = "", startAt = "", endDate = "2026-12-31")))
        assertEquals("2026-12-01 起", CouponPolicy.validPeriodText(detail.copy(startDate = "2026-12-01", endDate = "", endAt = "")))
        assertEquals("", CouponPolicy.validPeriodText(detail.copy(startDate = "", endDate = "", startAt = "", endAt = "")))

        assertNoForbidden(
            CouponPolicy.faceText(detail), CouponPolicy.typeName(detail), CouponPolicy.titleText(item),
            CouponPolicy.thresholdText(detail), CouponPolicy.validPeriodText(detail),
            CouponPolicy.scopeText(detail), CouponPolicy.summaryText(item)
        )
    }

    @Test
    fun discountExchangeAndUnknownTypesNeverEmitForbiddenWording() {
        // 折扣券
        val discount = CouponDetail(couponType = 3, percentage = "8")
        assertEquals("本单 8 折", CouponPolicy.faceText(discount))
        assertEquals("折扣券", CouponPolicy.typeName(discount))
        assertEquals("折扣券", CouponPolicy.faceText(discount.copy(percentage = "")))

        // 全额减免（兑换券 type 4，isFree 且 needPay<=0/空）
        val free = CouponDetail(couponType = 4, isFree = true, needPay = "0")
        assertEquals("全额减免", CouponPolicy.faceText(free))
        assertEquals("全额减免券", CouponPolicy.typeName(free))
        val qieItem = CouponItem(7, "P3", "", "ORG3", "A3", 7, true, false, "", free)
        assertEquals("企鹅券 全额减免券", CouponPolicy.titleText(qieItem))
        assertEquals("全额减免", CouponPolicy.faceText(free.copy(needPay = "")))
        assertEquals("全额减免券", CouponPolicy.typeName(free.copy(needPay = "")))

        // type 4 且 isFree=true 但 needPay>0：只输出「兑换券」，绝不出现「需支付」
        val benefitJson = JSONObject(
            """{"couponType":4,"shopName":"示例门店","orderReachPrice":"10","needPay":"0",
                "orderItemBenefit":{"isFree":true,"needPay":"5","reduce":""}}"""
        )
        val benefitItem = CouponPolicy.parseGroups(
            JSONArray().put(
                JSONObject().put("promotionType", 6).put("isAvailable", true)
                    .put("options", JSONArray().put(
                        JSONObject().put("promotionId", "P4").put("promotionType", 6).put("isAvailable", true)
                            .put("promotionDetail", benefitJson)
                    ))
            )
        )[0].items[0]
        val benefitDetail = benefitItem.detail!!
        assertTrue(benefitDetail.isFree)
        assertEquals("5", benefitDetail.needPay)
        assertEquals("兑换券", CouponPolicy.faceText(benefitDetail))
        assertEquals("兑换券", CouponPolicy.typeName(benefitDetail))
        assertNoForbidden(CouponPolicy.faceText(benefitDetail), CouponPolicy.typeName(benefitDetail))

        // orderItemBenefit.isFree=false, benefit.reduce="2.5" → -￥2.5
        val benefitReduce = benefitDetail.copy(isFree = false, benefitReduce = "2.5")
        assertEquals("-￥2.5", CouponPolicy.faceText(benefitReduce))
        assertEquals("兑换券", CouponPolicy.typeName(benefitReduce))

        // 未知类型 / detail null
        val unknown = CouponDetail(couponType = 99, reduce = "3")
        assertEquals("优惠券", CouponPolicy.faceText(unknown))
        assertEquals("优惠券", CouponPolicy.typeName(unknown))
        assertEquals("优惠券", CouponPolicy.faceText(null))
        assertEquals("优惠券", CouponPolicy.typeName(null))
        val nullDetailItem = CouponItem(6, "P5", "", "", "", 6, false, false, "", null)
        assertEquals("优惠券", CouponPolicy.titleText(nullDetailItem))
        assertEquals("优惠券（无门槛）", CouponPolicy.summaryText(nullDetailItem))

        // 满减 reduce 为空 → 「满减券」
        assertEquals("满减券", CouponPolicy.faceText(CouponDetail(couponType = 1, reduce = "")))

        val outputs = listOf(
            CouponPolicy.faceText(discount), CouponPolicy.typeName(discount),
            CouponPolicy.faceText(free), CouponPolicy.typeName(free), CouponPolicy.titleText(qieItem),
            CouponPolicy.faceText(benefitDetail), CouponPolicy.typeName(benefitDetail),
            CouponPolicy.faceText(benefitReduce), CouponPolicy.typeName(benefitReduce),
            CouponPolicy.faceText(unknown), CouponPolicy.typeName(unknown),
            CouponPolicy.faceText(null), CouponPolicy.typeName(null),
            CouponPolicy.titleText(nullDetailItem), CouponPolicy.summaryText(nullDetailItem)
        )
        assertNoForbidden(*outputs.toTypedArray())
    }

    @Test
    fun scopeTextFallsBackFromShopNameToShopNamesToOrganizationType() {
        val base = CouponDetail(couponType = 1, reduce = "3", orderReachPrice = "20")
        assertEquals("适用：A、B", CouponPolicy.scopeText(base.copy(shopNames = listOf("A", "B"))))
        assertEquals(
            "适用：全部店铺",
            CouponPolicy.scopeText(base.copy(organizationType = "1", blockedOrgIds = listOf("ORG_X")))
        )
        assertEquals(
            "适用：部分店铺",
            CouponPolicy.scopeText(base.copy(organizationType = "0", blockedOrgIds = listOf("ORG_X")))
        )
        assertEquals(
            "适用：部分店铺",
            CouponPolicy.scopeText(base.copy(organizationType = "1", blockedOrgIds = emptyList()))
        )
        assertEquals("适用：部分店铺", CouponPolicy.scopeText(base))
    }
}
