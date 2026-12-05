package com.example.live_translation.engine.cloud

import android.util.Base64
import com.example.live_translation.model.SourceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class TranslationPair(
    val sourceText: String,
    val englishText: String
)

class GeminiTranslationEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Serializable
    private data class GeminiSubtitlesPayload(
        val source: String = "",
        val english: String = ""
    )

    suspend fun transcribeAndTranslate(
        wavBytes: ByteArray,
        apiKey: String,
        model: String,
        sourceLanguage: SourceLanguage
    ): TranslationPair = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Gemini API key is missing in Settings" }

        val audioBase64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
        val langHint = when (sourceLanguage) {
            SourceLanguage.AUTO -> "the spoken language (primarily Japanese if applicable)"
            else -> "${sourceLanguage.displayName} (${sourceLanguage.code})"
        }

        val prompt = """
            Listen carefully to this short audio clip.
            1. Transcribe the exact spoken words in $langHint into "source".
            2. Translate those words into natural, idiomatic English in "english".
            If there is only silence, background music, or non-speech sound effects, return {"source":"","english":""}.
            Respond ONLY with valid JSON: {"source":"...","english":"..."}.
        """.trimIndent()

        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put("text", prompt)
                        })
                        add(buildJsonObject {
                            put("inline_data", buildJsonObject {
                                put("mime_type", "audio/wav")
                                put("data", audioBase64)
                            })
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
            })
        }

        val cleanModel = model.trim().removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey.trim())
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyString = response.body.string()
            if (!response.isSuccessful) {
                val apiMsg = extractErrorMessage(bodyString)
                throw IllegalStateException("Gemini HTTP ${response.code}: $apiMsg")
            }

            val root = json.parseToJsonElement(bodyString).jsonObject
            val candidateText = root["candidates"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("content")
                ?.jsonObject
                ?.get("parts")
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("text")
                ?.jsonPrimitive
                ?.content
                .orEmpty()
                .trim()

            if (candidateText.isEmpty()) {
                return@withContext TranslationPair("", "")
            }

            val strippedJson = candidateText
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val parsed = runCatching {
                json.decodeFromString<GeminiSubtitlesPayload>(strippedJson)
            }.getOrNull()

            if (parsed != null) {
                TranslationPair(
                    sourceText = parsed.source.trim(),
                    englishText = parsed.english.trim()
                )
            } else {
                TranslationPair(sourceText = "", englishText = strippedJson)
            }
        }
    }

    private fun extractErrorMessage(raw: String): String {
        return runCatching {
            val root = json.parseToJsonElement(raw) as? JsonObject
            root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull() ?: raw.take(180)
    }
}
