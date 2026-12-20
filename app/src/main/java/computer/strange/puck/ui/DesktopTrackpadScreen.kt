package computer.strange.puck.ui

import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import computer.strange.puck.domain.TouchZone
import computer.strange.puck.service.PuckServiceController
import computer.strange.puck.service.PuckServiceState
import computer.strange.puck.service.toTrackpadTouchEvent
import kotlin.math.roundToInt

private val DESKTOP_SCROLL_HIT_WIDTH_DP = 68.dp
private val DESKTOP_SCROLL_VISUAL_WIDTH_DP = 28.dp
private val DESKTOP_SCROLL_EDGE_PAD_DP = 24.dp
private val DESKTOP_HOLD_SIZE_DP = 104.dp
private val DESKTOP_HOLD_EDGE_PAD_DP = 24.dp
private val DESKTOP_HOLD_BOTTOM_PAD_DP = 24.dp
private val DESKTOP_HOLD_HIT_SLOP_DP = 14.dp
private val DEFAULT_KEYBOARD_DOCK_HEIGHT_DP = 310.dp

private enum class DesktopNavShape {
    BACK,
    HOME,
    RECENTS,
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun DesktopTrackpadScreen(
    state: PuckServiceState,
    window: Window,
    onExit: () -> Unit,
    onEnable: () -> Unit,
) {
    var dimmed by rememberSaveable { mutableStateOf(false) }
    var keyboardDockLocked by rememberSaveable { mutableStateOf(false) }
    var lastMeasuredImeHeightPx by rememberSaveable { mutableIntStateOf(0) }
    var displayMenuExpanded by remember { mutableStateOf(false) }

    val view = LocalView.current
    val density = LocalDensity.current
    val scrollHitWidthPx = with(density) { DESKTOP_SCROLL_HIT_WIDTH_DP.toPx() }
    val holdSizePx = with(density) { DESKTOP_HOLD_SIZE_DP.toPx() }
    val holdEdgePadPx = with(density) { DESKTOP_HOLD_EDGE_PAD_DP.toPx() }
    val holdBottomPadPx = with(density) { DESKTOP_HOLD_BOTTOM_PAD_DP.toPx() }
    val holdHitSlopPx = with(density) { DESKTOP_HOLD_HIT_SLOP_DP.toPx() }
    val defaultDockHeightPx = with(density) { DEFAULT_KEYBOARD_DOCK_HEIGHT_DP.toPx().roundToInt() }

    val externalDisplays = remember(state.displays) { state.displays.filter { it.isExternal } }
    val activeExternalDisplay = externalDisplays.firstOrNull { it.displayId == state.targetDisplayId }
        ?: externalDisplays.firstOrNull()
    val hasExternalDisplay = externalDisplays.isNotEmpty()
    val controlsEnabled = state.serviceConnected && hasExternalDisplay
    val flipped = state.config.flippedLayout
    val showHoldButton = state.config.desktopHoldButtonEnabled

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeTargetBottomPx = WindowInsets.imeAnimationTarget.getBottom(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
    val imeVisible = WindowInsets.isImeVisible || imeBottomPx > navBarBottomPx + 80
    LaunchedEffect(imeTargetBottomPx, navBarBottomPx) {
        if (imeTargetBottomPx > navBarBottomPx + 80) {
            lastMeasuredImeHeightPx = imeTargetBottomPx
        }
    }

    val reservedBottomPx = when {
        keyboardDockLocked -> maxOf(
            imeBottomPx,
            if (lastMeasuredImeHeightPx > 0) lastMeasuredImeHeightPx else defaultDockHeightPx,
        )
        else -> maxOf(imeBottomPx, navBarBottomPx)
    }
    val reservedBottomDp = with(density) { reservedBottomPx.toDp() }

    BackHandler(onBack = onExit)

    DisposableEffect(window, controlsEnabled) {
        if (controlsEnabled) {
            val imeFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            val previousFlags = window.attributes.flags
            window.setFlags(imeFlags, imeFlags)
            onDispose { window.setFlags(previousFlags, imeFlags) }
        } else {
            onDispose {}
        }
    }

    LifecycleResumeEffect(state.serviceConnected) {
        if (state.serviceConnected) PuckServiceController.setDesktopMode(true)
        onPauseOrDispose { PuckServiceController.setDesktopMode(false) }
    }

    DisposableEffect(window) {
        val keepAwake = window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val behavior = bars.systemBarsBehavior
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (!keepAwake) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            bars.systemBarsBehavior = behavior
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    if (dimmed) {
        DisposableEffect(window) {
            val brightness = window.attributes.screenBrightness
            window.attributes = window.attributes.apply { screenBrightness = 0.01f }
            onDispose { window.attributes = window.attributes.apply { screenBrightness = brightness } }
        }
    }

    val colors = MaterialTheme.colorScheme
    val topInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (dimmed) Color.Black else colors.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(topInsets),
        ) {
            // Single slim top bar: in dimmed mode, all buttons except Wake screen are removed/disabled
            // while preserving the exact row height so trackpad controls never shift position.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dimmed) {
                    Spacer(modifier = Modifier.weight(1f))
                    FilledTonalIconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            dimmed = false
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.08f),
                            contentColor = Color.White.copy(alpha = 0.42f),
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LightMode,
                            contentDescription = "Wake screen",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    IconButton(onClick = onExit) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Exit",
                            tint = colors.onSurfaceVariant,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                    ) {
                        val canSwitchDisplays = externalDisplays.size > 1
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .let { mod ->
                                    if (canSwitchDisplays) {
                                        mod.clickable { displayMenuExpanded = true }
                                    } else {
                                        mod
                                    }
                                },
                            shape = RoundedCornerShape(20.dp),
                            color = if (hasExternalDisplay) {
                                colors.surfaceContainerHigh
                            } else {
                                colors.surfaceContainer
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    end = if (canSwitchDisplays) 8.dp else 12.dp,
                                    top = 8.dp,
                                    bottom = 8.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DesktopWindows,
                                    contentDescription = "Desktop display",
                                    tint = if (hasExternalDisplay) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                if (activeExternalDisplay != null) {
                                    Text(
                                        text = activeExternalDisplay.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (canSwitchDisplays) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Switch display",
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        if (canSwitchDisplays) {
                            DropdownMenu(
                                expanded = displayMenuExpanded,
                                onDismissRequest = { displayMenuExpanded = false },
                                properties = PopupProperties(focusable = false),
                            ) {
                                externalDisplays.forEach { display ->
                                    val selected = display.displayId == state.targetDisplayId
                                    DropdownMenuItem(
                                        text = { Text(display.label) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.DesktopWindows,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            displayMenuExpanded = false
                                            PuckServiceController.selectTargetDisplay(display.displayId)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                keyboardDockLocked = !keyboardDockLocked
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (keyboardDockLocked) {
                                    colors.primaryContainer
                                } else {
                                    colors.surfaceContainerHigh
                                },
                                contentColor = if (keyboardDockLocked) {
                                    colors.onPrimaryContainer
                                } else {
                                    colors.onSurfaceVariant
                                },
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Keyboard,
                                    contentDescription = "Lock keyboard space",
                                    modifier = Modifier.size(20.dp),
                                )
                                if (keyboardDockLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(start = 14.dp, top = 12.dp)
                                            .size(11.dp),
                                    )
                                }
                            }
                        }

                        FilledTonalIconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                displayMenuExpanded = false
                                dimmed = true
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colors.surfaceContainerHigh,
                                contentColor = colors.onSurfaceVariant,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LightMode,
                                contentDescription = "Dim screen",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Trackpad stage: stays fixed across normal, dimmed, and keyboard-dock states
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val scrollRailColor = if (dimmed) {
                    Color.White.copy(alpha = if (controlsEnabled) 0.14f else 0.06f)
                } else {
                    colors.onSurfaceVariant.copy(alpha = if (controlsEnabled) 0.14f else 0.06f)
                }

                // Side scroll rail matching the floating trackpad (swaps sides with Flip layout)
                Box(
                    modifier = Modifier
                        .align(if (flipped) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(
                            start = if (flipped) DESKTOP_SCROLL_EDGE_PAD_DP else 0.dp,
                            end = if (flipped) 0.dp else DESKTOP_SCROLL_EDGE_PAD_DP,
                            top = 12.dp,
                            bottom = DESKTOP_HOLD_BOTTOM_PAD_DP,
                        )
                        .width(DESKTOP_SCROLL_VISUAL_WIDTH_DP)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scrollRailColor),
                )

                // Optional large square physical-style Click / Hold modifier button padded away from edges
                if (showHoldButton) {
                    val holdBg = if (dimmed) {
                        when {
                            state.liveDragActive -> Color.White.copy(alpha = 0.22f)
                            controlsEnabled -> Color.White.copy(alpha = 0.08f)
                            else -> Color.White.copy(alpha = 0.04f)
                        }
                    } else {
                        when {
                            state.liveDragActive -> colors.primaryContainer
                            controlsEnabled -> colors.surfaceContainerHigh
                            else -> colors.surfaceContainerHigh.copy(alpha = 0.45f)
                        }
                    }
                    val holdBorder = if (dimmed) {
                        when {
                            state.liveDragActive -> Color.White.copy(alpha = 0.46f)
                            controlsEnabled -> Color.White.copy(alpha = 0.18f)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                    } else {
                        when {
                            state.liveDragActive -> colors.primary
                            controlsEnabled -> colors.outlineVariant.copy(alpha = 0.7f)
                            else -> colors.outlineVariant.copy(alpha = 0.3f)
                        }
                    }
                    val holdDot = if (dimmed) {
                        when {
                            state.liveDragActive -> Color.White.copy(alpha = 0.75f)
                            controlsEnabled -> Color.White.copy(alpha = 0.36f)
                            else -> Color.White.copy(alpha = 0.14f)
                        }
                    } else {
                        when {
                            state.liveDragActive -> colors.primary
                            controlsEnabled -> colors.onSurfaceVariant.copy(alpha = 0.55f)
                            else -> colors.onSurfaceVariant.copy(alpha = 0.25f)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .align(if (flipped) Alignment.BottomEnd else Alignment.BottomStart)
                            .padding(
                                start = if (flipped) 0.dp else DESKTOP_HOLD_EDGE_PAD_DP,
                                end = if (flipped) DESKTOP_HOLD_EDGE_PAD_DP else 0.dp,
                                bottom = DESKTOP_HOLD_BOTTOM_PAD_DP,
                            )
                            .size(DESKTOP_HOLD_SIZE_DP)
                            .semantics { contentDescription = "Hold to drag" },
                        shape = RoundedCornerShape(28.dp),
                        color = holdBg,
                        border = BorderStroke(
                            width = if (state.liveDragActive) 1.5.dp else 1.dp,
                            color = holdBorder,
                        ),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(holdDot),
                            )
                        }
                    }
                }

                // Unified multi-touch capture surface for trackpad glide, scroll rail, and two-handed hold-drag
                DesktopPadTouchSurface(
                    scrollHitWidthPx = scrollHitWidthPx,
                    holdWidthPx = holdSizePx,
                    holdHeightPx = holdSizePx,
                    holdEdgePadPx = holdEdgePadPx,
                    holdBottomPadPx = holdBottomPadPx,
                    holdHitSlopPx = holdHitSlopPx,
                    flipped = flipped,
                    showHoldButton = showHoldButton,
                    enabled = controlsEnabled,
                )

                if (!dimmed) {
                    if (!state.serviceConnected) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Turn on Trackpad service to control an external display",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            TextButton(onClick = onEnable) { Text("Enable trackpad access") }
                        }
                    } else if (!hasExternalDisplay) {
                        Text(
                            text = "Connect an external display to use Desktop pad",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                        )
                    }
                }

                // Official Android 3-button navigation bar (Back triangle, Home circle, Overview square)
                val navPillBg = if (dimmed) {
                    Color.White.copy(alpha = if (controlsEnabled) 0.08f else 0.04f)
                } else {
                    colors.surfaceContainerHigh.copy(alpha = if (controlsEnabled) 0.90f else 0.50f)
                }
                val navIconTint = if (dimmed) {
                    Color.White.copy(alpha = 0.42f)
                } else {
                    colors.onSurfaceVariant
                }
                Surface(
                    modifier = Modifier
                        .align(
                            when {
                                !showHoldButton -> Alignment.BottomCenter
                                flipped -> Alignment.BottomStart
                                else -> Alignment.BottomEnd
                            },
                        )
                        .padding(
                            start = if (showHoldButton && flipped) 72.dp else 0.dp,
                            end = if (showHoldButton && !flipped) 72.dp else 0.dp,
                            bottom = 28.dp,
                        ),
                    shape = RoundedCornerShape(24.dp),
                    color = navPillBg,
                    tonalElevation = if (dimmed) 0.dp else 1.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DesktopNavButton(
                            label = "Back",
                            shape = DesktopNavShape.BACK,
                            keyCode = KeyEvent.KEYCODE_BACK,
                            tint = navIconTint,
                            enabled = controlsEnabled,
                        )
                        DesktopNavButton(
                            label = "Home",
                            shape = DesktopNavShape.HOME,
                            keyCode = KeyEvent.KEYCODE_HOME,
                            tint = navIconTint,
                            enabled = controlsEnabled,
                        )
                        DesktopNavButton(
                            label = "Recents",
                            shape = DesktopNavShape.RECENTS,
                            keyCode = KeyEvent.KEYCODE_APP_SWITCH,
                            tint = navIconTint,
                            enabled = controlsEnabled,
                        )
                    }
                }
            }

            // Reserved keyboard dock (matches live IME height or locked height so the pad never jumps)
            if (reservedBottomPx > 0) {
                if (keyboardDockLocked && !imeVisible) {
                    if (dimmed) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(reservedBottomDp)
                                .background(Color.Black)
                                .pointerInteropFilter { true },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.08f)),
                            )
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(reservedBottomDp)
                                .pointerInteropFilter { true },
                            color = colors.surfaceContainer,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Keyboard,
                                        contentDescription = null,
                                        tint = colors.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Keyboard dock locked",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant.copy(alpha = 0.55f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(reservedBottomDp))
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopPadTouchSurface(
    scrollHitWidthPx: Float,
    holdWidthPx: Float,
    holdHeightPx: Float,
    holdEdgePadPx: Float,
    holdBottomPadPx: Float,
    holdHitSlopPx: Float,
    flipped: Boolean,
    showHoldButton: Boolean,
    enabled: Boolean,
) {
    var width by remember { mutableIntStateOf(0) }
    var height by remember { mutableIntStateOf(0) }
    Box(
        Modifier
            .fillMaxSize()
            .testTag("desktop-trackpad")
            .onSizeChanged {
                width = it.width
                height = it.height
            }
            .pointerInteropFilter { motion ->
                if (!enabled) return@pointerInteropFilter false
                if (motion.isFromSource(InputDevice.SOURCE_MOUSE) ||
                    motion.isFromSource(InputDevice.SOURCE_STYLUS)
                ) {
                    return@pointerInteropFilter false
                }
                val index = motion.actionIndex.coerceIn(0, (motion.pointerCount - 1).coerceAtLeast(0))
                val x = motion.getX(index)
                val y = motion.getY(index)
                val isScrollStrip = width > 0 && if (flipped) {
                    x <= scrollHitWidthPx
                } else {
                    x >= width - scrollHitWidthPx
                }
                val holdLeft = if (flipped) width - holdEdgePadPx - holdWidthPx else holdEdgePadPx
                val holdRight = holdLeft + holdWidthPx
                val holdBottom = height - holdBottomPadPx
                val holdTop = holdBottom - holdHeightPx
                val isHoldButton = showHoldButton && width > 0 && height > 0 &&
                    x >= holdLeft - holdHitSlopPx && x <= holdRight + holdHitSlopPx &&
                    y >= holdTop - holdHitSlopPx && y <= holdBottom + holdHitSlopPx
                val zone = when {
                    isScrollStrip -> TouchZone.DRAG_STRIP
                    isHoldButton -> TouchZone.HOLD_BUTTON
                    else -> TouchZone.TRACKPAD
                }
                motion.toTrackpadTouchEvent(zone)?.let(PuckServiceController::desktopTouch)
                true
            },
    )
}

@Composable
private fun DesktopNavButton(
    label: String,
    shape: DesktopNavShape,
    keyCode: Int,
    tint: Color,
    enabled: Boolean,
) {
    val view = LocalView.current
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 44.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    PuckServiceController.desktopNavigation(keyCode)
                },
            )
            .alpha(if (enabled) 1f else 0.38f)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            when (shape) {
                DesktopNavShape.BACK -> {
                    val path = Path().apply {
                        moveTo(w * 0.14f, h * 0.50f)
                        lineTo(w * 0.84f, h * 0.12f)
                        lineTo(w * 0.84f, h * 0.88f)
                        close()
                    }
                    drawPath(path = path, color = tint, style = Fill)
                    drawPath(
                        path = path,
                        color = tint,
                        style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Round),
                    )
                }

                DesktopNavShape.HOME -> {
                    drawCircle(
                        color = tint,
                        radius = w * 0.44f,
                        center = Offset(w * 0.5f, h * 0.5f),
                    )
                }

                DesktopNavShape.RECENTS -> {
                    val inset = w * 0.10f
                    val side = w - inset * 2f
                    val corner = 2.6.dp.toPx()
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(inset, inset),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(corner, corner),
                    )
                }
            }
        }
    }
}
