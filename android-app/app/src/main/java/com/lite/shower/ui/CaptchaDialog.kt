package com.lite.shower.ui

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat

object CaptchaDialog {
    @SuppressLint("SetJavaScriptEnabled")
    fun show(context: Context, onResult: (String?) -> Unit) {
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
        webView.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: android.webkit.WebResourceRequest) =
                assetLoader.shouldInterceptRequest(request.url)
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle("阿里云滑块验证")
            .setView(webView)
            .setNegativeButton("取消") { d, _ ->
                webView.destroy()
                onResult(null)
            }
            .setCancelable(false)
            .create()

        class Bridge {
            @JavascriptInterface
            fun onSuccess(param: String) {
                webView.post {
                    if (dialog.isShowing) dialog.dismiss()
                    webView.destroy()
                    onResult(param)
                }
            }
        }
        webView.addJavascriptInterface(Bridge(), "AndroidCaptcha")
        dialog.setOnDismissListener {
            try { webView.destroy() } catch (_: Exception) {}
        }
        dialog.show()
        webView.loadUrl("https://appassets.androidplatform.net/assets/captcha.html")
    }
}