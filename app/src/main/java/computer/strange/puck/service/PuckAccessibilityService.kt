package computer.strange.puck.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Region
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.PowerManager
import android.view.Choreographer
import android.view.Display
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.SurfaceControl
import android.view.SurfaceControlViewHost
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.animation.DecelerateInterpolator
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import computer.strange.puck.data.PuckPreferences
import computer.strange.puck.domain.DisplayBounds
import computer.strange.puck.domain.InputInjector
import computer.strange.puck.domain.OverlayExit
import computer.strange.puck.domain.OverlayGeometry
import computer.strange.puck.domain.OverlayRect
import computer.strange.puck.domain.OverlayVisibilityPolicy
import computer.strange.puck.domain.PointF
import computer.strange.puck.domain.PointerStyle
import computer.strange.puck.domain.SafeBounds
import computer.strange.puck.domain.SizeConstraints
import computer.strange.puck.domain.TouchAction
import computer.strange.puck.domain.TrackpadAction
import computer.strange.puck.domain.TrackpadConfig
import computer.strange.puck.domain.TrackpadEngine
import computer.strange.puck.domain.TrackpadThemeCatalog
import computer.strange.puck.domain.TrackpadTouchEvent
import computer.strange.puck.rotation.UpsideDownFeature
import computer.strange.puck.ui.MainActivity
import computer.strange.puck.ui.theme.availableTrackpadThemes
import computer.strange.puck.ui.theme.resolveCursorColors
import computer.strange.puck.ui.theme.resolveTrackpadThemePalette
import kotlin.math.hypot

class PuckAccessibilityService : AccessibilityService(), PuckServiceBridge {

