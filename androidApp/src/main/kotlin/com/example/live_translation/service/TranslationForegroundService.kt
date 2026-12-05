package com.example.live_translation.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.example.live_translation.MainActivity
import com.example.live_translation.R
import com.example.live_translation.data.SettingsRepository
import com.example.live_translation.engine.PipelineCoordinator
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.overlay.FloatingOverlayController
import com.example.live_translation.state.LiveTranslationStateHolder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class TranslationForegroundService : LifecycleService() {

    companion object {
        const val ACTION_START_INTERNAL = "com.example.live_translation.action.START_INTERNAL"
        const val ACTION_START_MIC = "com.example.live_translation.action.START_MIC"
        const val ACTION_PAUSE = "com.example.live_translation.action.PAUSE"
        const val ACTION_RESUME = "com.example.live_translation.action.RESUME"
        const val ACTION_STOP = "com.example.live_translation.action.STOP"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "live_translation_channel"
        private const val NOTIFICATION_ID = 1001
        private const val SAMPLE_RATE = 16_000

        fun createInternalAudioStartIntent(
            context: Context,
            resultCode: Int,
            data: Intent
        ): Intent = Intent(context, TranslationForegroundService::class.java).apply {
            action = ACTION_START_INTERNAL
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, data)
        }

        fun createMicStartIntent(context: Context): Intent =
            Intent(context, TranslationForegroundService::class.java).apply {
                action = ACTION_START_MIC
            }

        fun createStopIntent(context: Context): Intent =
            Intent(context, TranslationForegroundService::class.java).apply {
                action = ACTION_STOP
            }
    }

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var pipelineCoordinator: PipelineCoordinator
    private lateinit var overlayController: FloatingOverlayController

    private var settingsObserverJob: Job? = null
    private var captureThread: Thread? = null
    private val isCapturing = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)

    private var mediaProjection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private var currentSourceMode: AudioSourceMode = AudioSourceMode.INTERNAL_AUDIO

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Handler(Looper.getMainLooper()).post {
                stopCaptureAndService()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        settingsRepository = SettingsRepository(applicationContext)
        pipelineCoordinator = PipelineCoordinator(applicationContext, lifecycleScope)
        overlayController = FloatingOverlayController(
            context = this,
            scope = lifecycleScope,
            settingsRepository = settingsRepository,
            onTogglePause = { togglePause() },
            onStopService = { stopCaptureAndService() }
        )
        settingsObserverJob = lifecycleScope.launch {
            settingsRepository.settingsFlow.collect { updated ->
                pipelineCoordinator.updateSettings(updated)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START_INTERNAL -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                startForegroundWithType(
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                    isPaused = false
                )
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    LiveTranslationStateHolder.setError("Screen/audio capture permission was denied", keepRunning = false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startSession(AudioSourceMode.INTERNAL_AUDIO, resultCode, resultData)
            }

            ACTION_START_MIC -> {
                startForegroundWithType(
                    micServiceType(),
                    isPaused = false
                )
                startSession(AudioSourceMode.MICROPHONE, Activity.RESULT_CANCELED, null)
            }

            ACTION_PAUSE -> setPausedState(true)
            ACTION_RESUME -> setPausedState(false)
            ACTION_STOP -> stopCaptureAndService()
            else -> {
                startForegroundWithType(
                    micServiceType(),
                    isPaused = false
                )
                stopCaptureAndService()
            }
        }
        return START_NOT_STICKY
    }

    private fun startSession(
        sourceMode: AudioSourceMode,
        resultCode: Int,
        resultData: Intent?
    ) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            LiveTranslationStateHolder.setError("Microphone/Audio permission is required", keepRunning = false)
            stopSelf()
            return
        }

        stopAudioResourcesOnly()
        currentSourceMode = sourceMode
        isPaused.set(false)

        lifecycleScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            LiveTranslationStateHolder.setServiceStarting(sourceMode, settings.engineMode)
            overlayController.show(settings)

            val pipelineReady = pipelineCoordinator.start(settings)
            if (!pipelineReady) {
                // Keep overlay open showing the actionable error message
                return@launch
            }

            try {
                val record = createAudioRecord(sourceMode, resultCode, resultData)
                audioRecord = record
                startAudioReadLoop(record, settings)
            } catch (t: Throwable) {
                LiveTranslationStateHolder.setError(
                    "Unable to start audio capture: ${t.message}",
                    keepRunning = true
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(
        sourceMode: AudioSourceMode,
        resultCode: Int,
        resultData: Intent?
    ): AudioRecord {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        val minBufSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val bufferSize = maxOf(minBufSize * 2, 8192)

        return if (sourceMode == AudioSourceMode.INTERNAL_AUDIO) {
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = projectionManager.getMediaProjection(resultCode, resultData!!)
                ?: throw IllegalStateException("MediaProjection token could not be created")
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
            mediaProjection = projection

            val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()
        } else {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .build()
        }
    }

    private fun startAudioReadLoop(record: AudioRecord, settings: AppSettings) {
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            throw IllegalStateException("AudioRecord failed to initialize")
        }
        record.startRecording()
        isCapturing.set(true)
        LiveTranslationStateHolder.setListening(currentSourceMode, settings.engineMode)

        val thread = Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            val buffer = ByteArray(4096)
            while (isCapturing.get()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0 && !isPaused.get()) {
                    pipelineCoordinator.onAudioFrame(buffer, read)
                } else if (read < 0) {
                    break
                }
            }
        }, "AudioCaptureThread")
        captureThread = thread
        thread.start()
    }

    private fun togglePause() {
        setPausedState(!isPaused.get())
    }

    private fun setPausedState(paused: Boolean) {
        isPaused.set(paused)
        pipelineCoordinator.setPaused(paused)
        LiveTranslationStateHolder.setPaused(paused)
        val type = if (currentSourceMode == AudioSourceMode.INTERNAL_AUDIO) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            micServiceType()
        }
        startForegroundWithType(type, isPaused = paused)
    }

    private fun micServiceType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
    }

    private fun stopAudioResourcesOnly() {
        isCapturing.set(false)
        captureThread?.interrupt()
        captureThread = null

        runCatching {
            audioRecord?.let {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    it.stop()
                }
                it.release()
            }
        }
        audioRecord = null

        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
    }

    private fun stopCaptureAndService() {
        stopAudioResourcesOnly()
        overlayController.hide()
        lifecycleScope.launch {
            pipelineCoordinator.stop()
            LiveTranslationStateHolder.setStopped()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        settingsObserverJob?.cancel()
        stopAudioResourcesOnly()
        overlayController.hide()
        pipelineCoordinator.release()
        LiveTranslationStateHolder.setStopped()
        super.onDestroy()
    }

    private fun startForegroundWithType(serviceType: Int, isPaused: Boolean) {
        val notification = buildNotification(isPaused)
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            createStopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseResumeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, TranslationForegroundService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val sourceLabel = if (currentSourceMode == AudioSourceMode.INTERNAL_AUDIO) {
            "device audio"
        } else {
            "microphone"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(if (isPaused) "Paused ($sourceLabel)" else "Listening to $sourceLabel (JA → EN)")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (isPaused) "Resume" else "Pause",
                pauseResumeIntent
            )
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
