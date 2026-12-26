package com.lite.shower.ui.screens

import com.lite.shower.data.SkuInfo
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState

/**
 * Phase 4 纯逻辑（无 Android View 依赖，供 JVM 单测直接覆盖）。
 */
object Phase4Logic {
    const val SMS_COOLDOWN_MS: Long = 60_000L
    const val CAPTCHA_LOAD_TIMEOUT_MS: Long = 15_000L
    const val CAPTCHA_BLANK_VERIFY_MESSAGE: String = "本次验证未通过，请重新拖动滑块或点击验证按钮"
    const val CAPTCHA_STALE_SUCCESS_MESSAGE: String = "结果已失效，请重新完成滑块"
    const val CAPTCHA_SHOW_FAIL_MESSAGE: String = "滑块弹窗打开失败，请点击重试"
    const val CAPTCHA_RESET_JS_LATCH_SCRIPT: String = "try{started=false;}catch(e){}"

    fun isValidPhone(phone: String): Boolean = Regex("^1\\d{10}$").matches(phone.trim())

    fun maskPhone(phone: String): String {
        val p = phone.trim()
        return if (p.length == 11) "${p.substring(0, 3)}****${p.substring(7)}" else p
    }

    fun cooldownRemainingSeconds(untilMs: Long, nowMs: Long): Int {
        val diff = untilMs - nowMs
        if (diff <= 0L) return 0
        return ((diff + 999L) / 1000L).toInt().coerceAtMost(60)
    }

    fun smsButtonLabel(remainingSeconds: Int): String =
        if (remainingSeconds > 0) "${remainingSeconds}s 后重发" else "获取验证码"

    fun isSmsCooldownActive(untilMs: Long, nowMs: Long): Boolean = untilMs > nowMs

    fun isValidImportedToken(raw: String): Boolean {
        val t = raw.trim()
        return t.length >= 8 && t.none { it.isWhitespace() }
    }

    fun tokenStatusText(savedToken: String): String {
        val t = savedToken.trim()
        return if (t.isEmpty()) "未登录" else "已加载（长度 ${t.length}）"
    }

    fun accountTokenCardText(savedToken: String): String {
        val t = savedToken.trim()
        return if (t.isEmpty()) "未加载 Token" else "Token 已加载（长度 ${t.length}）"
    }

    fun shouldEnterCaptchaFailure(elapsedMs: Long, mainResourceFailed: Boolean, scriptError: Boolean): Boolean =
        mainResourceFailed || scriptError || elapsedMs >= CAPTCHA_LOAD_TIMEOUT_MS

    /** V1-b：onReceivedError 对齐原 App，仅主 frame 失败进 03，子资源交脚本 onError 与 15s 超时。 */
    fun shouldHandleCaptchaWebResourceError(isForMainFrame: Boolean): Boolean = isForMainFrame

    /** W1：仅非空 validate param 允许结束 D1 并回调成功；空串/空白串留在 D1 提示重试。 */
    fun shouldAcceptCaptchaSuccessParam(param: String): Boolean = param.isNotBlank()

    /** X1：stale 非空成功回调仅在 02 正常态（非 03 失败态）提示用户；03 失败态已有 03 卡片，直接丢弃。 */
    fun shouldNotifyStaleCaptchaSuccess(inFailureState: Boolean): Boolean = !inFailureState

    /**
     * V1-c：对齐原 App rem 公式——pageWidth <= 360 时 Math.floor(pageWidth / 360 * 100) / 100，否则 1。
     * 规格镜像，运行时以 captcha.html computeRem 为准，由漂移守卫测试锁定。
     */
    fun captchaRemScale(pageWidthPx: Float): Float =
        if (pageWidthPx > 0f && pageWidthPx <= 360f) {
            (kotlin.math.floor(pageWidthPx / 360f * 100f) / 100f).coerceAtMost(1f)
        } else {
            1f
        }

    /** V1-c：onClose 语义=留在 D1 更新文案，不进 03、不销毁 WebView。 */
    fun captchaClosedStatusMessage(reason: String): String =
        if (reason.isBlank() || reason == "userDismiss") {
            "滑块弹窗已关闭，可点击上方「点击进行滑块验证」按钮重新打开"
        } else {
            "滑块弹窗已关闭（$reason），可点击上方「点击进行滑块验证」按钮重新打开"
        }

    /** V1-a：从 assets 读取 HTML 后注入当前 Palette CSS 变量，保证首屏与动态重绑同色。 */
    fun buildCaptchaHtmlDocument(
        rawHtml: String,
        brandHex: String,
        onBrandHex: String,
        bgHex: String,
        textHex: String
    ): String {
        val styleTag =
            "<style id=\"cap-palette-vars\">:root{--cap-brand:$brandHex;--cap-on-brand:$onBrandHex;" +
                "--cap-bg:$bgHex;--cap-text:$textHex;}</style>"
        val idx = rawHtml.lastIndexOf("</head>", ignoreCase = true)
        return if (idx >= 0) {
            rawHtml.substring(0, idx) + styleTag + rawHtml.substring(idx)
        } else {
            rawHtml + styleTag
        }
    }

    fun isSkuAvailable(sku: SkuInfo): Boolean = sku.scanAvailable && sku.stockState != 0 && sku.skuId.isNotBlank()

    /**
     * 默认选中优先级（计划 §8.3）：
     * 1. 设备已存 skuId 且在本次列表中可用；
     * 2. 设备已存 skuId 在列表中（即使标记不可用也仅在无任何可用 SKU 时兜底）；
     * 3. 预检预选 skuId 且可用；
     * 4. 首个可用 SKU（scanAvailable && stockState != 0）；
     * 5. 列表第一项（全部不可用时仅作展示兜底）。
     */
    fun chooseDefaultSkuId(savedSkuId: String?, preSelectedSkuId: String?, skus: List<SkuInfo>): String {
        if (skus.isEmpty()) return ""
        val saved = savedSkuId.orEmpty()
        if (saved.isNotEmpty()) {
            skus.firstOrNull { it.skuId == saved && isSkuAvailable(it) }?.let { return it.skuId }
        }
        if (preSelectedSkuId != null) {
            skus.firstOrNull { it.skuId == preSelectedSkuId && isSkuAvailable(it) }?.let { return it.skuId }
        }
        skus.firstOrNull { isSkuAvailable(it) }?.let { return it.skuId }
        if (saved.isNotEmpty()) {
            skus.firstOrNull { it.skuId == saved }?.let { return it.skuId }
        }
        return skus.first().skuId
    }

    fun isPrecheckChainStage(stage: SessionStage): Boolean = stage in setOf(
        SessionStage.PRECHECKING,
        SessionStage.PRECHECK_PASSED,
        SessionStage.PRECHECK_WARNING,
        SessionStage.PRECHECK_BLOCKED,
        SessionStage.LOCATION_DENIED,
        SessionStage.LOCATION_TIMEOUT
    )

    /**
     * 手输 / 扫码预检临时链栈帧在主链进入下述阶段时必须被清掉（防落回 08/08A/11B）。
     */
    fun shouldClearTransientPrecheckFrames(state: SessionState): Boolean {
        if (state.stage == SessionStage.HOME) return true
        if (state.d2Visible) return false
        return !isPrecheckChainStage(state.stage)
    }

    enum class GuideOrigin { SETTINGS, SESSION }

    fun guideShouldResetHomeOnBack(origin: GuideOrigin): Boolean = origin == GuideOrigin.SESSION
}
