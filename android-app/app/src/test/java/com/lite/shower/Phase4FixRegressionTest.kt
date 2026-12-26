package com.lite.shower

import com.lite.shower.data.SkuInfo
import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.ControlBarMode
import com.lite.shower.ui.screens.FixLogic
import com.lite.shower.ui.screens.Phase4Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4FixRegressionTest {
    @Test
    fun a1FlowChainNeverOverridesNonFlowSecondaryPages() {
        val secondaryTags = listOf(
            "page_28", "page_29", "page_30", "page_31", "page_32", "page_33",
            "page_34_869108060000001", "page_35_placeholder"
        )
        for (tag in secondaryTags) {
            assertTrue("Expected non-flow secondary: $tag", FixLogic.isNonFlowSecondaryTag(tag))
            assertFalse("Must not override $tag", FixLogic.canFlowChainOverrideTop(tag))
        }
        // page_07 / page_07a 属于手输/添加链输入源帧，允许预检提交后推进到 08 或 replaceTop 到 11A/阻断页
        val flowTags = listOf("page_07", "page_07a", "page_08_flow", "page_flow_pass", "page_flow_pass_loc_LOCATION_TIMEOUT", "__base__", null)
        for (tag in flowTags) {
            assertFalse("Expected flow frame or base: $tag", FixLogic.isNonFlowSecondaryTag(tag))
            assertTrue("Must allow overriding $tag", FixLogic.canFlowChainOverrideTop(tag))
        }
    }

    @Test
    fun a2PrecheckFlagsOnlySetWhenTokenPresentAndStartAccepted() {
        val startOk = FixLogic.precheckFlagsAfterSubmit(FlowMode.NORMAL_START, tokenPresent = true, precheckStarted = true)
        assertTrue(startOk.manualFlowActive)
        assertFalse(startOk.addFlowActive)

        val startRejected = FixLogic.precheckFlagsAfterSubmit(FlowMode.NORMAL_START, tokenPresent = true, precheckStarted = false)
        assertFalse(startRejected.manualFlowActive)
        assertFalse(startRejected.addFlowActive)

        val startNoToken = FixLogic.precheckFlagsAfterSubmit(FlowMode.NORMAL_START, tokenPresent = false, precheckStarted = false)
        assertFalse(startNoToken.manualFlowActive)
        assertFalse(startNoToken.addFlowActive)

        val addOk = FixLogic.precheckFlagsAfterSubmit(FlowMode.ADD_DEVICE, tokenPresent = true, precheckStarted = true)
        assertTrue(addOk.addFlowActive)
        assertFalse(addOk.manualFlowActive)
        assertTrue(addOk.shouldPushLoading)

        val addRejected = FixLogic.precheckFlagsAfterSubmit(FlowMode.ADD_DEVICE, tokenPresent = true, precheckStarted = false)
        assertFalse(addRejected.addFlowActive)
        assertFalse(addRejected.manualFlowActive)
        assertFalse(addRejected.shouldPushLoading)

        val addNoToken = FixLogic.precheckFlagsAfterSubmit(FlowMode.ADD_DEVICE, tokenPresent = false, precheckStarted = false)
        assertFalse(addNoToken.addFlowActive)
        assertFalse(addNoToken.manualFlowActive)
        assertFalse(addNoToken.shouldPushLoading)
    }

    @Test
    fun a3LoginReentryGuardBlocksDoubleSubmitUntilReset() {
        var loggingIn = false
        assertTrue(FixLogic.tryBeginLogin(loggingIn))
        loggingIn = true
        assertFalse(FixLogic.tryBeginLogin(loggingIn))
        assertFalse(FixLogic.tryBeginLogin(loggingIn))
        loggingIn = false
        assertTrue(FixLogic.tryBeginLogin(loggingIn))
    }

    @Test
    fun a4TokenGuardUsesFreshTokenValue() {
        assertTrue(FixLogic.hasUsableToken("token-value"))
        assertFalse(FixLogic.hasUsableToken(""))
        assertFalse(FixLogic.hasUsableToken("   "))
        assertFalse(FixLogic.hasUsableToken(null))
    }

    @Test
    fun a5ControlBarGeometryKeeps390SpecAndShrinksCleanlyAt360() {
        val density = 3f // 1080px / 360dp
        val container360 = 328 * 3 // 984px = 328dp content width
        val idle360 = FixLogic.controlBarGeometry(container360, ControlBarMode.IDLE, density)
        assertEquals(container360, idle360.trackRightPx)
        assertTrue(idle360.leftWidthPx > 0)
        assertTrue(idle360.trackLeftPx >= idle360.leftWidthPx)
        assertTrue(idle360.trackWidthPx > 0)

        val run360 = FixLogic.controlBarGeometry(container360, ControlBarMode.RUNNING, density)
        assertEquals(container360, run360.trackWidthPx)
        assertEquals(0, run360.trackLeftPx)
        assertEquals(0, run360.leftWidthPx)

        val container358 = 358 * 3
        val idle358 = FixLogic.controlBarGeometry(container358, ControlBarMode.IDLE, density)
        assertEquals(96 * 3, idle358.leftWidthPx)
        assertEquals(108 * 3, idle358.trackLeftPx)
        assertEquals(250 * 3, idle358.trackWidthPx)
        val run358 = FixLogic.controlBarGeometry(container358, ControlBarMode.RUNNING, density)
        assertEquals(358 * 3, run358.trackWidthPx)
        assertEquals(0, run358.trackLeftPx)
    }

    @Test
    fun a6ModalWidthCoercesToAvailableAndKeeps358On390Screen() {
        val density = 3f
        val desired = 358 * 3
        assertEquals(desired, FixLogic.modalTargetWidthPx(1100, desired))
        assertEquals(344 * 3, FixLogic.modalTargetWidthPx(344 * 3, desired))
        assertEquals(desired, FixLogic.modalTargetWidthPx(0, desired))

        val pad390 = FixLogic.modalDialogHorizontalPaddingPx((390 * density).toInt(), (16 * density).toInt(), density)
        assertEquals((16 * density).toInt(), pad390)
        val pad360 = FixLogic.modalDialogHorizontalPaddingPx((360 * density).toInt(), (16 * density).toInt(), density)
        val shell360 = FixLogic.modalTargetWidthPx((360 * density).toInt() - 2 * pad360, desired)
        assertTrue(shell360 + 2 * pad360 <= (360 * density).toInt())
    }

    @Test
    fun section83SkuAutoAlignRunsOncePerPrecheckAndSkipsUnavailable() {
        val base = SessionState(stage = SessionStage.PRECHECK_PASSED, mode = FlowMode.NORMAL_START)
        assertTrue(FixLogic.shouldAutoAlignSku(base.stage, base.mode, base.d2Visible, null, "k1"))
        assertFalse(FixLogic.shouldAutoAlignSku(base.stage, base.mode, base.d2Visible, "k1", "k1"))
        assertFalse(FixLogic.shouldAutoAlignSku(base.stage, FlowMode.ADD_DEVICE, false, null, "k2"))
        assertFalse(FixLogic.shouldAutoAlignSku(SessionStage.RUNNING, FlowMode.NORMAL_START, false, null, "k3"))
        assertFalse(FixLogic.shouldAutoAlignSku(SessionStage.PRECHECK_PASSED, FlowMode.NORMAL_START, true, null, "k4"))

        val skus = listOf(
            SkuInfo("SKU_1", "1号", "1号口", "1.50", stockState = 1, scanAvailable = true),
            SkuInfo("SKU_2", "2号", "2号口", "2.00", stockState = 1, scanAvailable = true),
            SkuInfo("SKU_3", "3号", "3号口", "2.50", stockState = 0, scanAvailable = true)
        )
        val chosen = Phase4Logic.chooseDefaultSkuId("SKU_2", "SKU_1", skus)
        assertEquals("SKU_2", chosen)
        val target = skus.first { it.skuId == chosen }
        assertTrue(Phase4Logic.isSkuAvailable(target))
        assertFalse(Phase4Logic.isSkuAvailable(skus[2]))

        // shouldClearTransientPrecheckFrames 生产语义：HOME 由前置 HOME 分支处理，非预检阶段清帧，D2 弹窗期不清
        assertTrue(Phase4Logic.shouldClearTransientPrecheckFrames(SessionState(stage = SessionStage.RUNNING)))
        assertFalse(Phase4Logic.shouldClearTransientPrecheckFrames(SessionState(stage = SessionStage.D2_PENDING, d2Visible = true)))
        assertFalse(Phase4Logic.shouldClearTransientPrecheckFrames(SessionState(stage = SessionStage.PRECHECK_PASSED)))
    }

    @Test
    fun debugHooksAreRestrictedToDebugBuilds() {
        assertTrue(FixLogic.isDebugHookAllowed(true))
        assertFalse(FixLogic.isDebugHookAllowed(false))
    }
}
