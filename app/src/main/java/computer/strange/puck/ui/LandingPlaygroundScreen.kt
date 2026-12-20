package computer.strange.puck.ui

import android.view.Choreographer
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.hypot
import computer.strange.puck.domain.PointerStyle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import computer.strange.puck.service.toTrackpadTouchEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import computer.strange.puck.domain.DisplayBounds
import computer.strange.puck.domain.PointF
import computer.strange.puck.domain.TrackpadAction
import computer.strange.puck.domain.TrackpadEngine
import computer.strange.puck.service.PuckServiceState

private const val CURSOR_FILL_PATH =
    "M16.34 11.18 6.77 4.02a1.78 1.78 0 0 0-1.88-.17c-.63.31-1 .91-1 1.6l.01 11.96" +
        "c0 .9.6 1.46 1.15 1.67a1.74 1.74 0 0 0 1.98-.45l2.96-3.19" +
        "c.3-.32.7-.52 1.13-.56l4.33-.47a1.8 1.8 0 0 0 .89-3.23z"

private const val CURSOR_STROKE_PATH =
    "M16.94 10.38 7.37 3.22a2.77 2.77 0 0 0-2.93-.27 2.75 2.75 0 0 0-1.55 2.51l.01 11.95" +
        "a2.78 2.78 0 0 0 2.82 2.8c.77 0 1.5-.32 2.03-.9l2.97-3.19" +
        "a.8.8 0 0 1 .5-.25l4.34-.46a2.76 2.76 0 0 0 2.4-2.05 2.8 2.8 0 0 0-1.02-2.98z" +
        "M17 13.1a1.77 1.77 0 0 1-1.55 1.31l-4.33.47a1.8 1.8 0 0 0-1.13.56l-2.97 3.2" +
        "c-.4.42-.86.57-1.3.57-.24 0-.48-.05-.68-.13a1.77 1.77 0 0 1-1.14-1.67V5.46" +
        "a1.81 1.81 0 0 1 1.8-1.8c.38 0 .75.11 1.07.36l9.57 7.16c.72.54.81 1.35.66 1.92z"

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LandingPlaygroundScreen(
    state: PuckServiceState,
    onOpenSettings: () -> Unit,
    onOpenDesktop: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme

    val engine = remember {
        TrackpadEngine(
            initialBounds = DisplayBounds(displayId = 0, width = 1080, height = 2200),
            config = state.config.copy(
                tapSlopPx = (12f * density.density).coerceAtLeast(16f),
                displayDensity = density.density,
            ),
        )
    }

    LaunchedEffect(state.config, density) {
        engine.updateConfig(
            state.config.copy(
                tapSlopPx = (12f * density.density).coerceAtLeast(16f),
                displayDensity = density.density,
            ),
        )
    }

    val latestConfig by rememberUpdatedState(state.config)
    var rootTopLeft by remember { mutableStateOf(Offset.Zero) }
    var cursorPos by remember { mutableStateOf(PointF(540f, 600f)) }
    var hasUserMovedCursor by remember { mutableStateOf(false) }
    var cursorInitializedToLogo by remember { mutableStateOf(false) }
    var parkFromPos by remember { mutableStateOf<PointF?>(null) }
    var parkNonce by remember { mutableLongStateOf(0L) }
    var parkProgress by remember { mutableFloatStateOf(1f) }

    var logoRect by remember { mutableStateOf(Rect.Zero) }
    var settingsRect by remember { mutableStateOf(Rect.Zero) }
    var desktopRect by remember { mutableStateOf(Rect.Zero) }
    var actionRect by remember { mutableStateOf(Rect.Zero) }

    fun logoHomePoint(rect: Rect = logoRect): PointF = PointF(
        x = rect.left + rect.width * 0.5770f,
        y = rect.top + rect.height * 0.4360f,
    )

    var tapRipplePos by remember { mutableStateOf<Offset?>(null) }
    var tapRippleNonce by remember { mutableLongStateOf(0L) }
    var tapRippleProgress by remember { mutableFloatStateOf(1f) }

    // Mirror PuckAccessibilityService's Choreographer loop so Smooth spring and Trackball coasting
    // run at exact native display vsync without Compose LaunchedEffect state-coalescing drops.
    val physicsRunner = remember(engine, view, density) {
        object : Choreographer.FrameCallback {
            private val choreographer = Choreographer.getInstance()
            private var scheduled = false
            private var lastFrameNs = 0L
            private var hapticAccumPx = 0f

            fun emitTrackballHaptic(from: PointF, to: PointF) {
                val cfg = latestConfig
                if (cfg.pointerStyle != PointerStyle.TRACKBALL || !cfg.trackballHaptics) return
                val stepPx = hypot(to.x - from.x, to.y - from.y)
                if (stepPx <= 0.1f) return
                hapticAccumPx += stepPx
                val thresholdPx = 40f * density.density
                if (hapticAccumPx >= thresholdPx) {
                    hapticAccumPx %= thresholdPx
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }

            fun schedule() {
                if (scheduled) return
                scheduled = true
                choreographer.postFrameCallback(this)
            }

            fun stop() {
                if (scheduled) {
                    choreographer.removeFrameCallback(this)
                    scheduled = false
                }
                lastFrameNs = 0L
                hapticAccumPx = 0f
            }

            override fun doFrame(frameTimeNanos: Long) {
                scheduled = false
                if (!engine.state.needsPhysicsTick) {
                    lastFrameNs = 0L
                    return
                }
                val dtSec = if (lastFrameNs == 0L) {
                    0.008f
                } else {
                    ((frameTimeNanos - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastFrameNs = frameTimeNanos

                val prev = engine.state.cursor
                val stillAnimating = engine.stepPhysics(dtSec)
                val next = engine.state.cursor
                cursorPos = next
                emitTrackballHaptic(prev, next)

                if (stillAnimating) {
                    schedule()
                } else {
                    lastFrameNs = 0L
                }
            }
        }
    }

    DisposableEffect(physicsRunner) {
        onDispose { physicsRunner.stop() }
    }

    fun startParkingCursor() {
        physicsRunner.stop()
        if (hasUserMovedCursor && !logoRect.isEmpty) {
            parkFromPos = cursorPos
            parkProgress = 0f
            parkNonce = System.nanoTime()
            hasUserMovedCursor = false
        } else if (!logoRect.isEmpty) {
            val home = logoHomePoint()
            engine.setCursorPosition(home)
            cursorPos = home
            hasUserMovedCursor = false
        }
    }

    // When the real floating trackpad turns on, zip the demo cursor snappily back into the logo slot.
    LaunchedEffect(state.overlayVisible) {
        if (state.overlayVisible) {
            startParkingCursor()
        }
    }

    // Animate the demo cursor back to the live logo slot (tracks logo layout shift as the demo pad collapses).
    LaunchedEffect(parkNonce) {
        if (parkNonce == 0L) return@LaunchedEffect
        val from = parkFromPos ?: return@LaunchedEffect
        var startNs = 0L
        while (parkProgress < 1f) {
            withFrameNanos { ns ->
                if (startNs == 0L) startNs = ns
                val raw = ((ns - startNs) / 210_000_000f).coerceIn(0f, 1f)
                parkProgress = raw
                val eased = FastOutSlowInEasing.transform(raw)
                val target = if (!logoRect.isEmpty) logoHomePoint() else from
                cursorPos = PointF(
                    x = from.x + (target.x - from.x) * eased,
                    y = from.y + (target.y - from.y) * eased,
                )
            }
        }
        parkFromPos = null
        if (!logoRect.isEmpty) {
            val home = logoHomePoint()
            engine.setCursorPosition(home)
            cursorPos = home
        }
    }

    // Subtle tap ripple animation at cursor
    LaunchedEffect(tapRippleNonce) {
        if (tapRippleNonce == 0L) return@LaunchedEffect
        tapRippleProgress = 0f
        var startNs = 0L
        while (tapRippleProgress < 1f) {
            withFrameNanos { ns ->
                if (startNs == 0L) startNs = ns
                tapRippleProgress = ((ns - startNs) / 260_000_000f).coerceIn(0f, 1f)
            }
        }
        tapRipplePos = null
    }

    LaunchedEffect(state.desktopPadBetaEnabled) {
        if (!state.desktopPadBetaEnabled) {
            desktopRect = Rect.Zero
        }
    }

    val cursorOffset = Offset(cursorPos.x, cursorPos.y)
    val hoveringSettings = hasUserMovedCursor && !settingsRect.isEmpty && settingsRect.contains(cursorOffset)
    val hoveringDesktop = state.desktopPadBetaEnabled && hasUserMovedCursor && !desktopRect.isEmpty && desktopRect.contains(cursorOffset)
    val hoveringAction = hasUserMovedCursor && !actionRect.isEmpty && actionRect.contains(cursorOffset)

    LaunchedEffect(hoveringSettings, hoveringDesktop, hoveringAction) {
        if (hoveringSettings || hoveringDesktop || hoveringAction) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val cursorSizeDp by animateFloatAsState(
        targetValue = if (hasUserMovedCursor) 30f else 41.8f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "logoCursorSize",
    )
    val logoCutoutAlpha by animateFloatAsState(
        targetValue = if (hasUserMovedCursor) 0f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "logoCutoutAlpha",
    )

    val cursorFillPath = remember { PathParser.createPathFromPathData(CURSOR_FILL_PATH).asComposePath() }
    val cursorStrokePath = remember { PathParser.createPathFromPathData(CURSOR_STROKE_PATH).asComposePath() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceContainer)
            .onGloballyPositioned { coords ->
                rootTopLeft = coords.boundsInRoot().topLeft
            }
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) {
                    engine.setDisplayBounds(
                        DisplayBounds(displayId = 0, width = size.width, height = size.height),
                    )
                    cursorPos = engine.state.cursor
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top / Center Stage: Interactive Puck Logo + App Icon Targets
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // Normal-sized Pixel app-icon mark matching Variation C so the cursor detaches at natural size
                val slabColor = colors.primaryContainer
                val iconBgBrush = Brush.linearGradient(
                    colors = listOf(
                        colors.surfaceContainerLowest,
                        colors.primaryContainer.copy(alpha = 0.42f),
                    ),
                )
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(iconBgBrush)
                        .clickable { startParkingCursor() }
                        .onGloballyPositioned { coords ->
                            val rect = coords.boundsInRoot().translate(-rootTopLeft.x, -rootTopLeft.y)
                            logoRect = rect
                            if (rect.width > 0f && rect.height > 0f) {
                                val logoCursorAnchor = logoHomePoint(rect)
                                if (!cursorInitializedToLogo) {
                                    engine.setCursorPosition(logoCursorAnchor)
                                    cursorPos = engine.state.cursor
                                    cursorInitializedToLogo = true
                                } else if (!hasUserMovedCursor && parkFromPos == null) {
                                    // Keep the parked cursor pixel-locked inside the logo during layout transitions
                                    engine.setCursorPosition(logoCursorAnchor)
                                    cursorPos = logoCursorAnchor
                                }
                            }
                        },
                ) {
                    // Offscreen layer so BlendMode.DstOut cleanly masks the 3:2 rounded rectangle without touching the icon background
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
                    ) {
                        val w = size.width
                        val h = size.height
                        val slabCorner = w * 0.1319f
                        drawRoundRect(
                            color = slabColor,
                            topLeft = Offset(w * 0.1875f, h * 0.2889f),
                            size = Size(w * 0.6250f, h * 0.4167f),
                            cornerRadius = CornerRadius(slabCorner, slabCorner),
                        )
                        if (logoCutoutAlpha > 0.01f) {
                            val parkedScale = (w * 0.5500f) / 24f
                            val strokeWidthRaw = (2.6f * 2f) / 1.65f
                            val eraseColor = Color.Black.copy(alpha = logoCutoutAlpha)
                            withTransform({
                                translate(left = w * 0.5770f, top = h * 0.4360f)
                                scale(scaleX = parkedScale, scaleY = parkedScale, pivot = Offset.Zero)
                                translate(left = -4.5f, top = -3.5f)
                            }) {
                                drawPath(
                                    path = cursorFillPath,
                                    color = eraseColor,
                                    blendMode = BlendMode.DstOut,
                                )
                                drawPath(
                                    path = cursorFillPath,
                                    color = eraseColor,
                                    style = Stroke(width = strokeWidthRaw, join = StrokeJoin.Round),
                                    blendMode = BlendMode.DstOut,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "Puck",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )

                Spacer(Modifier.height(28.dp))

                // Mini Pixel Home-Screen App Icons: Enable/Trackpad first, then Desktop (Beta), then Settings
                val trackpadActive = state.serviceConnected && state.overlayVisible
                val actionLabel = when {
                    !state.serviceConnected -> "Enable"
                    state.overlayVisible -> "Trackpad on"
                    else -> "Start trackpad"
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    PlaygroundAppIcon(
                        label = actionLabel,
                        hovered = hoveringAction,
                        active = trackpadActive,
                        onPositioned = { rect ->
                            actionRect = rect.translate(-rootTopLeft.x, -rootTopLeft.y)
                        },
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            if (state.serviceConnected) {
                                onToggleOverlay(!state.overlayVisible)
                            } else {
                                onOpenAccessibilitySettings()
                            }
                        },
                        iconContent = { tint ->
                            PuckLogoToggleGlyph(
                                active = trackpadActive,
                                tint = tint,
                                cursorFillPath = cursorFillPath,
                                modifier = Modifier.size(30.dp),
                            )
                        },
                    )

                    if (state.desktopPadBetaEnabled) {
                        PlaygroundAppIcon(
                            icon = Icons.Rounded.DesktopWindows,
                            label = "Desktop pad",
                            badge = "Beta",
                            hovered = hoveringDesktop,
                            active = false,
                            onPositioned = { rect ->
                                desktopRect = rect.translate(-rootTopLeft.x, -rootTopLeft.y)
                            },
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                onOpenDesktop()
                            },
                        )
                    }

                    PlaygroundAppIcon(
                        icon = Icons.Rounded.Settings,
                        label = "Settings",
                        hovered = hoveringSettings,
                        active = false,
                        onPositioned = { rect ->
                            settingsRect = rect.translate(-rootTopLeft.x, -rootTopLeft.y)
                        },
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onOpenSettings()
                        },
                    )
                }
            }

            // Bottom Virtual In-App Puck Trackpad (hidden automatically while the real floating trackpad is active)
            androidx.compose.animation.AnimatedVisibility(
                visible = !state.overlayVisible,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier
                            .widthIn(max = 340.dp)
                            .fillMaxWidth()
                            .height(184.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = colors.surfaceContainerLowest,
                        tonalElevation = 2.dp,
                        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f)),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Subtle decorative scroll rail matching the real overlay
                            Box(
                                modifier = Modifier
                                    .align(if (state.config.flippedLayout) Alignment.CenterStart else Alignment.CenterEnd)
                                    .padding(
                                        start = if (state.config.flippedLayout) 10.dp else 0.dp,
                                        end = if (state.config.flippedLayout) 0.dp else 10.dp,
                                        top = 14.dp,
                                        bottom = 14.dp,
                                    )
                                    .width(14.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.onSurfaceVariant.copy(alpha = 0.10f)),
                            )

                            // Subtle bottom Pixel nav pill matching the real overlay
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                                    .width(96.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colors.onSurfaceVariant.copy(alpha = 0.35f)),
                            )

                            // Faint prompt that fades away as soon as the user glides
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !hasUserMovedCursor,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier.align(Alignment.Center),
                            ) {
                                Text(
                                    text = "Try it",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.6f),
                                )
                            }

                            // Live touch surface feeding our real TrackpadEngine
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInteropFilter { motionEvent ->
                                        val touchEvent = motionEvent.toTrackpadTouchEvent() ?: return@pointerInteropFilter false
                                        if (parkFromPos != null) {
                                            parkFromPos = null
                                            parkProgress = 1f
                                            engine.setCursorPosition(cursorPos)
                                        }
                                        val prev = engine.state.cursor
                                        val action = engine.onTouch(touchEvent)
                                        val next = engine.state.cursor
                                        cursorPos = next
                                        physicsRunner.emitTrackballHaptic(prev, next)
                                        if (engine.state.needsPhysicsTick) {
                                            physicsRunner.schedule()
                                        } else {
                                            physicsRunner.stop()
                                        }
                                        if (next != prev || engine.state.needsPhysicsTick) {
                                            hasUserMovedCursor = true
                                        }

                                        if (action is TrackpadAction.Tap) {
                                            tapRipplePos = Offset(action.point.x, action.point.y)
                                            tapRippleNonce = System.nanoTime()
                                            val pt = Offset(action.point.x, action.point.y)
                                            when {
                                                !settingsRect.isEmpty && settingsRect.contains(pt) -> {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                    onOpenSettings()
                                                }

                                                state.desktopPadBetaEnabled && !desktopRect.isEmpty && desktopRect.contains(pt) -> {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                    onOpenDesktop()
                                                }

                                                !actionRect.isEmpty && actionRect.contains(pt) -> {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                    if (state.serviceConnected) {
                                                        onToggleOverlay(!state.overlayVisible)
                                                    } else {
                                                        onOpenAccessibilitySettings()
                                                    }
                                                }

                                                else -> {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                }
                                            }
                                        }
                                        true
                                    },
                            )
                        }
                    }
                }
            }
        }

        // Full-screen virtual cursor drawn above logo, app icons, and trackpad
        if (cursorInitializedToLogo) {
            val primaryColor = colors.primary
            val outlineColor = colors.surfaceContainerLowest
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rippleCenter = tapRipplePos
                if (rippleCenter != null && tapRippleProgress < 1f) {
                    val radius = (10.dp.toPx() + 26.dp.toPx() * tapRippleProgress)
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.35f * (1f - tapRippleProgress)),
                        radius = radius,
                        center = rippleCenter,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }

                val scale = (cursorSizeDp * density.density) / 24f
                val detachedAlpha = (1f - logoCutoutAlpha).coerceIn(0f, 1f)
                withTransform({
                    translate(left = cursorPos.x, top = cursorPos.y)
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                    translate(left = -4.5f, top = -3.5f)
                }) {
                    // Pure negative-space mark while parked; live outline + soft shadow appear as cursor glides away
                    if (detachedAlpha > 0.01f) {
                        withTransform({ translate(left = 0.5f, top = 1.2f) }) {
                            drawPath(cursorStrokePath, color = Color.Black.copy(alpha = 0.14f * detachedAlpha))
                        }
                        drawPath(cursorStrokePath, color = outlineColor.copy(alpha = detachedAlpha))
                    }
                    drawPath(cursorFillPath, color = primaryColor)
                }
            }
        }
    }
}

