package com.example.live_translation.engine.cloud

import com.example.live_translation.model.SourceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class OpenAiTranslationEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val commonWhisperHallucinations = setOf(
        "ご視聴ありがとうございました",
        "ご視聴ありがとうございました。",
        "おやすみなさい",
        "チャンネル登録お願いします",
        "thank you for watching",
        "thank you for watching.",
        "thanks for watching",
        "..."
    )

    suspend fun transcribeAndTranslate(
        wavBytes: ByteArray,
        apiKey: String,
        baseUrl: String,
        transcribeModel: String,
        translateModel: String,
        sourceLanguage: SourceLanguage
    ): TranslationPair = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "OpenAI API key is missing in Settings" }

        val cleanBaseUrl = baseUrl.trim().trimEnd('/')
        val transcript = transcribeAudio(
            wavBytes = wavBytes,
            apiKey = apiKey.trim(),
            baseUrl = cleanBaseUrl,
            model = transcribeModel.trim(),
            sourceLanguage = sourceLanguage
        ).trim()

        if (transcript.isEmpty() || commonWhisperHallucinations.contains(transcript.lowercase())) {
            return@withContext TranslationPair("", "")
        }

        val english = translateToEnglish(
            text = transcript,
            apiKey = apiKey.trim(),
            baseUrl = cleanBaseUrl,
            model = translateModel.trim(),
            sourceLanguage = sourceLanguage
        ).trim()

        TranslationPair(sourceText = transcript, englishText = english)
    }

    private fun transcribeAudio(
        wavBytes: ByteArray,
        apiKey: String,
        baseUrl: String,
        model: String,
        sourceLanguage: SourceLanguage
    ): String {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "audio.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType())
            )
            .addFormDataPart("model", model)
            .addFormDataPart("response_format", "json")
            .apply {
                if (sourceLanguage != SourceLanguage.AUTO) {
                    if (model == "gpt-transcribe") {
                        addFormDataPart("languages[]", sourceLanguage.code)
                    } else {
                        addFormDataPart("language", sourceLanguage.code)
                    }
                }
            }
            .build()

        val request = Request.Builder()
            .url("$baseUrl/audio/transcriptions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(multipart)
            .build()

        client.newCall(request).execute().use { response ->
            val bodyString = response.body.string()
            if (!response.isSuccessful) {
                throw IllegalStateException("Transcription HTTP ${response.code}: ${extractError(bodyString)}")
            }
            val root = json.parseToJsonElement(bodyString).jsonObject
            return root["text"]?.jsonPrimitive?.content.orEmpty()
        }
    }

    private fun translateToEnglish(
        text: String,
        apiKey: String,
        baseUrl: String,
        model: String,
        sourceLanguage: SourceLanguage
    ): String {
        val langLabel = if (sourceLanguage == SourceLanguage.AUTO) {
            "the input text"
        } else {
            "this ${sourceLanguage.displayName} text"
        }

        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put(
                        "content",
                        "You are a concise real-time subtitle translator. Translate $langLabel into natural, idiomatic English. Output only the English translation without notes or quotes."
                    )
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", text)
                })
            })
        }

        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyString = response.body.string()
            if (!response.isSuccessful) {
                throw IllegalStateException("Translation HTTP ${response.code}: ${extractError(bodyString)}")
            }
            val root = json.parseToJsonElement(bodyString).jsonObject
            return root["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonObject
                ?.get("content")
                ?.jsonPrimitive
                ?.content
                .orEmpty()
        }
    }

    private fun extractError(raw: String): String {
        return runCatching {
            val root = json.parseToJsonElement(raw) as? JsonObject
            root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull() ?: raw.take(180)
    }
}
