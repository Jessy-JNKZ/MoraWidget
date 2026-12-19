package com.mora.widget

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Gemini TTS rend un WAV ; certains modèles rendent du PCM brut, qu'on enveloppe. */
object Wav {
    private const val RATE = 24_000

    fun ensureHeader(audio: ByteArray): ByteArray {
        if (audio.size >= 4 && String(audio, 0, 4, Charsets.US_ASCII) == "RIFF") return audio
        // PCM 16 bits mono à 24 kHz.
        return ByteBuffer.allocate(44 + audio.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + audio.size).put("WAVE".toByteArray())
            .put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(audio.size).put(audio)
            .array()
    }
}
