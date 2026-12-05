package com.example.live_translation.model

enum class AudioSourceMode(val displayName: String, val subtitle: String) {
    INTERNAL_AUDIO(
        displayName = "Internal Device Audio",
        subtitle = "Captures audio from other apps (YouTube, games, streams)"
    ),
    MICROPHONE(
        displayName = "Microphone",
        subtitle = "Captures room audio or speaker output via mic"
    )
}

enum class EngineMode(val displayName: String, val badge: String, val description: String) {
    OFFLINE_VOSK_MLKIT(
        displayName = "Offline (Vosk + ML Kit)",
        badge = "Offline",
        description = "100% on-device. No API key or internet needed after downloading models."
    ),
    GEMINI_API(
        displayName = "Gemini API (BYOK)",
        badge = "Gemini",
        description = "Single-step multimodal Japanese transcription & natural translation."
    ),
    OPENAI_API(
        displayName = "OpenAI-Compatible (BYOK)",
        badge = "OpenAI",
        description = "Speech-to-text + LLM translation via OpenAI, Groq, or self-hosted endpoints."
    )
}

enum class SourceLanguage(
    val code: String,
    val displayName: String,
    val mlKitCode: String?
) {
    JAPANESE("ja", "Japanese", "ja"),
    KOREAN("ko", "Korean", "ko"),
    CHINESE("zh", "Chinese", "zh"),
    AUTO("auto", "Auto-detect (Cloud only)", null)
}

enum class CaptureStatus(val label: String) {
    STOPPED("Stopped"),
    STARTING("Starting..."),
    LISTENING("Listening"),
    TRANSLATING("Translating..."),
    PAUSED("Paused"),
    ERROR("Error")
}

data class SubtitleEntry(
    val id: Long,
    val sourceText: String,
    val translatedText: String,
    val timestampMs: Long
)

sealed interface ModelDownloadState {
    data object Checking : ModelDownloadState
    data object NotDownloaded : ModelDownloadState
    data class Downloading(val progress: Float, val detail: String = "") : ModelDownloadState
    data object Extracting : ModelDownloadState
    data object Ready : ModelDownloadState
    data class Error(val message: String) : ModelDownloadState
}

data class AppSettings(
    val audioSourceMode: AudioSourceMode = AudioSourceMode.INTERNAL_AUDIO,
    val engineMode: EngineMode = EngineMode.OFFLINE_VOSK_MLKIT,
    val sourceLanguage: SourceLanguage = SourceLanguage.JAPANESE,
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val openAiApiKey: String = "",
    val openAiBaseUrl: String = DEFAULT_OPENAI_BASE_URL,
    val openAiTranscribeModel: String = DEFAULT_OPENAI_TRANSCRIBE_MODEL,
    val openAiTranslateModel: String = DEFAULT_OPENAI_TRANSLATE_MODEL,
    val overlayOpacity: Float = 0.84f,
    val overlayFontSizeSp: Float = 16f,
    val showSourceText: Boolean = true,
    val showPreviousSubtitle: Boolean = true,
    val livePartialTranslation: Boolean = true,
    val vadSensitivity: Float = 0.5f,
    val maxChunkDurationSec: Float = 5.5f,
    val overlayX: Int = 36,
    val overlayY: Int = 180,
    val overlayWidthDp: Int = 330
) {
    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-4-hydrogen"
        const val DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_OPENAI_TRANSCRIBE_MODEL = "gpt-transcribe"
        const val DEFAULT_OPENAI_TRANSLATE_MODEL = "gpt-4o-mini"
    }
}

data class LiveTranslationState(
    val isServiceRunning: Boolean = false,
    val isPaused: Boolean = false,
    val status: CaptureStatus = CaptureStatus.STOPPED,
    val activeAudioSource: AudioSourceMode = AudioSourceMode.INTERNAL_AUDIO,
    val activeEngine: EngineMode = EngineMode.OFFLINE_VOSK_MLKIT,
    val currentSourceText: String = "",
    val currentTranslatedText: String = "",
    val isPartial: Boolean = false,
    val previousEntry: SubtitleEntry? = null,
    val history: List<SubtitleEntry> = emptyList(),
    val audioLevel: Float = 0f,
    val errorMessage: String? = null,
    val voskModelState: ModelDownloadState = ModelDownloadState.Checking,
    val mlKitModelState: ModelDownloadState = ModelDownloadState.Checking
)
