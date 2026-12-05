package com.example.live_translation.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.live_translation.MainActivity
import com.example.live_translation.data.SettingsRepository
import com.example.live_translation.model.AppSettings
import com.example.live_translation.state.LiveTranslationStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class FloatingOverlayController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settingsRepository: SettingsRepository,
    private val onTogglePause: () -> Unit,
    private val onStopService: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var latestSettings = AppSettings()

    fun show(initialSettings: AppSettings) {
        if (composeView != null) return
        if (!Settings.canDrawOverlays(context)) return

        latestSettings = initialSettings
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
            gravity = Gravity.TOP or Gravity.START
            x = initialSettings.overlayX
            y = initialSettings.overlayY
        }
        layoutParams = params

        val themedContext = ContextThemeWrapper(context, android.R.style.Theme_Material_NoActionBar)
        val view = ComposeView(themedContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val uiState by LiveTranslationStateHolder.state.collectAsState()
                val settings by settingsRepository.settingsFlow.collectAsState(initial = latestSettings)
                latestSettings = settings

                FloatingOverlayContent(
                    state = uiState,
                    settings = settings,
                    onDrag = { dx, dy ->
                        val p = this@FloatingOverlayController.layoutParams ?: return@FloatingOverlayContent
                        p.x = (p.x + dx.roundToInt()).coerceAtLeast(0)
                        p.y = (p.y + dy.roundToInt()).coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(this@apply, p) }
                    },
                    onDragEnd = {
                        val p = this@FloatingOverlayController.layoutParams ?: return@FloatingOverlayContent
                        scope.launch {
                            settingsRepository.saveOverlayBounds(p.x, p.y)
                        }
                    },
                    onResizeWidth = { dx ->
                        val density = resources.displayMetrics.density
                        val deltaDp = (dx / density).roundToInt()
                        if (deltaDp != 0) {
                            val newWidth = (latestSettings.overlayWidthDp + deltaDp).coerceIn(220, 600)
                            scope.launch {
                                val p = this@FloatingOverlayController.layoutParams
                                settingsRepository.saveOverlayBounds(
                                    x = p?.x ?: latestSettings.overlayX,
                                    y = p?.y ?: latestSettings.overlayY,
                                    widthDp = newWidth
                                )
                            }
                        }
                    },
                    onResizeEnd = {},
                    onTogglePause = onTogglePause,
                    onOpenApp = {
                        val launchIntent = Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        context.startActivity(launchIntent)
                    },
                    onStopService = onStopService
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
