package com.lite.shower.ui.screens

import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.ControlBarMode

/**
 * Phase 4 审查退回修复（A1–A7 / §8.3）抽离的纯逻辑，无 Android View 依赖，供 JVM 单测覆盖。
 */
object FixLogic {
    private val FLOW_FRAME_TAGS = setOf("page_08_flow", "page_flow_pass", "__base__")
    private val FLOW_FRAME_PREFIXES = listOf("page_flow_pass_loc_")

    private val NON_FLOW_SECONDARY_PREFIXES = listOf(
        "page_28",
        "page_29",
        "page_30",
        "page_31",
        "page_32",
        "page_33",
        "page_34",
        "page_35",
        "page_36",
        "page_37",
        "page_38"
    )

    fun isFlowFrameTag(tag: String?): Boolean {
        if (tag == null) return false
        if (tag in FLOW_FRAME_TAGS) return true
        return FLOW_FRAME_PREFIXES.any { tag.startsWith(it) }
    }

    fun isNonFlowSecondaryTag(tag: String?): Boolean {
        if (tag == null || isFlowFrameTag(tag)) return false
        return NON_FLOW_SECONDARY_PREFIXES.any { tag == it || tag.startsWith("${it}_") }
    }

    /** 流程旗标激活时，仅当栈顶不是非流程二级页才允许 replaceTop / clearToBase。 */
    fun canFlowChainOverrideTop(topTag: String?): Boolean = !isNonFlowSecondaryTag(topTag)

    data class PrecheckFlagResult(
        val manualFlowActive: Boolean,
        val addFlowActive: Boolean,
        val shouldPushLoading: Boolean
    )

    /**
     * A2：预检旗标只在 Token 非空且 startPrecheck 返回 true 时置位；所有失败路径复位为 false。
     */
    fun precheckFlagsAfterSubmit(
        mode: FlowMode,
        tokenPresent: Boolean,
        precheckStarted: Boolean
    ): PrecheckFlagResult {
        val accepted = tokenPresent && precheckStarted
        return when (mode) {
            FlowMode.ADD_DEVICE -> PrecheckFlagResult(
                manualFlowActive = false,
                addFlowActive = accepted,
                shouldPushLoading = accepted
            )
            else -> PrecheckFlagResult(
                manualFlowActive = accepted,
                addFlowActive = false,
                shouldPushLoading = false
            )
        }
    }

    /** A3：仅在未处于 loggingIn 时允许进入登录在途态。 */
    fun tryBeginLogin(currentlyLoggingIn: Boolean): Boolean = !currentlyLoggingIn

    /** A4：启动/再次启动守卫实时依据 TokenStore 当前 Token 是否存在。 */
    fun hasUsableToken(rawToken: String?): Boolean = !rawToken.isNullOrBlank()

    data class ControlBarGeometry(
        val leftWidthPx: Int,
        val trackLeftPx: Int,
        val trackWidthPx: Int
    ) {
        val trackRightPx: Int get() = trackLeftPx + trackWidthPx
    }

    /**
     * A5：容器内容宽 >= 358dp 时严格保持原 96+12+250 / 合并 358 像素规格；
     * 窄于 358dp 时按容器可用宽等比收缩，合并轨铺满容器全宽且不溢出、不遮盖左胶囊。
     */
    fun controlBarGeometry(
        containerWidthPx: Int,
        mode: ControlBarMode,
        density: Float,
        resultLeftWidthDp: Int = 120,
        resultRightWidthDp: Int = 226
    ): ControlBarGeometry {
        fun dp(v: Int): Int = (v * density + 0.5f).toInt()
        val standardContent = dp(358)
        val parentW = containerWidthPx.coerceAtLeast(0)
        return when (mode) {
            ControlBarMode.IDLE -> {
                val leftStd = dp(96)
                val gapStd = dp(12)
                val trackStd = dp(250)
                if (parentW >= standardContent) {
                    val trackW = trackStd
                    val trackLeft = (leftStd + gapStd).coerceAtMost((parentW - trackW).coerceAtLeast(0))
                    ControlBarGeometry(leftStd, trackLeft, trackW)
                } else {
                    val leftW = ((parentW.toLong() * leftStd) / standardContent).toInt()
                    val gap = ((parentW.toLong() * gapStd) / standardContent).toInt()
                    val trackW = (parentW - leftW - gap).coerceAtLeast(0)
                    ControlBarGeometry(leftW, leftW + gap, trackW)
                }
            }
            ControlBarMode.RESULT -> {
                val leftStd = dp(resultLeftWidthDp)
                val gapStd = dp(12)
                val trackStd = dp(resultRightWidthDp)
                if (parentW >= standardContent) {
                    val trackW = trackStd
                    val trackLeft = (leftStd + gapStd).coerceAtMost((parentW - trackW).coerceAtLeast(0))
                    ControlBarGeometry(leftStd, trackLeft, trackW)
                } else {
                    val leftW = ((parentW.toLong() * leftStd) / standardContent).toInt()
                    val gap = ((parentW.toLong() * gapStd) / standardContent).toInt()
                    val trackW = (parentW - leftW - gap).coerceAtLeast(0)
                    ControlBarGeometry(leftW, leftW + gap, trackW)
                }
            }
            else -> {
                val trackW = parentW.coerceAtMost(standardContent)
                val trackLeft = ((parentW - trackW) / 2).coerceAtLeast(0)
                ControlBarGeometry(0, trackLeft, trackW)
            }
        }
    }

