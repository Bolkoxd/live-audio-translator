package com.example.live_translation.state

import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.model.CaptureStatus
import com.example.live_translation.model.EngineMode
import com.example.live_translation.model.LiveTranslationState
import com.example.live_translation.model.ModelDownloadState
import com.example.live_translation.model.SubtitleEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

object LiveTranslationStateHolder {

    private const val MAX_HISTORY_SIZE = 200
    private val entryIdGenerator = AtomicLong(1L)

    private val _state = MutableStateFlow(LiveTranslationState())
    val state: StateFlow<LiveTranslationState> = _state.asStateFlow()

    fun setServiceStarting(audioSource: AudioSourceMode, engine: EngineMode) {
        _state.update {
            it.copy(
                isServiceRunning = true,
                isPaused = false,
                status = CaptureStatus.STARTING,
                activeAudioSource = audioSource,
                activeEngine = engine,
                errorMessage = null
            )
        }
    }

    fun setListening(audioSource: AudioSourceMode, engine: EngineMode) {
        _state.update {
            it.copy(
                isServiceRunning = true,
                isPaused = false,
                status = CaptureStatus.LISTENING,
                activeAudioSource = audioSource,
                activeEngine = engine,
                errorMessage = null
            )
        }
    }

    fun setTranslating() {
        _state.update {
            if (!it.isServiceRunning || it.isPaused) it
            else it.copy(status = CaptureStatus.TRANSLATING)
        }
    }

    fun setPaused(paused: Boolean) {
        _state.update {
            if (!it.isServiceRunning) it
            else it.copy(
                isPaused = paused,
                status = if (paused) CaptureStatus.PAUSED else CaptureStatus.LISTENING,
                audioLevel = if (paused) 0f else it.audioLevel
            )
        }
    }

    fun setStopped() {
        _state.update {
            it.copy(
                isServiceRunning = false,
                isPaused = false,
                status = CaptureStatus.STOPPED,
                audioLevel = 0f,
                isPartial = false
            )
        }
    }

    fun setError(message: String, keepRunning: Boolean = true) {
        _state.update {
            it.copy(
                isServiceRunning = keepRunning && it.isServiceRunning,
                status = if (keepRunning && it.isServiceRunning) CaptureStatus.ERROR else CaptureStatus.STOPPED,
                errorMessage = message
            )
        }
    }

    fun clearError() {
        _state.update {
            it.copy(
                errorMessage = null,
                status = when {
                    !it.isServiceRunning -> CaptureStatus.STOPPED
                    it.isPaused -> CaptureStatus.PAUSED
                    else -> CaptureStatus.LISTENING
                }
            )
        }
    }

    fun updateAudioLevel(level: Float) {
        _state.update {
            if (it.isPaused || !it.isServiceRunning) it
            else it.copy(audioLevel = level.coerceIn(0f, 1f))
        }
    }

    fun updatePartial(sourceText: String, translatedText: String? = null) {
        _state.update { current ->
            current.copy(
                currentSourceText = sourceText,
                currentTranslatedText = translatedText ?: current.currentTranslatedText,
                isPartial = true,
                errorMessage = null
            )
        }
    }

    fun commitFinalEntry(sourceText: String, translatedText: String) {
        val cleanSource = sourceText.trim()
        val cleanTranslated = translatedText.trim()
        if (cleanSource.isEmpty() && cleanTranslated.isEmpty()) return

        val entry = SubtitleEntry(
            id = entryIdGenerator.getAndIncrement(),
            sourceText = cleanSource,
            translatedText = cleanTranslated,
            timestampMs = System.currentTimeMillis()
        )
        _state.update { current ->
            val previous = if (current.currentSourceText.isNotBlank() && !current.isPartial) {
                SubtitleEntry(
                    id = entry.id - 1,
                    sourceText = current.currentSourceText,
                    translatedText = current.currentTranslatedText,
                    timestampMs = entry.timestampMs
                )
            } else {
                current.history.firstOrNull()
            }
            val updatedHistory = (listOf(entry) + current.history).take(MAX_HISTORY_SIZE)
            current.copy(
                currentSourceText = cleanSource,
                currentTranslatedText = cleanTranslated,
                isPartial = false,
                previousEntry = previous,
                history = updatedHistory,
                status = if (current.isPaused) CaptureStatus.PAUSED else CaptureStatus.LISTENING,
                errorMessage = null
            )
        }
    }

    fun clearCurrentSubtitles() {
        _state.update {
            it.copy(
                currentSourceText = "",
                currentTranslatedText = "",
                previousEntry = null,
                isPartial = false
            )
        }
    }

    fun clearHistory() {
        _state.update {
            it.copy(
                history = emptyList(),
                previousEntry = null
            )
        }
    }

    fun setVoskModelState(modelState: ModelDownloadState) {
        _state.update { it.copy(voskModelState = modelState) }
    }

    fun setMlKitModelState(modelState: ModelDownloadState) {
        _state.update { it.copy(mlKitModelState = modelState) }
    }
}
