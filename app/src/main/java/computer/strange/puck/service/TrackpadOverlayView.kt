package computer.strange.puck.service

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import computer.strange.puck.domain.HandleEvent
import computer.strange.puck.domain.HandleGestureConfig
import computer.strange.puck.domain.HandleGestureRecognizer
import computer.strange.puck.domain.PointerSample
import computer.strange.puck.domain.TouchAction
import computer.strange.puck.domain.TouchZone
import computer.strange.puck.domain.TrackpadThemeCatalog
import computer.strange.puck.domain.TrackpadTouchEvent
import computer.strange.puck.ui.theme.PuckTheme
import computer.strange.puck.ui.theme.availableTrackpadThemes
import computer.strange.puck.ui.theme.resolveTrackpadThemePalette
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh

private const val HANDLE_HOLD_TO_MOVE_MS = 180L
private const val HANDLE_HOLD_MENU_MS = 480L
private val DRAG_STRIP_HIT_WIDTH_DP = 44.dp
private val DRAG_STRIP_VISUAL_WIDTH_DP = 16.dp
private val HOLD_SQUARE_VISUAL_SIZE_DP = 36.dp
private val HOLD_SQUARE_HIT_SIZE_DP = 50.dp
private val BOTTOM_HANDLE_HEIGHT_DP = 30.dp
private val NAV_PILL_MAX_WIDTH_DP = 108.dp
private val NAV_PILL_REST_HEIGHT_DP = 4.dp
private val NAV_PILL_BOTTOM_OFFSET_DP = 8.dp
private val RESIZE_GRIP_SIZE_DP = 34.dp

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun TrackpadOverlayContent(
    state: PuckServiceState,
    onTouchEvent: (TrackpadTouchEvent) -> Unit,
    onMoveStart: () -> Unit,
    onMoveToOffset: (totalDx: Int, totalDy: Int) -> Unit,
    onMoveFinished: () -> Unit,
    onResizeStart: () -> Unit,
    onResizeByOffset: (totalDw: Int, totalDh: Int) -> Unit,
    onResizeFinished: () -> Unit,
    onGoHome: () -> Unit,
    onOpenRecents: () -> Unit,
    onSwitchAppPrevious: () -> Unit,
    onSwitchAppNext: () -> Unit,
    onFlipLayout: () -> Unit,
    onOpenSettings: () -> Unit,
    onCycleDisplay: () -> Unit,
    onDismiss: () -> Unit,
) {
    PuckTheme {
        val view = LocalView.current
        val density = LocalDensity.current
        val colors = MaterialTheme.colorScheme
        val mainHandler = remember { Handler(Looper.getMainLooper()) }

        var menuOpen by remember { mutableStateOf(false) }
        var cardWidthPx by remember { mutableIntStateOf(0) }
        var surfaceWidthPx by remember { mutableIntStateOf(0) }
        var surfaceHeightPx by remember { mutableIntStateOf(0) }
        var resizeStartRawX by remember { mutableFloatStateOf(0f) }
        var resizeStartRawY by remember { mutableFloatStateOf(0f) }
        var menuDragStartRawX by remember { mutableFloatStateOf(0f) }
        var menuDragStartRawY by remember { mutableFloatStateOf(0f) }
        var menuDragActive by remember { mutableStateOf(false) }
        var handlePressed by remember { mutableStateOf(false) }
        var handleMovingWindow by remember { mutableStateOf(false) }
        var handleRecentsReady by remember { mutableStateOf(false) }
        var handleRecentsTimerArmed by remember { mutableStateOf(false) }
        var handleDownRawX by remember { mutableFloatStateOf(0f) }
        var handleDownRawY by remember { mutableFloatStateOf(0f) }
        var handlePullDxDp by remember { mutableFloatStateOf(0f) }
        var handlePullDyDp by remember { mutableFloatStateOf(0f) }

        val dragStripHitWidthPx = with(density) { DRAG_STRIP_HIT_WIDTH_DP.toPx() }
        val holdSquareHitSizePx = with(density) { HOLD_SQUARE_HIT_SIZE_DP.toPx() }
        val menuDragSlopPx = with(density) { 6.dp.toPx() }
        val shizukuReady = state.privilegedServiceConnected && state.config.shizukuEnabled
        val recentsHoldMs = state.config.recentsHoldMs
        val handleHomeEnabled = state.config.handleHomeGestureEnabled
        val handleRecentsEnabled = state.config.handleRecentsGestureEnabled
        val handleSwitchAppsEnabled = state.config.handleSwitchAppsGestureEnabled
        val anyHandleNavGestureEnabled = handleHomeEnabled || handleRecentsEnabled || handleSwitchAppsEnabled
        val handleRecognizer = remember(
            density,
            recentsHoldMs,
            handleHomeEnabled,
            handleRecentsEnabled,
            handleSwitchAppsEnabled,
        ) {
            HandleGestureRecognizer(
                HandleGestureConfig(
                    moveSlopPx = with(density) { 10.dp.toPx() },
                    swipeUpThresholdPx = with(density) { 28.dp.toPx() },
                    swipeSideThresholdPx = with(density) { 28.dp.toPx() },
                    holdToMoveMs = HANDLE_HOLD_TO_MOVE_MS,
                    menuHoldMs = HANDLE_HOLD_MENU_MS,
                    recentsHoldMs = recentsHoldMs,
                    displayDensity = density.density,
                    homeGestureEnabled = handleHomeEnabled,
                    recentsGestureEnabled = handleRecentsEnabled,
                    switchAppsGestureEnabled = handleSwitchAppsEnabled,
                ),
            )
        }

        val handleMoveReadyRunnable = remember {
            Runnable {
                val tick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                } else {
                    HapticFeedbackConstants.CLOCK_TICK
                }
                view.performHapticFeedback(tick)
            }
        }

        val handleMenuTimerRunnable = remember(handleRecognizer) {
            Runnable {
                val event = handleRecognizer.onHoldTimer(SystemClock.uptimeMillis())
                if (event is HandleEvent.ToggleMenu) {
                    menuOpen = !menuOpen
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            }
        }

        val handleRecentsTimerRunnable = remember(handleRecognizer) {
            Runnable {
                handleRecentsTimerArmed = false
                val event = handleRecognizer.onRecentsTimer(SystemClock.uptimeMillis())
                if (event is HandleEvent.OpenRecents) {
                    handlePressed = false
                    handleRecentsReady = false
                    handlePullDxDp = 0f
                    handlePullDyDp = 0f
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onOpenRecents()
                }
            }
        }

        DisposableEffect(handleRecognizer) {
            onDispose {
                mainHandler.removeCallbacks(handleMoveReadyRunnable)
                mainHandler.removeCallbacks(handleMenuTimerRunnable)
                mainHandler.removeCallbacks(handleRecentsTimerRunnable)
            }
        }

        val seeThrough = state.cursorOverTrackpad && !menuOpen
        val activeTheme = TrackpadThemeCatalog.resolveActive(
            themeId = state.config.themeId,
            catalog = availableTrackpadThemes(),
        )
        val palette = resolveTrackpadThemePalette(activeTheme.id, colors)
        val themeTokens = TrackpadThemeCatalog.resolveSurfaceTokens(state.config.trackpadOpacity)
        val activeTokens = when {
            menuOpen -> themeTokens.menu
            seeThrough -> themeTokens.seeThrough
            else -> themeTokens.normal
        }
        val surfaceAlpha by animateFloatAsState(
            targetValue = activeTokens.surfaceAlpha,
            label = "trackpadSurfaceAlpha",
        )
        val borderAlpha by animateFloatAsState(
            targetValue = activeTokens.borderAlpha,
            label = "trackpadBorderAlpha",
        )
        val handlePillAlpha by animateFloatAsState(
            targetValue = if (handlePressed || handleRecentsReady) {
                activeTokens.handlePillPressedAlpha
            } else {
                activeTokens.handlePillAlpha
            },
            label = "handlePillAlpha",
        )
        val animatedTonalElevation by animateDpAsState(
            targetValue = activeTokens.tonalElevationDp.dp,
            label = "trackpadTonalElevation",
        )
        val cardWidthDp = with(density) { cardWidthPx.toDp() }
        val navHandleHitWidth = if (cardWidthPx > 0) {
            (cardWidthDp - 104.dp).coerceIn(88.dp, 168.dp)
        } else {
            144.dp
        }
        val basePillWidth = if (cardWidthPx > 0) {
            (cardWidthDp * 0.44f).coerceIn(68.dp, NAV_PILL_MAX_WIDTH_DP)
        } else {
            NAV_PILL_MAX_WIDTH_DP
        }
        val animatedPillWidth by animateDpAsState(
            targetValue = when {
                handleMovingWindow -> basePillWidth * 0.90f
                handlePressed -> basePillWidth + 12.dp
                else -> basePillWidth
            },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "navPillWidth",
        )
        val animatedPillHeight by animateDpAsState(
            targetValue = if (handlePressed || handleRecentsReady) 4.6.dp else NAV_PILL_REST_HEIGHT_DP,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "navPillHeight",
        )
        val animatedPillOffsetX by animateFloatAsState(
            targetValue = handlePullDxDp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "navPillOffsetX",
        )
        val animatedPillOffsetY by animateFloatAsState(
            targetValue = handlePullDyDp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "navPillOffsetY",
        )
        val animatedPillColor by animateColorAsState(
            targetValue = when {
                menuOpen || handleMovingWindow || handleRecentsReady -> palette.activeAccent
                else -> palette.chrome.copy(alpha = handlePillAlpha)
            },
            label = "navPillColor",
        )
        val sideBarAlpha by animateFloatAsState(
            targetValue = if (state.liveDragActive) {
                activeTokens.sideBarActiveAlpha
            } else {
                activeTokens.sideBarAlpha
            },
            label = "sideBarAlpha",
        )

        val hasExternalDisplay = state.displays.size > 1
        val activeDisplay = state.displays.firstOrNull { it.displayId == state.targetDisplayId }
            ?: state.displays.firstOrNull()

        fun dispatchHandleEvent(event: HandleEvent?) {
            when (event) {
                HandleEvent.GoHome -> {
                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onGoHome()
                }

                HandleEvent.OpenRecents -> {
                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onOpenRecents()
                }

                HandleEvent.SwitchAppPrevious -> {
                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onSwitchAppPrevious()
                }

                HandleEvent.SwitchAppNext -> {
                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onSwitchAppNext()
                }

                HandleEvent.MoveStart -> {
                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                    handleMovingWindow = true
                    handlePullDxDp = 0f
                    handlePullDyDp = 0f
                    view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                    onMoveStart()
                }

                is HandleEvent.MoveTo -> onMoveToOffset(event.totalDx, event.totalDy)
                HandleEvent.MoveEnd -> {
                    handleMovingWindow = false
                    onMoveFinished()
                }

                HandleEvent.ToggleMenu -> {
                    menuOpen = !menuOpen
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }

                HandleEvent.CloseMenu -> {
                    menuOpen = false
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }

                null -> Unit
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(26.dp),
            color = if (palette.backgroundDrawableRes != null) {
                Color.Transparent
            } else {
                palette.surface.copy(alpha = surfaceAlpha)
            },
            tonalElevation = if (palette.useTonalElevation) animatedTonalElevation else 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, palette.border.copy(alpha = borderAlpha)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { cardWidthPx = it.width },
            ) {
                if (palette.backgroundDrawableRes != null) {
                    Image(
                        painter = painterResource(palette.backgroundDrawableRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(surfaceAlpha),
                    )
                }

                // Full-bleed body: swaps between edge-to-edge trackpad and quick menu in the exact same bounds
                AnimatedContent(
                    targetState = menuOpen,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.fillMaxSize(),
                    label = "trackpadBody",
                ) { isMenu ->
                    if (isMenu) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Background drag target: any drag outside the buttons, handle, or resize grip moves the overlay.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInteropFilter { event ->
                                        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) {
                                            return@pointerInteropFilter false
                                        }
                                        when (event.actionMasked) {
                                            MotionEvent.ACTION_DOWN -> {
                                                menuDragStartRawX = event.rawX
                                                menuDragStartRawY = event.rawY
                                                menuDragActive = false
                                                true
                                            }

                                            MotionEvent.ACTION_MOVE -> {
                                                val dx = event.rawX - menuDragStartRawX
                                                val dy = event.rawY - menuDragStartRawY
                                                if (!menuDragActive && hypot(dx, dy) > menuDragSlopPx) {
                                                    menuDragActive = true
                                                    view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                                                    onMoveStart()
                                                }
                                                if (menuDragActive) {
                                                    onMoveToOffset(dx.roundToInt(), dy.roundToInt())
                                                }
                                                true
                                            }

                                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                                if (menuDragActive) {
                                                    menuDragActive = false
                                                    onMoveFinished()
                                                }
                                                true
                                            }

                                            else -> false
                                        }
                                    },
                            )

                            // Compact top-left corner Back icon button
                            FilledTonalIconButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    menuOpen = false
                                },
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 8.dp, top = 8.dp)
                                    .size(32.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = palette.menuBackContainer,
                                    contentColor = palette.menuBackContent,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to trackpad",
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            // Compact top-right corner Close button (always visible regardless of trackpad size)
                            FilledTonalIconButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 8.dp, top = 8.dp)
                                    .size(32.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = palette.menuCloseContainer,
                                    contentColor = palette.menuCloseContent,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close trackpad",
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            // Centered action buttons: collapse to icon-only before labels would wrap out of bounds or truncate
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 12.dp, end = 12.dp, top = 36.dp, bottom = RESIZE_GRIP_SIZE_DP),
                                contentAlignment = Alignment.Center,
                            ) {
                                val showDisplayButton = hasExternalDisplay && activeDisplay != null
                                val singleRowLabeledWidth = if (showDisplayButton) 316.dp else 204.dp
                                val canWrapLabeled = maxWidth >= 136.dp && maxHeight >= 96.dp
                                val showLabels = maxWidth >= singleRowLabeledWidth || canWrapLabeled

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                                ) {
                                    MenuActionButton(
                                        icon = Icons.Rounded.SwapHoriz,
                                        label = "Flip",
                                        showLabel = showLabels,
                                        containerColor = palette.menuActionContainer,
                                        contentColor = palette.menuActionContent,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onFlipLayout()
                                            menuOpen = false
                                        },
                                    )

                                    if (showDisplayButton) {
                                        MenuActionButton(
                                            icon = if (activeDisplay!!.isExternal) {
                                                Icons.Rounded.DesktopWindows
                                            } else {
                                                Icons.Rounded.Smartphone
                                            },
                                            label = if (activeDisplay.isExternal) "Desktop" else "Phone",
                                            showLabel = showLabels,
                                            containerColor = palette.menuActionContainer,
                                            contentColor = palette.menuActionContent,
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                onCycleDisplay()
                                                menuOpen = false
                                            },
                                        )
                                    }

                                    MenuActionButton(
                                        icon = Icons.Rounded.Settings,
                                        label = "Settings",
                                        showLabel = showLabels,
                                        containerColor = palette.menuActionContainer,
                                        contentColor = palette.menuActionContent,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            menuOpen = false
                                            onOpenSettings()
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged {
                                    surfaceWidthPx = it.width
                                    surfaceHeightPx = it.height
                                },
                        ) {
                            val flipped = state.config.flippedLayout

                            // Symmetrical inset rounded indicator for the side scroll rail (swaps left/right with Flip)
                            Box(
                                modifier = Modifier
                                    .align(if (flipped) Alignment.CenterStart else Alignment.CenterEnd)
                                    .padding(
                                        start = if (flipped) 10.dp else 0.dp,
                                        end = if (flipped) 0.dp else 10.dp,
                                        top = 12.dp,
                                        bottom = 12.dp,
                                    )
                                    .width(DRAG_STRIP_VISUAL_WIDTH_DP)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.chrome.copy(alpha = sideBarAlpha)),
                            )

                            // Corner click-and-hold square pushed flush into the opposite bottom corner (Shizuku only)
                            if (shizukuReady) {
                                Box(
                                    modifier = Modifier
                                        .align(if (flipped) Alignment.BottomEnd else Alignment.BottomStart)
                                        .padding(
                                            start = if (flipped) 0.dp else 10.dp,
                                            end = if (flipped) 10.dp else 0.dp,
                                            bottom = 10.dp,
                                        )
                                        .size(HOLD_SQUARE_VISUAL_SIZE_DP)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (state.liveDragActive) {
                                                palette.activeAccent.copy(alpha = 0.28f)
                                            } else {
                                                palette.chrome.copy(alpha = sideBarAlpha)
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (state.liveDragActive) {
                                                    palette.activeAccent
                                                } else {
                                                    palette.chrome.copy(alpha = 0.45f)
                                                },
                                            ),
                                    )
                                }
                            }

                            // Unified edge-to-edge touch capture surface (uses actionIndex coordinates for multi-finger chords)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInteropFilter { motionEvent ->
                                        // Ignore injected Shizuku events so live input never loops back in.
                                        if (motionEvent.isFromSource(InputDevice.SOURCE_MOUSE) ||
                                            motionEvent.isFromSource(InputDevice.SOURCE_STYLUS)
                                        ) {
                                            return@pointerInteropFilter false
                                        }
                                        val actionIdx = motionEvent.actionIndex.coerceIn(0, (motionEvent.pointerCount - 1).coerceAtLeast(0))
                                        val actionX = motionEvent.getX(actionIdx)
                                        val actionY = motionEvent.getY(actionIdx)
                                        val isScrollStrip = surfaceWidthPx > 0 && if (flipped) {
                                            actionX <= dragStripHitWidthPx
                                        } else {
                                            actionX >= surfaceWidthPx - dragStripHitWidthPx
                                        }
                                        val isHoldSquare = shizukuReady &&
                                            surfaceWidthPx > 0 &&
                                            surfaceHeightPx > 0 &&
                                            actionY >= surfaceHeightPx - holdSquareHitSizePx &&
                                            if (flipped) {
                                                actionX >= surfaceWidthPx - holdSquareHitSizePx
                                            } else {
                                                actionX <= holdSquareHitSizePx
                                            }
                                        val zone = when {
                                            isScrollStrip -> TouchZone.DRAG_STRIP
                                            isHoldSquare -> TouchZone.HOLD_BUTTON
                                            else -> TouchZone.TRACKPAD
                                        }
                                        val touchEvent = motionEvent.toTrackpadTouchEvent(zone)
                                        if (touchEvent != null) {
                                            onTouchEvent(touchEvent)
                                        }
                                        true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {}
                        }
                    }
                }

                // Native Pixel-style bottom navigation pill with spring rubber-band & Quickstep physics
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(navHandleHitWidth)
                        .height(BOTTOM_HANDLE_HEIGHT_DP)
                        .pointerInteropFilter { event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                                    handleRecentsTimerArmed = false
                                    handlePressed = true
                                    handleMovingWindow = false
                                    handleRecentsReady = false
                                    handleDownRawX = event.rawX
                                    handleDownRawY = event.rawY
                                    handlePullDxDp = 0f
                                    handlePullDyDp = 0f
                                    val nowMs = SystemClock.uptimeMillis()
                                    dispatchHandleEvent(
                                        handleRecognizer.onDown(
                                            rawX = event.rawX,
                                            rawY = event.rawY,
                                            timestampMs = nowMs,
                                            menuOpen = menuOpen,
                                        ),
                                    )
                                    if (!menuOpen && anyHandleNavGestureEnabled) {
                                        mainHandler.postDelayed(
                                            handleMoveReadyRunnable,
                                            HANDLE_HOLD_TO_MOVE_MS,
                                        )
                                    }
                                    // +16ms buffer ensures uptimeMillis() >= menuHoldMs when the runnable executes.
                                    mainHandler.postDelayed(
                                        handleMenuTimerRunnable,
                                        HANDLE_HOLD_MENU_MS + 16L,
                                    )
                                    true
                                }

                                MotionEvent.ACTION_MOVE -> {
                                    val nowMs = SystemClock.uptimeMillis()
                                    val wasRecentsReady = handleRecentsReady
                                    dispatchHandleEvent(
                                        handleRecognizer.onMove(
                                            rawX = event.rawX,
                                            rawY = event.rawY,
                                            timestampMs = nowMs,
                                        ),
                                    )
                                    if (handleRecognizer.isPullingUp) {
                                        mainHandler.removeCallbacks(handleMoveReadyRunnable)
                                        mainHandler.removeCallbacks(handleMenuTimerRunnable)
                                        val dyDp = ((event.rawY - handleDownRawY) / density.density).coerceAtMost(0f)
                                        val dxDp = (event.rawX - handleDownRawX) / density.density
                                        handlePullDyDp = rubberBand(dyDp, limitDp = 13f)
                                        handlePullDxDp = rubberBand(dxDp * 0.35f, limitDp = 8f)
                                        val recentsNow = handleRecognizer.isRecentsReady
                                        handleRecentsReady = recentsNow
                                        if (recentsNow && !wasRecentsReady) {
                                            val tick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                                            } else {
                                                HapticFeedbackConstants.CLOCK_TICK
                                            }
                                            view.performHapticFeedback(tick)
                                        }
                                        if (handleRecognizer.isAbovePullThreshold) {
                                            if (!handleRecentsTimerArmed) {
                                                handleRecentsTimerArmed = true
                                                mainHandler.postDelayed(
                                                    handleRecentsTimerRunnable,
                                                    recentsHoldMs + 16L,
                                                )
                                            }
                                        } else if (handleRecentsTimerArmed) {
                                            handleRecentsTimerArmed = false
                                            mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                                        }
                                    } else if (handleRecognizer.isSideSwiping) {
                                        mainHandler.removeCallbacks(handleMoveReadyRunnable)
                                        mainHandler.removeCallbacks(handleMenuTimerRunnable)
                                        mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                                        handleRecentsTimerArmed = false
                                        val dxDp = (event.rawX - handleDownRawX) / density.density
                                        handlePullDxDp = rubberBand(dxDp, limitDp = 16f)
                                        handlePullDyDp = 0f
                                        handleRecentsReady = false
                                    } else if (!handleRecognizer.isMoving && !menuOpen) {
                                        // Subtle live rubber-band feedback even before crossing swipe thresholds
                                        val dxDp = (event.rawX - handleDownRawX) / density.density
                                        val dyDp = ((event.rawY - handleDownRawY) / density.density).coerceAtMost(0f)
                                        handlePullDxDp = rubberBand(dxDp * 0.5f, limitDp = 10f)
                                        handlePullDyDp = rubberBand(dyDp * 0.6f, limitDp = 8f)
                                    }
                                    true
                                }

                                MotionEvent.ACTION_UP -> {
                                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                                    handleRecentsTimerArmed = false
                                    handlePressed = false
                                    handleMovingWindow = false
                                    handleRecentsReady = false
                                    handlePullDxDp = 0f
                                    handlePullDyDp = 0f
                                    dispatchHandleEvent(handleRecognizer.onUp(SystemClock.uptimeMillis()))
                                    true
                                }

                                MotionEvent.ACTION_CANCEL -> {
                                    mainHandler.removeCallbacks(handleMoveReadyRunnable)
                                    mainHandler.removeCallbacks(handleMenuTimerRunnable)
                                    mainHandler.removeCallbacks(handleRecentsTimerRunnable)
                                    handleRecentsTimerArmed = false
                                    handlePressed = false
                                    handleMovingWindow = false
                                    handleRecentsReady = false
                                    handlePullDxDp = 0f
                                    handlePullDyDp = 0f
                                    dispatchHandleEvent(handleRecognizer.onCancel())
                                    true
                                }

                                else -> false
                            }
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = NAV_PILL_BOTTOM_OFFSET_DP)
                            .graphicsLayer {
                                translationX = animatedPillOffsetX * density.density
                                translationY = animatedPillOffsetY * density.density
                            }
                            .width(animatedPillWidth)
                            .height(animatedPillHeight)
                            .clip(CircleShape)
                            .background(animatedPillColor),
                    )
                }

                // Bottom-right resize grip shown ONLY while menu mode is active
                if (menuOpen) {
                    val gripColor = palette.menuGrip
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(RESIZE_GRIP_SIZE_DP)
                            .pointerInteropFilter { event ->
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN -> {
                                        resizeStartRawX = event.rawX
                                        resizeStartRawY = event.rawY
                                        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
                                        onResizeStart()
                                        true
                                    }

                                    MotionEvent.ACTION_MOVE -> {
                                        onResizeByOffset(
                                            (event.rawX - resizeStartRawX).roundToInt(),
                                            (event.rawY - resizeStartRawY).roundToInt(),
                                        )
                                        true
                                    }

                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                        onResizeFinished()
                                        true
                                    }

                                    else -> false
                                }
                            },
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                        ) {
                            val w = size.width
                            val h = size.height
                            drawLine(
                                color = gripColor,
                                start = Offset(w * 0.32f, h),
                                end = Offset(w, h * 0.32f),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = gripColor,
                                start = Offset(w * 0.66f, h),
                                end = Offset(w, h * 0.66f),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuActionButton(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    if (showLabel) {
        FilledTonalButton(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
    } else {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = Modifier.size(40.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun rubberBand(valueDp: Float, limitDp: Float): Float =
    (limitDp * tanh((valueDp / (limitDp * 2.2f)).toDouble())).toFloat()

internal fun MotionEvent.toTrackpadTouchEvent(zone: TouchZone = TouchZone.TRACKPAD): TrackpadTouchEvent? {
    val mappedAction = when (actionMasked) {
        MotionEvent.ACTION_DOWN -> TouchAction.DOWN
        MotionEvent.ACTION_POINTER_DOWN -> TouchAction.POINTER_DOWN
        MotionEvent.ACTION_MOVE -> TouchAction.MOVE
        MotionEvent.ACTION_POINTER_UP -> TouchAction.POINTER_UP
        MotionEvent.ACTION_UP -> TouchAction.UP
        MotionEvent.ACTION_CANCEL -> TouchAction.CANCEL
        else -> return null
    }
    val pointers = ArrayList<PointerSample>(pointerCount)
    for (i in 0 until pointerCount) {
        pointers.add(PointerSample(getPointerId(i), getX(i), getY(i)))
    }
    val actionIdx = actionIndex.coerceIn(0, (pointerCount - 1).coerceAtLeast(0))
    val actionPointerId = if (pointerCount > 0) getPointerId(actionIdx) else -1
    return TrackpadTouchEvent(
        action = mappedAction,
        pointers = pointers,
        timestampMs = eventTime,
        zone = zone,
        actionPointerId = actionPointerId,
    )
}
