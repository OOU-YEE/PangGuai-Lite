package com.lite.shower

import com.lite.shower.data.QiekjClient
import com.lite.shower.ui.components.PointsDeductMode
import com.lite.shower.ui.screens.HomePointsTileModel
import com.lite.shower.ui.screens.PointsLogic
import com.lite.shower.ui.screens.PointsSnapshot
import com.lite.shower.ui.screens.PointsTileBottomKind
import com.lite.shower.ui.screens.centerCardModel
import com.lite.shower.ui.screens.homePointsTileModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PointsLogicTest {
    @Test
    fun fallbackFormulaAnchor12Equals003AndHalfUpBoundaries() {
        assertEquals("0.03", PointsLogic.fallbackStatYuan(12L))
        assertEquals("0.01", PointsLogic.fallbackStatYuan(2L))
        assertEquals("0.02", PointsLogic.fallbackStatYuan(6L))
        assertEquals("0.00", PointsLogic.fallbackStatYuan(1L))
        assertEquals("1.00", PointsLogic.fallbackStatYuan(400L))
        assertEquals("0.00", PointsLogic.fallbackStatYuan(-5L))
    }

    @Test
    fun serverAmountPreferredAndNeverReplacedBy400FallbackOnFailure() {
        assertEquals("0.03", PointsLogic.serverApproxAmount("0.03"))
        assertEquals("≈0.03元", PointsLogic.balanceAmountLabel("0.03"))
        assertNull(PointsLogic.serverApproxAmount(""))
        assertNull(PointsLogic.serverApproxAmount(null))
        assertEquals("约合金额 —", PointsLogic.balanceAmountLabel(null))
        val failed = PointsSnapshot(loggedIn = true, balanceLoaded = false, balanceFailed = true, signedToday = true)
        val card = centerCardModel(failed, signingIn = false)
        assertEquals("—", card.pointsText)
        assertEquals("约合金额 —", card.approxAmountText)
    }

    @Test
    fun signInSuccessRequiresCodeOkAndTrueFlag() {
        assertTrue(PointsLogic.isSignInSuccess(true, true))
        assertFalse(PointsLogic.isSignInSuccess(true, false))
        assertFalse(PointsLogic.isSignInSuccess(true, null))
        assertFalse(PointsLogic.isSignInSuccess(false, true))
    }

    @Test
    fun signStateNeverConvertsFailureToUnsigned() {
        assertEquals(true, PointsLogic.parseSignState(true, true))
        assertEquals(false, PointsLogic.parseSignState(true, false))
        assertNull(PointsLogic.parseSignState(false, true))
        assertNull(PointsLogic.parseSignState(false, false))
    }

    @Test
    fun promotionsDefaultUnchangedAndIntegral8Encoding() {
        assertEquals(listOf("-6", "-7", "-8"), PointsLogic.promotionTypes(false))
        assertEquals(listOf("-6", "-7", "8"), PointsLogic.promotionTypes(true))
        assertEquals(listOf("", "", "0"), PointsLogic.promotionOldIds())
    }

    @Test
    fun deductInitialModeTruthTable() {
        assertEquals(PointsDeductMode.HIDDEN, PointsLogic.initialDeductMode(false, true, 100, true))
        assertEquals(PointsDeductMode.HIDDEN, PointsLogic.initialDeductMode(true, false, 100, true))
        assertEquals(PointsDeductMode.HIDDEN, PointsLogic.initialDeductMode(true, true, 0, true))
        assertEquals(PointsDeductMode.HIDDEN, PointsLogic.initialDeductMode(true, true, -1, true))
        assertEquals(PointsDeductMode.GATE_ONLY, PointsLogic.initialDeductMode(true, true, 100, false))
        assertEquals(PointsDeductMode.DEFAULT_OFF, PointsLogic.initialDeductMode(true, true, 100, true))
    }

    @Test
    fun riskFailClosedTruthTableOnlyExplicitSafePasses() {
        assertEquals(PointsDeductMode.ENABLED_ON, PointsLogic.deductModeAfterRiskCheck(true, false))
        assertEquals(PointsDeductMode.BLOCKED, PointsLogic.deductModeAfterRiskCheck(true, true))
        assertEquals(PointsDeductMode.BLOCKED, PointsLogic.deductModeAfterRiskCheck(false, false))
        assertEquals(PointsDeductMode.BLOCKED, PointsLogic.deductModeAfterRiskCheck(false, true))
        assertEquals(PointsDeductMode.BLOCKED, PointsLogic.deductModeAfterRiskCheck(false, null))
        assertEquals(PointsDeductMode.BLOCKED, PointsLogic.deductModeAfterRiskCheck(true, null))
    }

    @Test
    fun autoSignInGateTruthTableAndStageLock() {
        assertTrue(PointsLogic.shouldStartAutoSignIn(true, true, false, false, false))
        assertFalse(PointsLogic.shouldStartAutoSignIn(false, true, false, false, false))
        assertFalse(PointsLogic.shouldStartAutoSignIn(true, false, false, false, false))
        assertFalse(PointsLogic.shouldStartAutoSignIn(true, true, true, false, false))
        assertFalse(PointsLogic.shouldStartAutoSignIn(true, true, false, true, false))
        assertFalse(PointsLogic.shouldStartAutoSignIn(true, true, false, false, true))
        assertTrue(PointsLogic.shouldExecuteAutoSignInAfterTodayCheck(true, false))
        assertFalse(PointsLogic.shouldExecuteAutoSignInAfterTodayCheck(true, true))
        assertFalse(PointsLogic.shouldExecuteAutoSignInAfterTodayCheck(false, false))
        assertFalse(PointsLogic.shouldExecuteAutoSignInAfterTodayCheck(true, null))
        assertTrue(PointsLogic.shouldSuppressAutoSignRetry("2026-12-27", "2026-12-27"))
        assertFalse(PointsLogic.shouldSuppressAutoSignRetry("2026-12-26", "2026-12-27"))
        assertFalse(PointsLogic.shouldSuppressAutoSignRetry(null, "2026-12-27"))
    }

    @Test
    fun verificationRequiredErrorKeywordDetection() {
        assertTrue(PointsLogic.isVerificationRequiredError(1001, "请先完成滑块验证"))
        assertTrue(PointsLogic.isVerificationRequiredError(null, "触发风控验证"))
        assertTrue(PointsLogic.isVerificationRequiredError(403, "captcha required"))
        assertFalse(PointsLogic.isVerificationRequiredError(500, "系统繁忙请稍后再试"))
        assertFalse(PointsLogic.isVerificationRequiredError(0, "活动已结束"))
    }

    @Test
    fun staleOrLogoutResponsesDiscardedByGenerationAndToken() {
        assertTrue(PointsLogic.shouldAcceptResult(false, 3, 3, "TOK_A", "TOK_A"))
        assertFalse(PointsLogic.shouldAcceptResult(true, 3, 3, "TOK_A", "TOK_A"))
        assertFalse(PointsLogic.shouldAcceptResult(false, 2, 3, "TOK_A", "TOK_A"))
        assertFalse(PointsLogic.shouldAcceptResult(false, 3, 3, "TOK_A", ""))
        assertFalse(PointsLogic.shouldAcceptResult(false, 3, 3, "TOK_A", "TOK_B"))
    }

    @Test
    fun homeTileAndCenterModelsRespectFailSafeDegradation() {
        val loggedOut = homePointsTileModel(PointsSnapshot(loggedIn = false))
        assertEquals("—", loggedOut.numberText)
        assertEquals("登录后查看", loggedOut.subText)
        assertEquals(PointsTileBottomKind.LINK, loggedOut.bottomKind)

        val failSnap = PointsSnapshot(loggedIn = true, balanceFailed = true, signedToday = null, balanceError = "服务端繁忙 msg 原文")
        val tile = homePointsTileModel(failSnap)
        assertEquals("—", tile.numberText)
        assertEquals("暂不可用", tile.subText)
        assertEquals(PointsTileBottomKind.PILL_NEUTRAL, tile.bottomKind)
        val centerFail = centerCardModel(failSnap, signingIn = false)
        assertEquals("状态未知", centerFail.statusText)
        assertFalse(centerFail.statusText.contains("未签到"))
        assertTrue(centerFail.signSubtitle.contains("服务端繁忙 msg 原文"))

        val signed = PointsSnapshot(
            loggedIn = true, balanceLoaded = true, pointsText = "120", integralAmount = "0.30", signedToday = true
        )
        val signedModel = centerCardModel(signed, signingIn = false)
        assertEquals("今日已签到", signedModel.statusText)
        assertNull(signedModel.ctaText)
        assertNull(signedModel.ctaType)

        val unsigned = signed.copy(signedToday = false, autoSignVerifyRequired = true)
        val unsignedCenter = centerCardModel(unsigned, signingIn = false)
        assertEquals("立即签到", unsignedCenter.ctaText)
        assertTrue(homePointsTileModel(unsigned).subText.contains("今日签到需验证，点击处理"))
    }

    @Test
    fun clientDefaultPromotionsTypesAndPathsWhitelisted() {
        assertTrue(QiekjClient.POINTS_READ_PATHS.contains("/user/balance"))
        assertTrue(QiekjClient.SIGNIN_APPROVED_PATHS.contains("/signin/doUserSignIn"))
        assertFalse(QiekjClient.POINTS_READ_PATHS.any { it.contains("consumeIntegralRateForDay") })
        assertFalse(QiekjClient.SIGNIN_APPROVED_PATHS.any { it == "signin/" || it.contains("unlock") })
    }
}
