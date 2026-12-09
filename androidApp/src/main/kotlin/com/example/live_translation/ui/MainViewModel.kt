package com.example.live_translation.ui

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.live_translation.data.SettingsRepository
import com.example.live_translation.engine.offline.MlKitTranslatorManager
import com.example.live_translation.engine.offline.VoskModelManager
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.model.EngineMode
import com.example.live_translation.model.LiveTranslationState
import com.example.live_translation.model.SourceLanguage
import com.example.live_translation.ocr.OcrForegroundService
import com.example.live_translation.ocr.OcrStateHolder
import com.example.live_translation.service.TranslationForegroundService
import com.example.live_translation.state.LiveTranslationStateHolder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application.applicationContext)
    private val voskModelManager = VoskModelManager(application.applicationContext)
    private val mlKitTranslatorManager = MlKitTranslatorManager()

    private var voskDownloadJob: Job? = null
    private var mlKitDownloadJob: Job? = null

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    val liveState: StateFlow<LiveTranslationState> = LiveTranslationStateHolder.state

    val ocrState = OcrStateHolder.state

    init {
        refreshModelStates()
    }

    fun refreshModelStates() {
        voskModelManager.refreshState()
        viewModelScope.launch {
            val langCode = settings.value.sourceLanguage.mlKitCode ?: "ja"
            mlKitTranslatorManager.refreshState(langCode)
        }
    }

    fun downloadOfflineModels() {
        downloadVoskModel()
        downloadMlKitModel()
    }

    fun downloadVoskModel() {
        if (voskDownloadJob?.isActive == true) return
        voskDownloadJob = viewModelScope.launch {
            voskModelManager.downloadAndInstallModel()
        }
    }

    fun cancelVoskDownload() {
        voskDownloadJob?.cancel()
        voskDownloadJob = null
        voskModelManager.refreshState()
    }

    fun deleteVoskModel() {
        viewModelScope.launch {
            voskModelManager.deleteModel()
        }
    }

    fun downloadMlKitModel() {
        if (mlKitDownloadJob?.isActive == true) return
        mlKitDownloadJob = viewModelScope.launch {
            val langCode = settings.value.sourceLanguage.mlKitCode ?: "ja"
            mlKitTranslatorManager.downloadModel(langCode)
        }
    }

    fun deleteMlKitModel() {
        viewModelScope.launch {
            val langCode = settings.value.sourceLanguage.mlKitCode ?: "ja"
            mlKitTranslatorManager.deleteModel(langCode)
        }
    }

    fun setAudioSourceMode(mode: AudioSourceMode) {
        viewModelScope.launch {
            settingsRepository.setAudioSourceMode(mode)
        }
    }

    fun setEngineMode(mode: EngineMode) {
        viewModelScope.launch {
            settingsRepository.setEngineMode(mode)
        }
    }

    fun setSourceLanguage(language: SourceLanguage) {
        viewModelScope.launch {
            settingsRepository.setSourceLanguage(language)
            language.mlKitCode?.let { mlKitTranslatorManager.refreshState(it) }
        }
    }

    fun saveGeminiConfig(apiKey: String, model: String) {
        viewModelScope.launch {
            settingsRepository.setGeminiConfig(apiKey, model)
        }
    }

    fun saveOpenAiConfig(
        apiKey: String,
        baseUrl: String,
        transcribeModel: String,
        translateModel: String
    ) {
        viewModelScope.launch {
            settingsRepository.setOpenAiConfig(apiKey, baseUrl, transcribeModel, translateModel)
        }
    }

    fun updateOverlayAppearance(
        opacity: Float? = null,
        fontSizeSp: Float? = null,
        showSourceText: Boolean? = null,
        showPreviousSubtitle: Boolean? = null
    ) {
        viewModelScope.launch {
            settingsRepository.setOverlayAppearance(
                opacity = opacity,
                fontSizeSp = fontSizeSp,
                showSourceText = showSourceText,
                showPreviousSubtitle = showPreviousSubtitle
            )
        }
    }

    fun setLivePartialTranslation(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLivePartialTranslation(enabled)
        }
    }

    fun updateVadConfig(sensitivity: Float? = null, maxChunkDurationSec: Float? = null) {
        viewModelScope.launch {
            settingsRepository.setVadConfig(sensitivity, maxChunkDurationSec)
        }
    }

    fun startInternalAudioService(resultCode: Int, data: Intent) {
        val app = getApplication<Application>()
        val intent = TranslationForegroundService.createInternalAudioStartIntent(
            context = app,
            resultCode = resultCode,
            data = data
        )
        ContextCompat.startForegroundService(app, intent)
    }

    fun startMicrophoneService() {
        val app = getApplication<Application>()
        val intent = TranslationForegroundService.createMicStartIntent(app)
        ContextCompat.startForegroundService(app, intent)
    }

    fun togglePauseService() {
        val app = getApplication<Application>()
        val action = if (liveState.value.isPaused) {
            TranslationForegroundService.ACTION_RESUME
        } else {
            TranslationForegroundService.ACTION_PAUSE
        }
        val intent = Intent(app, TranslationForegroundService::class.java).apply {
            this.action = action
        }
        app.startService(intent)
    }

    fun stopService() {
        val app = getApplication<Application>()
        app.startService(TranslationForegroundService.createStopIntent(app))
    }

    fun clearHistory() {
        LiveTranslationStateHolder.clearHistory()
    }

    fun clearCurrentSubtitles() {
        LiveTranslationStateHolder.clearCurrentSubtitles()
    }

    fun dismissError() {
        LiveTranslationStateHolder.clearError()
    }

    fun startOcrService(resultCode: Int, data: Intent) {
        val app = getApplication<Application>()
        val intent = OcrForegroundService.createStartIntent(app, resultCode, data)
        ContextCompat.startForegroundService(app, intent)
    }

    fun stopOcrService() {
        val app = getApplication<Application>()
        app.startService(OcrForegroundService.createStopIntent(app))
    }

    fun clearOcrResult() {
        OcrStateHolder.clearResult()
    }

    override fun onCleared() {
        mlKitTranslatorManager.close()
    }
}
