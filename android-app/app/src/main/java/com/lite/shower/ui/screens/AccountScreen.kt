package com.lite.shower.ui.screens

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.BuildConfig
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.TokenReadCache
import com.lite.shower.data.TokenStore
import com.lite.shower.session.SessionRuntime
import com.lite.shower.session.SessionState
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.ui.CaptchaDialog
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.BtnSmallType
import com.lite.shower.ui.components.BtnState
import com.lite.shower.ui.components.BtnType
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.UiBtnSmallView
import com.lite.shower.ui.components.UiBtnView
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.components.UiInputView
import com.lite.shower.ui.components.UiInputs
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 29 账号与登录 / 04 短信已发送与 60s 冷却（同页冷却态，不建独立页面类）。
 */
class AccountScreen(
    private val context: Context,
    private val tokenStore: TokenStore,
    private val deviceStore: DeviceStore,
    private val controller: ShowerSessionController,
    private val scope: CoroutineScope,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val onTokenChanged: () -> Unit = {},
    private val onBack: () -> Unit,
    private val onFlowFinished: () -> Unit,
    private val onToast: (String) -> Unit
) : Screen {
    companion object {
        @Volatile
        internal var debugSmsLoginExecutor: (suspend (String, String) -> String)? = null

        internal fun setDebugSmsLoginExecutorForTest(executor: (suspend (String, String) -> String)?) {
            if (BuildConfig.DEBUG) debugSmsLoginExecutor = executor
        }
    }

    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "account_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var phoneInput: UiInputView? = null
    private var codeInput: UiInputView? = null
    private var tokenInput: UiInputView? = null
    private var smsSmallButton: UiBtnSmallView? = null
    private var cooldownPillHost: LinearLayout? = null
    private var tokenStatusLabel: android.widget.TextView? = null
    private var revealToken = false
    private var ticking = false
    private var sendingSms = false
    private var loggingIn = false
    private var loginButton: UiBtnView? = null
    private var lastSmsSentPhone: String = ""
    private var captchaShowing = false
    private var lastCooldownBucket = -1
    private var tokenStatusCache = ""
    private var disposed = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!ticking) return
            updateCooldownUi()
            mainHandler.postDelayed(this, 1000L)
        }
    }

    override fun onShown() {
        updateCooldownUi(force = true)
        startTicker()
    }

    override fun onRefresh() {
        refreshTokenStatus()
    }

    override fun onDispose() {
        disposed = true
        captchaShowing = false
        stopTicker()
    }

    private fun startTicker() {
        if (ticking) return
        ticking = true
        mainHandler.postDelayed(ticker, 1000L)
    }

    private fun stopTicker() {
        ticking = false
        mainHandler.removeCallbacks(ticker)
    }

    override fun render(state: SessionState) {
        refreshTokenStatus()
        updateCooldownUi()
        if (phoneInput != null) return
        rebuild()
    }

    private fun refreshTokenStatus() {
        val label = Phase4Logic.accountTokenCardText(TokenReadCache.load(context, tokenStore))
        if (label != tokenStatusCache) {
            tokenStatusCache = label
            tokenStatusLabel?.text = label
        }
    }

    private fun updateCooldownUi(force: Boolean = false) {
        val now = nowMsProvider()
        val until = deviceStore.smsCooldownUntilMs()
        val remaining = Phase4Logic.cooldownRemainingSeconds(until, now)
        if (!force && remaining == lastCooldownBucket) return
        lastCooldownBucket = remaining
        val btn = smsSmallButton
        if (btn != null) {
            if (remaining > 0) {
                btn.configure(Phase4Logic.smsButtonLabel(remaining), BtnSmallType.DISABLED, null)
            } else {
                btn.configure(Phase4Logic.smsButtonLabel(0), BtnSmallType.SOFT) { requestSms() }
            }
        }
        val host = cooldownPillHost
        if (host != null) {
            host.removeAllViews()
            if (remaining > 0) {
                val phone = lastSmsSentPhone.ifBlank {
                    phoneInput?.text?.toString()?.trim().orEmpty()
                }
                val masked = if (Phase4Logic.isValidPhone(phone)) Phase4Logic.maskPhone(phone) else "本机号码"
                host.addView(StatusWidgets.pill(context, StatusTone.SAGE, "验证码已发送至 $masked · ${remaining}s"))
            }
        }
    }

    private fun rebuild() {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "账号与登录", onBack))
        val content = scaffold.content

        content.addView(UiCards.sectionHeader(context, "当前登录状态"), context.uiVlp(4))
        val statusCard = UiCards.card(context)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            context.uiText("本地 Token", DesignTokens.TEXT_SIZE_CARD_TITLE, bold = true, lineHeightDp = 22f, colorSlot = { it.textPrimary }).apply { maxLines = 1 },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        val statusLabel = context.uiText(
            Phase4Logic.accountTokenCardText(TokenReadCache.load(context, tokenStore)),
            DesignTokens.TEXT_SIZE_BODY,
            colorSlot = { it.textBody }
        ).apply {
            tag = "token_status_text"
            maxLines = 1
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            if (resources.configuration.fontScale > 1f) {
                androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    this,
                    context.dp(10),
                    context.dp(DesignTokens.TEXT_SIZE_BODY.toInt()),
                    context.dp(1),
                    android.util.TypedValue.COMPLEX_UNIT_PX
                )
            }
        }
        tokenStatusLabel = statusLabel
        row.addView(
            statusLabel,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.dp(12) }
        )
        statusCard.addView(row)
        content.addView(statusCard, context.uiVlp(12))

        content.addView(UiCards.sectionHeader(context, "短信验证码登录"), context.uiVlp(24))
        val formCard = UiCards.card(context)
        val phone = UiInputs.phone(context, "手机号（11 位）").apply { tag = "account_phone_input" }
        phoneInput = phone
        formCard.addView(phone, context.uiVlp(0))

        val smsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val code = UiInputs.smsCode(context, "验证码").apply { tag = "account_code_input" }
        codeInput = code
        smsRow.addView(
            code,
            LinearLayout.LayoutParams(0, context.dp(DesignTokens.HEIGHT_INPUT), 1f)
        )
        val smallBtn = UiButtons.softSmall(context, "获取验证码") { requestSms() }.apply {
            tag = "account_sms_btn"
        }
        smsSmallButton = smallBtn
        smsRow.addView(
            smallBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, context.dp(DesignTokens.HEIGHT_BUTTON_SM)).apply {
                marginStart = context.dp(10)
            }
        )
        formCard.addView(smsRow, context.uiVlp(12))

        val pillHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        cooldownPillHost = pillHost
        formCard.addView(pillHost, context.uiVlp(10))
        content.addView(formCard, context.uiVlp(12))

        val smsLoginBtn = UiButtons.btn(context, BtnType.PRIMARY, BtnState.DEFAULT, "短信登录") {
            performSmsLogin()
        }.apply { tag = "account_login_btn" }
        loginButton = smsLoginBtn
        content.addView(smsLoginBtn, context.uiVlp(14))

        content.addView(UiCards.sectionHeader(context, "Token 导入与管理"), context.uiVlp(24))
        val tokenCard = UiCards.card(context)
        tokenCard.addView(
            context.uiText(
                "可粘贴已有 Token 导入（掩码输入，导入成功后立即清空输入框）。",
                DesignTokens.TEXT_SIZE_CARD_BODY,
                lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_BODY,
                colorSlot = { it.textBody }
            )
        )
        val tokenFieldRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tokenField = UiInputs.token(context, "粘贴 Token").apply { tag = "account_token_input" }
        tokenInput = tokenField
        tokenFieldRow.addView(
            tokenField,
            LinearLayout.LayoutParams(0, context.dp(DesignTokens.HEIGHT_INPUT), 1f)
        )
        val revealBtn = UiButtons.neutralSmall(context, "查看") { }
        revealBtn.configure(if (revealToken) "隐藏" else "查看", BtnSmallType.NEUTRAL) {
            revealToken = !revealToken
            tokenField.setRevealSecure(revealToken)
            revealBtn.configure(if (revealToken) "隐藏" else "查看", BtnSmallType.NEUTRAL)
        }
        tokenFieldRow.addView(
            revealBtn,
            LinearLayout.LayoutParams(context.dp(DesignTokens.WIDTH_BUTTON_SM), context.dp(DesignTokens.HEIGHT_BUTTON_SM)).apply {
                marginStart = context.dp(10)
            }
        )
        tokenCard.addView(tokenFieldRow, context.uiVlp(12))
        tokenCard.addView(
            UiButtons.primary(context, "导入 Token") { importToken() },
            context.uiVlp(12)
        )
        tokenCard.addView(
            UiButtons.secondary(context, "清除 Token").apply {
                tag = "account_clear_token_btn"
                setOnClickListener { clearToken() }
            },
            context.uiVlp(10)
        )
        tokenCard.addView(
            context.uiText(
                "清除 Token 只删除本机保存的登录凭证，不影响设备当前出水，也不会发送远程结束指令。",
                DesignTokens.TEXT_SIZE_CAPTION,
                lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(8)
        )
        content.addView(tokenCard, context.uiVlp(12))

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
        lastCooldownBucket = -1
        updateCooldownUi(force = true)
        startTicker()
    }

    private fun requestSms() {
        val now = nowMsProvider()
        val remaining = Phase4Logic.cooldownRemainingSeconds(deviceStore.smsCooldownUntilMs(), now)
        if (remaining > 0) {
            onToast("短信冷却中，还需等待 ${remaining} 秒")
            return
        }
        if (sendingSms) {
            onToast("正在发送验证码，请稍候")
            return
        }
        if (!FixLogic.tryBeginCaptchaRequest(sendingSms, captchaShowing)) {
            onToast("安全验证进行中")
            return
        }
        val phone = phoneInput?.text?.toString()?.trim().orEmpty()
        if (!Phase4Logic.isValidPhone(phone)) {
            onToast("请输入正确的 11 位手机号")
            return
        }
        captchaShowing = true
        CaptchaDialog.show(context) { param ->
            captchaShowing = false
            if (param.isNullOrBlank() || closedOrDisposed()) {
                onTokenChanged()
                return@show
            }
            val againRemaining = Phase4Logic.cooldownRemainingSeconds(deviceStore.smsCooldownUntilMs(), nowMsProvider())
            if (againRemaining > 0) {
                onToast("短信冷却中，还需等待 ${againRemaining} 秒")
                updateCooldownUi(force = true)
                return@show
            }
            sendingSms = true
            scope.launch {
                val outcome = runCatching {
                    withContext(Dispatchers.Default) {
                        controller.sendSmsWithCaptcha(phone, param)
                    }
                }
                withContext(Dispatchers.Main) {
                    sendingSms = false
                    if (closedOrDisposed()) return@withContext
                    outcome.onSuccess {
                        lastSmsSentPhone = phone
                        lastCooldownBucket = -1
                        updateCooldownUi(force = true)
                        onToast(it.ifBlank { "验证码已发送" })
                    }.onFailure { err ->
                        onToast(err.message ?: "发送验证码失败，请稍后重试")
                    }
                }
            }
        }
    }

    private fun closedOrDisposed(): Boolean = disposed

    private fun performSmsLogin() {
        if (!FixLogic.tryBeginLogin(loggingIn)) return
        val phone = phoneInput?.text?.toString()?.trim().orEmpty()
        val code = codeInput?.text?.toString()?.trim().orEmpty()
        if (!Phase4Logic.isValidPhone(phone)) {
            onToast("请输入正确的 11 位手机号")
            return
        }
        if (code.isEmpty()) {
            onToast("请输入短信验证码")
            return
        }
        loggingIn = true
        loginButton?.configure("正在登录…", BtnType.PRIMARY, BtnState.LOADING) { performSmsLogin() }
        onToast("正在登录…")
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    val debugExec = if (BuildConfig.DEBUG) debugSmsLoginExecutor else null
                    if (debugExec != null) debugExec(phone, code) else QiekjClient().loginBySms(phone, code)
                }
            }
            withContext(Dispatchers.Main) {
                loggingIn = false
                result.onSuccess { token ->
                    tokenStore.saveToken(token)
                    SessionRuntime.syncTokenFromStore()
                    if (FixLogic.shouldRunLoginCompletionUi(disposed)) {
                        loginButton?.configure("短信登录", BtnType.PRIMARY, BtnState.DEFAULT) { performSmsLogin() }
                        codeInput?.setText("")
                        onToast("登录成功，Token 已加密保存")
                        onFlowFinished()
                    } else {
                        onTokenChanged()
                    }
                }.onFailure { err ->
                    if (FixLogic.shouldRunLoginCompletionUi(disposed)) {
                        loginButton?.configure("短信登录", BtnType.PRIMARY, BtnState.DEFAULT) { performSmsLogin() }
                        onToast(err.message ?: "登录失败，请稍后重试")
                    }
                }
            }
        }
    }

    private fun importToken() {
        val raw = tokenInput?.text?.toString().orEmpty()
        if (!Phase4Logic.isValidImportedToken(raw)) {
            onToast("Token 格式无效（至少 8 位且不含空白字符）")
            return
        }
        val cleaned = raw.trim()
        tokenStore.saveToken(cleaned)
        SessionRuntime.syncTokenFromStore()
        tokenInput?.setText("")
        revealToken = false
        tokenInput?.setRevealSecure(false)
        tokenStatusCache = ""
        refreshTokenStatus()
        onToast("Token 已导入并加密保存")
        onFlowFinished()
    }

    private fun clearToken() {
        if (closedOrDisposed()) return
        tokenStore.clear()
        SessionRuntime.syncTokenFromStore()
        tokenInput?.setText("")
        tokenStatusCache = ""
        refreshTokenStatus()
        onToast("已清除本地 Token（不影响设备当前出水）")
        onTokenChanged()
    }
}
