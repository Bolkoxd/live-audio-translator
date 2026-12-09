package com.example.live_translation.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.model.CaptureStatus
import com.example.live_translation.model.EngineMode
import com.example.live_translation.model.LiveTranslationState
import com.example.live_translation.model.ModelDownloadState
import com.example.live_translation.ocr.OcrStatus
import com.example.live_translation.ocr.OcrUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    liveState: LiveTranslationState,
    settings: AppSettings,
    hasAudioPermission: Boolean,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectAudioSource: (AudioSourceMode) -> Unit,
    onSelectEngine: (EngineMode) -> Unit,
    onDownloadOfflineModels: () -> Unit,
    onStartTranslator: () -> Unit,
    onTogglePause: () -> Unit,
    onStopTranslator: () -> Unit,
    onClearSubtitles: () -> Unit,
    onDismissError: () -> Unit,
    onNavigateToSettings: () -> Unit,
    ocrState: OcrUiState = OcrUiState(),
    onStartOcrScanner: () -> Unit = {},
    onStopOcrScanner: () -> Unit = {},
    onClearOcrResult: () -> Unit = {}
) {
    val offlineReady = liveState.voskModelState is ModelDownloadState.Ready &&
        liveState.mlKitModelState is ModelDownloadState.Ready

    val engineReady = when (settings.engineMode) {
        EngineMode.OFFLINE_VOSK_MLKIT -> offlineReady
        EngineMode.GEMINI_API -> settings.geminiApiKey.isNotBlank()
        EngineMode.OPENAI_API -> settings.openAiApiKey.isNotBlank()
    }

    val allPermissionsReady = hasAudioPermission && hasOverlayPermission && hasNotificationPermission

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Error banner if present
        if (!liveState.errorMessage.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = liveState.errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissError) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }

        // Primary Control Card
        item {
            val containerColor by animateColorAsState(
                targetValue = if (liveState.isServiceRunning) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                label = "controlCardBg"
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = containerColor),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (liveState.isServiceRunning) {
                                    "Floating Translator: ${liveState.status.label}"
                                } else {
                                    "Ready to Translate"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (liveState.isServiceRunning) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Input Audio Level",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { liveState.audioLevel },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!liveState.isServiceRunning) {
                            Button(
                                onClick = onStartTranslator,
                                enabled = allPermissionsReady && engineReady,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 14.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Start Floating Window")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onTogglePause,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = if (liveState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (liveState.isPaused) "Resume" else "Pause")
                            }
                            Button(
                                onClick = onStopTranslator,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop")
                            }
                        }
                    }

                    if (!liveState.isServiceRunning && (!allPermissionsReady || !engineReady)) {
                        Text(
                            text = "Complete the setup items below to enable the floating translator.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Permissions & Readiness Card
        if (!allPermissionsReady || !engineReady ||
            liveState.voskModelState is ModelDownloadState.Downloading ||
            liveState.voskModelState is ModelDownloadState.Extracting ||
            liveState.mlKitModelState is ModelDownloadState.Downloading
        ) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Setup Checklist",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        PermissionRow(
                            title = "Audio Capture Permission",
                            subtitle = "Required by Android for internal audio & mic capture",
                            granted = hasAudioPermission,
                            actionLabel = "Grant",
                            onAction = onRequestAudioPermission
                        )

                        PermissionRow(
                            title = "Floating Overlay Permission",
                            subtitle = "Allows displaying subtitles on top of other apps",
                            granted = hasOverlayPermission,
                            actionLabel = "Allow",
                            onAction = onRequestOverlayPermission
                        )

                        PermissionRow(
                            title = "Notifications Permission",
                            subtitle = "Keeps the audio translation service active",
                            granted = hasNotificationPermission,
                            actionLabel = "Grant",
                            onAction = onRequestNotificationPermission
                        )

                        HorizontalDivider()

                        if (settings.engineMode == EngineMode.OFFLINE_VOSK_MLKIT) {
                            OfflineModelsSetupRow(
                                voskState = liveState.voskModelState,
                                mlKitState = liveState.mlKitModelState,
                                onDownloadBoth = onDownloadOfflineModels
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${settings.engineMode.badge} API Key",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (engineReady) "Configured" else "Required for ${settings.engineMode.badge} mode",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!engineReady) {
                                    Button(onClick = onNavigateToSettings) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Configure")
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Ready",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Audio Source Selector
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Audio Input Source",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AudioSourceMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.audioSourceMode == mode,
                                onClick = { onSelectAudioSource(mode) },
                                enabled = !liveState.isServiceRunning,
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AudioSourceMode.entries.size
                                ),
                                icon = {
                                    Icon(
                                        imageVector = if (mode == AudioSourceMode.INTERNAL_AUDIO) {
                                            Icons.Rounded.Headphones
                                        } else {
                                            Icons.Rounded.Mic
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            ) {
                                Text(
                                    text = if (mode == AudioSourceMode.INTERNAL_AUDIO) "Device Audio" else "Microphone",
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Text(
                        text = settings.audioSourceMode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (settings.audioSourceMode == AudioSourceMode.INTERNAL_AUDIO) {
                        Text(
                            text = "Note: Some DRM video apps block internal audio capture; use Microphone mode as a fallback.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Engine Switcher
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Translation Engine",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = onNavigateToSettings) {
                            Text("Settings")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EngineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.engineMode == mode,
                                onClick = { if (!liveState.isServiceRunning) onSelectEngine(mode) },
                                enabled = !liveState.isServiceRunning,
                                label = { Text(mode.badge) }
                            )
                        }
                    }

                    Text(
                        text = settings.engineMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // In-app Live Preview Card
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Preview (${settings.sourceLanguage.displayName} → English)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (liveState.currentSourceText.isNotBlank() || liveState.currentTranslatedText.isNotBlank()) {
                            TextButton(onClick = onClearSubtitles) {
                                Text("Clear")
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (liveState.currentSourceText.isBlank() && liveState.currentTranslatedText.isBlank()) {
                                Text(
                                    text = if (liveState.status == CaptureStatus.LISTENING) {
                                        "Listening... Play Japanese audio or speak."
                                    } else {
                                        "Subtitles will appear here and in the floating window."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                if (liveState.currentSourceText.isNotBlank()) {
                                    Text(
                                        text = liveState.currentSourceText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (liveState.currentTranslatedText.isNotBlank()) {
                                    Text(
                                        text = liveState.currentTranslatedText,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Screen Text Scanner (Japanese OCR) Card
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Screen Text Scanner",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (ocrState.isRunning) {
                            Text(
                                text = ocrState.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Text(
                        text = "Select any area of the screen to copy Japanese text. " +
                            "Grant screen capture, switch to the app with Japanese text, " +
                            "tap the floating Scan bubble, then drag over the text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!hasOverlayPermission) {
                        Text(
                            text = "Floating overlay permission is required for the scan bubble and selection box.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!ocrState.isRunning) {
                            Button(
                                onClick = onStartOcrScanner,
                                enabled = hasOverlayPermission,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Start Screen Scanner")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onStopOcrScanner,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Scanner")
                            }
                        }
                    }

                    if (!ocrState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = ocrState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (ocrState.lastRecognizedText.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Last copied Japanese text",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    TextButton(onClick = onClearOcrResult) {
                                        Text("Clear")
                                    }
                                }
                                Text(
                                    text = ocrState.lastRecognizedText,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (ocrState.lastTranslatedText.isNotBlank()) {
                                    Text(
                                        text = ocrState.lastTranslatedText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Scans: ${ocrState.scanCount} · Status: ${ocrState.status.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Granted",
                tint = MaterialTheme.colorScheme.primary
            )
        } else {
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun OfflineModelsSetupRow(
    voskState: ModelDownloadState,
    mlKitState: ModelDownloadState,
    onDownloadBoth: () -> Unit
) {
    val isDownloading = voskState is ModelDownloadState.Downloading ||
        voskState is ModelDownloadState.Extracting ||
        mlKitState is ModelDownloadState.Downloading

    val bothReady = voskState is ModelDownloadState.Ready && mlKitState is ModelDownloadState.Ready

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Offline Models (~78 MB total)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Vosk JA Speech (~48 MB) + ML Kit JA→EN (~30 MB)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            when {
                bothReady -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Ready",
                    tint = MaterialTheme.colorScheme.primary
                )
                !isDownloading -> Button(onClick = onDownloadBoth) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download")
                }
            }
        }

        if (voskState is ModelDownloadState.Downloading) {
            Text(
                text = "Speech model: ${voskState.detail}",
                style = MaterialTheme.typography.labelSmall
            )
            LinearProgressIndicator(
                progress = { voskState.progress },
                modifier = Modifier.fillMaxWidth()
            )
        } else if (voskState is ModelDownloadState.Extracting) {
            Text(
                text = "Extracting speech model...",
                style = MaterialTheme.typography.labelSmall
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (voskState is ModelDownloadState.Error) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = voskState.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (mlKitState is ModelDownloadState.Downloading) {
            Text(
                text = mlKitState.detail.ifBlank { "Downloading ML Kit translation model..." },
                style = MaterialTheme.typography.labelSmall
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (mlKitState is ModelDownloadState.Error) {
            Text(
                text = mlKitState.message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
