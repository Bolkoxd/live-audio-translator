package com.example.live_translation.ocr

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.example.live_translation.MainActivity
import com.example.live_translation.R
import com.example.live_translation.data.SettingsRepository
import com.example.live_translation.engine.offline.MlKitTranslatorManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service for screen-region Japanese OCR.
 *
 * Flow: user taps the floating bubble -> drag-selects a region -> the service
 * captures the screen, crops the region, runs ML Kit Japanese OCR, copies the
 * text to the clipboard, translates it to English (ML Kit), and shows a result
 * panel. The bubble stays available for repeated scans.
 */
class OcrForegroundService : LifecycleService() {

    companion object {
        const val ACTION_START = "com.example.live_translation.ocr.action.START"
        const val ACTION_SCAN = "com.example.live_translation.ocr.action.SCAN"
        const val ACTION_STOP = "com.example.live_translation.ocr.action.STOP"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "ocr_scanner_channel"
        private const val NOTIFICATION_ID = 2002

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, OcrForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }

        fun createScanIntent(context: Context): Intent =
            Intent(context, OcrForegroundService::class.java).apply {
                action = ACTION_SCAN
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, OcrForegroundService::class.java).apply {
                action = ACTION_STOP
            }
    }

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var captureManager: ScreenCaptureManager
    private lateinit var ocrEngine: JapaneseOcrEngine
    private lateinit var translatorManager: MlKitTranslatorManager
    private lateinit var bubbleController: OcrBubbleController
    private lateinit var selectionController: RegionSelectionController
    private lateinit var resultController: OcrResultController

    private var scanJob: Job? = null
    private var lastRegion: PixelRect? = null
    private var lastBitmapSize: Pair<Int, Int>? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        settingsRepository = SettingsRepository(applicationContext)
        captureManager = ScreenCaptureManager(applicationContext)
        ocrEngine = JapaneseOcrEngine()
        translatorManager = MlKitTranslatorManager()
        bubbleController = OcrBubbleController(
            context = this,
            onScanRequested = { startSelectionFlow() },
            onStopRequested = { stopCaptureAndService() }
        )
        selectionController = RegionSelectionController(this)
        resultController = OcrResultController(
            context = this,
            onRescan = { startSelectionFlow() },
            onDismiss = { OcrStateHolder.setReady() }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                startForegroundWithType()
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    OcrStateHolder.setError("Screen capture permission was denied")
                    stopSelf()
                    return START_NOT_STICKY
                }
                try {
                    captureManager.start(resultCode, resultData)
                } catch (t: Throwable) {
                    OcrStateHolder.setError("Could not start screen capture: ${t.message}")
                    stopSelf()
                    return START_NOT_STICKY
                }
                OcrStateHolder.setReady()
                bubbleController.show()
            }

            ACTION_SCAN -> {
                startForegroundWithType()
                startSelectionFlow()
            }

            ACTION_STOP -> stopCaptureAndService()

            else -> {
                startForegroundWithType()
                stopCaptureAndService()
            }
        }
        return START_NOT_STICKY
    }

    private fun startSelectionFlow() {
        if (!captureManager.isActive) {
            OcrStateHolder.setError("Screen capture is not active. Restart the scanner.")
            return
        }
        scanJob?.cancel()
        resultController.hide()
        OcrStateHolder.setSelecting()
        selectionController.show { rect ->
            if (rect == null) {
                OcrStateHolder.setReady()
                return@show
            }
            lastRegion = rect
            scanJob = lifecycleScope.launch { performScan(rect) }
        }
    }

    private suspend fun performScan(selection: PixelRect) {
        var fullBitmap: Bitmap? = null
        var cropped: Bitmap? = null
        try {
            OcrStateHolder.setCapturing()
            fullBitmap = withContext(Dispatchers.IO) { captureManager.captureScreen() }
            lastBitmapSize = fullBitmap.width to fullBitmap.height

            val mapped = RegionMath.scaleRect(
                rect = selection,
                sourceWidth = fullBitmap.width,
                sourceHeight = fullBitmap.height,
                targetWidth = fullBitmap.width,
                targetHeight = fullBitmap.height
            ) ?: selection.clampedTo(fullBitmap.width, fullBitmap.height)

            if (mapped.isEmpty) {
                OcrStateHolder.setError("Selected area is empty. Try dragging a larger box.")
                OcrStateHolder.setReady()
                return
            }

            cropped = Bitmap.createBitmap(
                fullBitmap,
                mapped.left,
                mapped.top,
                mapped.width,
                mapped.height
            )

            OcrStateHolder.setRecognizing()
            val recognized = withContext(Dispatchers.IO) { ocrEngine.recognize(cropped) }

            if (recognized.isBlank() || OcrTextCleaner.isMostlyNoise(recognized)) {
                OcrStateHolder.setError("No Japanese text found in that area. Try a tighter box around the text.")
                OcrStateHolder.setReady()
                return
            }

            copyToClipboard(recognized)

            OcrStateHolder.setTranslating()
            val settings = settingsRepository.settingsFlow.first()
            val sourceCode = settings.sourceLanguage.mlKitCode ?: "ja"
            val translated = runCatching {
                withContext(Dispatchers.IO) {
                    translatorManager.ensureReadyAndTranslate(recognized, sourceCode)
                }
            }.getOrElse { "" }

            OcrStateHolder.setResult(recognized, translated, mapped)
            resultController.show(recognized, translated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            OcrStateHolder.setError("Scan failed: ${t.message}")
            OcrStateHolder.setReady()
        } finally {
            runCatching { cropped?.recycle() }
            runCatching { fullBitmap?.recycle() }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Japanese text", text)
        clipboard.setPrimaryClip(clip)
    }

    private fun stopCaptureAndService() {
        scanJob?.cancel()
        scanJob = null
        selectionController.hide()
        resultController.hide()
        bubbleController.hide()
        captureManager.release()
        OcrStateHolder.setStopped()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scanJob?.cancel()
        selectionController.hide()
        resultController.hide()
        bubbleController.hide()
        captureManager.release()
        ocrEngine.close()
        translatorManager.close()
        OcrStateHolder.setStopped()
        super.onDestroy()
    }

    private fun startForegroundWithType() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val scanPendingIntent = PendingIntent.getService(
            this,
            1,
            createScanIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            createStopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Japanese OCR ready — tap Scan, then drag over text")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Scan", scanPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Screen Text Scanner",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the Japanese screen OCR scanner active"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
