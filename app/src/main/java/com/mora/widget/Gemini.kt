package com.mora.widget

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"

    data class Answer(val text: String, val emotion: Slot)

    class ApiException(val code: Int) : IOException("HTTP $code")

    /** Appel bloquant : à lancer hors du thread principal. */
    fun generate(apiKey: String, systemPrompt: String, messages: List<ChatMessage>): Answer {
        val payload = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", textParts(systemPrompt)))
            .put("generationConfig", emotionSchema())
            .put("contents", JSONArray().apply {
                messages.forEach {
                    put(
                        JSONObject()
                            .put("role", if (it.isUser) "user" else "model")
                            .put("parts", textParts(it.text))
                    )
                }
            })

        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            connection.doOutput = true
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }

            val code = connection.responseCode
            if (code !in 200..299) throw ApiException(code)

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val text = JSONObject(body)
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0)
                .getString("text")
                .trim()
            return parseAnswer(text)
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

    private fun textParts(text: String) = JSONArray().put(JSONObject().put("text", text))
}
