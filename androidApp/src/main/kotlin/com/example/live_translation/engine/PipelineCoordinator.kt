package com.example.live_translation.engine

import android.content.Context
import com.example.live_translation.engine.audio.AudioVadChunker
import com.example.live_translation.engine.audio.WavEncoder
import com.example.live_translation.engine.cloud.GeminiTranslationEngine
import com.example.live_translation.engine.cloud.OpenAiTranslationEngine
import com.example.live_translation.engine.offline.MlKitTranslatorManager
import com.example.live_translation.engine.offline.VoskModelManager
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.EngineMode
import com.example.live_translation.model.SourceLanguage
import com.example.live_translation.state.LiveTranslationStateHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class PipelineCoordinator(
    context: Context,
    private val scope: CoroutineScope
) {
    private val voskModelManager = VoskModelManager(context)
    private val mlKitTranslator = MlKitTranslatorManager()
    private val geminiEngine = GeminiTranslationEngine()
    private val openAiEngine = OpenAiTranslationEngine()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cjkSpaceRegex = Regex(
        "(?<=[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}ー、。！？「」『』・])\\s+(?=[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}ー、。！？「」『』・])"
    )

    private val voskDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "VoskDecoderThread")
    }.asCoroutineDispatcher()

    private var voskModel: Model? = null
    private var voskRecognizer: Recognizer? = null

    private var vadChunker: AudioVadChunker? = null
    private var cloudChannel: Channel<ByteArray>? = null
    private var cloudWorkerJob: Job? = null
    private var partialTranslateJob: Job? = null

    private var currentSettings: AppSettings = AppSettings()
    private val isPausedFlag = AtomicBoolean(false)
    private val isStartedFlag = AtomicBoolean(false)
    private var lastPartialTranslatedSource = ""
    private var lastPartialTranslateTimeMs = 0L

    suspend fun start(settings: AppSettings): Boolean {
        stop()
        currentSettings = settings
        isPausedFlag.set(false)
        lastPartialTranslatedSource = ""
        lastPartialTranslateTimeMs = 0L

        when (settings.engineMode) {
            EngineMode.OFFLINE_VOSK_MLKIT,
            EngineMode.OFFLINE_SENSEVOICE_MLKIT,
            EngineMode.OFFLINE_KOTOBA_LLM -> {
                val modelPath = voskModelManager.getModelPath()
                if (modelPath == null) {
                    LiveTranslationStateHolder.setError(
                        "Offline Japanese speech model not downloaded yet. Download it on the Live tab or Settings.",
                        keepRunning = true
                    )
                    return false
                }
                try {
                    withContext(voskDispatcher) {
                        val loadedModel = Model(modelPath)
                        val recognizer = Recognizer(loadedModel, 16_000f)
                        voskModel = loadedModel
                        voskRecognizer = recognizer
                    }
                } catch (t: Throwable) {
                    LiveTranslationStateHolder.setError(
                        "Failed to load offline Vosk model: ${t.message}",
                        keepRunning = true
                    )
                    return false
                }
                // Warm up ML Kit translator in background
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        mlKitTranslator.ensureReadyAndTranslate(
                            "こんにちは",
                            settings.sourceLanguage.mlKitCode ?: "ja"
                        )
                    }.onFailure {
                        LiveTranslationStateHolder.setError(
                            "ML Kit translation model unavailable: ${it.message}",
                            keepRunning = true
                        )
                    }
                }
            }

            EngineMode.GEMINI_API -> {
                if (settings.geminiApiKey.isBlank()) {
                    LiveTranslationStateHolder.setError(
                        "Gemini API key is empty. Add your key in Settings.",
                        keepRunning = true
                    )
                    return false
                }
                setupCloudPipeline(settings)
            }

            EngineMode.OPENAI_API -> {
                if (settings.openAiApiKey.isBlank()) {
                    LiveTranslationStateHolder.setError(
                        "OpenAI API key is empty. Add your key in Settings.",
                        keepRunning = true
                    )
                    return false
                }
                setupCloudPipeline(settings)
            }
        }

        isStartedFlag.set(true)
        return true
    }

    private fun setupCloudPipeline(settings: AppSettings) {
        vadChunker = AudioVadChunker(
            sampleRate = 16_000,
            sensitivity = settings.vadSensitivity,
            maxChunkDurationSec = settings.maxChunkDurationSec
        )
        val channel = Channel<ByteArray>(
            capacity = 4,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
        cloudChannel = channel
        cloudWorkerJob = scope.launch(Dispatchers.IO) {
            for (wavBytes in channel) {
                if (isPausedFlag.get()) continue
                processCloudChunk(wavBytes, currentSettings)
            }
        }
    }

    fun updateSettings(settings: AppSettings) {
        val engineChanged = settings.engineMode != currentSettings.engineMode
        currentSettings = settings
        if (!engineChanged && isStartedFlag.get() && !settings.engineMode.isOffline) {
            vadChunker = AudioVadChunker(
                sampleRate = 16_000,
                sensitivity = settings.vadSensitivity,
                maxChunkDurationSec = settings.maxChunkDurationSec
            )
        }
    }

    fun setPaused(paused: Boolean) {
        isPausedFlag.set(paused)
        if (paused) {
            vadChunker?.reset()
        }
    }

    fun onAudioFrame(pcmBytes: ByteArray, length: Int) {
        if (!isStartedFlag.get() || isPausedFlag.get() || length <= 1) return

        val level = WavEncoder.computeNormalizedRms(pcmBytes, length)
        LiveTranslationStateHolder.updateAudioLevel(level)

        when (currentSettings.engineMode) {
            EngineMode.OFFLINE_VOSK_MLKIT,
            EngineMode.OFFLINE_SENSEVOICE_MLKIT,
            EngineMode.OFFLINE_KOTOBA_LLM -> {
                val copy = pcmBytes.copyOf(length)
                scope.launch(voskDispatcher) {
                    processVoskFrame(copy)
                }
            }

            EngineMode.GEMINI_API, EngineMode.OPENAI_API -> {
                val wavChunk = vadChunker?.feed(pcmBytes, length)
                if (wavChunk != null) {
                    cloudChannel?.trySend(wavChunk)
                }
            }
        }
    }

    private suspend fun processVoskFrame(pcmBytes: ByteArray) {
        val recognizer = voskRecognizer ?: return
        if (!isStartedFlag.get() || isPausedFlag.get()) return

        val isFinal = try {
            recognizer.acceptWaveForm(pcmBytes, pcmBytes.size)
        } catch (_: Throwable) {
            return
        }

        if (isFinal) {
            val rawJson = recognizer.result
            val rawText = extractJsonField(rawJson, "text")
            val cleaned = cleanJapaneseSpaces(rawText)
            if (cleaned.isNotBlank()) {
                lastPartialTranslatedSource = ""
                translateAndCommitOffline(cleaned)
            }
        } else {
            val rawPartialJson = recognizer.partialResult
            val rawPartial = extractJsonField(rawPartialJson, "partial")
            val cleanedPartial = cleanJapaneseSpaces(rawPartial)
            if (cleanedPartial.isNotBlank()) {
                LiveTranslationStateHolder.updatePartial(sourceText = cleanedPartial)
                maybeTranslatePartialOffline(cleanedPartial)
            }
        }
    }

    private fun maybeTranslatePartialOffline(partialText: String) {
        if (!currentSettings.livePartialTranslation) return
        val now = System.currentTimeMillis()
        if (partialText == lastPartialTranslatedSource) return
        if (now - lastPartialTranslateTimeMs < 850L) return
        if (partialTranslateJob?.isActive == true) return

        lastPartialTranslatedSource = partialText
        lastPartialTranslateTimeMs = now
        val srcCode = currentSettings.sourceLanguage.mlKitCode ?: "ja"

        partialTranslateJob = scope.launch(Dispatchers.IO) {
            val translated = runCatching {
                mlKitTranslator.ensureReadyAndTranslate(partialText, srcCode)
            }.getOrNull()
            if (!translated.isNullOrBlank() && LiveTranslationStateHolder.state.value.isPartial) {
                LiveTranslationStateHolder.updatePartial(
                    sourceText = partialText,
                    translatedText = translated
                )
            }
        }
    }

    private fun translateAndCommitOffline(sourceText: String) {
        val srcCode = currentSettings.sourceLanguage.mlKitCode ?: "ja"
        scope.launch(Dispatchers.IO) {
            LiveTranslationStateHolder.setTranslating()
            try {
                val english = mlKitTranslator.ensureReadyAndTranslate(sourceText, srcCode)
                LiveTranslationStateHolder.commitFinalEntry(sourceText, english)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                LiveTranslationStateHolder.commitFinalEntry(sourceText, "[Translation error: ${t.message}]")
            }
        }
    }

    private suspend fun processCloudChunk(wavBytes: ByteArray, settings: AppSettings) {
        LiveTranslationStateHolder.setTranslating()
        try {
            val pair = when (settings.engineMode) {
                EngineMode.GEMINI_API -> geminiEngine.transcribeAndTranslate(
                    wavBytes = wavBytes,
                    apiKey = settings.geminiApiKey,
                    model = settings.geminiModel,
                    sourceLanguage = settings.sourceLanguage
                )

                EngineMode.OPENAI_API -> openAiEngine.transcribeAndTranslate(
                    wavBytes = wavBytes,
                    apiKey = settings.openAiApiKey,
                    baseUrl = settings.openAiBaseUrl,
                    transcribeModel = settings.openAiTranscribeModel,
                    translateModel = settings.openAiTranslateModel,
                    sourceLanguage = settings.sourceLanguage
                )

                EngineMode.OFFLINE_VOSK_MLKIT,
                EngineMode.OFFLINE_SENSEVOICE_MLKIT,
                EngineMode.OFFLINE_KOTOBA_LLM -> return
            }

            if (pair.sourceText.isNotBlank() || pair.englishText.isNotBlank()) {
                LiveTranslationStateHolder.commitFinalEntry(pair.sourceText, pair.englishText)
            } else {
                LiveTranslationStateHolder.setListening(settings.audioSourceMode, settings.engineMode)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            LiveTranslationStateHolder.setError(
                t.message ?: "Cloud translation failed",
                keepRunning = true
            )
        }
    }

    suspend fun stop() {
        isStartedFlag.set(false)
        partialTranslateJob?.cancel()
        partialTranslateJob = null

        cloudChannel?.close()
        cloudChannel = null
        cloudWorkerJob?.cancel()
        cloudWorkerJob = null
        vadChunker?.reset()
        vadChunker = null

        withContext(voskDispatcher) {
            runCatching { voskRecognizer?.close() }
            runCatching { voskModel?.close() }
            voskRecognizer = null
            voskModel = null
        }
    }

    fun release() {
        mlKitTranslator.close()
        voskDispatcher.close()
    }

    private fun extractJsonField(rawJson: String, field: String): String {
        return runCatching {
            json.parseToJsonElement(rawJson).jsonObject[field]?.jsonPrimitive?.content.orEmpty()
        }.getOrDefault("")
    }

    private fun cleanJapaneseSpaces(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        return if (currentSettings.sourceLanguage == SourceLanguage.JAPANESE ||
            currentSettings.sourceLanguage == SourceLanguage.CHINESE
        ) {
            cjkSpaceRegex.replace(trimmed, "")
        } else {
            trimmed
        }
    }
}
