package com.lite.shower

import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.ui.screens.FixLogic
import com.lite.shower.ui.screens.Phase4Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4Fix2RegressionTest {

    @Test
    fun r1ScanPrecheckRequiresTokenForStartAndStop() {
        assertFalse(FixLogic.shouldProceedScanPrecheck(FlowMode.NORMAL_START, tokenPresent = false))
        assertFalse(FixLogic.shouldProceedScanPrecheck(FlowMode.STOP_ONLY, tokenPresent = false))
        assertTrue(FixLogic.shouldProceedScanPrecheck(FlowMode.NORMAL_START, tokenPresent = true))
        assertTrue(FixLogic.shouldProceedScanPrecheck(FlowMode.STOP_ONLY, tokenPresent = true))
        assertFalse(FixLogic.shouldProceedScanPrecheck(FlowMode.ADD_DEVICE, tokenPresent = true))

        // Token 缺失早退后旗标为 false，不会留下孤儿 08 流帧
        val flags = FixLogic.precheckFlagsAfterSubmit(FlowMode.NORMAL_START, tokenPresent = false, precheckStarted = false)
        assertFalse(flags.manualFlowActive)
        assertFalse(flags.addFlowActive)
        assertFalse(flags.shouldPushLoading)
    }

    @Test
    fun r2OpenSnInputResetsStaleOppositeChainButKeepsSameFlowAnd07Pushable() {
        // ① 旧 START 阻断链旗标残留 + 新开 07A(ADD_DEVICE) -> 需要 resetToHome 清链，07A 不被旧阻断页替换
        assertTrue(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.ADD_DEVICE,
                manualFlowActive = true,
                addFlowActive = false,
                controllerStage = SessionStage.PRECHECK_BLOCKED,
                controllerMode = FlowMode.NORMAL_START,
                sameInputAlreadyTop = false
            )
        )
        // 反过来旧 ADD 链旗标残留 + 新开 07(NORMAL_START) -> 清理
        assertTrue(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.NORMAL_START,
                manualFlowActive = false,
                addFlowActive = true,
                controllerStage = SessionStage.PRECHECK_BLOCKED,
                controllerMode = FlowMode.ADD_DEVICE,
                sameInputAlreadyTop = false
            )
        )
        // 旗标已被清但 controller 仍停在异 mode 的 PRECHECK_BLOCKED -> 清理防旧阻断页残留
        assertTrue(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.ADD_DEVICE,
                manualFlowActive = false,
                addFlowActive = false,
                controllerStage = SessionStage.PRECHECK_BLOCKED,
                controllerMode = FlowMode.NORMAL_START,
                sameInputAlreadyTop = false
            )
        )

        // ③ D2 取消回 07 回填：resetToHome 已把 stage 置 HOME 且 manualFlowActive=false，或当前栈顶已是同一输入页 -> 不得误清
        assertFalse(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.NORMAL_START,
                manualFlowActive = false,
                addFlowActive = false,
                controllerStage = SessionStage.HOME,
                controllerMode = FlowMode.NORMAL_START,
                sameInputAlreadyTop = false
            )
        )
        assertFalse(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.NORMAL_START,
                manualFlowActive = true,
                addFlowActive = false,
                controllerStage = SessionStage.PRECHECK_BLOCKED,
                controllerMode = FlowMode.NORMAL_START,
                sameInputAlreadyTop = true
            )
        )

        // ② 07/07a 不在 A1 非流程二级保护列表，提交后允许 replaceTop/push 推进到 08/11A/阻断页
        assertTrue(FixLogic.canFlowChainOverrideTop("page_07"))
        assertTrue(FixLogic.canFlowChainOverrideTop("page_07a"))

        // T1：同 mode ADD 阻断 + 新开 07A -> true；同 mode START 阻断 + 新开 07 -> true（即使 manualFlowActive/addFlowActive 已清）
        assertTrue(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.ADD_DEVICE,
                manualFlowActive = false,
                addFlowActive = true,
                controllerStage = SessionStage.PRECHECK_BLOCKED,
                controllerMode = FlowMode.ADD_DEVICE,
                sameInputAlreadyTop = false
            )
        )
        assertTrue(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.NORMAL_START,
                manualFlowActive = false,
                addFlowActive = false,
                controllerStage = SessionStage.PRECHECK_BLOCKED,
                controllerMode = FlowMode.NORMAL_START,
                sameInputAlreadyTop = false
            )
        )
        // T1：同 mode 通过态残留旗标不误清（阻断态才终态清链，PASSED/WARNING 保留最小修）
        assertFalse(
            FixLogic.shouldResetTransientFlowBeforeOpenSnInput(
                targetMode = FlowMode.ADD_DEVICE,
                manualFlowActive = false,
                addFlowActive = true,
                controllerStage = SessionStage.PRECHECK_PASSED,
                controllerMode = FlowMode.ADD_DEVICE,
                sameInputAlreadyTop = false
            )
        )
    }

    @Test
    fun r3ScrimBoundsGuardTruthTable() {
        // 已 dismiss (overlayView !== ov) 一律跳过，即使 ov.height != 0
        assertFalse(FixLogic.shouldUpdateScrimBounds(isCurrentOverlay = false, overlayHeight = 2000, fullHeight = 2000))
        assertFalse(FixLogic.shouldUpdateScrimBounds(isCurrentOverlay = false, overlayHeight = 0, fullHeight = 0))
        // 同实例但未完成首次布局 height == 0 一律跳过（防 coerceIn(1, 0) 崩溃）
        assertFalse(FixLogic.shouldUpdateScrimBounds(isCurrentOverlay = true, overlayHeight = 0, fullHeight = 0))
        // 当前实例且非零高度正常执行
        assertTrue(FixLogic.shouldUpdateScrimBounds(isCurrentOverlay = true, overlayHeight = 2337, fullHeight = 2337))
    }

    @Test
    fun r4LoginCompletionUiSkippedWhenDisposed() {
        assertTrue(FixLogic.shouldRunLoginCompletionUi(disposed = false))
        assertFalse(FixLogic.shouldRunLoginCompletionUi(disposed = true))
    }

    @Test
    fun r5CaptchaReentryGuardBlocksWhileCaptchaOrSendInFlight() {
        assertTrue(FixLogic.tryBeginCaptchaRequest(sendingSms = false, captchaShowing = false))
        assertFalse(FixLogic.tryBeginCaptchaRequest(sendingSms = false, captchaShowing = true))
        assertFalse(FixLogic.tryBeginCaptchaRequest(sendingSms = true, captchaShowing = false))
        assertFalse(FixLogic.tryBeginCaptchaRequest(sendingSms = true, captchaShowing = true))
    }

    @Test
    fun r6HomeReturnClearsStackOnlyWhenOriginMissingAndDepthAboveBase() {
        assertTrue(FixLogic.shouldClearStackOnHomeReturn(originExistsAndFinished = false, isStackDeeperThanBase = true))
        assertFalse(FixLogic.shouldClearStackOnHomeReturn(originExistsAndFinished = true, isStackDeeperThanBase = true))
        assertFalse(FixLogic.shouldClearStackOnHomeReturn(originExistsAndFinished = false, isStackDeeperThanBase = false))

        // T2：来源帧「在栈且已在顶」视为 originSatisfied=true，不走 clearToBase 兜底
        assertTrue(FixLogic.isHomeOriginSatisfied(tagInStack = true, finishFlowToTagReturned = false, isTargetOnTop = true))
        assertFalse(
            FixLogic.shouldClearStackOnHomeReturn(
                originExistsAndFinished = FixLogic.isHomeOriginSatisfied(
                    tagInStack = true,
                    finishFlowToTagReturned = false,
                    isTargetOnTop = true
                ),
                isStackDeeperThanBase = true
            )
        )
        // 来源帧在栈但不在顶、finishFlowToTag 成功弹回 -> originSatisfied=true，不清栈底
        assertFalse(
            FixLogic.shouldClearStackOnHomeReturn(
                originExistsAndFinished = FixLogic.isHomeOriginSatisfied(
                    tagInStack = true,
                    finishFlowToTagReturned = true,
                    isTargetOnTop = false
                ),
                isStackDeeperThanBase = true
            )
        )
        // 来源帧真缺失 -> originSatisfied=false，depth>1 时才 clearToBase
        val missingSatisfied = FixLogic.isHomeOriginSatisfied(tagInStack = false, finishFlowToTagReturned = false, isTargetOnTop = false)
        assertFalse(missingSatisfied)
        assertTrue(FixLogic.shouldClearStackOnHomeReturn(missingSatisfied, isStackDeeperThanBase = true))
        assertFalse(FixLogic.shouldClearStackOnHomeReturn(missingSatisfied, isStackDeeperThanBase = false))
    }

    @Test
    fun r7SkuAvailabilitySummaryChangesWhenStockOrAvailabilityFlips() {
        val before = listOf("SKU_10023" to (1 to true), "SKU_20002" to (1 to true))
        val afterStock = listOf("SKU_10023" to (0 to true), "SKU_20002" to (1 to true))
        val afterScan = listOf("SKU_10023" to (1 to false), "SKU_20002" to (1 to true))
        val kBefore = FixLogic.skuAvailabilityKeyPart(before)
        assertEquals("SKU_10023:1:true;SKU_20002:1:true", kBefore)
        assertTrue(kBefore != FixLogic.skuAvailabilityKeyPart(afterStock))
        assertTrue(kBefore != FixLogic.skuAvailabilityKeyPart(afterScan))
    }
}
