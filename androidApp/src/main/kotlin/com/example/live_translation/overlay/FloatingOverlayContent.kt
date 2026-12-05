package com.example.live_translation.overlay

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.live_translation.model.AppSettings
import com.example.live_translation.model.AudioSourceMode
import com.example.live_translation.model.CaptureStatus
import com.example.live_translation.model.LiveTranslationState

@Composable
fun FloatingOverlayContent(
    state: LiveTranslationState,
    settings: AppSettings,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onResizeWidth: (dx: Float) -> Unit,
    onResizeEnd: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenApp: () -> Unit,
    onStopService: () -> Unit
) {
    var isCollapsed by remember { mutableStateOf(false) }

    val statusColor by animateColorAsState(
        targetValue = when (state.status) {
            CaptureStatus.LISTENING -> if (state.audioLevel > 0.08f) Color(0xFF4ADE80) else Color(0xFF22C55E)
            CaptureStatus.TRANSLATING -> Color(0xFFFBBF24)
            CaptureStatus.PAUSED -> Color(0xFF94A3B8)
            CaptureStatus.STARTING -> Color(0xFF38BDF8)
            CaptureStatus.ERROR -> Color(0xFFF87171)
            CaptureStatus.STOPPED -> Color(0xFF64748B)
        },
        label = "statusDot"
    )

    val bgColor = Color(0xFF0F172A).copy(alpha = settings.overlayOpacity)
    val borderColor = Color.White.copy(alpha = 0.16f)

    if (isCollapsed) {
        Surface(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd
                    ) { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .border(1.dp, borderColor, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = bgColor,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = "JA→EN",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                OverlaySmallIconButton(
                    icon = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (state.isPaused) "Resume" else "Pause",
                    onClick = onTogglePause
                )
                OverlaySmallIconButton(
                    icon = Icons.Rounded.ExpandMore,
                    contentDescription = "Expand",
                    onClick = { isCollapsed = false }
                )
                OverlaySmallIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Stop",
                    tint = Color(0xFFFCA5A5),
                    onClick = onStopService
                )
            }
        }
        return
    }

    Surface(
        modifier = Modifier
            .width(settings.overlayWidthDp.dp)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Draggable header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.06f))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd
                        ) { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = "Drag overlay",
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                val sourceLabel = if (state.activeAudioSource == AudioSourceMode.INTERNAL_AUDIO) {
                    "Device"
                } else {
                    "Mic"
                }
                Text(
                    text = "${state.activeEngine.badge} · $sourceLabel",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                OverlaySmallIconButton(
                    icon = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (state.isPaused) "Resume" else "Pause",
                    onClick = onTogglePause
                )
                OverlaySmallIconButton(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open app",
                    onClick = onOpenApp
                )
                OverlaySmallIconButton(
                    icon = Icons.Rounded.ExpandLess,
                    contentDescription = "Minimize",
                    onClick = { isCollapsed = true }
                )
                OverlaySmallIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Stop",
                    tint = Color(0xFFFCA5A5),
                    onClick = onStopService
                )
            }

            // Subtitle area (also draggable for convenience)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragEnd
                        ) { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Optional faded previous utterance
                val prev = state.previousEntry
                if (settings.showPreviousSubtitle && prev != null &&
                    (prev.sourceText != state.currentSourceText || prev.translatedText != state.currentTranslatedText)
                ) {
                    if (settings.showSourceText && prev.sourceText.isNotBlank()) {
                        Text(
                            text = prev.sourceText,
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = (settings.overlayFontSizeSp - 3f).coerceAtLeast(11f).sp,
                            lineHeight = (settings.overlayFontSizeSp + 1f).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (prev.translatedText.isNotBlank()) {
                        Text(
                            text = prev.translatedText,
                            color = Color(0xFFFDE68A).copy(alpha = 0.50f),
                            fontSize = (settings.overlayFontSizeSp - 2f).coerceAtLeast(11f).sp,
                            lineHeight = (settings.overlayFontSizeSp + 2f).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = Color.White.copy(alpha = 0.10f)
                    )
                }

                val hasContent = state.currentSourceText.isNotBlank() || state.currentTranslatedText.isNotBlank()
                if (!hasContent) {
                    Text(
                        text = when {
                            state.isPaused -> "Paused — tap Play to resume"
                            state.status == CaptureStatus.TRANSLATING -> "Translating audio..."
                            else -> "Listening for Japanese audio..."
                        },
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = (settings.overlayFontSizeSp - 1f).coerceAtLeast(12f).sp,
                        fontStyle = FontStyle.Italic
                    )
                } else {
                    if (settings.showSourceText && state.currentSourceText.isNotBlank()) {
                        Text(
                            text = state.currentSourceText,
                            color = if (state.isPartial) {
                                Color(0xFFBAE6FD).copy(alpha = 0.85f)
                            } else {
                                Color(0xFFE0F2FE)
                            },
                            fontSize = settings.overlayFontSizeSp.sp,
                            lineHeight = (settings.overlayFontSizeSp + 6f).sp,
                            fontWeight = FontWeight.Normal
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (state.currentTranslatedText.isNotBlank()) {
                        Text(
                            text = state.currentTranslatedText,
                            color = Color(0xFFFEF08A),
                            fontSize = (settings.overlayFontSizeSp + 1f).sp,
                            lineHeight = (settings.overlayFontSizeSp + 7f).sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (state.isPartial) {
                        Text(
                            text = "...",
                            color = Color(0xFFFEF08A).copy(alpha = 0.55f),
                            fontSize = settings.overlayFontSizeSp.sp
                        )
                    }
                }
            }

            // Bottom subtle resize handle row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = onResizeEnd,
                                onDragCancel = onResizeEnd
                            ) { change, dragAmount ->
                                change.consume()
                                onResizeWidth(dragAmount.x)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "◢",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlaySmallIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = Color.White.copy(alpha = 0.85f),
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(26.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}
