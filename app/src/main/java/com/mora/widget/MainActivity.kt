package com.mora.widget

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject

class MainActivity : Activity() {

    private lateinit var webView: WebView

    private val refresh = Runnable { webView.evaluateJavascript("refresh()", null) }

    // Le widget et le job écrivent dans les préférences : l'écran suit.
    // La référence est conservée ici car SharedPreferences n'en garde qu'une faible.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        webView.removeCallbacks(refresh)
        webView.post(refresh)
    }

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
            setBackgroundColor("#0F1115".toColorInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(AndroidBridge(applicationContext), "AndroidBridge")
            webViewClient = WebViewClient()
            loadUrl(url)
        }

        // Android 15+ dessine sous les barres système : on réserve leur place
        // (et celle du clavier) autour de la WebView.
        val root = FrameLayout(this).apply {
            setBackgroundColor("#0F1115".toColorInt())
            addView(webView)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        MoraStore.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        refresh.run()
    }

    override fun onStop() {
        MoraStore.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onStop()
    }

    class AndroidBridge(private val context: Context) {

        @JavascriptInterface
        fun getHistory(): String = MoraStore.historyJson(context)

        @JavascriptInterface
        fun getAvatar(): String =
            if (MoraStore.isThinking(context)) "travail"
            else MoraStore.avatar(context).takeIf { it != "travail" } ?: "idle"

        @JavascriptInterface
        fun isThinking(): Boolean = MoraStore.isThinking(context)

        @JavascriptInterface
        fun sendMessage(text: String): Boolean = MoraChat.send(context, text, fromWidget = false)

        @JavascriptInterface
        fun clearHistory() {
            MoraStore.clearHistory(context)
            MoraWidget.updateAllWidgets(context)
        }

        @JavascriptInterface
        fun getSettings(): String = JSONObject()
            .put("apiKey", MoraStore.apiKey(context))
            .put("systemPrompt", MoraStore.systemPrompt(context))
            .toString()

        @JavascriptInterface
        fun saveSettings(apiKey: String, systemPrompt: String) {
            MoraStore.setApiKey(context, apiKey)
            MoraStore.setSystemPrompt(context, systemPrompt)
        }
    }
}
