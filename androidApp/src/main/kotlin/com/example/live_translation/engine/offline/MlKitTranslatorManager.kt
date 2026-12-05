package com.example.live_translation.engine.offline

import com.example.live_translation.model.ModelDownloadState
import com.example.live_translation.state.LiveTranslationStateHolder
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class MlKitTranslatorManager {

    private val mutex = Mutex()
    private var activeSourceCode: String? = null
    private var translator: Translator? = null

    suspend fun refreshState(sourceLanguageCode: String = TranslateLanguage.JAPANESE) {
        val resolvedSource = resolveMlKitLanguage(sourceLanguageCode)
        withContext(Dispatchers.IO) {
            try {
                val model = TranslateRemoteModel.Builder(resolvedSource).build()
                val downloaded = RemoteModelManager.getInstance()
                    .isModelDownloaded(model)
                    .await()
                LiveTranslationStateHolder.setMlKitModelState(
                    if (downloaded) ModelDownloadState.Ready else ModelDownloadState.NotDownloaded
                )
            } catch (t: Throwable) {
                LiveTranslationStateHolder.setMlKitModelState(
                    ModelDownloadState.Error(t.message ?: "Failed to check ML Kit model")
                )
            }
        }
    }

    suspend fun downloadModel(sourceLanguageCode: String = TranslateLanguage.JAPANESE) {
        val resolvedSource = resolveMlKitLanguage(sourceLanguageCode)
        withContext(Dispatchers.IO) {
            try {
                LiveTranslationStateHolder.setMlKitModelState(
                    ModelDownloadState.Downloading(0.25f, "Downloading ML Kit $resolvedSource→en...")
                )
                val client = getOrCreateTranslator(resolvedSource)
                client.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                LiveTranslationStateHolder.setMlKitModelState(ModelDownloadState.Ready)
            } catch (t: Throwable) {
                LiveTranslationStateHolder.setMlKitModelState(
                    ModelDownloadState.Error(t.message ?: "ML Kit model download failed")
                )
            }
        }
    }

    suspend fun deleteModel(sourceLanguageCode: String = TranslateLanguage.JAPANESE) {
        val resolvedSource = resolveMlKitLanguage(sourceLanguageCode)
        withContext(Dispatchers.IO) {
            try {
                val model = TranslateRemoteModel.Builder(resolvedSource).build()
                RemoteModelManager.getInstance().deleteDownloadedModel(model).await()
                LiveTranslationStateHolder.setMlKitModelState(ModelDownloadState.NotDownloaded)
            } catch (t: Throwable) {
                LiveTranslationStateHolder.setMlKitModelState(
                    ModelDownloadState.Error(t.message ?: "Failed to delete ML Kit model")
                )
            }
        }
    }

    suspend fun ensureReadyAndTranslate(
        text: String,
        sourceLanguageCode: String = TranslateLanguage.JAPANESE
    ): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        val resolvedSource = resolveMlKitLanguage(sourceLanguageCode)
        val client = getOrCreateTranslator(resolvedSource)
        client.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
        return client.translate(trimmed).await()
    }

    private suspend fun getOrCreateTranslator(sourceLang: String): Translator = mutex.withLock {
        val existing = translator
        if (existing != null && activeSourceCode == sourceLang) {
            return@withLock existing
        }
        existing?.close()
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
        val created = Translation.getClient(options)
        translator = created
        activeSourceCode = sourceLang
        created
    }

    fun close() {
        translator?.close()
        translator = null
        activeSourceCode = null
    }

    private fun resolveMlKitLanguage(code: String): String {
        return TranslateLanguage.fromLanguageTag(code) ?: TranslateLanguage.JAPANESE
    }
}
