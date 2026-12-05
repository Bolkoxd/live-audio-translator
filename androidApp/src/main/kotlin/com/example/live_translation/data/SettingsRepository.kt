package com.example.live_translation.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.model.EngineMode
import com.example.live_translation.model.SourceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "live_translation_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val SOURCE_LANGUAGE = stringPreferencesKey("source_language")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val OPENAI_API_KEY = stringPreferencesKey("openai_api_key")
        val OPENAI_BASE_URL = stringPreferencesKey("openai_base_url")
        val OPENAI_TRANSCRIBE_MODEL = stringPreferencesKey("openai_transcribe_model")
        val OPENAI_TRANSLATE_MODEL = stringPreferencesKey("openai_translate_model")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_FONT_SIZE = floatPreferencesKey("overlay_font_size")
        val SHOW_SOURCE_TEXT = booleanPreferencesKey("show_source_text")
        val SHOW_PREVIOUS_SUBTITLE = booleanPreferencesKey("show_previous_subtitle")
        val LIVE_PARTIAL_TRANSLATION = booleanPreferencesKey("live_partial_translation")
        val VAD_SENSITIVITY = floatPreferencesKey("vad_sensitivity")
        val MAX_CHUNK_DURATION_SEC = floatPreferencesKey("max_chunk_duration_sec")
        val OVERLAY_X = intPreferencesKey("overlay_x")
        val OVERLAY_Y = intPreferencesKey("overlay_y")
        val OVERLAY_WIDTH_DP = intPreferencesKey("overlay_width_dp")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            audioSourceMode = prefs[Keys.AUDIO_SOURCE]
                ?.let { runCatching { AudioSourceMode.valueOf(it) }.getOrNull() }
                ?: AudioSourceMode.INTERNAL_AUDIO,
            engineMode = prefs[Keys.ENGINE_MODE]
                ?.let { runCatching { EngineMode.valueOf(it) }.getOrNull() }
                ?: EngineMode.OFFLINE_VOSK_MLKIT,
            sourceLanguage = prefs[Keys.SOURCE_LANGUAGE]
                ?.let { runCatching { SourceLanguage.valueOf(it) }.getOrNull() }
                ?: SourceLanguage.JAPANESE,
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            geminiModel = prefs[Keys.GEMINI_MODEL]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_GEMINI_MODEL,
            openAiApiKey = prefs[Keys.OPENAI_API_KEY] ?: "",
            openAiBaseUrl = prefs[Keys.OPENAI_BASE_URL]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_OPENAI_BASE_URL,
            openAiTranscribeModel = prefs[Keys.OPENAI_TRANSCRIBE_MODEL]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_OPENAI_TRANSCRIBE_MODEL,
            openAiTranslateModel = prefs[Keys.OPENAI_TRANSLATE_MODEL]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_OPENAI_TRANSLATE_MODEL,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.84f).coerceIn(0.25f, 0.96f),
            overlayFontSizeSp = (prefs[Keys.OVERLAY_FONT_SIZE] ?: 16f).coerceIn(12f, 26f),
            showSourceText = prefs[Keys.SHOW_SOURCE_TEXT] ?: true,
            showPreviousSubtitle = prefs[Keys.SHOW_PREVIOUS_SUBTITLE] ?: true,
            livePartialTranslation = prefs[Keys.LIVE_PARTIAL_TRANSLATION] ?: true,
            vadSensitivity = (prefs[Keys.VAD_SENSITIVITY] ?: 0.5f).coerceIn(0.1f, 0.95f),
            maxChunkDurationSec = (prefs[Keys.MAX_CHUNK_DURATION_SEC] ?: 5.5f).coerceIn(2.0f, 12.0f),
            overlayX = prefs[Keys.OVERLAY_X] ?: 36,
            overlayY = prefs[Keys.OVERLAY_Y] ?: 180,
            overlayWidthDp = (prefs[Keys.OVERLAY_WIDTH_DP] ?: 330).coerceIn(220, 600)
        )
    }

    suspend fun setAudioSourceMode(mode: AudioSourceMode) {
        context.dataStore.edit { it[Keys.AUDIO_SOURCE] = mode.name }
    }

    suspend fun setEngineMode(mode: EngineMode) {
        context.dataStore.edit { it[Keys.ENGINE_MODE] = mode.name }
    }

    suspend fun setSourceLanguage(language: SourceLanguage) {
        context.dataStore.edit { it[Keys.SOURCE_LANGUAGE] = language.name }
    }

    suspend fun setGeminiConfig(apiKey: String, model: String) {
        context.dataStore.edit {
            it[Keys.GEMINI_API_KEY] = apiKey.trim()
            it[Keys.GEMINI_MODEL] = model.trim().ifBlank { AppSettings.DEFAULT_GEMINI_MODEL }
        }
    }

    suspend fun setOpenAiConfig(
        apiKey: String,
        baseUrl: String,
        transcribeModel: String,
        translateModel: String
    ) {
        context.dataStore.edit {
            it[Keys.OPENAI_API_KEY] = apiKey.trim()
            it[Keys.OPENAI_BASE_URL] = baseUrl.trim().trimEnd('/').ifBlank {
                AppSettings.DEFAULT_OPENAI_BASE_URL
            }
            it[Keys.OPENAI_TRANSCRIBE_MODEL] = transcribeModel.trim().ifBlank {
                AppSettings.DEFAULT_OPENAI_TRANSCRIBE_MODEL
            }
            it[Keys.OPENAI_TRANSLATE_MODEL] = translateModel.trim().ifBlank {
                AppSettings.DEFAULT_OPENAI_TRANSLATE_MODEL
            }
        }
    }

    suspend fun setOverlayAppearance(
        opacity: Float? = null,
        fontSizeSp: Float? = null,
        showSourceText: Boolean? = null,
        showPreviousSubtitle: Boolean? = null
    ) {
        context.dataStore.edit { prefs ->
            opacity?.let { prefs[Keys.OVERLAY_OPACITY] = it.coerceIn(0.25f, 0.96f) }
            fontSizeSp?.let { prefs[Keys.OVERLAY_FONT_SIZE] = it.coerceIn(12f, 26f) }
            showSourceText?.let { prefs[Keys.SHOW_SOURCE_TEXT] = it }
            showPreviousSubtitle?.let { prefs[Keys.SHOW_PREVIOUS_SUBTITLE] = it }
        }
    }

    suspend fun setLivePartialTranslation(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIVE_PARTIAL_TRANSLATION] = enabled }
    }

    suspend fun setVadConfig(sensitivity: Float? = null, maxChunkDurationSec: Float? = null) {
        context.dataStore.edit { prefs ->
            sensitivity?.let { prefs[Keys.VAD_SENSITIVITY] = it.coerceIn(0.1f, 0.95f) }
            maxChunkDurationSec?.let { prefs[Keys.MAX_CHUNK_DURATION_SEC] = it.coerceIn(2.0f, 12.0f) }
        }
    }

    suspend fun saveOverlayBounds(x: Int, y: Int, widthDp: Int? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.OVERLAY_X] = x
            prefs[Keys.OVERLAY_Y] = y
            widthDp?.let { prefs[Keys.OVERLAY_WIDTH_DP] = it.coerceIn(220, 600) }
        }
    }
}
