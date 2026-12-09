package com.example.live_translation.ocr

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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

/**
 * Full-screen transparent overlay used to drag-select a region of the screen.
 *
 * Reports the selection in overlay-window pixels (which match physical screen
 * pixels for a full-screen window). The caller maps it onto the captured
 * bitmap via [RegionMath.scaleRect].
 */
class RegionSelectionController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    /**
     * Shows the selection overlay.
     * @param onSelected called with the dragged rect in screen pixels, or null if cancelled/too small.
     */
    fun show(onSelected: (PixelRect?) -> Unit) {
        hide()
        if (!Settings.canDrawOverlays(context)) {
            onSelected(null)
            return
        }

        val owner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
        }
        lifecycleOwner = owner

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        val themedContext = ContextThemeWrapper(context, android.R.style.Theme_Material_NoActionBar)
        val view = ComposeView(themedContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                RegionSelectionContent(
                    onSelected = { rect ->
                        hide()
                        onSelected(rect)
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
    }
}

@Composable
private fun RegionSelectionContent(onSelected: (PixelRect?) -> Unit) {
    var start by remember { mutableStateOf<Offset?>(null) }
    var current by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        start = offset
                        current = offset
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        current = change.position
                    },
                    onDragEnd = {
                        val s = start
                        val c = current
                        if (s != null && c != null) {
                            val rect = PixelRect.fromDrag(s.x, s.y, c.x, c.y)
                            onSelected(if (RegionMath.isMeaningfulSelection(rect)) rect else null)
                        } else {
                            onSelected(null)
                        }
                        start = null
                        current = null
                    },
                    onDragCancel = {
                        onSelected(null)
                        start = null
                        current = null
                    }
                )
            }
    ) {
        val s = start
        val c = current
        if (s != null && c != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val left = minOf(s.x, c.x)
                val top = minOf(s.y, c.y)
                val width = kotlin.math.abs(c.x - s.x)
                val height = kotlin.math.abs(c.y - s.y)
                drawRect(
                    color = Color(0xFF38BDF8),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(width = 3f)
                )
                drawRect(
                    color = Color(0xFF38BDF8).copy(alpha = 0.18f),
                    topLeft = Offset(left, top),
                    size = Size(width, height)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0F172A).copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
        ) {
            Text(
                text = "Drag over the Japanese text, then release",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}
