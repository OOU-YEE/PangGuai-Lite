package com.lite.shower.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import com.lite.shower.BuildConfig
import com.lite.shower.ui.components.BtnType
import com.lite.shower.ui.components.ModalController
import com.lite.shower.ui.components.ModalShellView
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.screens.Phase4Logic
import com.lite.shower.ui.screens.uiText
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.dp
import java.util.Locale

/**
 * D1 滑块验证（02 正常 / 03 失败重试）：
 * ModalShell 外壳、无关闭叉、setCancelable(false)、系统返回走与「取消验证」一致的清理销毁逻辑。
 */
object CaptchaDialog {
    private const val TAG = "CaptchaDialog"
    private const val CAPTCHA_BASE_URL = "https://o.alicdn.com"
    private const val CAPTCHA_ASSET_NAME = "captcha.html"

    @Volatile
    var lastCreatedWebViewForTest: WebView? = null
        private set

    @Volatile
    var lastDestroyedCountForTest: Int = 0
        private set

    @Volatile
    var lastStatusTextForTest: String = ""
        private set

    @Volatile
    var staleSuccessCountForTest: Int = 0
        private set

    @Volatile
    private var activeBridgeInvoker: DebugBridgeEntry? = null

    private class DebugBridgeEntry(
        val owner: CaptchaSession,
        val invoke: (String) -> Unit
    )

    private fun isDebugHookEnabled(): Boolean = BuildConfig.DEBUG

