package com.mora.widget

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val openSettings = intent.getBooleanExtra("open_settings", false)
        val url = if (openSettings) {
            "file:///android_asset/index.html#settings"
        } else {
            "file:///android_asset/index.html"
        }

        webView = WebView(this).apply {
            fitsSystemWindows = true
            setBackgroundColor(Color.parseColor("#0F1115"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            addJavascriptInterface(AndroidBridge(this@MainActivity), "AndroidBridge")
            webViewClient = WebViewClient()
            loadUrl(url)
        }

        setContentView(webView)
    }

    class AndroidBridge(private val context: Context) {
        private val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)

        @JavascriptInterface
        fun getHistory(): String = prefs.getString("chat_history", "[]") ?: "[]"

        @JavascriptInterface
        fun saveHistory(json: String) {
            prefs.edit().putString("chat_history", json).apply()
            MoraWidget.updateAllWidgets(context)
        }

        @JavascriptInterface
        fun saveApiKey(key: String) {
            prefs.edit().putString("gemini_api_key", key).apply()
        }
    }
}