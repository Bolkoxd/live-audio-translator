package com.example.live_translation.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device Japanese OCR via ML Kit Text Recognition (Japanese script model).
 * No API key or network needed; the model ships with the Play services bundle.
 */
class JapaneseOcrEngine {

    private var recognizer: TextRecognizer? = null

    private fun getOrCreate(): TextRecognizer {
        return recognizer ?: TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            .also { recognizer = it }
    }

    suspend fun recognize(bitmap: Bitmap): String {
        if (bitmap.isRecycled) return ""
        val image = InputImage.fromBitmap(bitmap, 0)
        val client = getOrCreate()
        val raw = suspendCancellableCoroutine<String> { cont ->
            val task = client.process(image)
            task.addOnSuccessListener { visionText ->
                if (cont.isActive) cont.resume(visionText.text)
            }
            task.addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
            cont.invokeOnCancellation { /* ML Kit Task has no cancel(); result is ignored if cancelled */ }
        }
        return OcrTextCleaner.clean(raw)
    }

    fun close() {
        runCatching { recognizer?.close() }
        recognizer = null
    }
}
