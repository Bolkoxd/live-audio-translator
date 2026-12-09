package com.example.live_translation.ocr

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.live_translation.overlay.OverlayLifecycleOwner
import kotlin.math.roundToInt

/**
 * Small draggable floating bubble shown while the OCR session is active.
 * Tap it to start a region selection; drag it out of the way.
 */
class OcrBubbleController(
    private val context: Context,
    private val onScanRequested: () -> Unit,
    private val onStopRequested: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    // typed alias so Compose lambda captures resolve x/y correctly

    fun show() {
        if (composeView != null) return
        if (!Settings.canDrawOverlays(context)) return

        val owner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
        }
        lifecycleOwner = owner

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16
            y = 220
        }
        layoutParams = params

        val themedContext = ContextThemeWrapper(context, android.R.style.Theme_Material_NoActionBar)
        val view = ComposeView(themedContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val uiState by OcrStateHolder.state.collectAsState()
                OcrBubbleContent(
                    state = uiState,
                    onTap = onScanRequested,
                    onClose = onStopRequested,
                    onDrag = { dx, dy ->
                        val p = layoutParams ?: return@OcrBubbleContent
                        val wmParams = p as WindowManager.LayoutParams
                        wmParams.x = (wmParams.x - dx.roundToInt()).coerceAtLeast(0)
                        wmParams.y = (wmParams.y + dy.roundToInt()).coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(this@apply, wmParams) }
                    }
                )
            }
        }

        composeView = view
        windowManager.addView(view, params)
    }

    fun hide() {
        val view = composeView
        composeView = null
        if (view != null) {
            runCatching { windowManager.removeView(view) }
        }
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        layoutParams = null
    }
}

@Composable
private fun OcrBubbleContent(
    state: OcrUiState,
    onTap: () -> Unit,
    onClose: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit
) {
    val busy = state.status == OcrStatus.CAPTURING ||
        state.status == OcrStatus.RECOGNIZING ||
        state.status == OcrStatus.TRANSLATING ||
        state.status == OcrStatus.SELECTING

    val dotColor = when (state.status) {
        OcrStatus.READY, OcrStatus.DONE -> Color(0xFF4ADE80)
        OcrStatus.ERROR -> Color(0xFFF87171)
        OcrStatus.CAPTURING, OcrStatus.RECOGNIZING, OcrStatus.TRANSLATING, OcrStatus.SELECTING -> Color(0xFFFBBF24)
        else -> Color(0xFF94A3B8)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.88f),
        shadowElevation = 8.dp,
        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
    ) {
        Row(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount.x, dragAmount.y)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onTap() })
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.CenterFocusStrong,
                contentDescription = "Scan Japanese text",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (busy) "Scanning..." else "Scan JP",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(2.dp))
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Stop OCR",
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
