package com.example.live_translation.ocr

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Owns a [MediaProjection] session and grabs single screen frames on demand.
 *
 * A fresh [VirtualDisplay] + [ImageReader] is created per capture so the
 * frame always reflects the current screen (important when the user switches
 * apps between scans). The projection token itself is reused for the whole
 * OCR session.
 */
class ScreenCaptureManager(private val context: Context) {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post { release() }
        }
    }

    val isActive: Boolean get() = projection != null

    fun start(resultCode: Int, data: Intent) {
        release()
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        val created = manager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("MediaProjection token could not be created")
        created.registerCallback(projectionCallback, mainHandler)
        projection = created
        ensureThread()
    }

    private fun ensureThread() {
        if (captureThread == null) {
            captureThread = HandlerThread("ScreenCaptureThread").apply { start() }
            captureHandler = Handler(captureThread!!.looper)
        }
    }

    /**
     * Captures the current screen as a [Bitmap] in physical pixels.
     * Suspends until the first frame arrives (or times out via cancellation).
     */
    suspend fun captureScreen(): Bitmap {
        val proj = projection ?: throw IllegalStateException("Screen capture not started")
        val metrics = screenMetrics()
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val densityDpi = metrics.densityDpi

        return suspendCancellableCoroutine { cont ->
            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            var display: VirtualDisplay? = null
            var resumed = false

            fun finish(bitmap: Bitmap?, error: Throwable?) {
                if (resumed) return
                resumed = true
                runCatching { display?.release() }
                runCatching { reader.close() }
                if (bitmap != null) {
                    if (cont.isActive) cont.resume(bitmap)
                } else {
                    if (cont.isActive) cont.resumeWithException(error ?: IllegalStateException("Screen capture failed"))
                }
            }

            reader.setOnImageAvailableListener({ r ->
                val image = r.acquireLatestImage()
                if (image == null) {
                    finish(null, IllegalStateException("No frame available"))
                    return@setOnImageAvailableListener
                }
                try {
                    val plane = image.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val bitmapWidth = width + rowPadding / pixelStride
                    val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
                    buffer.rewind()
                    bitmap.copyPixelsFromBuffer(buffer)
                    val cropped = if (rowPadding > 0) {
                        val trimmed = Bitmap.createBitmap(bitmap, 0, 0, width, height)
                        if (trimmed !== bitmap) bitmap.recycle()
                        trimmed
                    } else {
                        bitmap
                    }
                    finish(cropped, null)
                } catch (t: Throwable) {
                    finish(null, t)
                } finally {
                    image.close()
                }
            }, captureHandler)

            cont.invokeOnCancellation {
                runCatching { display?.release() }
                runCatching { reader.close() }
            }

            display = proj.createVirtualDisplay(
                "LiveTranslationOcrCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                captureHandler
            )
            virtualDisplay = display
        }
    }

    private fun screenMetrics(): DisplayMetrics {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(metrics)
        return metrics
    }

    fun release() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { projection?.unregisterCallback(projectionCallback) }
        runCatching { projection?.stop() }
        projection = null
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
    }
}
