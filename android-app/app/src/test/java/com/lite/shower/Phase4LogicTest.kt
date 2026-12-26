package com.lite.shower

import com.lite.shower.data.SkuInfo
import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.nav.AppRoute
import com.lite.shower.ui.shell.ControlBarState
import com.lite.shower.ui.shell.ShellBarMode
import com.lite.shower.ui.screens.Phase4Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4LogicTest {
    @Test
    fun phoneValidationAndMasking() {
        assertTrue(Phase4Logic.isValidPhone("13800136621"))
        assertTrue(Phase4Logic.isValidPhone(" 13800136621 "))
        assertFalse(Phase4Logic.isValidPhone("23800136621"))
        assertFalse(Phase4Logic.isValidPhone("1380013662"))
        assertFalse(Phase4Logic.isValidPhone("138001366210"))
        assertFalse(Phase4Logic.isValidPhone("1380013662a"))
        assertEquals("138****6621", Phase4Logic.maskPhone("13800136621"))
    }

    @Test
    fun smsCooldownCalculationIsAccurateAcrossRestart() {
        val start = 1_700_000_000_000L
        val until = start + 60_000L
        assertTrue(Phase4Logic.isSmsCooldownActive(until, start + 2_000L))
        assertEquals(58, Phase4Logic.cooldownRemainingSeconds(until, start + 2_000L))
        assertEquals(58, Phase4Logic.cooldownRemainingSeconds(until, start + 2_001L))
        assertEquals(1, Phase4Logic.cooldownRemainingSeconds(until, until - 1L))
        assertEquals(0, Phase4Logic.cooldownRemainingSeconds(until, until))
        assertEquals(0, Phase4Logic.cooldownRemainingSeconds(until, until + 500L))
        assertFalse(Phase4Logic.isSmsCooldownActive(until, until))
        assertEquals("58s 后重发", Phase4Logic.smsButtonLabel(58))
        assertEquals("获取验证码", Phase4Logic.smsButtonLabel(0))
    }

    @Test
    fun importedTokenValidationNeverAllowsShortOrWhitespaceTokens() {
        assertTrue(Phase4Logic.isValidImportedToken("abcdefgh"))
        assertTrue(Phase4Logic.isValidImportedToken("  abcdefgh123  "))
        assertFalse(Phase4Logic.isValidImportedToken("short7"))
        assertFalse(Phase4Logic.isValidImportedToken("abcd efgh"))
        assertFalse(Phase4Logic.isValidImportedToken(""))
        assertEquals("未登录", Phase4Logic.tokenStatusText(""))
        assertEquals("已加载（长度 10）", Phase4Logic.tokenStatusText("0123456789"))
        assertEquals("Token 已加载（长度 10）", Phase4Logic.accountTokenCardText("0123456789"))
    }

    @Test
    fun skuDefaultSelectionPriorityFollowsPlanSection8_3() {
        val skus = listOf(
            SkuInfo("SKU_1", "1号", "1号口", "1.50", stockState = 0, scanAvailable = true),
            SkuInfo("SKU_2", "2号", "2号口", "2.00", stockState = 1, scanAvailable = false),
            SkuInfo("SKU_3", "3号", "3号口", "2.50", stockState = 1, scanAvailable = true),
            SkuInfo("SKU_4", "4号", "4号口", "3.00", stockState = 1, scanAvailable = true)
        )
        // 已存 skuId 可用时优先
        assertEquals("SKU_4", Phase4Logic.chooseDefaultSkuId("SKU_4", "SKU_3", skus))
        // 已存 skuId 不可用（stockState=0）时不作为默认，退到预检预选可用 SKU
        assertEquals("SKU_3", Phase4Logic.chooseDefaultSkuId("SKU_1", "SKU_3", skus))
        // 预检预选也不可用时选首个可用 SKU
        assertEquals("SKU_3", Phase4Logic.chooseDefaultSkuId("SKU_1", "SKU_2", skus))
        assertEquals("SKU_3", Phase4Logic.chooseDefaultSkuId(null, null, skus))
        // 全部不可用时回退已存项，再回退首项
        val allBad = listOf(skus[0], skus[1])
        assertEquals("SKU_1", Phase4Logic.chooseDefaultSkuId("SKU_1", null, allBad))
        assertEquals("SKU_1", Phase4Logic.chooseDefaultSkuId("SKU_X", null, allBad))
        assertEquals("", Phase4Logic.chooseDefaultSkuId("SKU_1", null, emptyList()))
    }

    @Test
    fun captchaFailureTriggersOnMainFailureScriptErrorOr15sTimeout() {
        assertFalse(Phase4Logic.shouldEnterCaptchaFailure(14_999L, false, false))
        assertTrue(Phase4Logic.shouldEnterCaptchaFailure(15_000L, false, false))
        assertTrue(Phase4Logic.shouldEnterCaptchaFailure(1_000L, true, false))
        assertTrue(Phase4Logic.shouldEnterCaptchaFailure(100L, false, true))
        // V1-b：仅主 frame 失败触发 onReceivedError 进 03
        assertTrue(Phase4Logic.shouldHandleCaptchaWebResourceError(isForMainFrame = true))
        assertFalse(Phase4Logic.shouldHandleCaptchaWebResourceError(isForMainFrame = false))
        // V1-c：rem 小屏缩放对齐原 App 公式
        assertEquals(1f, Phase4Logic.captchaRemScale(375f))
        assertEquals(1f, Phase4Logic.captchaRemScale(360f))
        assertEquals(0.88f, Phase4Logic.captchaRemScale(320f), 0.001f)
        assertEquals(0.91f, Phase4Logic.captchaRemScale(328f), 0.001f)
        assertEquals(1f, Phase4Logic.captchaRemScale(0f))
        // V1-c：onClose 留在 D1 的文案不进 03 失败态
        assertEquals("滑块弹窗已关闭，可点击上方「点击进行滑块验证」按钮重新打开", Phase4Logic.captchaClosedStatusMessage("userDismiss"))
        assertEquals("滑块弹窗已关闭，可点击上方「点击进行滑块验证」按钮重新打开", Phase4Logic.captchaClosedStatusMessage(""))
        assertTrue(Phase4Logic.captchaClosedStatusMessage("close").contains("重新打开"))
        // V1-a：HTML 注入 Palette CSS 变量，双主题互不串色且不改原参数
        val raw = "<!DOCTYPE html><html><head><title>x</title></head><body>SceneId</body></html>"
        val lightDoc = Phase4Logic.buildCaptchaHtmlDocument(raw, "#22201D", "#FFFFFF", "#FFFFFF", "#5E5B55")
        val darkDoc = Phase4Logic.buildCaptchaHtmlDocument(raw, "#F0EFEA", "#141615", "#1C1C1C", "#ECEBE6")
        assertTrue(lightDoc.contains("--cap-brand:#22201D") && lightDoc.contains("--cap-bg:#FFFFFF"))
        assertTrue(lightDoc.indexOf("cap-palette-vars") < lightDoc.indexOf("</head>"))
        assertTrue(darkDoc.contains("--cap-brand:#F0EFEA") && darkDoc.contains("--cap-bg:#1C1C1C"))
        assertFalse(darkDoc.contains("--cap-brand:#22201D"))
    }

    @Test
    fun guideBackOriginRoutingAndControlBarHiddenOnSecondaryRoutes() {
        assertFalse(Phase4Logic.guideShouldResetHomeOnBack(Phase4Logic.GuideOrigin.SETTINGS))
        assertTrue(Phase4Logic.guideShouldResetHomeOnBack(Phase4Logic.GuideOrigin.SESSION))

        val secondaryRoutes = listOf(
            AppRoute.SETTINGS, AppRoute.ACCOUNT, AppRoute.APPEARANCE, AppRoute.GUIDE,
            AppRoute.ABOUT, AppRoute.DEVICES, AppRoute.DEVICE_DETAIL,
            AppRoute.SN_INPUT_START, AppRoute.SN_INPUT_ADD, AppRoute.ADD_PASS,
            AppRoute.PRECHECK_PASS, AppRoute.PRECHECK_WARNING
        )
        for (r in secondaryRoutes) {
            val ui = ControlBarState.forState(
                SessionState(stage = SessionStage.HOME, mode = FlowMode.NORMAL_START),
                r,
                hasDefaultDevice = true,
                secondaryPageOpen = false
            )
            assertEquals("ControlBar must be hidden on $r", ShellBarMode.HIDDEN, ui.mode)
        }

        assertFalse(
            Phase4Logic.shouldClearTransientPrecheckFrames(
                SessionState(stage = SessionStage.PRECHECKING, mode = FlowMode.ADD_DEVICE)
            )
        )
        assertTrue(
            Phase4Logic.shouldClearTransientPrecheckFrames(
                SessionState(stage = SessionStage.RUNNING, mode = FlowMode.NORMAL_START)
            )
        )
        assertTrue(
            Phase4Logic.shouldClearTransientPrecheckFrames(
                SessionState(stage = SessionStage.HOME)
            )
        )
    }
}
