package computer.strange.puck.rotation

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Self-contained controller that enables 4-way (including 180-degree upside-down) screen rotation
 * via a 1x1 invisible, non-touchable Accessibility overlay requesting SCREEN_ORIENTATION_FULL_SENSOR.
 * Kept isolated in the `rotation` package so it can be cleanly extracted into its own app later.
 */
object UpsideDownRotationController {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    @Volatile
    private var hostContext: Context? = null

    @Volatile
    private var windowManager: WindowManager? = null

    @Volatile
    private var orientationView: View? = null

    val isServiceReady: Boolean
        get() = hostContext != null && windowManager != null

    fun attach(context: Context, wm: WindowManager) {
        hostContext = context
        windowManager = wm
        if (_enabled.value) {
            attachOrientationOverlay()
        }
        requestTileRefresh(context)
    }

    fun detach(context: Context) {
        detachOrientationOverlay()
        hostContext = null
        windowManager = null
        requestTileRefresh(context)
    }

    fun toggle(): Boolean {
        if (!isServiceReady) return false
        setEnabled(!_enabled.value)
        return true
    }

    fun setEnabled(enable: Boolean): Boolean {
        if (!isServiceReady) return false
        if (_enabled.value == enable) return true
        _enabled.value = enable
        if (enable) {
            attachOrientationOverlay()
        } else {
            detachOrientationOverlay()
        }
        hostContext?.let(::requestTileRefresh)
        return true
    }

    private fun attachOrientationOverlay() {
        if (orientationView != null) return
        val ctx = hostContext ?: return
        val wm = windowManager ?: return

        val view = View(ctx).apply {
            isClickable = false
            isFocusable = false
        }
        val params = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }

        runCatching {
            wm.addView(view, params)
            orientationView = view
        }
    }

    private fun detachOrientationOverlay() {
        val view = orientationView ?: return
        runCatching { windowManager?.removeViewImmediate(view) }
        orientationView = null
    }

    private fun requestTileRefresh(context: Context) {
        runCatching {
            TileService.requestListeningState(
                context.applicationContext,
                ComponentName(context.applicationContext, UpsideDownTileService::class.java),
            )
        }
    }
}
