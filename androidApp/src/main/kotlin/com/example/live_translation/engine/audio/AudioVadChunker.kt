package com.example.live_translation.engine.audio

import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * Voice-activity chunker for 16 kHz, 16-bit mono PCM audio.
 * Collects speech segments with a small pre-roll and emits complete WAV buffers
 * on silence pauses or when maxChunkMs is reached.
 */
class AudioVadChunker(
    private val sampleRate: Int = 16_000,
    sensitivity: Float = 0.5f,
    maxChunkDurationSec: Float = 5.5f
) {
    private val bytesPerMs = (sampleRate * 2) / 1000 // 32 bytes/ms at 16kHz 16-bit mono
    private val preRollMaxBytes = 320 * bytesPerMs
    private val minSpeechBytes = 400 * bytesPerMs
    private val silenceHangoverMs = 650L
    private val maxChunkBytes = (maxChunkDurationSec * 1000f).toInt().coerceIn(2000, 12000) * bytesPerMs

    // Higher sensitivity -> lower RMS threshold
    private val rmsThreshold: Double = 0.032 - (sensitivity.coerceIn(0.1f, 0.95f) * 0.026)

    private val preRollBuffer = ArrayDeque<ByteArray>()
    private var preRollBytesCount = 0

    private var speechBuffer = ByteArrayOutputStream()
    private var isSpeaking = false
    private var lastSpeechTimeMs = 0L

    fun feed(pcmBytes: ByteArray, length: Int, nowMs: Long = System.currentTimeMillis()): ByteArray? {
        if (length <= 1) return null
        val chunk = pcmBytes.copyOf(length)
        val rms = computeRawRms(chunk)
        val hasVoice = rms >= rmsThreshold

        if (!isSpeaking) {
            if (hasVoice) {
                isSpeaking = true
                lastSpeechTimeMs = nowMs
                speechBuffer.reset()
                while (preRollBuffer.isNotEmpty()) {
                    speechBuffer.write(preRollBuffer.removeFirst())
                }
                preRollBytesCount = 0
                speechBuffer.write(chunk)
            } else {
                appendPreRoll(chunk)
            }
            return null
        }

        // Currently in a speech segment
        speechBuffer.write(chunk)
        if (hasVoice) {
            lastSpeechTimeMs = nowMs
        }

        val elapsedSilenceMs = nowMs - lastSpeechTimeMs
        val currentSize = speechBuffer.size()

        if (currentSize >= maxChunkBytes) {
            return flushSpeech(keepSpeaking = hasVoice, nowMs = nowMs)
        }

        if (!hasVoice && elapsedSilenceMs >= silenceHangoverMs) {
            return if (currentSize >= minSpeechBytes) {
                flushSpeech(keepSpeaking = false, nowMs = nowMs)
            } else {
                resetSpeech()
                null
            }
        }

        return null
    }

    fun flushPending(): ByteArray? {
        if (!isSpeaking || speechBuffer.size() < minSpeechBytes) {
            resetSpeech()
            return null
        }
        return flushSpeech(keepSpeaking = false, nowMs = System.currentTimeMillis())
    }

    fun reset() {
        preRollBuffer.clear()
        preRollBytesCount = 0
        resetSpeech()
    }

    private fun resetSpeech() {
        speechBuffer.reset()
        isSpeaking = false
        lastSpeechTimeMs = 0L
    }

    private fun flushSpeech(keepSpeaking: Boolean, nowMs: Long): ByteArray {
        val pcm = speechBuffer.toByteArray()
        speechBuffer.reset()
        isSpeaking = keepSpeaking
        lastSpeechTimeMs = if (keepSpeaking) nowMs else 0L
        return WavEncoder.encodePcm16MonoToWav(pcm, sampleRate = sampleRate)
    }

    private fun appendPreRoll(chunk: ByteArray) {
        preRollBuffer.addLast(chunk)
        preRollBytesCount += chunk.size
        while (preRollBytesCount > preRollMaxBytes && preRollBuffer.isNotEmpty()) {
            val removed = preRollBuffer.removeFirst()
            preRollBytesCount -= removed.size
        }
    }

    private fun computeRawRms(pcmBytes: ByteArray): Double {
        var sum = 0.0
        val samples = pcmBytes.size / 2
        if (samples == 0) return 0.0
        var i = 0
        while (i + 1 < pcmBytes.size) {
            val lo = pcmBytes[i].toInt() and 0xFF
            val hi = pcmBytes[i + 1].toInt()
            val sample = ((hi shl 8) or lo) / 32768.0
            sum += sample * sample
            i += 2
        }
        return sqrt(sum / samples)
    }
}
