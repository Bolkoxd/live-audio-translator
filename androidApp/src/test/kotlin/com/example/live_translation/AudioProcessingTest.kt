package com.example.live_translation

import com.example.live_translation.engine.audio.AudioVadChunker
import com.example.live_translation.engine.audio.WavEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioProcessingTest {

    @Test
    fun wavEncoderWritesValidRiffHeader() {
        val pcm = ByteArray(3200) { 0x10 }
        val wav = WavEncoder.encodePcm16MonoToWav(pcm, sampleRate = 16_000)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals("fmt ", String(wav.copyOfRange(12, 16), Charsets.US_ASCII))
        assertEquals("data", String(wav.copyOfRange(36, 40), Charsets.US_ASCII))

        val bb = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcm.size, bb.getInt(4))
        assertEquals(16_000, bb.getInt(24))
        assertEquals(pcm.size, bb.getInt(40))
    }

    @Test
    fun vadChunkerEmitsWavAfterSpeechAndSilence() {
        val chunker = AudioVadChunker(sampleRate = 16_000, sensitivity = 0.5f, maxChunkDurationSec = 5.0f)

        // 200ms frame = 6400 bytes at 16kHz 16-bit mono
        val loudFrame = createConstantPcmFrame(bytes = 6400, sampleValue = 5000)
        val silentFrame = ByteArray(6400)

        var now = 1_000L
        // Feed 600ms of speech (3 frames)
        repeat(3) {
            assertNull(chunker.feed(loudFrame, loudFrame.size, now))
            now += 200L
        }

        // Feed 800ms of silence (4 frames) -> should emit WAV after hangover (>= 650ms)
        var emitted: ByteArray? = null
        repeat(4) {
            val res = chunker.feed(silentFrame, silentFrame.size, now)
            if (res != null) emitted = res
            now += 200L
        }

        assertNotNull(emitted)
        assertTrue(emitted!!.size > 44)
        assertEquals("RIFF", String(emitted!!.copyOfRange(0, 4), Charsets.US_ASCII))
    }

    @Test
    fun vadChunkerIgnoresPureSilence() {
        val chunker = AudioVadChunker(sampleRate = 16_000, sensitivity = 0.5f, maxChunkDurationSec = 5.0f)
        val silentFrame = ByteArray(6400)
        var now = 1_000L
        repeat(10) {
            assertNull(chunker.feed(silentFrame, silentFrame.size, now))
            now += 200L
        }
        assertNull(chunker.flushPending())
    }

    private fun createConstantPcmFrame(bytes: Int, sampleValue: Short): ByteArray {
        val out = ByteArray(bytes)
        val lo = (sampleValue.toInt() and 0xFF).toByte()
        val hi = ((sampleValue.toInt() shr 8) and 0xFF).toByte()
        var i = 0
        while (i + 1 < bytes) {
            out[i] = lo
            out[i + 1] = hi
            i += 2
        }
        return out
    }
}
