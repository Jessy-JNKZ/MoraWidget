package com.mora.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.RemoteViews
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class InputActivity : Activity() {

    private val systemPrompt = """
        Tu es Mora, une assistante et compagne virtuelle inspirée de l'archétype gaming/ops.
        Adresse toujours l'utilisateur par "Commander" (jamais de vouvoiement).
        Réponds en français, de manière concise et directe (2 à 3 phrases max) pour tenir dans un widget.
    """.trimIndent()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        setContentView(R.layout.activity_input)

        val rootView = findViewById<View>(R.id.input_overlay_root)
        val input = findViewById<EditText>(R.id.quick_input)
        val sendBtn = findViewById<TextView>(R.id.quick_send)

        // Ferme la barre dès que le clavier est masqué + la place exactement au-dessus du clavier
        var keyboardWasVisible = false
        val extraMarginPx = (8 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val isKeyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime())

            val bottomPadding = if (isKeyboardVisible) {
                imeInsets.bottom + extraMarginPx
            } else {
                navInsets.bottom + extraMarginPx
            }

            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, bottomPadding)

            if (isKeyboardVisible) {
                keyboardWasVisible = true
            } else if (keyboardWasVisible) {
                finish()
            }
            insets
        }

        // Ferme aussi si tu tapes dans la zone grisée au-dessus
        rootView.setOnClickListener { finish() }

        input.requestFocus()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)

        val sendAction = {
            val message = input.text.toString().trim()
            if (message.isNotEmpty()) {
                val prefs = applicationContext.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putInt("widget_mode", MoraWidget.MODE_SPLIT)
                    .putBoolean("is_thinking", true)
                    .apply()
                MoraWidget.cancelIdleReset(applicationContext)

                appendToHistory(applicationContext, "user", message)
                updateWidgetAvatar(applicationContext, "travail")
                MoraWidget.updateAllWidgets(applicationContext)

                callGeminiInBackground(applicationContext, message)
            }
            finish()
        }

        sendBtn.setOnClickListener { sendAction() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendAction()
                true
            } else false
        }
    }

    private fun appendToHistory(context: Context, role: String, text: String) {
        val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)
        val currentJson = prefs.getString("chat_history", "[]") ?: "[]"
        val arr = try {
            JSONArray(currentJson)
        } catch (_: Exception) {
            JSONArray()
        }
        val entry = JSONObject().apply {
            put("role", role)
            put("text", text)
        }
        arr.put(entry)
        prefs.edit().putString("chat_history", arr.toString()).apply()
    }

    private fun callGeminiInBackground(context: Context, userText: String) {
        thread {
            val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)
            val apiKey = prefs.getString("gemini_api_key", "")?.trim().orEmpty()

            if (apiKey.isBlank()) {
                finishThinking(context, "Clé API manquante, Commander. Enregistre-la dans les paramètres (⚙).", "idle")
                return@thread
            }

            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 20000
                }

                val payload = JSONObject().apply {
                    put("systemInstruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                    })
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", userText)))
                    }))
                }

                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val responseText = stream.bufferedReader().use { it.readText() }

                if (code !in 200..299) {
                    finishThinking(context, "Erreur API ($code), Commander.", "idle")
                    return@thread
                }

                val json = JSONObject(responseText)
                val answer = json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()

                finishThinking(context, answer, "celebration")
            } catch (e: Exception) {
                finishThinking(context, "Erreur réseau : ${e.message}", "idle")
            }
        }
    }

    private fun finishThinking(context: Context, replyText: String, avatarName: String) {
        val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)
        appendToHistory(context, "mora", replyText)
        prefs.edit().putBoolean("is_thinking", false).apply()
        updateWidgetAvatar(context, avatarName)
        MoraWidget.updateAllWidgets(context)
        MoraWidget.scheduleIdleReset(context)
    }

    private fun updateWidgetAvatar(context: Context, avatarName: String) {
        val prefs = context.getSharedPreferences("mora_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("current_avatar_name", avatarName).apply()
        val resId = MoraWidget.resolveAvatarRes(avatarName)
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, MoraWidget::class.java))
        val softBitmap = MoraWidget.createSoftEdgeBitmap(context, resId)
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.mora_widget).apply {
                setImageViewBitmap(R.id.mora_widget_avatar, softBitmap)
            }
            manager.partiallyUpdateAppWidget(id, views)
        }
    }
}