    private lateinit var preferences: PuckPreferences
    private lateinit var displayManager: DisplayManager
    private lateinit var defaultWindowManager: WindowManager
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var powerManager: PowerManager
    private var sensorManager: SensorManager? = null
    private var hingeAngleSensor: Sensor? = null
    private var hingeListenerRegistered = false
    private lateinit var visibilityPolicy: OverlayVisibilityPolicy
    private lateinit var engine: TrackpadEngine
    private lateinit var shizukuInjector: ShizukuInputInjector
    private lateinit var privilegedConnection: ShizukuUserServiceConnection
    private lateinit var inputInjector: InputInjector

    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() }

    private var trackpadView: ComposeView? = null
    private var trackpadViewHost: SurfaceControlViewHost? = null
    private var trackpadSurfacePackage: SurfaceControlViewHost.SurfacePackage? = null
    private var trackpadLifecycleOwner: OverlayLifecycleOwner? = null
    private var trackpadUntouchable: Boolean = false
    private var currentOverlayRect: OverlayRect? = null
    private var gestureStartOverlayRect: OverlayRect? = null

    private var cursorView: CursorOverlayView? = null
    private var cursorViewHost: SurfaceControlViewHost? = null
    private var cursorSurfacePackage: SurfaceControlViewHost.SurfacePackage? = null
    private var cursorSizeWidth: Int = 0
    private var cursorSizeHeight: Int = 0
    private var cursorDisplayId: Int = Display.DEFAULT_DISPLAY

    private var pendingFoldUnfolded: Boolean? = null
    private val applyFoldStateRunnable = Runnable {
        val unfolded = pendingFoldUnfolded ?: return@Runnable
        pendingFoldUnfolded = null
        val shouldShow = visibilityPolicy.onFoldStateChanged(unfolded)
        applyResolvedOverlayVisibility(shouldShow)
    }

    private var overlayVisible = false
    private val desktopHasExternalDisplay get() = engine.desktopMode && targetDisplayId != Display.DEFAULT_DISPLAY
    private val cursorActive get() = overlayVisible || desktopHasExternalDisplay
    private val keyboardRecheck = Runnable { if (hideWhenKeyboardOpen) syncKeyboardState() }
    private val trackpadExit = OverlayExit()
    private var trackpadAnimation: ValueAnimator? = null
    private var trackpadProgress = 0f
    private var previousDisplayId = Display.DEFAULT_DISPLAY
    private lateinit var accessibilityInjector: AccessibilityInputInjector
    private var fallbackDragOrigin: PointF? = null
    private var fallbackScroll = PointF(0f, 0f)
    private var fallbackScrollBusy = false
    private var autoShowWhenUnfolded = false
    private var hideOnLockScreen = true
    private var hideWhenKeyboardOpen = false
    private var targetDisplayId: Int = Display.DEFAULT_DISPLAY
    private var screenReceiverRegistered = false

    private var coastFrameScheduled = false
    private var lastCoastFrameNs = 0L
    private var hapticTravelAccumPx = 0f

    private val coastFrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            coastFrameScheduled = false
            if (!cursorActive || !engine.state.needsPhysicsTick) {
                lastCoastFrameNs = 0L
                return
            }

            val dtSec = if (lastCoastFrameNs == 0L) {
                0.016f
            } else {
                ((frameTimeNanos - lastCoastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            }
            lastCoastFrameNs = frameTimeNanos

            val prev = engine.state.cursor
            val scrollCoastAction = engine.stepScrollPhysics(dtSec)
            if (scrollCoastAction != null) {
                if (engine.desktopMode) dispatchDesktop(scrollCoastAction) else inputInjector.dispatch(scrollCoastAction)
            }
            val stillAnimating = engine.stepPhysics(dtSec)
            val next = engine.state.cursor
            if (engine.state.isLiveDragging && next != prev) {
                val move = TrackpadAction.LiveDragMove(targetDisplayId, next)
                if (engine.desktopMode) dispatchDesktop(move) else inputInjector.dispatch(move)
            }
            engine.hoverSince(prev)?.let(::dispatchDesktop)
            if (!engine.desktopMode && !engine.state.isSnappingBack) {
                emitTrackballHapticIfCrossed(prev, next)
            }
            syncCursorView(visible = true)
            updateCursorOverlapState()

            if (stillAnimating) {
                scheduleCoastFrame()
            } else {
                lastCoastFrameNs = 0L
                scheduleCursorAutoHide()
            }
        }
    }

    private val hideCursorRunnable = Runnable {
        cursorView?.updateState(
            cursor = engine.state.cursor,
            slingshotVector = null,
            cursorStyle = PuckServiceController.state.value.config.cursorStyle,
            isScrolling = engine.state.isScrolling,
            visible = false,
        )
    }

    private val hingeSensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_HINGE_ANGLE || event.values.isEmpty()) return
            val angle = event.values[0]
            when {
                angle >= HINGE_UNFOLDED_THRESHOLD_DEG -> handleFoldStateChanged(unfolded = true)
                angle <= HINGE_FOLDED_THRESHOLD_DEG -> handleFoldStateChanged(unfolded = false)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val screenLockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    unregisterHingeListener()
                    syncLockState(forceLocked = true)
                }

                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    syncFoldFromConfiguration(resources.configuration)
                    syncLockState(forceLocked = false)
                    updateHingeListenerRegistration()
                }
            }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            refreshDisplays(preferNewExternalId = displayId)
        }

        override fun onDisplayRemoved(displayId: Int) {
            refreshDisplays()
        }

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == targetDisplayId) {
                val bounds = displayBoundsFor(targetDisplayId)
                engine.setDisplayBounds(bounds)
                resizeCursorOverlay(bounds)
                syncCursorView(visible = true)
            }
            if (displayId == Display.DEFAULT_DISPLAY && overlayVisible) {
                reclampTrackpadForCurrentPosture()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferences = PuckPreferences(this)
        displayManager = getSystemService(DisplayManager::class.java)
        defaultWindowManager = getSystemService(WindowManager::class.java)
        keyguardManager = getSystemService(KeyguardManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        sensorManager = getSystemService(SensorManager::class.java)
        hingeAngleSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)

        val config = withDisplayMetrics(preferences.loadConfig())
        autoShowWhenUnfolded = preferences.loadAutoShowWhenUnfolded()
        hideOnLockScreen = preferences.loadHideOnLockScreen()
        hideWhenKeyboardOpen = preferences.loadHideWhenKeyboardOpen()
        val isFoldable = hingeAngleSensor != null
        val initiallyUnfolded = isFoldable && resources.configuration.smallestScreenWidthDp >= UNFOLDED_SMALLEST_WIDTH_DP
        val initiallyLocked = keyguardManager.isKeyguardLocked || !powerManager.isInteractive
        val initiallyKeyboardOpen = isSoftKeyboardOpen()
        visibilityPolicy = OverlayVisibilityPolicy(
            initialUnfolded = initiallyUnfolded,
            initialLocked = initiallyLocked,
            initialKeyboardOpen = initiallyKeyboardOpen,
            hideOnLockScreen = hideOnLockScreen,
            hideWhenKeyboardOpen = hideWhenKeyboardOpen,
            autoShowWhenUnfolded = autoShowWhenUnfolded,
        )
        val summaries = enumerateDisplays()
        targetDisplayId = Display.DEFAULT_DISPLAY

        engine = TrackpadEngine(
            initialBounds = displayBoundsFor(targetDisplayId),
            config = config,
        )

        privilegedConnection = ShizukuUserServiceConnection.get(this)
        shizukuInjector = ShizukuInputInjector(privilegedConnection)
        accessibilityInjector = AccessibilityInputInjector(
            service = this,
            boundsProvider = ::displayBoundsFor,
            beforeDispatch = ::prepareTrackpadPassThroughIfNeeded,
            afterDispatch = ::restoreTrackpadTouchability,
        )
        shizukuInjector.holdDragMode = config.holdDragMode
        inputInjector = CompositeInputInjector(shizukuInjector, accessibilityInjector)

        displayManager.registerDisplayListener(displayListener, mainHandler)
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenLockReceiver, screenFilter, Context.RECEIVER_EXPORTED)
        screenReceiverRegistered = true
        updateHingeListenerRegistration()

        PuckServiceController.attachService(
            serviceBridge = this,
            config = config,
            autoShowUnfolded = autoShowWhenUnfolded,
            hideOnLockScreen = hideOnLockScreen,
            hideWhenKeyboardOpen = hideWhenKeyboardOpen,
            isFoldableDevice = isFoldable,
            displays = summaries,
            targetDisplayId = targetDisplayId,
            context = this,
        )
        UpsideDownFeature.attach(this, defaultWindowManager)
        onPrivilegedServiceChanged()
        syncDesktopImePolicy()

        if (initiallyUnfolded && autoShowWhenUnfolded) {
            setOverlayVisible(true)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!hideWhenKeyboardOpen) return
        val type = event?.eventType ?: return
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            syncKeyboardState()
            mainHandler.removeCallbacks(keyboardRecheck)
            mainHandler.postDelayed(keyboardRecheck, 175L)
        }
    }

    override fun onInterrupt() {
        applyResolvedOverlayVisibility(visibilityPolicy.onManualToggle(false))
        cancelInput()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyCursorTheme(PuckServiceController.state.value.config)
        engine.updateConfig(withDisplayMetrics(PuckServiceController.state.value.config))
        syncFoldFromConfiguration(newConfig)
        if (targetDisplayId == Display.DEFAULT_DISPLAY) {
            val bounds = displayBoundsFor(Display.DEFAULT_DISPLAY)
            engine.setDisplayBounds(bounds)
            resizeCursorOverlay(bounds)
            syncCursorView(visible = cursorActive)
        }
        if (overlayVisible) {
            reclampTrackpadForCurrentPosture()
        }
    }

    override fun onDestroy() {
        stopCoastLoop()
        mainHandler.removeCallbacksAndMessages(null)
        unregisterHingeListener()
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenLockReceiver) }
            screenReceiverRegistered = false
        }
        runCatching { displayManager.unregisterDisplayListener(displayListener) }
        if (::engine.isInitialized) cancelInput()
        if (::privilegedConnection.isInitialized) privilegedConnection.update(enabled = false)
        detachTrackpadOverlay()
        detachCursorOverlay()
        UpsideDownFeature.detach(this)
        PuckServiceController.detachService(this)
        super.onDestroy()
    }

    override fun onPrivilegedServiceChanged() {
        val connected = shizukuInjector.supportsLiveDrag
        if (!connected) shizukuInjector.resetDragSession()
        engine.setLiveDragEnabled(connected && PuckServiceController.state.value.config.shizukuEnabled)
    }

    override fun setOverlayVisible(visible: Boolean) {
        if (visible) {
            // Re-sync live lock and keyboard state before resolving so stale state never traps the overlay hidden.
            visibilityPolicy.onLockStateChanged(keyguardManager.isKeyguardLocked || !powerManager.isInteractive)
            visibilityPolicy.onKeyboardStateChanged(isSoftKeyboardOpen())
        }
        val shouldShow = visibilityPolicy.onManualToggle(visible)
        applyResolvedOverlayVisibility(shouldShow)
    }

    override fun selectTargetDisplay(displayId: Int) {
        val available = enumerateDisplays()
        val resolvedId = available.firstOrNull { it.displayId == displayId }?.displayId
            ?: Display.DEFAULT_DISPLAY
        if (engine.desktopMode && resolvedId == Display.DEFAULT_DISPLAY) return
        if (resolvedId == targetDisplayId && cursorDisplayId == resolvedId) return

        cancelInput()
        targetDisplayId = resolvedId
        engine.setDisplayBounds(displayBoundsFor(resolvedId))
        PuckServiceController.updateDisplays(available, resolvedId)
        syncDesktopImePolicy()

        if (cursorActive) {
            detachCursorOverlay()
            attachCursorOverlay(resolvedId)
            syncCursorView(visible = true)
            scheduleCursorAutoHide()
        }
    }

    override fun applyConfig(config: TrackpadConfig) {
        preferences.saveConfig(config)
        shizukuInjector.holdDragMode = config.holdDragMode
        engine.setLiveDragEnabled(shizukuInjector.supportsLiveDrag && config.shizukuEnabled)
        engine.updateConfig(withDisplayMetrics(config))
        applyCursorTheme(config)
        syncDesktopImePolicy()
        if (cursorActive) {
            syncCursorView(visible = true)
            scheduleCursorAutoHide()
        }
    }

    override fun applyAutoShowWhenUnfolded(enabled: Boolean) {
        autoShowWhenUnfolded = enabled
        preferences.saveAutoShowWhenUnfolded(enabled)
        updateHingeListenerRegistration()
        val shouldShow = visibilityPolicy.onSettingsChanged(
            hideOnLockScreen = hideOnLockScreen,
            hideWhenKeyboardOpen = hideWhenKeyboardOpen,
            autoShowWhenUnfolded = enabled,
        )
        applyResolvedOverlayVisibility(shouldShow)
    }

    override fun applyHideOnLockScreen(enabled: Boolean) {
        hideOnLockScreen = enabled
        preferences.saveHideOnLockScreen(enabled)
        val shouldShow = visibilityPolicy.onSettingsChanged(
            hideOnLockScreen = enabled,
            hideWhenKeyboardOpen = hideWhenKeyboardOpen,
            autoShowWhenUnfolded = autoShowWhenUnfolded,
        )
        applyResolvedOverlayVisibility(shouldShow)
    }

    override fun applyHideWhenKeyboardOpen(enabled: Boolean) {
        hideWhenKeyboardOpen = enabled
        mainHandler.removeCallbacks(keyboardRecheck)
        preferences.saveHideWhenKeyboardOpen(enabled)
        visibilityPolicy.onKeyboardStateChanged(isSoftKeyboardOpen())
        val shouldShow = visibilityPolicy.onSettingsChanged(
            hideOnLockScreen = hideOnLockScreen,
            hideWhenKeyboardOpen = enabled,
            autoShowWhenUnfolded = autoShowWhenUnfolded,
        )
        applyResolvedOverlayVisibility(shouldShow)
    }

    private fun applyResolvedOverlayVisibility(shouldShow: Boolean) {
        if (overlayVisible == shouldShow) return
        if (shouldShow) {
            showOverlays()
        } else {
            hideOverlays()
        }
    }

    private fun syncLockState(forceLocked: Boolean) {
        val locked = forceLocked || keyguardManager.isKeyguardLocked || !powerManager.isInteractive
        val shouldShow = visibilityPolicy.onLockStateChanged(locked)
        applyResolvedOverlayVisibility(shouldShow)
    }

    private fun syncKeyboardState() {
        val open = isSoftKeyboardOpen()
        val shouldShow = visibilityPolicy.onKeyboardStateChanged(open)
        applyResolvedOverlayVisibility(shouldShow)
    }

    private fun isSoftKeyboardOpen(): Boolean {
        val bounds = Rect()
        return runCatching {
            windows.any { window ->
                if (window.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD) return@any false
                if (window.displayId != Display.DEFAULT_DISPLAY) return@any false
                window.getBoundsInScreen(bounds)
                bounds.width() > 0 && bounds.height() > 0
            }
        }.getOrDefault(false)
    }

    private fun syncFoldFromConfiguration(config: Configuration) {
        if (hingeAngleSensor == null) return
        val unfolded = config.smallestScreenWidthDp >= UNFOLDED_SMALLEST_WIDTH_DP
        handleFoldStateChanged(unfolded)
    }

    private fun handleFoldStateChanged(unfolded: Boolean) {
        mainHandler.removeCallbacks(applyFoldStateRunnable)
        pendingFoldUnfolded = unfolded
        if (unfolded) {
            // Wait for Android's foldable display-switch transition (~550ms) to settle before attaching overlays.
            mainHandler.postDelayed(applyFoldStateRunnable, UNFOLD_SETTLE_DELAY_MS)
        } else {
            applyFoldStateRunnable.run()
        }
    }

    private fun updateHingeListenerRegistration() {
        val sensor = hingeAngleSensor ?: return
        val manager = sensorManager ?: return
        val screenAwake = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        if (autoShowWhenUnfolded && screenAwake) {
            if (!hingeListenerRegistered) {
                manager.registerListener(hingeSensorListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                hingeListenerRegistered = true
            }
        } else {
            unregisterHingeListener()
        }
    }

    private fun unregisterHingeListener() {
        if (hingeListenerRegistered) {
            runCatching { sensorManager?.unregisterListener(hingeSensorListener) }
            hingeListenerRegistered = false
        }
    }

    override fun resetOverlayBounds() {
        val safeBounds = currentSafeBounds()
        val constraints = currentSizeConstraints()
        val resetRect = OverlayGeometry.defaultRect(safeBounds, constraints)
        currentOverlayRect = resetRect
        preferences.saveOverlayRect(currentPostureKey(), resetRect)
        applyTrackpadRect(resetRect)
    }

    private fun showOverlays() {
        overlayVisible = true
        syncDesktopImePolicy()
        engine.setDisplayBounds(displayBoundsFor(targetDisplayId))
        // Attach cursor beneath the trackpad so it glides under the translucent pad surface.
        attachCursorOverlay(targetDisplayId)
        attachTrackpadOverlay()
        animateTrackpad(show = true)
        syncCursorView(visible = true)
        updateCursorOverlapState()
        scheduleCursorAutoHide()
        PuckServiceController.updateOverlayVisible(true, this)
    }

    private fun hideOverlays() {
        cancelInput()
        mainHandler.removeCallbacks(hideCursorRunnable)
        overlayVisible = false
        PuckServiceController.updateLiveDragActive(false)
        PuckServiceController.updateCursorOverTrackpad(false)
        animateTrackpad(show = false)
        if (!desktopHasExternalDisplay) detachCursorOverlay()
        PuckServiceController.updateOverlayVisible(false, this)
    }

    override fun setDesktopMode(active: Boolean) {
        if (engine.desktopMode == active) return
        cancelInput()
        if (active) {
            previousDisplayId = targetDisplayId
            engine.desktopMode = true
            applyResolvedOverlayVisibility(visibilityPolicy.onDesktopModeChanged(true))
            val available = enumerateDisplays()
            val external = available.firstOrNull { it.isExternal && it.displayId == targetDisplayId }
                ?: available.firstOrNull { it.isExternal }
            if (external != null) {
                targetDisplayId = external.displayId
                engine.setDisplayBounds(displayBoundsFor(external.displayId))
                PuckServiceController.updateDisplays(available, external.displayId)
                detachCursorOverlay()
                attachCursorOverlay(external.displayId)
                syncCursorView(visible = true)
                scheduleCursorAutoHide()
            } else {
                targetDisplayId = Display.DEFAULT_DISPLAY
                PuckServiceController.updateDisplays(available, Display.DEFAULT_DISPLAY)
                detachCursorOverlay()
            }
        } else {
            engine.desktopMode = false
            val available = enumerateDisplays()
            val restoredId = available.firstOrNull { it.displayId == previousDisplayId }?.displayId
                ?: Display.DEFAULT_DISPLAY
            targetDisplayId = restoredId
            engine.setDisplayBounds(displayBoundsFor(restoredId))
            PuckServiceController.updateDisplays(available, restoredId)
            detachCursorOverlay()
            applyResolvedOverlayVisibility(visibilityPolicy.onDesktopModeChanged(false))
            if (overlayVisible) {
                attachCursorOverlay(restoredId)
                syncCursorView(visible = true)
                scheduleCursorAutoHide()
            }
        }
        syncDesktopImePolicy()
    }

    private fun syncDesktopImePolicy() {
        privilegedConnection.update(
            enabled = PuckServiceController.state.value.config.shizukuEnabled,
            targetDisplayId = targetDisplayId.takeIf { desktopHasExternalDisplay },
        )
    }

    override fun desktopTouch(event: TrackpadTouchEvent) {
        if (desktopHasExternalDisplay) handleTrackpadTouch(event)
    }

    override fun desktopNavigation(keyCode: Int) {
        if (!desktopHasExternalDisplay) return
        val action = when (keyCode) {
            KeyEvent.KEYCODE_BACK -> GLOBAL_ACTION_BACK
            KeyEvent.KEYCODE_HOME -> GLOBAL_ACTION_HOME
            KeyEvent.KEYCODE_APP_SWITCH -> GLOBAL_ACTION_RECENTS
            else -> null
        }
        val displayId = targetDisplayId
        if (desktopMouseEnabled) {
            val queued = privilegedConnection.injectNavigation(displayId, keyCode) {
                if (action != null && desktopHasExternalDisplay && targetDisplayId == displayId) {
                    performGlobalAction(action)
                }
            }
            if (queued) return
        }
        if (action != null) performGlobalAction(action)
    }

    private val desktopMouseEnabled: Boolean
        get() = PuckServiceController.state.value.let {
            it.config.shizukuEnabled && shizukuInjector.supportsLiveDrag
        }

    private fun cancelInput() {
        val cancel = engine.onTouch(TrackpadTouchEvent(TouchAction.CANCEL, emptyList(), SystemClock.uptimeMillis()))
        if (cancel != null && fallbackDragOrigin == null) {
            if (engine.desktopMode) shizukuInjector.dispatchDesktop(cancel)
            else shizukuInjector.dispatch(cancel)
        }
        fallbackDragOrigin = null
        fallbackScroll = PointF(0f, 0f)
        stopCoastLoop()
    }

    private fun dispatchDesktop(action: TrackpadAction) {
        if (fallbackDragOrigin == null && desktopMouseEnabled && shizukuInjector.dispatchDesktop(action)) return
        when (action) {
            is TrackpadAction.MouseClick -> {
                fallbackScroll = PointF(0f, 0f)
                val click = if (action.secondary) TrackpadAction.LongPress(action.displayId, action.point)
                else TrackpadAction.Tap(action.displayId, action.point)
                dispatchDesktopGesture(click)
            }
            is TrackpadAction.NativeScroll -> {
                fallbackScroll = PointF(
                    (fallbackScroll.x - action.hScroll * 64f).coerceIn(-450f, 450f),
                    (fallbackScroll.y + action.vScroll * 64f).coerceIn(-450f, 450f),
                )
                flushDesktopScroll()
            }
            is TrackpadAction.LiveDragStart -> fallbackDragOrigin = action.point
            is TrackpadAction.LiveDragEnd -> {
                val origin = fallbackDragOrigin
                fallbackDragOrigin = null
                if (origin != null) {
                    dispatchDesktopGesture(TrackpadAction.Drag(action.displayId, origin, action.point))
                }
            }
            is TrackpadAction.LiveDragCancel -> fallbackDragOrigin = null
            is TrackpadAction.Scroll -> dispatchDesktopGesture(action)
            else -> Unit
        }
    }

    private fun dispatchDesktopGesture(action: TrackpadAction, onComplete: () -> Unit = {}) {
        accessibilityInjector.dispatch(action) {
            onComplete()
        }
    }

    private fun flushDesktopScroll() {
        if (!engine.desktopMode || fallbackScrollBusy) return
        val delta = fallbackScroll
        if (hypot(delta.x, delta.y) < 3f) return
        fallbackScroll = PointF(0f, 0f)
        fallbackScrollBusy = true
        dispatchDesktopGesture(TrackpadAction.Scroll(
            targetDisplayId, engine.state.cursor, delta.x, delta.y, 85L,
        )) {
            fallbackScrollBusy = false
            if (engine.desktopMode) flushDesktopScroll()
        }
    }

    private fun animateTrackpad(show: Boolean) {
        trackpadExit.cancel()
        trackpadAnimation?.cancel()
        val view = trackpadView ?: return
        if (show) restoreTrackpadTouchability()
        else {
            trackpadUntouchable = true
            view.rootSurfaceControl?.setTouchableRegion(Region())
        }

        val exit = if (show) null else trackpadExit.begin()
        val animation = ValueAnimator.ofFloat(trackpadProgress, if (show) 1f else 0f).apply {
            duration = if (show) 200L else 135L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                trackpadProgress = it.animatedValue as Float
                updateTrackpadSurface()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (trackpadAnimation === animation) trackpadAnimation = null
                    if (exit != null && trackpadExit.complete(exit)) detachTrackpadOverlay()
                }
            })
        }
        trackpadAnimation = animation
        animation.start()
    }

    private fun updateTrackpadSurface() {
        val sc = trackpadSurfacePackage?.surfaceControl ?: return
        val rect = currentOverlayRect ?: return
        val offset = (1f - trackpadProgress) * 14f * resources.displayMetrics.density
        SurfaceControl.Transaction().use {
            it.setAlpha(sc, trackpadProgress)
                .setPosition(sc, rect.x.toFloat(), rect.y + offset)
                .apply()
        }
    }

    private fun createViewHost(context: Context, display: Display): SurfaceControlViewHost {
        @Suppress("DEPRECATION")
        return SurfaceControlViewHost(context, display, Binder())
    }

    private fun attachTrackpadOverlay() {
        if (trackpadView != null) return

        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val safeBounds = currentSafeBounds()
        val constraints = currentSizeConstraints()
        val saved = preferences.loadOverlayRect(currentPostureKey())
        val rect = if (saved != null) {
            OverlayGeometry.clamp(saved, safeBounds, constraints)
        } else {
            OverlayGeometry.defaultRect(safeBounds, constraints)
        }
        currentOverlayRect = rect

        val lifecycleOwner = OverlayLifecycleOwner().also { it.onCreate() }
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                val uiState by PuckServiceController.state.collectAsState()
                TrackpadOverlayContent(
                    state = uiState,
                    onTouchEvent = { if (overlayVisible) handleTrackpadTouch(it) },
                    onMoveStart = ::beginOverlayGeometryGesture,
                    onMoveToOffset = ::handleMoveWindowToOffset,
                    onMoveFinished = ::finishOverlayGeometryGesture,
                    onResizeStart = ::beginOverlayGeometryGesture,
                    onResizeByOffset = ::handleResizeWindowByOffset,
                    onResizeFinished = ::finishOverlayGeometryGesture,
                    onGoHome = ::handleGoHome,
                    onOpenRecents = ::handleOpenRecents,
                    onSwitchAppPrevious = { handleSwitchApp(toPrevious = true) },
                    onSwitchAppNext = { handleSwitchApp(toPrevious = false) },
                    onFlipLayout = ::handleFlipLayout,
                    onOpenSettings = ::handleOpenSettings,
                    onCycleDisplay = ::cycleTargetDisplay,
                    onDismiss = { setOverlayVisible(false) },
                )
            }
        }

        val viewHost = createViewHost(this, display)
        viewHost.setView(composeView, rect.width, rect.height)
        val pkg = viewHost.surfacePackage
        val sc = pkg?.surfaceControl
        if (pkg == null || sc == null) {
            viewHost.release()
            lifecycleOwner.onDestroy()
            return
        }

        // Attach to Android 14+'s dedicated Accessibility Overlays layer (completely outside OneHanded:26:31).
        attachAccessibilityOverlayToDisplay(Display.DEFAULT_DISPLAY, sc)
        SurfaceControl.Transaction()
            .setPosition(sc, rect.x.toFloat(), rect.y + 14f * resources.displayMetrics.density)
            .setAlpha(sc, 0f)
            .setLayer(sc, TRACKPAD_OVERLAY_Z_LAYER)
            .setVisibility(sc, true)
            .apply()

        trackpadLifecycleOwner = lifecycleOwner
        trackpadView = composeView
        trackpadViewHost = viewHost
        trackpadSurfacePackage = pkg
        trackpadUntouchable = false
    }

    private fun detachTrackpadOverlay() {
        trackpadExit.cancel()
        val animation = trackpadAnimation
        trackpadAnimation = null
        animation?.removeAllListeners()
        animation?.cancel()
        trackpadProgress = 0f
        trackpadSurfacePackage?.let { pkg ->
            runCatching {
                SurfaceControl.Transaction().reparent(pkg.surfaceControl, null).apply()
                pkg.release()
            }
        }
        trackpadViewHost?.let { host ->
            runCatching { host.release() }
        }
        trackpadLifecycleOwner?.onDestroy()
        trackpadSurfacePackage = null
        trackpadViewHost = null
        trackpadLifecycleOwner = null
        trackpadView = null
        trackpadUntouchable = false
    }

    private fun attachCursorOverlay(displayId: Int) {
        if (cursorView != null && cursorDisplayId == displayId) return
        detachCursorOverlay()

        val display = displayManager.getDisplay(displayId)
            ?: displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return
        val displayContext: Context = if (display.displayId == Display.DEFAULT_DISPLAY) {
            this
        } else {
            createDisplayContext(display)
        }
        val bounds = displayBoundsFor(display.displayId)
        val view = CursorOverlayView(displayContext).apply {
            addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: android.view.View) {
                    v.rootSurfaceControl?.setTouchableRegion(Region())
                }

                override fun onViewDetachedFromWindow(v: android.view.View) = Unit
            })
        }

        val viewHost = createViewHost(displayContext, display)
        viewHost.setView(view, bounds.width, bounds.height)
        view.rootSurfaceControl?.setTouchableRegion(Region())
        val pkg = viewHost.surfacePackage
        val sc = pkg?.surfaceControl
        if (pkg == null || sc == null) {
            viewHost.release()
            return
        }

        attachAccessibilityOverlayToDisplay(display.displayId, sc)
        SurfaceControl.Transaction()
            .setPosition(sc, 0f, 0f)
            .setLayer(sc, CURSOR_OVERLAY_Z_LAYER)
            .setVisibility(sc, true)
            .apply()

        cursorView = view
        cursorViewHost = viewHost
        cursorSurfacePackage = pkg
        cursorSizeWidth = bounds.width
        cursorSizeHeight = bounds.height
        cursorDisplayId = display.displayId
        applyCursorTheme(PuckServiceController.state.value.config)
        if (display.displayId != Display.DEFAULT_DISPLAY) {
            // WindowManager may publish the overlay layer after the display is first announced.
            mainHandler.postDelayed({
                if (cursorSurfacePackage === pkg) attachAccessibilityOverlayToDisplay(display.displayId, sc)
            }, 250L)
        }
    }

    private fun resizeCursorOverlay(bounds: DisplayBounds) {
        val host = cursorViewHost ?: return
        if (cursorSizeWidth == bounds.width && cursorSizeHeight == bounds.height) return
        cursorSizeWidth = bounds.width
        cursorSizeHeight = bounds.height
        runCatching {
            host.relayout(bounds.width, bounds.height)
            cursorView?.rootSurfaceControl?.setTouchableRegion(Region())
        }
    }

    private fun detachCursorOverlay() {
        cursorSurfacePackage?.let { pkg ->
            runCatching {
                SurfaceControl.Transaction().reparent(pkg.surfaceControl, null).apply()
                pkg.release()
            }
        }
        cursorViewHost?.let { host ->
            runCatching { host.release() }
        }
        cursorSurfacePackage = null
        cursorViewHost = null
        cursorSizeWidth = 0
        cursorSizeHeight = 0
        cursorView = null
    }

    private fun handleTrackpadTouch(event: TrackpadTouchEvent) {
        val prevCursor = engine.state.cursor
        val action = engine.onTouch(event)
        val snapshot = engine.state

        if (engine.desktopMode) {
            engine.hoverSince(prevCursor)?.let(::dispatchDesktop)
        } else if (!snapshot.isLiveDragging) {
            emitTrackballHapticIfCrossed(prevCursor, snapshot.cursor)
        } else {
            hapticTravelAccumPx = 0f
        }

        PuckServiceController.updateLiveDragActive(snapshot.isLiveDragging)
        syncCursorView(visible = true)
        updateCursorOverlapState()

        if (snapshot.needsPhysicsTick) {
            mainHandler.removeCallbacks(hideCursorRunnable)
            scheduleCoastFrame()
        } else {
            stopCoastLoop()
            scheduleCursorAutoHide()
        }

        if (action != null) {
            if (engine.desktopMode) {
                dispatchDesktop(action)
                return
            }
            val haptic = when (action) {
                is TrackpadAction.MouseClick, is TrackpadAction.Hover, is TrackpadAction.Drag -> null
                is TrackpadAction.Tap -> HapticFeedbackConstants.CLOCK_TICK
                is TrackpadAction.LongPress -> HapticFeedbackConstants.LONG_PRESS
                is TrackpadAction.Scroll -> HapticFeedbackConstants.CLOCK_TICK
                is TrackpadAction.LiveDragStart -> HapticFeedbackConstants.GESTURE_START
                is TrackpadAction.LiveDragMove,
                is TrackpadAction.LiveDragEnd,
                is TrackpadAction.LiveDragCancel,
                is TrackpadAction.NativeScroll,
                -> null
            }
            if (haptic != null) {
                trackpadView?.performHapticFeedback(haptic)
            }
            inputInjector.dispatch(action)
        }
    }

    private fun emitTrackballHapticIfCrossed(from: PointF, to: PointF) {
        val cfg = PuckServiceController.state.value.config
        if (cfg.pointerStyle != PointerStyle.TRACKBALL || !cfg.trackballHaptics) return
        val dist = hypot(to.x - from.x, to.y - from.y)
        if (dist <= 0.1f) return
        val stepPx = 30f * resources.displayMetrics.density
        hapticTravelAccumPx += dist
        if (hapticTravelAccumPx >= stepPx) {
            hapticTravelAccumPx %= stepPx
            val tick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            trackpadView?.performHapticFeedback(tick)
        }
    }

    private fun scheduleCoastFrame() {
        if (coastFrameScheduled) return
        coastFrameScheduled = true
        choreographer.postFrameCallback(coastFrameCallback)
    }

    private fun stopCoastLoop() {
        if (coastFrameScheduled) {
            choreographer.removeFrameCallback(coastFrameCallback)
            coastFrameScheduled = false
        }
        lastCoastFrameNs = 0L
    }

    private fun handleGoHome() {
        stopCoastLoop()
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun handleOpenRecents() {
        stopCoastLoop()
        performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    private fun handleSwitchApp(toPrevious: Boolean) {
        stopCoastLoop()
        // Wait briefly for the user's physical ACTION_UP on the handle to finish before injecting QuickSwitch.
        mainHandler.postDelayed(
            {
                val defaultBounds = displayBoundsFor(Display.DEFAULT_DISPLAY)
                val density = resources.displayMetrics.density
                val y = (defaultBounds.height - 8f * density).coerceIn(1f, (defaultBounds.height - 1).coerceAtLeast(1).toFloat())
                val leftX = defaultBounds.width * 0.22f
                val rightX = defaultBounds.width * 0.78f
                val path = Path().apply {
                    if (toPrevious) {
                        moveTo(leftX, y)
                        lineTo(rightX, y)
                    } else {
                        moveTo(rightX, y)
                        lineTo(leftX, y)
                    }
                }
                val gesture = GestureDescription.Builder()
                    .setDisplayId(Display.DEFAULT_DISPLAY)
                    .addStroke(GestureDescription.StrokeDescription(path, 0L, 135L))
                    .build()

                val view = trackpadView
                val temporarilyUntouchable = view != null && !trackpadUntouchable
                if (temporarilyUntouchable) {
                    trackpadUntouchable = true
                    runCatching { view!!.rootSurfaceControl?.setTouchableRegion(Region()) }
                }

                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (temporarilyUntouchable) restoreTrackpadTouchability()
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (temporarilyUntouchable) restoreTrackpadTouchability()
                        }
                    },
                    null,
                )
                if (!dispatched && temporarilyUntouchable) {
                    restoreTrackpadTouchability()
                }
            },
            35L,
        )
    }

    private fun handleFlipLayout() {
        val current = PuckServiceController.state.value.config
        PuckServiceController.updateConfig(current.copy(flippedLayout = !current.flippedLayout))
    }

    private fun handleOpenSettings() {
        stopCoastLoop()
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        }
        runCatching { startActivity(intent) }
    }

    private fun beginOverlayGeometryGesture() {
        gestureStartOverlayRect = currentOverlayRect
    }

    private fun handleMoveWindowToOffset(totalDx: Int, totalDy: Int) {
        val base = gestureStartOverlayRect ?: currentOverlayRect ?: return
        val next = OverlayGeometry.moveBy(
            rect = base,
            dx = totalDx,
            dy = totalDy,
            safeBounds = currentSafeBounds(),
            constraints = currentSizeConstraints(),
        )
        currentOverlayRect = next
        applyTrackpadRect(next)
    }

    private fun handleResizeWindowByOffset(totalDw: Int, totalDh: Int) {
        val base = gestureStartOverlayRect ?: currentOverlayRect ?: return
        val next = OverlayGeometry.resizeBy(
            rect = base,
            dw = totalDw,
            dh = totalDh,
            safeBounds = currentSafeBounds(),
            constraints = currentSizeConstraints(),
        )
        currentOverlayRect = next
        applyTrackpadRect(next)
    }

    private fun finishOverlayGeometryGesture() {
        gestureStartOverlayRect = null
        val rect = currentOverlayRect ?: return
        preferences.saveOverlayRect(currentPostureKey(), rect)
    }

    private fun reclampTrackpadForCurrentPosture() {
        val safeBounds = currentSafeBounds()
        val constraints = currentSizeConstraints()
        val saved = preferences.loadOverlayRect(currentPostureKey())
        val base = saved ?: currentOverlayRect ?: OverlayGeometry.defaultRect(safeBounds, constraints)
        val clamped = OverlayGeometry.clamp(base, safeBounds, constraints)
        currentOverlayRect = clamped
        applyTrackpadRect(clamped)
    }

    private fun applyTrackpadRect(rect: OverlayRect) {
        val host = trackpadViewHost ?: return
        runCatching { host.relayout(rect.width, rect.height) }
        updateTrackpadSurface()
        updateCursorOverlapState()
    }

    private fun updateCursorOverlapState() {
        val over = overlayVisible &&
            targetDisplayId == Display.DEFAULT_DISPLAY &&
            currentOverlayRect?.contains(engine.state.cursor) == true
        PuckServiceController.updateCursorOverTrackpad(over)
    }

    private fun prepareTrackpadPassThroughIfNeeded(action: TrackpadAction): Boolean {
        if (!overlayVisible || action.displayId != Display.DEFAULT_DISPLAY) return false
        val rect = currentOverlayRect ?: return false
        val overlaps = when (action) {
            is TrackpadAction.MouseClick, is TrackpadAction.Hover, is TrackpadAction.Drag -> false
            is TrackpadAction.Tap -> rect.contains(action.point)
            is TrackpadAction.LongPress -> rect.contains(action.point)
            is TrackpadAction.Scroll -> rect.contains(action.at)
            is TrackpadAction.LiveDragStart,
            is TrackpadAction.LiveDragMove,
            is TrackpadAction.LiveDragEnd,
            is TrackpadAction.LiveDragCancel,
            is TrackpadAction.NativeScroll,
            -> false
        }
        if (!overlaps) return false

        val view = trackpadView ?: return false
        trackpadUntouchable = true
        runCatching { view.rootSurfaceControl?.setTouchableRegion(Region()) }
        return true
    }

    private fun restoreTrackpadTouchability() {
        val view = trackpadView ?: return
        if (!overlayVisible || !trackpadUntouchable) return
        trackpadUntouchable = false
        runCatching { view.rootSurfaceControl?.setTouchableRegion(null) }
    }

    private fun OverlayRect.contains(point: PointF): Boolean =
        point.x >= x && point.x <= x + width && point.y >= y && point.y <= y + height

    private fun applyCursorTheme(config: TrackpadConfig) {
        val view = cursorView ?: return
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val colorScheme = if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
        val activeTheme = TrackpadThemeCatalog.resolveActive(config.themeId, availableTrackpadThemes())
        val palette = resolveTrackpadThemePalette(activeTheme.id, colorScheme)
        val resolved = resolveCursorColors(config.cursorColorMode, palette, colorScheme.primary)
        view.applyCursorColors(resolved.fill.toArgb(), resolved.outline.toArgb())
    }

    private fun syncCursorView(visible: Boolean) {
        cursorView?.updateState(
            cursor = engine.state.cursor,
            slingshotVector = engine.state.slingshotVector,
            cursorStyle = PuckServiceController.state.value.config.cursorStyle,
            isScrolling = engine.state.isScrolling || engine.state.isLiveDragging,
            visible = visible,
        )
    }

    private fun scheduleCursorAutoHide() {
        mainHandler.removeCallbacks(hideCursorRunnable)
        val timeout = PuckServiceController.state.value.config.cursorAutoHideMs
        if (timeout > 0L && !engine.state.isLiveDragging) {
            mainHandler.postDelayed(hideCursorRunnable, timeout)
        }
    }

    private fun cycleTargetDisplay() {
        val displays = enumerateDisplays()
        if (displays.size <= 1) return
        val currentIndex = displays.indexOfFirst { it.displayId == targetDisplayId }.coerceAtLeast(0)
        val next = displays[(currentIndex + 1) % displays.size]
        selectTargetDisplay(next.displayId)
    }

    private fun refreshDisplays(preferNewExternalId: Int? = null) {
        val displays = enumerateDisplays()
        val hasCurrent = displays.any { it.displayId == targetDisplayId }
        val newExternal = preferNewExternalId?.let { id ->
            displays.firstOrNull { it.displayId == id && it.isExternal }
        }

        if (engine.desktopMode) {
            val resolvedExternal = when {
                newExternal != null -> newExternal.displayId
                hasCurrent && targetDisplayId != Display.DEFAULT_DISPLAY -> targetDisplayId
                else -> displays.firstOrNull { it.isExternal }?.displayId
            }
            if (resolvedExternal != null) {
                PuckServiceController.updateDisplays(displays, resolvedExternal)
                if (resolvedExternal != targetDisplayId || cursorDisplayId != resolvedExternal || cursorView == null) {
                    selectTargetDisplay(resolvedExternal)
                }
            } else {
                cancelInput()
                targetDisplayId = Display.DEFAULT_DISPLAY
                PuckServiceController.updateDisplays(displays, Display.DEFAULT_DISPLAY)
                detachCursorOverlay()
            }
            syncDesktopImePolicy()
            return
        }

        syncDesktopImePolicy()
        val resolvedTarget = if (hasCurrent) targetDisplayId else Display.DEFAULT_DISPLAY
        PuckServiceController.updateDisplays(displays, resolvedTarget)

        if (resolvedTarget != targetDisplayId) {
            selectTargetDisplay(resolvedTarget)
        }
    }

    private fun enumerateDisplays(): List<DisplaySummary> {
        return displayManager.displays
            .filter { it.isValid }
            .map { display ->
                val isExternal = display.displayId != Display.DEFAULT_DISPLAY
                DisplaySummary(
                    displayId = display.displayId,
                    label = if (isExternal) {
                        display.name.ifBlank { "External display" }
                    } else {
                        "Phone"
                    },
                    isExternal = isExternal,
                )
            }
            .ifEmpty {
                listOf(DisplaySummary(Display.DEFAULT_DISPLAY, "Phone", isExternal = false))
            }
    }

    private fun displayBoundsFor(displayId: Int): DisplayBounds {
        val display = displayManager.getDisplay(displayId)
        if (display != null && display.displayId != Display.DEFAULT_DISPLAY) {
            val size = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)
            return DisplayBounds(display.displayId, size.x.coerceAtLeast(1), size.y.coerceAtLeast(1))
        }
        val bounds = defaultWindowManager.currentWindowMetrics.bounds
        return DisplayBounds(
            Display.DEFAULT_DISPLAY,
            bounds.width().coerceAtLeast(1),
            bounds.height().coerceAtLeast(1),
        )
    }

    private fun currentSafeBounds(): SafeBounds {
        val metrics = defaultWindowManager.currentWindowMetrics
        val bounds = metrics.bounds
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
        )
        val margin = (8 * resources.displayMetrics.density).toInt()
        return SafeBounds(
            left = insets.left + margin,
            top = insets.top + margin,
            right = (bounds.width() - insets.right - margin).coerceAtLeast(insets.left + margin + 1),
            bottom = (bounds.height() - insets.bottom - margin).coerceAtLeast(insets.top + margin + 1),
        )
    }

    private fun currentSizeConstraints(): SizeConstraints {
        val density = resources.displayMetrics.density
        return SizeConstraints(
            minWidth = (176 * density).toInt(),
            minHeight = (132 * density).toInt(),
        )
    }

    private fun withDisplayMetrics(config: TrackpadConfig): TrackpadConfig {
        val density = resources.displayMetrics.density
        val scaledSlop = (12f * density).coerceAtLeast(16f)
        return config.copy(
            tapSlopPx = scaledSlop,
            displayDensity = density,
        )
    }

    private fun currentPostureKey(): String {
        val cfg = resources.configuration
        val widthBucket = (cfg.screenWidthDp / 100) * 100
        return "${cfg.orientation}_w$widthBucket"
    }

    companion object {
        private const val UNFOLDED_SMALLEST_WIDTH_DP = 600
        private const val HINGE_UNFOLDED_THRESHOLD_DEG = 120f
        private const val HINGE_FOLDED_THRESHOLD_DEG = 30f
        private const val UNFOLD_SETTLE_DELAY_MS = 650L
        private const val CURSOR_OVERLAY_Z_LAYER = 10
        private const val TRACKPAD_OVERLAY_Z_LAYER = 20
    }
}
