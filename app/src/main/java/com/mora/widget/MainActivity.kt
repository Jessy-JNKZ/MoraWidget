package com.mora.widget

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

private const val CUSTOM_URL = "https://mora.local/anim/"
private const val FILE_URL = "https://mora.local/file/"
private const val REQUEST_GIF = 1
private const val REQUEST_SPEECH = 3

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var root: FrameLayout
    private val picker = AttachmentPicker(this) { chosen ->
        if (chosen != null) {
            MoraStore.pendingAttachment(this)?.let { Attachments.discard(this, it) }
            MoraStore.setPendingAttachment(this, chosen)
        }
    }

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
        picker.restore(savedInstanceState)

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
            addJavascriptInterface(AndroidBridge(applicationContext, ::paintBars, ::pickGif, ::askNotifications, ::dictate, ::attach), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                // Sert les GIF importés sans donner à la page l'accès aux fichiers.
                override fun shouldInterceptRequest(
                    view: WebView, request: WebResourceRequest,
                ): WebResourceResponse? {
                    val url = request.url.toString()
                    if (url.startsWith(FILE_URL)) {
                        val file = Attachments.file(applicationContext, url.removePrefix(FILE_URL))
                            ?: return null
                        return WebResourceResponse("image/jpeg", null, file.inputStream())
                    }
                    if (!url.startsWith(CUSTOM_URL)) return null
                    val gif = CustomAnimations.gif(applicationContext, url.removePrefix(CUSTOM_URL))
                        ?: return null
                    return WebResourceResponse("image/gif", null, gif.inputStream())
                }
            }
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

    // Pour voir la notification et son bouton « Arrêter » pendant la lecture.
    private fun askNotifications() = runOnUiThread {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_GIF + 1)
        }
    }

    private fun attach() = runOnUiThread { picker.show() }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        picker.save(outState)
    }

    private fun dictate() = runOnUiThread { Speech.start(this, REQUEST_SPEECH) }

    private fun pickGif() = runOnUiThread {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/gif")
        startActivityForResult(intent, REQUEST_GIF)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (picker.onActivityResult(requestCode, resultCode, data)) return
        if (requestCode == REQUEST_SPEECH) {
            val spoken = Speech.result(resultCode, data) ?: return
            // Mora répond déjà : le texte va dans le champ au lieu d'être perdu.
            if (!MoraChat.send(this, spoken, fromWidget = false)) {
                webView.evaluateJavascript("dictated(${JSONObject.quote(spoken)})", null)
            }
            return
        }
        val uri = data?.data
        if (requestCode != REQUEST_GIF || resultCode != RESULT_OK || uri == null) return
        thread {
            val error = try {
                CustomAnimations.import(applicationContext, uri)
            } catch (_: Exception) {
                R.string.import_invalid
            }
            runOnUiThread {
                Toast.makeText(this, error ?: R.string.import_done, Toast.LENGTH_LONG).show()
                webView.evaluateJavascript("reloadAnimations()", null)
            }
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
        private val onImport: () -> Unit,
        private val onVoiceEnabled: () -> Unit,
        private val onDictate: () -> Unit,
        private val onAttach: () -> Unit,
    ) {

        @JavascriptInterface
        fun getHistory(): String = MoraStore.historyJson(context)

        @JavascriptInterface
        fun isThinking(): Boolean = MoraStore.isThinking(context)

        @JavascriptInterface
        fun sendMessage(text: String): Boolean {
            val attachment = MoraStore.pendingAttachment(context)
            if (text.isBlank() && attachment == null) return false
            val sent = MoraChat.send(context, text, fromWidget = false, attachment)
            if (sent) MoraStore.setPendingAttachment(context, null)
            return sent
        }

        @JavascriptInterface
        fun attach() = onAttach()

        @JavascriptInterface
        fun getPendingAttachment(): String =
            MoraStore.pendingAttachment(context)?.toJson()?.toString().orEmpty()

        @JavascriptInterface
        fun removePendingAttachment() {
            MoraStore.pendingAttachment(context)?.let { Attachments.discard(context, it) }
            MoraStore.setPendingAttachment(context, null)
        }

        /** Ouvre un fichier joint dans l'application du téléphone qui sait le lire. */
        @JavascriptInterface
        fun openAttachment(name: String, mime: String) {
            val file = Attachments.file(context, name) ?: return
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(Attachments.uri(context, file), mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
            }
        }

        @JavascriptInterface
        fun clearHistory() {
            MoraSpeaker.stop()
            MoraStore.clearHistory(context)
            MoraWidget.updateAllWidgets(context)
        }

        @JavascriptInterface
        fun getSettings(): String = JSONObject()
            .put("apiKey", MoraStore.apiKey(context))
            .put("systemPrompt", MoraStore.systemPrompt(context))
            .put("voices", JSONArray(GEMINI_VOICES))
            .put("voice", MoraStore.voice(context).let {
                JSONObject().put("enabled", it.enabled).put("name", it.name).put("style", it.style)
            })
            .put("animations", JSONArray().apply {
                BuiltInAnimation.entries.forEach { put(JSONObject().put("id", it.id)) }
                CustomAnimations.list(context).forEach {
                    put(JSONObject().put("id", it.id).put("name", it.name).put("custom", true))
                }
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
            settings.optJSONObject("voice")?.let {
                val voice = voiceFrom(it)
                MoraStore.setVoice(context, voice)
                if (voice.enabled) onVoiceEnabled() else MoraSpeaker.stop()
            }
            MoraWidget.updateAllWidgets(context)
        }

        @JavascriptInterface
        fun testVoice(apiKey: String, json: String) {
            val voice = voiceFrom(JSONObject(json))
            val sample = context.getString(R.string.welcome)
            thread { MoraSpeaker.speak(context, apiKey, sample, voice) }
        }

        private fun voiceFrom(json: JSONObject) =
            VoiceSettings(json.getBoolean("enabled"), json.getString("name"), json.getString("style"))

        @JavascriptInterface
        fun migrate(apiKey: String, systemPrompt: String) {
            if (MoraStore.apiKey(context).isEmpty()) MoraStore.setApiKey(context, apiKey)
            if (systemPrompt.isNotEmpty()) MoraStore.setSystemPrompt(context, systemPrompt)
        }

        @JavascriptInterface
        fun animationUrl(id: String): String =
            if (CustomAnimations.gif(context, id) != null) "$CUSTOM_URL$id"
            else "file:///android_asset/mora-${(BuiltInAnimation.find(id) ?: BuiltInAnimation.REPOS).id}.webp"

        @JavascriptInterface
        fun dictate() = onDictate()

        @JavascriptInterface
        fun importAnimation() = onImport()

        @JavascriptInterface
        fun deleteAnimation(id: String) {
            CustomAnimations.delete(context, id)
            MoraWidget.updateAllWidgets(context)
        }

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