@Composable
private fun PuckLogoToggleGlyph(
    active: Boolean,
    tint: Color,
    cursorFillPath: androidx.compose.ui.graphics.Path,
    modifier: Modifier = Modifier,
) {
    val strikeProgress by animateFloatAsState(
        targetValue = if (active) 0f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "logoStrikeProgress",
    )

    Canvas(
        modifier = modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val w = size.width
        val h = size.height

        // Variation C Puck logo mark (rounded 3:2 slab + negative-space masked pointer breaking bottom-right)
        val slabCorner = w * 0.16f
        drawRoundRect(
            color = tint.copy(alpha = 0.32f),
            topLeft = Offset(w * 0.08f, h * 0.22f),
            size = Size(w * 0.80f, h * 0.533f),
            cornerRadius = CornerRadius(slabCorner, slabCorner),
        )
        val pointerScale = (w * 0.68f) / 24f
        val maskStrokeRaw = 3.2f
        withTransform({
            translate(left = w * 0.56f, top = h * 0.42f)
            scale(scaleX = pointerScale, scaleY = pointerScale, pivot = Offset.Zero)
            translate(left = -4.5f, top = -3.5f)
        }) {
            drawPath(
                path = cursorFillPath,
                color = Color.Black,
                blendMode = BlendMode.DstOut,
            )
            drawPath(
                path = cursorFillPath,
                color = Color.Black,
                style = Stroke(width = maskStrokeRaw, join = StrokeJoin.Round),
                blendMode = BlendMode.DstOut,
            )
            drawPath(
                path = cursorFillPath,
                color = tint,
            )
        }

        // Classic Material diagonal strikethrough with DstOut cutout channel when trackpad is off
        if (strikeProgress > 0.01f) {
            val start = Offset(w * 0.14f, h * 0.14f)
            val fullEnd = Offset(w * 0.86f, h * 0.86f)
            val currentEnd = Offset(
                x = start.x + (fullEnd.x - start.x) * strikeProgress,
                y = start.y + (fullEnd.y - start.y) * strikeProgress,
            )
            val strokePx = 2.3.dp.toPx()
            val gapOffset = 1.9.dp.toPx()
            // Offset cutout on the upper-right side of the slash just like Material Symbols *_off icons
            drawLine(
                color = Color.Black,
                start = Offset(start.x + gapOffset, start.y - gapOffset),
                end = Offset(currentEnd.x + gapOffset, currentEnd.y - gapOffset),
                strokeWidth = strokePx * 1.15f,
                cap = StrokeCap.Round,
                blendMode = BlendMode.DstOut,
            )
            drawLine(
                color = tint,
                start = start,
                end = currentEnd,
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PlaygroundAppIcon(
    label: String,
    hovered: Boolean,
    active: Boolean,
    onPositioned: (Rect) -> Unit,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    iconContent: (@Composable (tint: Color) -> Unit)? = null,
    badge: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        targetValue = if (hovered) 1.09f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "appIconHoverScale",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .width(84.dp)
            .onGloballyPositioned { onPositioned(it.boundsInRoot()) },
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Surface(
                modifier = Modifier
                    .size(64.dp)
                    .scale(scale)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onClick),
                shape = RoundedCornerShape(20.dp),
                color = if (active) colors.primaryContainer else colors.surfaceContainerLowest,
                tonalElevation = if (hovered) 4.dp else 1.dp,
                border = if (hovered) {
                    BorderStroke(2.dp, colors.primary)
                } else {
                    BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f))
                },
            ) {
                Box(
                    modifier = Modifier.semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (active || hovered) colors.primary else colors.onSurfaceVariant
                    if (iconContent != null) {
                        iconContent(tint)
                    } else if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            if (badge != null) {
                BetaBadge(
                    label = badge,
                    modifier = Modifier.offset(x = 8.dp, y = (-5).dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (hovered) colors.primary else colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