    /** A6：弹窗壳宽取 358dp 与父可用宽较小值；父宽未指定时回退 358dp。 */
    fun modalTargetWidthPx(parentAvailablePx: Int, desiredPx: Int): Int =
        if (parentAvailablePx <= 0) desiredPx else minOf(desiredPx, parentAvailablePx)

    /**
     * A6：全屏 Dialog 容器左右内边距。
     * 390dp 标准宽保持 16dp（358+32=390 恰好铺满）；窄于 390dp 时收紧到 8dp，保证壳宽 <= 屏宽 - 2*pad。
     */
    fun modalDialogHorizontalPaddingPx(screenWidthPx: Int, basePadPx: Int, density: Float): Int {
        val screenWidthDp = if (density > 0f) screenWidthPx / density else 390f
        return if (screenWidthDp >= 390f - 0.5f) basePadPx else minOf(basePadPx, (8 * density + 0.5f).toInt())
    }

    /** §8.3：每次预检结果落地只对齐一次已存 SKU，避免覆盖用户在 11A 的手动切换。 */
    fun shouldAutoAlignSku(
        stage: SessionStage,
        mode: FlowMode,
        d2Visible: Boolean,
        alignedKey: String?,
        currentKey: String
    ): Boolean {
        if (mode != FlowMode.NORMAL_START) return false
        if (d2Visible) return false
        if (stage != SessionStage.PRECHECKING &&
            stage != SessionStage.PRECHECK_PASSED &&
            stage != SessionStage.PRECHECK_WARNING
        ) return false
        return alignedKey != currentKey
    }

    /** A7 / 走查辅助：测试钩子仅在 debug 构建开放。 */
    fun isDebugHookAllowed(isDebugBuild: Boolean): Boolean = isDebugBuild

    /** R1：扫码 START/STOP 等非手输非 ADD 分支预检前置守卫，Token 为空一律不预挂旗标不启动预检。 */
    fun shouldProceedScanPrecheck(mode: FlowMode, tokenPresent: Boolean): Boolean =
        mode != FlowMode.ADD_DEVICE && tokenPresent

    /**
     * R2 / T1：打开 SnInputScreen 前是否需要清掉残留链旗标 / 旧预检阻断状态。
     * 预检阻断（PRECHECK_BLOCKED 终态失败）在异 mode 旗标残留或同 mode 非栈顶重开时都需清链；
     * D2 取消回 07 回填（stage=HOME）与同页已在栈顶（sameInputAlreadyTop）不得误清。
     */
    fun shouldResetTransientFlowBeforeOpenSnInput(
        targetMode: FlowMode,
        manualFlowActive: Boolean,
        addFlowActive: Boolean,
        controllerStage: SessionStage,
        controllerMode: FlowMode,
        sameInputAlreadyTop: Boolean
    ): Boolean {
        if (sameInputAlreadyTop) return false
        if (controllerStage == SessionStage.PRECHECK_BLOCKED) return true
        if (targetMode == FlowMode.ADD_DEVICE && manualFlowActive) return true
        if (targetMode != FlowMode.ADD_DEVICE && addFlowActive) return true
        if (!manualFlowActive && !addFlowActive) {
            val staleStage = controllerStage in setOf(
                SessionStage.PRECHECKING,
                SessionStage.PRECHECK_PASSED,
                SessionStage.PRECHECK_WARNING,
                SessionStage.PRECHECK_BLOCKED
            )
            if (staleStage && controllerMode != targetMode) return true
        }
        return false
    }

    /** R3：遮罩 bounds 更新守卫——只有当前遮罩仍是本实例且已完成非零高度布局时才允许计算。 */
    fun shouldUpdateScrimBounds(isCurrentOverlay: Boolean, overlayHeight: Int, fullHeight: Int): Boolean =
        isCurrentOverlay && overlayHeight != 0 && fullHeight > 0

    /** R4：登录结果落地后是否执行页面 UI 写操作与 finishFlow 导航回调（disposed 时仍保存 Token 但不跳栈）。 */
    fun shouldRunLoginCompletionUi(disposed: Boolean): Boolean = !disposed

    /** R5：是否允许发起一次新的滑块弹窗（sendingSms 或 captchaShowing 期间一律防重）。 */
    fun tryBeginCaptchaRequest(sendingSms: Boolean, captchaShowing: Boolean): Boolean =
        !sendingSms && !captchaShowing

    /** R6：HOME 分支弹回来源帧失败时是否执行 clearToBase 兜底，防 08/11B 残留盖主页。 */
    fun shouldClearStackOnHomeReturn(originExistsAndFinished: Boolean, isStackDeeperThanBase: Boolean): Boolean =
        !originExistsAndFinished && isStackDeeperThanBase

    /** T2：来源帧在栈且「弹回成功或已在栈顶」均视为来源满足，只有来源帧真缺失才允许 clearToBase 兜底。 */
    fun isHomeOriginSatisfied(
        tagInStack: Boolean,
        finishFlowToTagReturned: Boolean,
        isTargetOnTop: Boolean
    ): Boolean = tagInStack && (finishFlowToTagReturned || isTargetOnTop)

    /** R7：11A 去重 key 追加 SKU 列表与库存/可用性摘要，翻转时触发重建刷新「当前不可用」后缀。 */
    fun skuAvailabilityKeyPart(skus: List<Pair<String, Pair<Int, Boolean>>>): String =
        skus.joinToString(";") { (id, flags) -> "${id}:${flags.first}:${flags.second}" }
}
