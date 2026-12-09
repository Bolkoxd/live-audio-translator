package com.example.live_translation.ocr

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class OcrStatus(val label: String) {
    STOPPED("Stopped"),
    STARTING("Starting..."),
    READY("Ready — tap the bubble, then drag over Japanese text"),
    SELECTING("Drag to select text..."),
    CAPTURING("Capturing screen..."),
    RECOGNIZING("Reading Japanese text..."),
    TRANSLATING("Translating..."),
    DONE("Copied to clipboard"),
    ERROR("Error")
}

data class OcrUiState(
    val isRunning: Boolean = false,
    val status: OcrStatus = OcrStatus.STOPPED,
    val lastRecognizedText: String = "",
    val lastTranslatedText: String = "",
    val lastRegion: PixelRect? = null,
    val errorMessage: String? = null,
    val scanCount: Int = 0
)

/**
 * Singleton state for the screen-region OCR feature, mirroring
 * [com.example.live_translation.state.LiveTranslationStateHolder].
 */
object OcrStateHolder {

    private val _state = MutableStateFlow(OcrUiState())
    val state: StateFlow<OcrUiState> = _state.asStateFlow()

    fun setStarting() {
        _state.update {
            it.copy(isRunning = true, status = OcrStatus.STARTING, errorMessage = null)
        }
    }

    fun setReady() {
        _state.update {
            it.copy(isRunning = true, status = OcrStatus.READY, errorMessage = null)
        }
    }

    fun setSelecting() {
        _state.update { it.copy(status = OcrStatus.SELECTING, errorMessage = null) }
    }

    fun setCapturing() {
        _state.update { it.copy(status = OcrStatus.CAPTURING, errorMessage = null) }
    }

    fun setRecognizing() {
        _state.update { it.copy(status = OcrStatus.RECOGNIZING, errorMessage = null) }
    }

    fun setTranslating() {
        _state.update { it.copy(status = OcrStatus.TRANSLATING, errorMessage = null) }
    }

    fun setResult(recognized: String, translated: String, region: PixelRect?) {
        _state.update {
            it.copy(
                status = OcrStatus.DONE,
                lastRecognizedText = recognized,
                lastTranslatedText = translated,
                lastRegion = region,
                errorMessage = null,
                scanCount = it.scanCount + 1
            )
        }
    }

    fun setError(message: String) {
        _state.update {
            it.copy(
                status = OcrStatus.ERROR,
                errorMessage = message
            )
        }
    }

    fun setStopped() {
        _state.update {
            it.copy(
                isRunning = false,
                status = OcrStatus.STOPPED,
                errorMessage = null
            )
        }
    }

    fun clearResult() {
        _state.update {
            it.copy(
                lastRecognizedText = "",
                lastTranslatedText = "",
                lastRegion = null,
                status = if (it.isRunning) OcrStatus.READY else OcrStatus.STOPPED,
                errorMessage = null
            )
        }
    }
}
