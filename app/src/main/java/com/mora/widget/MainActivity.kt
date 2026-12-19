package com.mora.widget

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var root: FrameLayout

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
            addJavascriptInterface(AndroidBridge(applicationContext, ::paintBars), "AndroidBridge")
            webViewClient = WebViewClient()
            loadUrl(url)
        }

        // Android 15+ dessine sous les barres système : on réserve leur place
        // (et celle du clavier) autour de la WebView.
        root = FrameLayout(this).apply {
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

    // Les barres système prennent la couleur du thème choisi dans la page.
    private fun paintBars(color: Int, light: Boolean) = runOnUiThread {
        root.setBackgroundColor(color)
        webView.setBackgroundColor(color)
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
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

    class AndroidBridge(
        private val context: Context,
        private val onBars: (Int, Boolean) -> Unit,
    ) {

        @JavascriptInterface
        fun getHistory(): String = MoraStore.historyJson(context)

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
            .put("animations", JSONArray().apply {
                BuiltInAnimation.entries.forEach { put(JSONObject().put("id", it.id)) }
            })
            .put("slots", JSONArray().apply {
                Slot.entries.forEach { put(JSONObject().put("id", it.id).put("fallback", it.fallback.id)) }
            })
            .toString()

        @JavascriptInterface
        fun getAppearance(): String = Appearance.json(context)

        @JavascriptInterface
        fun saveSettings(json: String) {
            val settings = JSONObject(json)
            MoraStore.setApiKey(context, settings.getString("apiKey"))
            MoraStore.setSystemPrompt(context, settings.getString("systemPrompt"))
            Appearance.save(context, settings.getJSONObject("appearance"))
            MoraWidget.updateAllWidgets(context)
        }

        @JavascriptInterface
        fun migrate(apiKey: String, systemPrompt: String) {
            if (MoraStore.apiKey(context).isEmpty()) MoraStore.setApiKey(context, apiKey)
            if (systemPrompt.isNotEmpty()) MoraStore.setSystemPrompt(context, systemPrompt)
        }

        @JavascriptInterface
        fun animationUrl(id: String): String =
            "file:///android_asset/mora-${(BuiltInAnimation.find(id) ?: BuiltInAnimation.IDLE).id}.gif"

        /** Animation de l'en-tête : celle de la situation demandée, sinon l'actuelle. */
        @JavascriptInterface
        fun avatarUrl(slotId: String): String {
            val slot = Slot.find(slotId) ?: MoraStore.slot(context)
            return animationUrl(Appearance.widget(context).animationId(slot))
        }

        @JavascriptInterface
        fun isNight(): Boolean = context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

        @JavascriptInterface
        fun setBarsColor(color: String, light: Boolean) = onBars(color.toColorInt(), light)
    }
}
