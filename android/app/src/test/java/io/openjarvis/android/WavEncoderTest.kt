package io.openjarvis.android

import io.openjarvis.android.voice.WavEncoder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavEncoderTest {

    @Test
    fun encodesValidRiffWaveHeader() {
        val pcm = ByteArray(320) { 0x01 }
        val wav = WavEncoder.encodePcm16Mono(pcm, sampleRate = 16_000)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcm.size, buf.getInt(4))
        assertEquals(1.toShort(), buf.getShort(20)) // PCM format
        assertEquals(1.toShort(), buf.getShort(22)) // mono
        assertEquals(16_000, buf.getInt(24))
        assertEquals(32_000, buf.getInt(28)) // byteRate
        assertEquals(16.toShort(), buf.getShort(34)) // bitsPerSample
        assertEquals(pcm.size, buf.getInt(40))
    }
}
