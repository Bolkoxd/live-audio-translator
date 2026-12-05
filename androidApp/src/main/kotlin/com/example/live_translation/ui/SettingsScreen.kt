package com.example.live_translation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.EngineMode
import com.example.live_translation.model.LiveTranslationState
import com.example.live_translation.model.ModelDownloadState
import com.example.live_translation.model.SourceLanguage
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    liveState: LiveTranslationState,
    onSelectEngine: (EngineMode) -> Unit,
    onSelectSourceLanguage: (SourceLanguage) -> Unit,
    onSaveGeminiConfig: (apiKey: String, model: String) -> Unit,
    onSaveOpenAiConfig: (apiKey: String, baseUrl: String, transcribeModel: String, translateModel: String) -> Unit,
    onDownloadVosk: () -> Unit,
    onCancelVoskDownload: () -> Unit,
    onDeleteVosk: () -> Unit,
    onDownloadMlKit: () -> Unit,
    onDeleteMlKit: () -> Unit,
    onUpdateOverlayAppearance: (opacity: Float?, fontSizeSp: Float?, showSourceText: Boolean?, showPrevious: Boolean?) -> Unit,
    onToggleLivePartial: (Boolean) -> Unit,
    onUpdateVadConfig: (sensitivity: Float?, maxChunkDurationSec: Float?) -> Unit
) {
    var geminiKey by remember { mutableStateOf(settings.geminiApiKey) }
    var geminiModel by remember { mutableStateOf(settings.geminiModel) }
    var showGeminiKey by remember { mutableStateOf(false) }

    var openAiKey by remember { mutableStateOf(settings.openAiApiKey) }
    var openAiBaseUrl by remember { mutableStateOf(settings.openAiBaseUrl) }
    var openAiTranscribeModel by remember { mutableStateOf(settings.openAiTranscribeModel) }
    var openAiTranslateModel by remember { mutableStateOf(settings.openAiTranslateModel) }
    var showOpenAiKey by remember { mutableStateOf(false) }

    LaunchedEffect(settings.geminiApiKey, settings.geminiModel) {
        if (geminiKey.isEmpty() && settings.geminiApiKey.isNotEmpty()) geminiKey = settings.geminiApiKey
        geminiModel = settings.geminiModel
    }

    LaunchedEffect(
        settings.openAiApiKey,
        settings.openAiBaseUrl,
        settings.openAiTranscribeModel,
        settings.openAiTranslateModel
    ) {
        if (openAiKey.isEmpty() && settings.openAiApiKey.isNotEmpty()) openAiKey = settings.openAiApiKey
        openAiBaseUrl = settings.openAiBaseUrl
        openAiTranscribeModel = settings.openAiTranscribeModel
        openAiTranslateModel = settings.openAiTranslateModel
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Engine & Source Language
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Engine & Language",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = "Engine & Model Selection",
                        style = MaterialTheme.typography.labelLarge
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EngineMode.entries.forEach { mode ->
                            val isSelected = settings.engineMode == mode
                            val cardBorderColor = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }

                            Card(
                                onClick = { if (!liveState.isServiceRunning) onSelectEngine(mode) },
                                enabled = !liveState.isServiceRunning,
                                shape = RoundedCornerShape(12.dp),
                                colors = androidx.compose.material3.CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ),
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = cardBorderColor
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = mode.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { if (!liveState.isServiceRunning) onSelectEngine(mode) },
                                            enabled = !liveState.isServiceRunning,
                                            label = { Text(mode.badge) }
                                        )
                                    }

                                    Text(
                                        text = mode.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row {
                                            Text("Setup: ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Text(mode.setup, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Row {
                                            Text("Size: ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Text(mode.size, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Row {
                                            Text("Quality: ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Text(mode.quality, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Row {
                                            Text("Phone Load: ", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            Text(mode.phoneLoad, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.size(4.dp))

                    Text(
                        text = "Source Language",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SourceLanguage.entries.forEach { lang ->
                            val enabled = !liveState.isServiceRunning &&
                                (!settings.engineMode.isOffline || lang == SourceLanguage.JAPANESE)
                            FilterChip(
                                selected = settings.sourceLanguage == lang,
                                onClick = { onSelectSourceLanguage(lang) },
                                enabled = enabled,
                                label = { Text(lang.displayName) }
                            )
                        }
                    }
                    if (settings.engineMode.isOffline) {
                        Text(
                            text = "Offline engines process Japanese speech directly on-device using local speech and translation models.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Offline Models Card
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Offline Models (On-Device)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    ModelManagementRow(
                        title = "Vosk Japanese Speech (~48 MB)",
                        subtitle = "vosk-model-small-ja-0.22 (Apache 2.0)",
                        state = liveState.voskModelState,
                        onDownload = onDownloadVosk,
                        onCancel = onCancelVoskDownload,
                        onDelete = onDeleteVosk
                    )

                    HorizontalDivider()

                    ModelManagementRow(
                        title = "ML Kit Translation (~30 MB)",
                        subtitle = "On-device Japanese → English translator",
                        state = liveState.mlKitModelState,
                        onDownload = onDownloadMlKit,
                        onCancel = null,
                        onDelete = onDeleteMlKit
                    )

                    HorizontalDivider()

                    SwitchRow(
                        title = "Live partial translation",
                        subtitle = "Translate Japanese text while speech is still ongoing",
                        checked = settings.livePartialTranslation,
                        onCheckedChange = onToggleLivePartial
                    )
                }
            }
        }

        // Offline Upgrade Guide Card
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Offline Engine Upgrade Guide & Recommendations",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = "If you want to upgrade your offline translation experience beyond Vosk + ML Kit:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "💡 Recommended Upgrade Path",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "1. Swap Vosk → sherpa-onnx (SenseVoice-Small) or whisper.cpp (Kotoba-Whisper) first for noticeably better Japanese STT & punctuation (~250–450 MB).\n" +
                                       "2. Optionally add a 1.5B–3B on-device LLM (Qwen/Gemma 4-bit via LiteRT-LM or llama.cpp) for cloud-like offline translation on devices with Snapdragon 8 Gen 2+ or newer Tensor (~1.5–2.5 GB).",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Gemini BYOK Card
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Gemini API (Bring Your Own Key)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Stored locally on your device. Uses a single multimodal request for transcription + English translation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        label = { Text("Gemini API Key") },
                        singleLine = true,
                        visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                Icon(
                                    imageVector = if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle visibility"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = geminiModel,
                        onValueChange = { geminiModel = it },
                        label = { Text("Gemini Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash").forEach { preset ->
                            FilterChip(
                                selected = geminiModel == preset,
                                onClick = { geminiModel = preset },
                                label = { Text(preset) }
                            )
                        }
                    }

                    Button(
                        onClick = { onSaveGeminiConfig(geminiKey, geminiModel) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Save Gemini Config")
                    }
                }
            }
        }

        // OpenAI-Compatible BYOK Card
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "OpenAI-Compatible API (BYOK)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Works with OpenAI, Groq, Together, or local Whisper + LLM servers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = openAiKey,
                        onValueChange = { openAiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = if (showOpenAiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showOpenAiKey = !showOpenAiKey }) {
                                Icon(
                                    imageVector = if (showOpenAiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle visibility"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = openAiBaseUrl,
                        onValueChange = { openAiBaseUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = openAiTranscribeModel,
                        onValueChange = { openAiTranscribeModel = it },
                        label = { Text("Transcription Model (e.g. gpt-transcribe, whisper-1)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = openAiTranslateModel,
                        onValueChange = { openAiTranslateModel = it },
                        label = { Text("Translation Chat Model (e.g. gpt-4o-mini)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveOpenAiConfig(
                                openAiKey,
                                openAiBaseUrl,
                                openAiTranscribeModel,
                                openAiTranslateModel
                            )
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Save OpenAI Config")
                    }
                }
            }
        }

        // Floating Window Appearance
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Floating Window Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = "Background Opacity: ${(settings.overlayOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.overlayOpacity,
                        onValueChange = { onUpdateOverlayAppearance(it, null, null, null) },
                        valueRange = 0.25f..0.96f
                    )

                    Text(
                        text = "Subtitle Font Size: ${settings.overlayFontSizeSp.roundToInt()} sp",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.overlayFontSizeSp,
                        onValueChange = { onUpdateOverlayAppearance(null, it, null, null) },
                        valueRange = 12f..26f
                    )

                    SwitchRow(
                        title = "Show Japanese text above translation",
                        subtitle = "Display original Japanese transcript on top",
                        checked = settings.showSourceText,
                        onCheckedChange = { onUpdateOverlayAppearance(null, null, it, null) }
                    )

                    SwitchRow(
                        title = "Show previous subtitle line",
                        subtitle = "Keep the previous line faded above the active subtitle",
                        checked = settings.showPreviousSubtitle,
                        onCheckedChange = { onUpdateOverlayAppearance(null, null, null, it) }
                    )
                }
            }
        }

        // Cloud Audio Chunking (VAD)
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Cloud Voice Activity Detection",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Controls when speech chunks are sent in Gemini / OpenAI mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Speech Sensitivity: ${(settings.vadSensitivity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.vadSensitivity,
                        onValueChange = { onUpdateVadConfig(it, null) },
                        valueRange = 0.1f..0.95f
                    )

                    Text(
                        text = "Max Utterance Chunk: ${"%.1f".format(settings.maxChunkDurationSec)} s",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.maxChunkDurationSec,
                        onValueChange = { onUpdateVadConfig(null, it) },
                        valueRange = 2.5f..10.0f
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelManagementRow(
    title: String,
    subtitle: String,
    state: ModelDownloadState,
    onDownload: () -> Unit,
    onCancel: (() -> Unit)?,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            when (state) {
                is ModelDownloadState.Ready -> {
                    OutlinedButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
                is ModelDownloadState.Downloading -> {
                    if (onCancel != null) {
                        OutlinedButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                }
                is ModelDownloadState.Extracting, is ModelDownloadState.Checking -> Unit
                is ModelDownloadState.NotDownloaded, is ModelDownloadState.Error -> {
                    Button(onClick = onDownload) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Download")
                    }
                }
            }
        }

        if (state is ModelDownloadState.Downloading) {
            if (state.detail.isNotBlank()) {
                Text(state.detail, style = MaterialTheme.typography.labelSmall)
            }
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth()
            )
        } else if (state is ModelDownloadState.Extracting) {
            Text("Extracting...", style = MaterialTheme.typography.labelSmall)
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (state is ModelDownloadState.Error) {
            Text(
                text = state.message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
