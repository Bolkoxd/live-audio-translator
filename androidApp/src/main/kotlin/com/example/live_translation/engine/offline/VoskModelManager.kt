package com.example.live_translation.engine.offline

import android.content.Context
import com.example.live_translation.model.ModelDownloadState
import com.example.live_translation.state.LiveTranslationStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

class VoskModelManager(private val context: Context) {

    companion object {
        const val MODEL_NAME = "vosk-model-small-ja-0.22"
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val modelsRootDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    private val modelDir: File
        get() = File(modelsRootDir, MODEL_NAME)

    fun isModelReady(): Boolean {
        val dir = modelDir
        return dir.isDirectory &&
            (File(dir, "am").isDirectory || File(dir, "conf").isDirectory)
    }

    fun getModelPath(): String? = if (isModelReady()) modelDir.absolutePath else null

    fun refreshState() {
        LiveTranslationStateHolder.setVoskModelState(
            if (isModelReady()) ModelDownloadState.Ready else ModelDownloadState.NotDownloaded
        )
    }

    suspend fun downloadAndInstallModel() = withContext(Dispatchers.IO) {
        val zipFile = File(modelsRootDir, "$MODEL_NAME.zip.tmp")
        val stagingDir = File(modelsRootDir, "$MODEL_NAME.staging")
        try {
            LiveTranslationStateHolder.setVoskModelState(
                ModelDownloadState.Downloading(0f, "Connecting...")
            )
            stagingDir.deleteRecursively()
            zipFile.delete()

            val request = Request.Builder().url(MODEL_URL).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${response.code})")
                }
                val body = response.body
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L

                body.byteStream().use { input ->
                    FileOutputStream(zipFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            val progress = if (totalBytes > 0) {
                                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val mbDone = downloadedBytes / (1024f * 1024f)
                            val mbTotal = if (totalBytes > 0) totalBytes / (1024f * 1024f) else 48f
                            LiveTranslationStateHolder.setVoskModelState(
                                ModelDownloadState.Downloading(
                                    progress = progress,
                                    detail = "%.1f / %.1f MB".format(mbDone, mbTotal)
                                )
                            )
                        }
                    }
                }
            }

            coroutineContext.ensureActive()
            LiveTranslationStateHolder.setVoskModelState(ModelDownloadState.Extracting)
            stagingDir.mkdirs()
            unzipSafely(zipFile, stagingDir)

            val extractedRoot = findModelRoot(stagingDir)
                ?: throw IllegalStateException("Unexpected archive layout in Vosk model")

            modelDir.deleteRecursively()
            if (!extractedRoot.renameTo(modelDir)) {
                extractedRoot.copyRecursively(modelDir, overwrite = true)
            }

            if (!isModelReady()) {
                throw IllegalStateException("Model extraction incomplete")
            }

            LiveTranslationStateHolder.setVoskModelState(ModelDownloadState.Ready)
        } catch (t: Throwable) {
            modelDir.deleteRecursively()
            LiveTranslationStateHolder.setVoskModelState(
                ModelDownloadState.Error(t.message ?: "Model download failed")
            )
        } finally {
            zipFile.delete()
            stagingDir.deleteRecursively()
        }
    }

    suspend fun deleteModel() = withContext(Dispatchers.IO) {
        modelDir.deleteRecursively()
        LiveTranslationStateHolder.setVoskModelState(ModelDownloadState.NotDownloaded)
    }

    private suspend fun unzipSafely(zipFile: File, targetDir: File) {
        val targetCanonical = targetDir.canonicalPath
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            val buffer = ByteArray(16 * 1024)
            var entry = zis.nextEntry
            while (entry != null) {
                coroutineContext.ensureActive()
                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(targetCanonical + File.separator)) {
                    throw SecurityException("Invalid zip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val count = zis.read(buffer)
                            if (count == -1) break
                            fos.write(buffer, 0, count)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun findModelRoot(dir: File): File? {
        if (File(dir, "am").isDirectory || File(dir, "conf").isDirectory) return dir
        val children = dir.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            if (File(child, "am").isDirectory || File(child, "conf").isDirectory) {
                return child
            }
        }
        return null
    }
}
