package com.mora.widget

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"

    private const val TTS_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash-lite-tts:generateContent"

    data class Answer(val text: String, val emotion: Slot)

    class ApiException(val code: Int) : IOException("HTTP $code")

    /** Appel bloquant : à lancer hors du thread principal. */
    fun generate(context: Context, apiKey: String, systemPrompt: String, messages: List<ChatMessage>): Answer {
        // Un seul fichier par requête, le plus récent : il reste disponible pour les questions suivantes.
        val attached = messages.lastOrNull { it.attachment != null }
        val payload = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", textParts(systemPrompt)))
            .put("generationConfig", emotionSchema())
            .put("contents", JSONArray().apply {
                messages.forEach {
                    put(
                        JSONObject()
                            .put("role", if (it.isUser) "user" else "model")
                            .put("parts", messageParts(context, it, it === attached))
                    )
                }
            })

        val text = JSONObject(post(ENDPOINT, apiKey, payload, readTimeout = if (attached == null) 20_000 else 60_000))
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0)
            .getString("text")
            .trim()
        return parseAnswer(text)
    }

    /** Retourne un fichier WAV. Appel bloquant. */
    fun speak(apiKey: String, text: String, voice: String, style: String): ByteArray {
        val part = JSONObject().put("text", text)
        if (style.isNotBlank()) part.put("speech_metadata", JSONObject().put("style", style))
        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(part))))
            .put(
                "generationConfig", JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("voice", voice)))
            )

        val data = JSONObject(post(TTS_ENDPOINT, apiKey, payload, readTimeout = 60_000))
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0)
            .getJSONObject("inlineData")
            .getString("data")
        return Wav.ensureHeader(Base64.decode(data, Base64.DEFAULT))
    }

    private fun post(url: String, apiKey: String, payload: JSONObject, readTimeout: Int): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = readTimeout
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }

            val code = connection.responseCode
            if (code !in 200..299) throw ApiException(code)
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseAnswer(text: String): Answer = try {
        val json = JSONObject(text)
        Answer(json.getString("reply").trim(), Slot.find(json.optString("emotion")) ?: Slot.NEUTRE)
    } catch (_: JSONException) {
        Answer(text, Slot.NEUTRE)
    }

    private fun emotionSchema(): JSONObject {
        val string = JSONObject().put("type", "STRING")
        val emotion = JSONObject().put("type", "STRING")
            .put("enum", JSONArray(Slot.emotions.map { it.id }))
        return JSONObject()
            .put("responseMimeType", "application/json")
            .put(
                "responseSchema", JSONObject()
                    .put("type", "OBJECT")
                    .put("properties", JSONObject().put("reply", string).put("emotion", emotion))
                    .put("required", JSONArray().put("reply").put("emotion"))
            )
    }

    private fun messageParts(context: Context, message: ChatMessage, withFile: Boolean): JSONArray {
        val parts = JSONArray()
        val attachment = message.attachment
        if (attachment != null) {
            val file = if (withFile) Attachments.file(context, attachment.file) else null
            parts.put(
                if (file == null) JSONObject().put("text", "[${attachment.name}]")
                else JSONObject().put(
                    "inline_data", JSONObject()
                        .put("mime_type", attachment.mime)
                        .put("data", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                )
            )
        }
        if (message.text.isNotEmpty()) parts.put(JSONObject().put("text", message.text))
        return parts
    }

    private fun textParts(text: String) = JSONArray().put(JSONObject().put("text", text))
}
