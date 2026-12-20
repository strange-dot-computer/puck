package computer.strange.puck.service

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import android.view.Display
import computer.strange.puck.domain.TrackpadTouchEvent
import computer.strange.puck.domain.TrackpadConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DisplaySummary(
    val displayId: Int,
    val label: String,
    val isExternal: Boolean,
)

data class PuckServiceState(
    val serviceConnected: Boolean = false,
    val overlayVisible: Boolean = false,
    val targetDisplayId: Int = Display.DEFAULT_DISPLAY,
    val displays: List<DisplaySummary> = listOf(
        DisplaySummary(Display.DEFAULT_DISPLAY, "Phone", isExternal = false),
    ),
    val liveDragActive: Boolean = false,
    val cursorOverTrackpad: Boolean = false,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.STOPPED,
    val privilegedServiceConnected: Boolean = false,
    val config: TrackpadConfig = TrackpadConfig(),
    val desktopPadBetaEnabled: Boolean = false,
    val autoShowWhenUnfolded: Boolean = false,
    val hideOnLockScreen: Boolean = true,
    val hideWhenKeyboardOpen: Boolean = false,
    val isFoldableDevice: Boolean = false,
)

interface PuckServiceBridge {
    fun setOverlayVisible(visible: Boolean)
    fun setDesktopMode(active: Boolean)
    fun desktopTouch(event: TrackpadTouchEvent)
    fun desktopNavigation(keyCode: Int)
    fun selectTargetDisplay(displayId: Int)
    fun applyConfig(config: TrackpadConfig)
    fun applyAutoShowWhenUnfolded(enabled: Boolean)
    fun applyHideOnLockScreen(enabled: Boolean)
    fun applyHideWhenKeyboardOpen(enabled: Boolean)
    fun resetOverlayBounds()
    fun onPrivilegedServiceChanged()
}

/**
 * Process-local bridge synchronizing state between PuckAccessibilityService,
 * PuckTileService, and MainActivity.
 */
object PuckServiceController {
    private val _state = MutableStateFlow(PuckServiceState())
    val state: StateFlow<PuckServiceState> = _state.asStateFlow()

    @Volatile
    private var bridge: PuckServiceBridge? = null

    fun attachService(
        serviceBridge: PuckServiceBridge,
        config: TrackpadConfig,
        autoShowUnfolded: Boolean,
        hideOnLockScreen: Boolean,
        hideWhenKeyboardOpen: Boolean,
        isFoldableDevice: Boolean,
        displays: List<DisplaySummary>,
        targetDisplayId: Int,
        context: Context,
    ) {
        bridge = serviceBridge
        _state.update {
            it.copy(
                serviceConnected = true,
                config = config,
                autoShowWhenUnfolded = autoShowUnfolded,
                hideOnLockScreen = hideOnLockScreen,
                hideWhenKeyboardOpen = hideWhenKeyboardOpen,
                isFoldableDevice = isFoldableDevice,
                displays = displays,
                targetDisplayId = targetDisplayId,
            )
        }
        requestTileRefresh(context)
    }

    fun detachService(context: Context) {
        bridge = null
        _state.update {
            it.copy(
                serviceConnected = false,
                overlayVisible = false,
            )
        }
        requestTileRefresh(context)
    }

    fun updateOverlayVisible(visible: Boolean, context: Context) {
        _state.update { it.copy(overlayVisible = visible) }
        requestTileRefresh(context)
    }

    fun updateDisplays(displays: List<DisplaySummary>, targetDisplayId: Int) {
        _state.update {
            it.copy(
                displays = displays,
                targetDisplayId = targetDisplayId,
            )
        }
    }

    fun updateLiveDragActive(active: Boolean) {
        _state.update { it.copy(liveDragActive = active) }
    }

    fun updateCursorOverTrackpad(over: Boolean) {
        if (_state.value.cursorOverTrackpad != over) {
            _state.update { it.copy(cursorOverTrackpad = over) }
        }
    }

    fun updateShizukuStatus(status: ShizukuStatus) {
        _state.update { it.copy(shizukuStatus = status) }
    }

    internal fun updatePrivilegedServiceConnected(connected: Boolean) {
        _state.update { it.copy(privilegedServiceConnected = connected) }
        bridge?.onPrivilegedServiceChanged()
    }

    fun toggleOverlay(): Boolean {
        val currentBridge = bridge ?: return false
        currentBridge.setOverlayVisible(!_state.value.overlayVisible)
        return true
    }

    fun setOverlayVisible(visible: Boolean): Boolean {
        val currentBridge = bridge ?: return false
        currentBridge.setOverlayVisible(visible)
        return true
    }

    fun setDesktopMode(active: Boolean) {
        bridge?.setDesktopMode(active)
    }

    fun desktopTouch(event: TrackpadTouchEvent) {
        bridge?.desktopTouch(event)
    }

    fun desktopNavigation(keyCode: Int) {
        bridge?.desktopNavigation(keyCode)
    }

    fun selectTargetDisplay(displayId: Int) {
        bridge?.selectTargetDisplay(displayId)
    }

    fun updateConfig(config: TrackpadConfig) {
        _state.update { it.copy(config = config) }
        bridge?.applyConfig(config)
    }

    fun updateDesktopPadBetaEnabled(enabled: Boolean) {
        _state.update { it.copy(desktopPadBetaEnabled = enabled) }
    }

    fun updateAutoShowWhenUnfolded(enabled: Boolean) {
        _state.update { it.copy(autoShowWhenUnfolded = enabled) }
        bridge?.applyAutoShowWhenUnfolded(enabled)
    }

    fun updateHideOnLockScreen(enabled: Boolean) {
        _state.update { it.copy(hideOnLockScreen = enabled) }
        bridge?.applyHideOnLockScreen(enabled)
    }

    fun updateHideWhenKeyboardOpen(enabled: Boolean) {
        _state.update { it.copy(hideWhenKeyboardOpen = enabled) }
        bridge?.applyHideWhenKeyboardOpen(enabled)
    }

    fun resetOverlayBounds() {
        bridge?.resetOverlayBounds()
    }

    private fun requestTileRefresh(context: Context) {
        runCatching {
            TileService.requestListeningState(
                context.applicationContext,
                ComponentName(context.applicationContext, PuckTileService::class.java),
            )
        }
    }
}
