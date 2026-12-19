package com.mora.widget

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

data class ChatMessage(
    val role: String,
    val text: String,
    val isError: Boolean = false,
    val attachment: Attachment? = null,
) {
    val isUser get() = role == ROLE_USER

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MORA = "mora"
    }
}

/** Unique point d'accès aux données partagées entre l'app et le widget. */
object MoraStore {
    private const val PREFS = "mora_prefs"
    private const val SECRETS = "mora_secrets"

    private const val KEY_HISTORY = "chat_history"
    private const val KEY_MODE = "widget_mode"
    private const val KEY_SLOT = "current_slot"
    private const val KEY_WAKE_UNTIL = "wake_until"
    private const val KEY_THINKING_ID = "thinking_id"
    private const val KEY_API = "gemini_api_key"
    private const val KEY_PROMPT = "system_prompt"

    private const val MAX_HISTORY = 100

    /** Au-delà, une requête est considérée comme perdue et l'anneau disparaît. */
    const val THINKING_TIMEOUT_MS = 90_000L

    // Anciens textes par défaut, parfois enregistrés tels quels : on les ignore
    // pour que la personnalité suive la langue du téléphone.
    private val OLD_DEFAULT_STARTS = listOf(
        "Tu es Mora, une assistante virtuelle gaming/ops.",
        "Tu es Mora, une assistante et compagne virtuelle inspirée de l'archétype gaming/ops.",
        "You are Mora, a virtual assistant and companion inspired by",
    )

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Historique ---

    @Synchronized
    fun history(context: Context): List<ChatMessage> = try {
        val array = JSONArray(historyJson(context))
        List(array.length()) { i ->
            val item = array.getJSONObject(i)
            ChatMessage(
                role = item.optString("role", ChatMessage.ROLE_MORA),
                text = item.optString("text").trim(),
                isError = item.optBoolean("error"),
                attachment = Attachment.from(item.optJSONObject("attachment")),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun historyJson(context: Context): String = prefs(context).getString(KEY_HISTORY, "[]") ?: "[]"

    @Synchronized
    fun append(context: Context, message: ChatMessage) {
        val array = JSONArray()
        val kept = (history(context) + message).takeLast(MAX_HISTORY)
        Attachments.prune(context, kept.mapNotNull { it.attachment?.file }.toSet())
        kept.forEach {
            val item = JSONObject().put("role", it.role).put("text", it.text)
            if (it.isError) item.put("error", true)
            it.attachment?.let { a -> item.put("attachment", a.toJson()) }
            array.put(item)
        }
        prefs(context).edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    /** Efface la conversation et abandonne la requête en cours. */
    @Synchronized
    fun clearHistory(context: Context) {
        if (thinkingId(context) != 0L) setSlot(context, Slot.REST)
        Attachments.prune(context, emptySet())
        prefs(context).edit().remove(KEY_HISTORY).remove(KEY_THINKING_ID).apply()
    }

    // --- État du widget ---

    fun mode(context: Context) = prefs(context).getInt(KEY_MODE, MoraWidget.MODE_SPLIT)

    fun setMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_MODE, mode).apply()
    }

    /** Le réveil ne dure qu'un passage : ensuite Mora est au repos. */
    fun slot(context: Context): Slot {
        val slot = Slot.find(prefs(context).getString(KEY_SLOT, null)) ?: Slot.REST
        if (slot != Slot.WAKING) return slot
        // Hors de cet intervalle : réveil fini, ou téléphone redémarré depuis.
        val left = prefs(context).getLong(KEY_WAKE_UNTIL, 0L) - SystemClock.elapsedRealtime()
        return if (left in 1..MoraWidget.MAX_WAKING_MS) Slot.WAKING else Slot.REST
    }

    fun setSlot(context: Context, slot: Slot) {
        val editor = prefs(context).edit().putString(KEY_SLOT, slot.id)
        if (slot == Slot.WAKING) {
            editor.putLong(KEY_WAKE_UNTIL, SystemClock.elapsedRealtime() + MoraWidget.wakingMs(context))
        }
        editor.apply()
    }

    // --- Requête en cours ---

    fun thinkingId(context: Context) = prefs(context).getLong(KEY_THINKING_ID, 0L)

    fun isThinking(context: Context): Boolean {
        val age = System.currentTimeMillis() - thinkingId(context)
        return age in 0 until THINKING_TIMEOUT_MS
    }

    fun setThinkingId(context: Context, id: Long) {
        prefs(context).edit().putLong(KEY_THINKING_ID, id).apply()
    }

    // --- Pièce jointe choisie dans l'app, pas encore envoyée ---

    fun pendingAttachment(context: Context): Attachment? = prefs(context).getString("pending_attachment", null)
        ?.let { Attachment.from(JSONObject(it)) }

    fun setPendingAttachment(context: Context, attachment: Attachment?) {
        prefs(context).edit().putString("pending_attachment", attachment?.toJson()?.toString()).apply()
    }

    // --- Paramètres ---

    /** La clé est dans un fichier à part, exclu des sauvegardes. */
    fun apiKey(context: Context): String {
        val secrets = context.applicationContext.getSharedPreferences(SECRETS, Context.MODE_PRIVATE)
        // Migration depuis la v1.0, qui la rangeait avec le reste.
        prefs(context).getString(KEY_API, null)?.let { old ->
            secrets.edit().putString(KEY_API, old).apply()
            prefs(context).edit().remove(KEY_API).apply()
        }
        return secrets.getString(KEY_API, "")?.trim().orEmpty()
    }

    fun setApiKey(context: Context, key: String) {
        prefs(context).edit().remove(KEY_API).apply()
        context.applicationContext.getSharedPreferences(SECRETS, Context.MODE_PRIVATE)
            .edit().putString(KEY_API, key.trim()).apply()
    }

    fun voice(context: Context) = prefs(context).run {
        VoiceSettings(
            enabled = getBoolean("voice_enabled", false),
            name = getString("voice_name", null) ?: GEMINI_VOICES.first(),
            style = getString("voice_style", "").orEmpty(),
        )
    }

    fun setVoice(context: Context, voice: VoiceSettings) {
        prefs(context).edit()
            .putBoolean("voice_enabled", voice.enabled)
            .putString("voice_name", voice.name)
            .putString("voice_style", voice.style)
            .apply()
    }

    fun systemPrompt(context: Context): String =
        prefs(context).getString(KEY_PROMPT, null)?.takeIf { isCustomPrompt(context, it) }
            ?: context.getString(R.string.default_prompt)

    fun setSystemPrompt(context: Context, prompt: String) {
        val value = prompt.trim()
        prefs(context).edit().apply {
            if (isCustomPrompt(context, value)) putString(KEY_PROMPT, value) else remove(KEY_PROMPT)
        }.apply()
    }

    private fun isCustomPrompt(context: Context, prompt: String) =
        prompt.isNotBlank() && prompt != context.getString(R.string.default_prompt) &&
            OLD_DEFAULT_STARTS.none { prompt.startsWith(it) && prompt.length < 260 }
}
