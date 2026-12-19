package com.mora.widget

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class WavTest {
    @Test
    fun rawPcmGetsAHeader() {
        val wav = Wav.ensureHeader(byteArrayOf(1, 2, 3, 4))
        assertEquals(48, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), wav.copyOfRange(44, 48))
    }

    @Test
    fun wavIsLeftUntouched() {
        val wav = Wav.ensureHeader(byteArrayOf(1, 2))
        assertArrayEquals(wav, Wav.ensureHeader(wav))
    }
}
