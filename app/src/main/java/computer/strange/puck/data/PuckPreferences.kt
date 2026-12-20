package computer.strange.puck.data

import android.content.Context
import computer.strange.puck.domain.CursorColorMode
import computer.strange.puck.domain.CursorStyle
import computer.strange.puck.domain.DragStripMode
import computer.strange.puck.domain.HoldDragMode
import computer.strange.puck.domain.OverlayRect
import computer.strange.puck.domain.PointerStyle
import computer.strange.puck.domain.TrackpadConfig
import computer.strange.puck.domain.TrackpadNotches
import computer.strange.puck.domain.TrackpadThemeId

class PuckPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun loadConfig(): TrackpadConfig {
        val styleName = prefs.getString(KEY_POINTER_STYLE, PointerStyle.SMOOTH.name)
        val style = runCatching { PointerStyle.valueOf(styleName ?: PointerStyle.SMOOTH.name) }
            .getOrDefault(PointerStyle.SMOOTH)
        return loadConfigForStyle(style)
    }

    fun loadConfigForStyle(style: PointerStyle): TrackpadConfig {
        val baseDefaults = TrackpadConfig(pointerStyle = style)
        val profileDefaults = TrackpadNotches.defaultsFor(style)
        val prefix = profilePrefix(style)

        val cursorStyleName = prefs.getString(KEY_CURSOR_STYLE, baseDefaults.cursorStyle.name)
        val cursorStyle = runCatching { CursorStyle.valueOf(cursorStyleName ?: baseDefaults.cursorStyle.name) }
            .getOrDefault(baseDefaults.cursorStyle)
        val cursorColorModeName = prefs.getString(KEY_CURSOR_COLOR_MODE, baseDefaults.cursorColorMode.name)
        val cursorColorMode = runCatching {
            CursorColorMode.valueOf(cursorColorModeName ?: baseDefaults.cursorColorMode.name)
        }.getOrDefault(baseDefaults.cursorColorMode)
        val themeId = prefs.getString(KEY_TRACKPAD_THEME, null)
            ?.takeIf { it.isNotBlank() }
            ?: TrackpadThemeId.DYNAMIC
        val trackpadOpacity = prefs.getFloat(KEY_TRACKPAD_OPACITY, baseDefaults.trackpadOpacity)
        val dragStripName = prefs.getString(KEY_DRAG_STRIP_MODE, baseDefaults.dragStripMode.name)
        val dragStripMode = runCatching { DragStripMode.valueOf(dragStripName ?: baseDefaults.dragStripMode.name) }
            .getOrDefault(baseDefaults.dragStripMode)
        val holdDragName = prefs.getString(KEY_HOLD_DRAG_MODE, baseDefaults.holdDragMode.name)
        val holdDragMode = runCatching { HoldDragMode.valueOf(holdDragName ?: baseDefaults.holdDragMode.name) }
            .getOrDefault(baseDefaults.holdDragMode)

        return TrackpadConfig(
            pointerStyle = style,
            cursorStyle = cursorStyle,
            cursorColorMode = cursorColorMode,
            themeId = themeId,
            trackpadOpacity = trackpadOpacity,
            dragStripMode = dragStripMode,
            holdDragMode = holdDragMode,
            shizukuEnabled = prefs.getBoolean(KEY_SHIZUKU_ENABLED, baseDefaults.shizukuEnabled),
            flippedLayout = prefs.getBoolean(KEY_FLIPPED_LAYOUT, baseDefaults.flippedLayout),
            desktopHoldButtonEnabled = prefs.getBoolean(KEY_DESKTOP_HOLD_BUTTON, baseDefaults.desktopHoldButtonEnabled),
            sensitivity = prefs.getFloat("${prefix}$KEY_SENSITIVITY", profileDefaults.sensitivity),
            acceleration = prefs.getFloat("${prefix}$KEY_ACCELERATION", profileDefaults.acceleration),
            smoothing = prefs.getFloat("${prefix}$KEY_SMOOTHING", profileDefaults.smoothing),
            trackballFriction = prefs.getFloat(
                "${prefix}$KEY_TRACKBALL_FRICTION",
                profileDefaults.trackballFriction,
            ),
            maxCoastSpeedPxPerSec = prefs.getFloat(
                "${prefix}$KEY_MAX_COAST_SPEED",
                profileDefaults.maxCoastSpeedPxPerSec,
            ),
            trackballHaptics = prefs.getBoolean(
                "${prefix}$KEY_TRACKBALL_HAPTICS",
                profileDefaults.trackballHaptics,
            ),
            nativeScrollSpeed = prefs.getFloat(KEY_NATIVE_SCROLL_SPEED, baseDefaults.nativeScrollSpeed),
            scrollMultiplier = prefs.getFloat(KEY_SCROLL_MULTIPLIER, baseDefaults.scrollMultiplier),
            recentsHoldMs = prefs.getLong(KEY_RECENTS_HOLD_MS, baseDefaults.recentsHoldMs),
            handleHomeGestureEnabled = prefs.getBoolean(KEY_HANDLE_HOME_GESTURE, baseDefaults.handleHomeGestureEnabled),
            handleRecentsGestureEnabled = prefs.getBoolean(KEY_HANDLE_RECENTS_GESTURE, baseDefaults.handleRecentsGestureEnabled),
            handleSwitchAppsGestureEnabled = prefs.getBoolean(KEY_HANDLE_SWITCH_APPS_GESTURE, baseDefaults.handleSwitchAppsGestureEnabled),
            naturalScrolling = prefs.getBoolean(KEY_NATURAL_SCROLLING, baseDefaults.naturalScrolling),
            cursorAutoHideMs = prefs.getLong(KEY_AUTO_HIDE_MS, baseDefaults.cursorAutoHideMs),
        )
    }

    fun saveConfig(config: TrackpadConfig) {
        val prefix = profilePrefix(config.pointerStyle)
        prefs.edit()
            .putString(KEY_POINTER_STYLE, config.pointerStyle.name)
            .putString(KEY_CURSOR_STYLE, config.cursorStyle.name)
            .putString(KEY_CURSOR_COLOR_MODE, config.cursorColorMode.name)
            .putString(KEY_TRACKPAD_THEME, config.themeId)
            .putFloat(KEY_TRACKPAD_OPACITY, config.trackpadOpacity)
            .putString(KEY_DRAG_STRIP_MODE, config.dragStripMode.name)
            .putString(KEY_HOLD_DRAG_MODE, config.holdDragMode.name)
            .putBoolean(KEY_SHIZUKU_ENABLED, config.shizukuEnabled)
            .putBoolean(KEY_FLIPPED_LAYOUT, config.flippedLayout)
            .putBoolean(KEY_DESKTOP_HOLD_BUTTON, config.desktopHoldButtonEnabled)
            .putFloat("${prefix}$KEY_SENSITIVITY", config.sensitivity)
            .putFloat("${prefix}$KEY_ACCELERATION", config.acceleration)
            .putFloat("${prefix}$KEY_SMOOTHING", config.smoothing)
            .putFloat("${prefix}$KEY_TRACKBALL_FRICTION", config.trackballFriction)
            .putFloat("${prefix}$KEY_MAX_COAST_SPEED", config.maxCoastSpeedPxPerSec)
            .putBoolean("${prefix}$KEY_TRACKBALL_HAPTICS", config.trackballHaptics)
            .putFloat(KEY_NATIVE_SCROLL_SPEED, config.nativeScrollSpeed)
            .putFloat(KEY_SCROLL_MULTIPLIER, config.scrollMultiplier)
            .putLong(KEY_RECENTS_HOLD_MS, config.recentsHoldMs)
            .putBoolean(KEY_HANDLE_HOME_GESTURE, config.handleHomeGestureEnabled)
            .putBoolean(KEY_HANDLE_RECENTS_GESTURE, config.handleRecentsGestureEnabled)
            .putBoolean(KEY_HANDLE_SWITCH_APPS_GESTURE, config.handleSwitchAppsGestureEnabled)
            .putBoolean(KEY_NATURAL_SCROLLING, config.naturalScrolling)
            .putLong(KEY_AUTO_HIDE_MS, config.cursorAutoHideMs)
            .apply()
    }

    fun loadDesktopPadBetaEnabled(): Boolean =
        prefs.getBoolean(KEY_DESKTOP_PAD_BETA, false)

    fun saveDesktopPadBetaEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DESKTOP_PAD_BETA, enabled).apply()
    }

    fun loadAutoShowWhenUnfolded(): Boolean =
        prefs.getBoolean(KEY_AUTO_SHOW_UNFOLDED, false)

    fun saveAutoShowWhenUnfolded(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SHOW_UNFOLDED, enabled).apply()
    }

    fun loadHideOnLockScreen(): Boolean =
        prefs.getBoolean(KEY_HIDE_ON_LOCK_SCREEN, true)

    fun saveHideOnLockScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_ON_LOCK_SCREEN, enabled).apply()
    }

    fun loadHideWhenKeyboardOpen(): Boolean =
        prefs.getBoolean(KEY_HIDE_WHEN_KEYBOARD_OPEN, false)

    fun saveHideWhenKeyboardOpen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_WHEN_KEYBOARD_OPEN, enabled).apply()
    }

    fun loadShizukuBannerDismissed(): Boolean =
        prefs.getBoolean(KEY_SHIZUKU_BANNER_DISMISSED, false)

    fun saveShizukuBannerDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_SHIZUKU_BANNER_DISMISSED, dismissed).apply()
    }

    fun loadOverlayRect(postureKey: String): OverlayRect? {
        val prefix = "$KEY_RECT_PREFIX$postureKey"
        if (!prefs.contains("${prefix}_w")) return null
        return OverlayRect(
            x = prefs.getInt("${prefix}_x", 0),
            y = prefs.getInt("${prefix}_y", 0),
            width = prefs.getInt("${prefix}_w", 0),
            height = prefs.getInt("${prefix}_h", 0),
        )
    }

    fun saveOverlayRect(postureKey: String, rect: OverlayRect) {
        val prefix = "$KEY_RECT_PREFIX$postureKey"
        prefs.edit()
            .putInt("${prefix}_x", rect.x)
            .putInt("${prefix}_y", rect.y)
            .putInt("${prefix}_w", rect.width)
            .putInt("${prefix}_h", rect.height)
            .apply()
    }

    private fun profilePrefix(style: PointerStyle): String = when (style) {
        PointerStyle.SMOOTH -> "profile_smooth_"
        PointerStyle.TRACKBALL -> "profile_trackball_"
    }

    companion object {
        private const val PREFS_NAME = "puck_prefs"
        private const val KEY_POINTER_STYLE = "pointer_style"
        private const val KEY_CURSOR_STYLE = "cursor_style"
        private const val KEY_CURSOR_COLOR_MODE = "cursor_color_mode"
        private const val KEY_TRACKPAD_THEME = "trackpad_theme"
        private const val KEY_TRACKPAD_OPACITY = "trackpad_opacity"
        private const val KEY_DRAG_STRIP_MODE = "drag_strip_mode"
        private const val KEY_HOLD_DRAG_MODE = "hold_drag_mode"
        private const val KEY_SHIZUKU_ENABLED = "shizuku_enabled"
        private const val KEY_SHIZUKU_BANNER_DISMISSED = "shizuku_banner_dismissed"
        private const val KEY_FLIPPED_LAYOUT = "flipped_layout"
        private const val KEY_DESKTOP_HOLD_BUTTON = "desktop_hold_button"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_ACCELERATION = "acceleration"
        private const val KEY_SMOOTHING = "smoothing"
        private const val KEY_TRACKBALL_FRICTION = "trackball_friction"
        private const val KEY_MAX_COAST_SPEED = "max_coast_speed"
        private const val KEY_TRACKBALL_HAPTICS = "trackball_haptics"
        private const val KEY_NATIVE_SCROLL_SPEED = "native_scroll_speed"
        private const val KEY_SCROLL_MULTIPLIER = "scroll_multiplier"
        private const val KEY_RECENTS_HOLD_MS = "recents_hold_ms"
        private const val KEY_HANDLE_HOME_GESTURE = "handle_home_gesture"
        private const val KEY_HANDLE_RECENTS_GESTURE = "handle_recents_gesture"
        private const val KEY_HANDLE_SWITCH_APPS_GESTURE = "handle_switch_apps_gesture"
        private const val KEY_NATURAL_SCROLLING = "natural_scrolling"
        private const val KEY_AUTO_HIDE_MS = "auto_hide_ms"
        private const val KEY_DESKTOP_PAD_BETA = "desktop_pad_beta"
        private const val KEY_AUTO_SHOW_UNFOLDED = "auto_show_unfolded"
        private const val KEY_HIDE_ON_LOCK_SCREEN = "hide_on_lock_screen"
        private const val KEY_HIDE_WHEN_KEYBOARD_OPEN = "hide_when_keyboard_open"
        private const val KEY_RECT_PREFIX = "overlay_rect_"
    }
}
