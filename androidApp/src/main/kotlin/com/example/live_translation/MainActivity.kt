package com.example.live_translation

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.ui.HistoryScreen
import com.example.live_translation.ui.HomeScreen
import com.example.live_translation.ui.MainViewModel
import com.example.live_translation.ui.SettingsScreen
import com.example.live_translation.ui.theme.LiveTranslationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            LiveTranslationTheme {
                LiveTranslationApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveTranslationApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsState()
    val liveState by viewModel.liveState.collectAsState()
    val ocrState by viewModel.ocrState.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }

    var hasAudioPermission by remember {
        mutableStateOf(checkPermission(context, Manifest.permission.RECORD_AUDIO))
    }
    var hasOverlayPermission by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                checkPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        )
    }

    fun refreshPermissions() {
        hasAudioPermission = checkPermission(context, Manifest.permission.RECORD_AUDIO)
        hasOverlayPermission = Settings.canDrawOverlays(context)
        hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
                viewModel.refreshModelStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    val overlayPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startInternalAudioService(result.resultCode, result.data!!)
        }
    }

    val ocrProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startOcrService(result.resultCode, result.data!!)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (selectedTab) {
                            0 -> "Live Translation"
                            1 -> "History"
                            else -> "Settings"
                        }
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Translate, contentDescription = "Live") },
                    label = { Text("Live") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.History, contentDescription = "History") },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> HomeScreen(
                    liveState = liveState,
                    settings = settings,
                    hasAudioPermission = hasAudioPermission,
                    hasOverlayPermission = hasOverlayPermission,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestAudioPermission = {
                        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestOverlayPermission = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        overlayPermLauncher.launch(intent)
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onSelectAudioSource = viewModel::setAudioSourceMode,
                    onSelectEngine = viewModel::setEngineMode,
                    onDownloadOfflineModels = viewModel::downloadOfflineModels,
                    onStartTranslator = {
                        if (settings.audioSourceMode == AudioSourceMode.INTERNAL_AUDIO) {
                            val projectionManager =
                                context.getSystemService(MediaProjectionManager::class.java)
                            mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                        } else {
                            viewModel.startMicrophoneService()
                        }
                    },
                    onTogglePause = viewModel::togglePauseService,
                    onStopTranslator = viewModel::stopService,
                    onClearSubtitles = viewModel::clearCurrentSubtitles,
                    onDismissError = viewModel::dismissError,
                    onNavigateToSettings = { selectedTab = 2 },
                    ocrState = ocrState,
                    onStartOcrScanner = {
                        val projectionManager =
                            context.getSystemService(MediaProjectionManager::class.java)
                        ocrProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
                    },
                    onStopOcrScanner = viewModel::stopOcrService,
                    onClearOcrResult = viewModel::clearOcrResult
                )

                1 -> HistoryScreen(
                    history = liveState.history,
                    onClearHistory = viewModel::clearHistory
                )

                2 -> SettingsScreen(
                    settings = settings,
                    liveState = liveState,
                    onSelectEngine = viewModel::setEngineMode,
                    onSelectSourceLanguage = viewModel::setSourceLanguage,
                    onSaveGeminiConfig = viewModel::saveGeminiConfig,
                    onSaveOpenAiConfig = viewModel::saveOpenAiConfig,
                    onDownloadVosk = viewModel::downloadVoskModel,
                    onCancelVoskDownload = viewModel::cancelVoskDownload,
                    onDeleteVosk = viewModel::deleteVoskModel,
                    onDownloadMlKit = viewModel::downloadMlKitModel,
                    onDeleteMlKit = viewModel::deleteMlKitModel,
                    onUpdateOverlayAppearance = viewModel::updateOverlayAppearance,
                    onToggleLivePartial = viewModel::setLivePartialTranslation,
                    onUpdateVadConfig = viewModel::updateVadConfig
                )
            }
        }
    }
}

private fun checkPermission(context: android.content.Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
