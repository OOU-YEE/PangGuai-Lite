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
    private var activeBridgeInvoker: ((String) -> Unit)? = null

    private fun isDebugHookEnabled(): Boolean = BuildConfig.DEBUG

    /** 仅供同进程 debug 测试广播调用，用于验证 Bridge 回调分发；release 不触发。 */
    fun debugInvokeBridgeActionForTest(action: String) {
        if (!isDebugHookEnabled()) return
        activeBridgeInvoker?.invoke(action)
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
        }

        private fun webViewHeightDp(): Int {
            val screenHDp = context.resources.displayMetrics.heightPixels / context.resources.displayMetrics.density
            return (screenHDp * 0.38f).toInt().coerceIn(220, 380)
        }

        private fun renderFailureContent(s: ModalShellView, message: String) {
            destroyWebView()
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
                    wv.post {
                        if (closed || generation != currentGen || param.isBlank()) return@post
                        finishedResult = true
                        val cb = onResult
                        closeInternal()
                        cb(param)
                    }
                }

                @JavascriptInterface
                fun onReady() {
                    wv.post {
                        if (closed || generation != currentGen) return@post
                        Log.i(TAG, "D1_READY gen=$currentGen")
                        waitingScript = false
                        statusView?.text = "滑块已就绪，请拖动完成验证"
                    }
                }

                @JavascriptInterface
                fun onFail() {
                    wv.post {
                        if (closed || generation != currentGen) return@post
                        statusView?.text = "本次验证未通过，请重新拖动滑块或点击验证按钮"
                    }
                }

                @JavascriptInterface
                fun onError(msg: String) {
                    wv.post {
                        if (closed || generation != currentGen || finishedResult) return@post
                        Log.w(TAG, "D1_SCRIPT_ERROR gen=$currentGen msg=$msg")
                        enterFailure(msg.ifBlank { "滑块脚本加载或初始化失败，请检查网络后重试。" })
                    }
                }

                @JavascriptInterface
                fun onClose(reason: String) {
                    wv.post {
                        if (closed || generation != currentGen || finishedResult) return@post
                        Log.i(TAG, "D1_CLOSE reason=$reason")
                        waitingScript = false
                        statusView?.text = Phase4Logic.captchaClosedStatusMessage(reason)
                    }
                }
            }
            wv.addJavascriptInterface(Bridge(), "AndroidCaptcha")
            if (isDebugHookEnabled()) {
                activeBridgeInvoker = { action ->
                    mainHandler.post {
                        when (action) {
                            "fail" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onFail();", null)
                            "error" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onError('debug injected script error');", null)
                            "close" -> wv.evaluateJavascript("window.AndroidCaptcha && AndroidCaptcha.onClose('userDismiss');", null)
                        }
                    }
                }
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
            if (closed || finishedResult) return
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
            activeBridgeInvoker = null
            mainHandler.removeCallbacks(timeoutRunnable)
            themeListener?.let { ThemeManager.removeOnPaletteChangedListener(it) }
            themeListener = null
            destroyWebView()
            modal.dismissAll(notifyCallback = false)
        }

        private fun destroyWebView() {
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