    /** 仅供同进程 debug 测试广播调用，用于验证 Bridge 回调分发；release 不触发。 */
    fun debugInvokeBridgeActionForTest(action: String) {
        if (!isDebugHookEnabled()) return
        activeBridgeInvoker?.invoke?.invoke(action)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun show(context: Context, onResult: (String?) -> Unit) {
        CaptchaSession(context, onResult).start()
    }

    private class CaptchaSession(
        private val context: Context,
        private val onResult: (String?) -> Unit
    ) {
        private val modal = ModalController(context)
        private val mainHandler = Handler(Looper.getMainLooper())
        private var webView: WebView? = null
        private var shell: ModalShellView? = null
        private var statusView: TextView? = null
        private var generation: Int = 0
        private var closed: Boolean = false
        private var finishedResult: Boolean = false
        private var loadStartElapsed: Long = 0L
        private var waitingScript: Boolean = true
        private var themeListener: ThemeManager.PaletteChangeListener? = null

        private val timeoutRunnable = object : Runnable {
            override fun run() {
                if (closed || finishedResult) return
                val elapsed = SystemClock.elapsedRealtime() - loadStartElapsed
                if (waitingScript && Phase4Logic.shouldEnterCaptchaFailure(elapsed, false, false)) {
                    enterFailure("滑块脚本加载超时（15 秒未就绪），请检查网络后重试。")
                } else if (waitingScript) {
                    mainHandler.postDelayed(this, 500L)
                }
            }
        }

        fun start() {
            val s = ModalShellView(context).configureShell("安全验证", showCloseButton = false)
            shell = s
            renderNormalContent(s)
            modal.showDialog(
                shell = s,
                cancelable = false,
                kind = "d1",
                onCancel = { cancelAndClose() },
                onNonCancelableBack = { cancelAndClose() }
            )
            val listener = ThemeManager.PaletteChangeListener { injectThemeColors() }
            themeListener = listener
            ThemeManager.addOnPaletteChangedListener(listener)
            createAndLoadWebView()
        }

        private fun renderNormalContent(s: ModalShellView) {
            s.slotContainer.removeAllViews()
            s.clearButtons()
            s.addSlotView(
                context.uiText(
                    "拖动滑块完成安全验证。验证通过后才会复核并发送短信。",
                    DesignTokens.TEXT_SIZE_CARD_BODY,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CARD_BODY,
                    colorSlot = { it.textBody }
                )
            )
            val holder = FrameLayout(context).apply { tag = "captcha_webview_slot" }
            s.addSlotView(holder)
            val tv = context.uiText(
                "正在加载滑块…",
                DesignTokens.TEXT_SIZE_CAPTION,
                lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                colorSlot = { it.textMuted }
            ).apply { tag = "captcha_status_text" }
            statusView = tv
            s.addSlotView(tv, 8)
            s.setButtons("取消验证", "重试加载滑块", { cancelAndClose() }, { retryLoad() }, rightType = BtnType.PRIMARY)
            s.rightButton?.visibility = View.GONE
            if (isDebugHookEnabled()) lastStatusTextForTest = "正在加载滑块…"
        }

        private fun setStatus(text: String) {
            if (isDebugHookEnabled()) lastStatusTextForTest = text
            statusView?.text = text
        }

        private fun webViewHeightDp(): Int {
            val screenHDp = context.resources.displayMetrics.heightPixels / context.resources.displayMetrics.density
            return (screenHDp * 0.38f).toInt().coerceIn(220, 380)
        }

        private fun renderFailureContent(s: ModalShellView, message: String) {
            destroyWebView()
            statusView = null
            s.slotContainer.removeAllViews()
            val card = UiCards.textCard(context, "滑块脚本加载失败", message).apply { tag = "captcha_failure_card" }
            s.addSlotView(card)
            s.addSlotView(
                ModalShellView.paramCard(
                    context,
                    listOf("可点击「重试加载滑块」重新加载，或选择「取消」返回账号页。")
                )
            )
            s.setButtons("取消", "重试加载滑块", { cancelAndClose() }, { retryLoad() }, rightType = BtnType.PRIMARY)
        }

        private fun createAndLoadWebView() {
            if (closed) return
            destroyWebView()
            generation++
            val currentGen = generation
            waitingScript = true
            loadStartElapsed = SystemClock.elapsedRealtime()

            val wv = WebView(context).apply { tag = "captcha_webview" }
            if (isDebugHookEnabled()) lastCreatedWebViewForTest = wv
            wv.settings.javaScriptEnabled = true
            wv.settings.domStorageEnabled = true
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true

            wv.webViewClient = object : WebViewClient() {
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    Log.w(
                        TAG,
                        "onReceivedError isMainFrame=${request.isForMainFrame} code=${error.errorCode} " +
                            "msg=${error.description} url=${request.url}"
                    )
                    // W3 防御性保留：loadDataWithBaseURL 下主 frame 为 data 文档、无网络失败面，此分支实际不可达；
                    // 真实失败由脚本 typeof 检查 / onError 桥 / 15s 加载超时覆盖。
                    if (closed || finishedResult || generation != currentGen) return
                    if (!Phase4Logic.shouldHandleCaptchaWebResourceError(request.isForMainFrame)) return
                    mainHandler.post {
                        if (closed || finishedResult || generation != currentGen) return@post
                        enterFailure("滑块页面主资源加载失败，请检查网络连接后重试。")
                    }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (closed || finishedResult || generation != currentGen) return
                    injectThemeColors()
                }
            }

            class Bridge {
                @JavascriptInterface
                fun onSuccess(param: String) {
                    mainHandler.post {
                        if (closed || finishedResult) return@post
                        if (statusView == null) return@post
                        if (!Phase4Logic.shouldAcceptCaptchaSuccessParam(param)) {
                            if (generation == currentGen && webView === wv) {
                                Log.i(TAG, "D1_BLANK_PARAM gen=$currentGen")
                                setStatus(Phase4Logic.CAPTCHA_BLANK_VERIFY_MESSAGE)
                                // X3：拒收时复位 JS started 闩，避免 JS 闩与 Kotlin isBlank 谓词差异导致后续重拖被吞
                                try { wv.evaluateJavascript(Phase4Logic.CAPTCHA_RESET_JS_LATCH_SCRIPT, null) } catch (_: Exception) {}
                                shell?.rightButton?.visibility = View.VISIBLE
                            }
                            return@post
                        }
                        if (generation != currentGen || webView !== wv) {
                            // X1 兜底：stale 非空结果仅在 02 正常态提示；03 失败态（statusView==null）直接丢弃。
                            // inFailureState 取真实状态而非硬编码，谓词与早退守卫双保险（N3）。
                            if (Phase4Logic.shouldNotifyStaleCaptchaSuccess(inFailureState = statusView == null)) {
                                Log.w(TAG, "D1_STALE_SUCCESS gen=$currentGen current=$generation")
                                if (isDebugHookEnabled()) staleSuccessCountForTest++
                                setStatus(Phase4Logic.CAPTCHA_STALE_SUCCESS_MESSAGE)
                                if (isDebugHookEnabled()) Log.i(TAG, "D1_STALE_STATUS_APPLIED status=$lastStatusTextForTest")
                            }
                            return@post
                        }
                        finishedResult = true
                        val cb = onResult
                        closeInternal()
                        cb(param)
                    }
                }

                @JavascriptInterface
                fun onShowError(msg: String) {
                    mainHandler.post {
                        if (closed || generation != currentGen || finishedResult || statusView == null) return@post
                        Log.w(TAG, "D1_SHOW_ERROR gen=$currentGen msg=$msg")
                        setStatus(msg.ifBlank { Phase4Logic.CAPTCHA_SHOW_FAIL_MESSAGE })
                        shell?.rightButton?.visibility = View.VISIBLE
                    }
                }

                @JavascriptInterface
                fun onReady() {
                    mainHandler.post {
                        if (closed || generation != currentGen) return@post
                        Log.i(TAG, "D1_READY gen=$currentGen")
                        waitingScript = false
                        setStatus("滑块已就绪，请拖动完成验证")
                        shell?.rightButton?.visibility = View.VISIBLE
                    }
                }

                @JavascriptInterface
                fun onFail() {
                    mainHandler.post {
                        if (closed || generation != currentGen) return@post
                        setStatus("本次验证未通过，请重新拖动滑块或点击验证按钮")
                        shell?.rightButton?.visibility = View.VISIBLE
                    }
                }

                @JavascriptInterface
                fun onError(msg: String) {
                    mainHandler.post {
                        if (closed || generation != currentGen || finishedResult) return@post
                        Log.w(TAG, "D1_SCRIPT_ERROR gen=$currentGen msg=$msg")
                        enterFailure(msg.ifBlank { "滑块脚本加载或初始化失败，请检查网络后重试。" })
                    }
                }

                @JavascriptInterface
                fun onClose(reason: String) {
                    mainHandler.post {
                        if (closed || generation != currentGen || finishedResult) return@post
                        Log.i(TAG, "D1_CLOSE reason=$reason")
                        waitingScript = false
                        setStatus(Phase4Logic.captchaClosedStatusMessage(reason))
                        shell?.rightButton?.visibility = View.VISIBLE
                    }
                }
            }
            val bridgeInstance = Bridge()
            wv.addJavascriptInterface(bridgeInstance, "AndroidCaptcha")
            if (isDebugHookEnabled()) {
                val entry = DebugBridgeEntry(this@CaptchaSession) { action ->
                    mainHandler.post {
                        // N2：direct_* 直调生产 Bridge（不经 evaluateJavascript/webView 前置守卫），
                        // 用于 03 态（webView==null）实证生产桥守卫本身，而非 debug 分发守卫。
                        if (action.startsWith("direct_")) {
                            if (closed) return@post
                            Log.i(TAG, "D1_DEBUG_BRIDGE_DISPATCH action=$action gen=$currentGen")
                            when (action) {
                                "direct_fail" -> bridgeInstance.onFail()
                                "direct_close" -> bridgeInstance.onClose("userDismiss")
                                "direct_success" -> bridgeInstance.onSuccess("debug-direct-verify-param")
                                "direct_blank_success" -> bridgeInstance.onSuccess("")
                                "direct_error" -> bridgeInstance.onError("debug direct script error")
                            }
                            return@post
                        }
                        if (closed || generation != currentGen || webView !== wv) return@post
                        Log.i(TAG, "D1_DEBUG_BRIDGE_DISPATCH action=$action gen=$currentGen")
                        when (action) {
                            "fail" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onFail();", null)
                            "blank_success" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onSuccess('');", null)
                            "success" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onSuccess('debug-followup-verify-param');", null)
                            "error" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onError('debug injected script error');", null)
                            "close" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onClose('userDismiss');", null)
                            "show_error" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onShowError('滑块弹窗打开失败，请点击重试');", null)
                            "js_set_started_true" -> wv.evaluateJavascript("try{started=true;}catch(e){}", null)
                            // X1 确定性竞态：旧实例先调真实 onSuccess 把任务排到 mainHandler，紧接着同步 retryLoad() 递增 generation 并销毁旧 wv
                            // （mainHandler 不会被旧 wv.destroy 清空队列，旧闭包稍后执行时 generation != currentGen，走真实 stale 分支）
                            "race_stale_pair" -> {
                                bridgeInstance.onSuccess("stale-verify-param-in-flight")
                                retryLoad()
                            }
                            "force_real_enter_failure" -> enterFailure("debug 触发 enterFailure 验证守卫")
                        }
                    }
                }
                activeBridgeInvoker = entry
            }
            webView = wv
            (shell?.slotContainer?.findViewWithTag<View>("captcha_webview_slot") as? FrameLayout)?.let { holder ->
                holder.removeAllViews()
                holder.addView(
                    wv,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        context.dp(webViewHeightDp()),
                        Gravity.CENTER
                    )
                )
            }
            val rawHtml = try {
                context.assets.open(CAPTCHA_ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: Exception) {
                mainHandler.post {
                    if (!closed && !finishedResult && generation == currentGen) {
                        enterFailure("滑块页面资源读取失败，请重试。")
                    }
                }
                return
            }
            val p: ThemePalette = ThemeManager.current
            fun hex(colorInt: Int) = String.format(Locale.US, "#%06X", 0xFFFFFF and colorInt)
            val html = Phase4Logic.buildCaptchaHtmlDocument(
                rawHtml,
                brandHex = hex(p.brand),
                onBrandHex = hex(p.onBrand),
                bgHex = hex(p.surface),
                textHex = hex(p.textBody)
            )
            wv.loadDataWithBaseURL(CAPTCHA_BASE_URL, html, "text/html", "utf-8", null)
            injectThemeColors()
            mainHandler.removeCallbacks(timeoutRunnable)
            mainHandler.postDelayed(timeoutRunnable, 1000L)
        }

        private fun injectThemeColors() {
            val wv = webView ?: return
            if (closed) return
            val p: ThemePalette = ThemeManager.current
            val brand = String.format(Locale.US, "#%06X", 0xFFFFFF and p.brand)
            val onBrand = String.format(Locale.US, "#%06X", 0xFFFFFF and p.onBrand)
            val surface = String.format(Locale.US, "#%06X", 0xFFFFFF and p.surface)
            val text = String.format(Locale.US, "#%06X", 0xFFFFFF and p.textBody)
            wv.evaluateJavascript(
                "(function(){try{var r=document.documentElement;r.style.setProperty('--cap-brand','$brand');" +
                    "r.style.setProperty('--cap-on-brand','$onBrand');" +
                    "r.style.setProperty('--cap-bg','$surface');" +
                    "r.style.setProperty('--cap-text','$text');}catch(e){}})();",
                null
            )
        }

        private fun retryLoad() {
            if (closed) return
            val s = shell ?: return
            s.configureShell("安全验证", showCloseButton = false)
            renderNormalContent(s)
            createAndLoadWebView()
        }

        private fun enterFailure(message: String) {
            if (closed || finishedResult || statusView == null) return
            generation++
            waitingScript = false
            val s = shell ?: return
            s.configureShell("安全验证", showCloseButton = false)
            renderFailureContent(s, message)
            mainHandler.removeCallbacks(timeoutRunnable)
        }

        fun cancelAndClose() {
            if (closed) return
            closeInternal()
            onResult(null)
        }

        private fun closeInternal() {
            if (closed) return
            closed = true
            if (isDebugHookEnabled() && activeBridgeInvoker?.owner === this) activeBridgeInvoker = null
            mainHandler.removeCallbacks(timeoutRunnable)
            themeListener?.let { ThemeManager.removeOnPaletteChangedListener(it) }
            themeListener = null
            destroyWebView()
            modal.dismissAll(notifyCallback = false)
        }

        private fun destroyWebView() {
            if (isDebugHookEnabled() && activeBridgeInvoker?.owner === this) activeBridgeInvoker = null
            val wv = webView ?: return
            webView = null
            try { wv.stopLoading() } catch (_: Exception) {}
            try { wv.removeJavascriptInterface("AndroidCaptcha") } catch (_: Exception) {}
            try { wv.loadUrl("about:blank") } catch (_: Exception) {}
            try { (wv.parent as? android.view.ViewGroup)?.removeView(wv) } catch (_: Exception) {}
            try {
                wv.destroy()
            } catch (_: Exception) {
            } finally {
                if (isDebugHookEnabled()) lastDestroyedCountForTest++
            }
        }
    }
}
