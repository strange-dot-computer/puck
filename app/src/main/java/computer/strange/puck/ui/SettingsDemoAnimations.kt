package computer.strange.puck.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import computer.strange.puck.domain.CursorStyle
import computer.strange.puck.domain.DragStripMode
import computer.strange.puck.domain.PointerStyle
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

private const val DEMO_POINTER_FILL_PATH =
    "M16.34 11.18 6.77 4.02a1.78 1.78 0 0 0-1.88-.17c-.63.31-1 .91-1 1.6l.01 11.96" +
        "c0 .9.6 1.46 1.15 1.67a1.74 1.74 0 0 0 1.98-.45l2.96-3.19" +
        "c.3-.32.7-.52 1.13-.56l4.33-.47a1.8 1.8 0 0 0 .89-3.23z"

private const val DEMO_POINTER_STROKE_PATH =
    "M16.94 10.38 7.37 3.22a2.77 2.77 0 0 0-2.93-.27 2.75 2.75 0 0 0-1.55 2.51l.01 11.95" +
        "a2.78 2.78 0 0 0 2.82 2.8c.77 0 1.5-.32 2.03-.9l2.97-3.19" +
        "a.8.8 0 0 1 .5-.25l4.34-.46a2.76 2.76 0 0 0 2.4-2.05 2.8 2.8 0 0 0-1.02-2.98z" +
        "M17 13.1a1.77 1.77 0 0 1-1.55 1.31l-4.33.47a1.8 1.8 0 0 0-1.13.56l-2.97 3.2" +
        "c-.4.42-.86.57-1.3.57-.24 0-.48-.05-.68-.13a1.77 1.77 0 0 1-1.14-1.67V5.46" +
        "a1.81 1.81 0 0 1 1.8-1.8c.38 0 .75.11 1.07.36l9.57 7.16c.72.54.81 1.35.66 1.92z"

@Composable
private fun SettingsDemoContainer(
    caption: String,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLowest,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                shape = RoundedCornerShape(50),
                color = colors.surfaceContainerHigh.copy(alpha = 0.9f),
            ) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
fun PointerDemoCard(
    pointerStyle: PointerStyle,
    cursorStyle: CursorStyle,
    cursorFillColor: Color = MaterialTheme.colorScheme.primary,
    cursorOutlineColor: Color = Color.White,
) {
    val colors = MaterialTheme.colorScheme
    val fillPath = remember { PathParser.createPathFromPathData(DEMO_POINTER_FILL_PATH).asComposePath() }
    val strokePath = remember { PathParser.createPathFromPathData(DEMO_POINTER_STROKE_PATH).asComposePath() }

    val transition = rememberInfiniteTransition(label = "pointerDemo")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pointerCycle",
    )

    val caption = when (pointerStyle) {
        PointerStyle.SMOOTH -> "Smooth glide"
        PointerStyle.TRACKBALL -> "Flick & coast"
    }

    SettingsDemoContainer(caption = caption) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Soft tonal backdrop tiles representing a phone screen canvas
            val targetA = Offset(w * 0.24f, h * 0.38f)
            val targetB = Offset(w * 0.66f, h * 0.30f)

            drawRoundRect(
                color = colors.surfaceContainerHigh.copy(alpha = 0.65f),
                topLeft = Offset(targetA.x - 24.dp.toPx(), targetA.y - 16.dp.toPx()),
                size = Size(48.dp.toPx(), 32.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx()),
            )
            drawRoundRect(
                color = colors.primaryContainer.copy(alpha = 0.72f),
                topLeft = Offset(targetB.x - 28.dp.toPx(), targetB.y - 16.dp.toPx()),
                size = Size(56.dp.toPx(), 32.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx()),
            )

            // Mini floating trackpad in the lower-right corner
            val padW = 86.dp.toPx()
            val padH = 58.dp.toPx()
            val padLeft = w - padW - 18.dp.toPx()
            val padTop = h - padH - 16.dp.toPx()
            drawRoundRect(
                color = colors.surfaceContainerHigh,
                topLeft = Offset(padLeft, padTop),
                size = Size(padW, padH),
                cornerRadius = CornerRadius(16.dp.toPx()),
            )
            drawRoundRect(
                color = colors.outlineVariant.copy(alpha = 0.6f),
                topLeft = Offset(padLeft, padTop),
                size = Size(padW, padH),
                cornerRadius = CornerRadius(16.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
            // Bottom pill inside the mini pad
            drawRoundRect(
                color = colors.onSurfaceVariant.copy(alpha = 0.35f),
                topLeft = Offset(padLeft + padW * 0.30f, padTop + padH - 7.dp.toPx()),
                size = Size(padW * 0.40f, 2.5.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )

            val cursorPos: Offset
            val touchPos: Offset?
            var rippleProgress = 0f

            if (pointerStyle == PointerStyle.SMOOTH) {
                // Smooth damped glide from A -> B, brief tap ripple on B, smooth return
                val cursorFrac = when {
                    t < 0.42f -> smoothstep(t / 0.42f)
                    t < 0.60f -> 1f
                    t < 0.92f -> 1f - smoothstep((t - 0.60f) / 0.32f)
                    else -> 0f
                }
                val fingerFrac = when {
                    t < 0.36f -> smoothstep(t / 0.36f)
                    t < 0.60f -> 1f
                    t < 0.88f -> 1f - smoothstep((t - 0.60f) / 0.28f)
                    else -> 0f
                }
                cursorPos = lerpOffset(targetA, targetB, cursorFrac) + Offset(0f, -sin(cursorFrac * PI).toFloat() * 10.dp.toPx())
                touchPos = Offset(
                    x = padLeft + padW * (0.24f + 0.50f * fingerFrac),
                    y = padTop + padH * (0.58f - 0.14f * fingerFrac),
                )
                if (t in 0.45f..0.60f) {
                    rippleProgress = (t - 0.45f) / 0.15f
                }
            } else {
                // Trackball flick (short fast touch 0..0.18) -> long decelerating coast (0.06..0.68) -> tap to catch -> reset
                val coastFrac = when {
                    t < 0.06f -> 0f
                    t < 0.66f -> {
                        val u = (t - 0.06f) / 0.60f
                        1f - (1f - u).pow(3)
                    }
                    t < 0.82f -> 1f
                    else -> 1f - smoothstep((t - 0.82f) / 0.18f)
                }
                cursorPos = lerpOffset(targetA, targetB, coastFrac)

                // Draw faint momentum trail dots while coasting
                if (t in 0.08f..0.64f) {
                    for (k in 1..4) {
                        val trailT = (t - k * 0.035f).coerceAtLeast(0.06f)
                        val u = ((trailT - 0.06f) / 0.60f).coerceIn(0f, 1f)
                        val f = 1f - (1f - u).pow(3)
                        val dotPos = lerpOffset(targetA, targetB, f)
                        drawCircle(
                            color = colors.primary.copy(alpha = 0.22f * (1f - k / 5f)),
                            radius = (4.5f - k * 0.7f).dp.toPx(),
                            center = dotPos,
                        )
                    }
                }

                touchPos = when {
                    t < 0.20f -> {
                        val f = (t / 0.20f).coerceIn(0f, 1f)
                        Offset(
                            x = padLeft + padW * (0.24f + 0.34f * f),
                            y = padTop + padH * (0.58f - 0.12f * f),
                        )
                    }
                    t in 0.66f..0.78f -> {
                        rippleProgress = (t - 0.66f) / 0.12f
                        Offset(padLeft + padW * 0.48f, padTop + padH * 0.48f)
                    }
                    else -> null
                }
            }

            if (touchPos != null) {
                drawCircle(
                    color = colors.primary.copy(alpha = 0.26f),
                    radius = 10.dp.toPx(),
                    center = touchPos,
                )
                drawCircle(
                    color = colors.primary,
                    radius = 4.5.dp.toPx(),
                    center = touchPos,
                )
            }

            if (rippleProgress > 0f) {
                drawCircle(
                    color = colors.primary.copy(alpha = 0.4f * (1f - rippleProgress)),
                    radius = (8f + 18f * rippleProgress).dp.toPx(),
                    center = cursorPos,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            drawDemoCursor(
                style = cursorStyle,
                position = cursorPos,
                fillColor = cursorFillColor,
                outlineColor = cursorOutlineColor,
                fillPath = fillPath,
                strokePath = strokePath,
            )
        }
    }
}

@Composable
fun ScrollAndHoldDemoCard(
    shizukuActive: Boolean,
    dragStripMode: DragStripMode,
) {
    val colors = MaterialTheme.colorScheme
    val usingSideScroll = shizukuActive && dragStripMode == DragStripMode.LIVE_DRAG

    val transition = rememberInfiniteTransition(label = "scrollDemo")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scrollCycle",
    )

    val caption = if (usingSideScroll) "Continuous side scroll" else "Pull & release slingshot"

    SettingsDemoContainer(caption = caption) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Mini scrolling feed card on the left
            val feedLeft = 22.dp.toPx()
            val feedTop = 18.dp.toPx()
            val feedW = (w * 0.48f).coerceAtLeast(120.dp.toPx())
            val feedH = h - 52.dp.toPx()
            val feedRect = Rect(feedLeft, feedTop, feedLeft + feedW, feedTop + feedH)
            val feedClip = Path().apply {
                addRoundRect(RoundRect(feedRect, CornerRadius(18.dp.toPx())))
            }

            drawRoundRect(
                color = colors.surfaceContainerLow,
                topLeft = Offset(feedLeft, feedTop),
                size = Size(feedW, feedH),
                cornerRadius = CornerRadius(18.dp.toPx()),
            )

            // Mini trackpad on the right with highlighted side rail
            val padW = 86.dp.toPx()
            val padH = 88.dp.toPx()
            val padLeft = w - padW - 22.dp.toPx()
            val padTop = (h - padH) * 0.46f
            drawRoundRect(
                color = colors.surfaceContainerHigh,
                topLeft = Offset(padLeft, padTop),
                size = Size(padW, padH),
                cornerRadius = CornerRadius(18.dp.toPx()),
            )
            // Side scroll bar visual inside mini trackpad
            val railW = 10.dp.toPx()
            val railX = padLeft + padW - railW - 7.dp.toPx()
            drawRoundRect(
                color = colors.primary.copy(alpha = 0.24f),
                topLeft = Offset(railX, padTop + 10.dp.toPx()),
                size = Size(railW, padH - 20.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )

            val scrollOffsetPx: Float
            val fingerY: Float?
            var slingshotPull = 0f

            if (usingSideScroll) {
                val wave = 0.5f - 0.5f * kotlin.math.cos(t * 2.0 * PI).toFloat()
                scrollOffsetPx = wave * 56.dp.toPx()
                fingerY = padTop + 18.dp.toPx() + (padH - 36.dp.toPx()) * wave
            } else {
                // Pull down on rail (0..0.42), release & fling feed (0.42..0.82), settle
                when {
                    t < 0.42f -> {
                        val u = smoothstep(t / 0.42f)
                        slingshotPull = u
                        scrollOffsetPx = 0f
                        fingerY = padTop + 26.dp.toPx() + (padH - 46.dp.toPx()) * u
                    }
                    t < 0.82f -> {
                        val u = (t - 0.42f) / 0.40f
                        val fling = 1f - (1f - u).pow(3)
                        scrollOffsetPx = fling * 64.dp.toPx()
                        fingerY = null
                    }
                    else -> {
                        val u = smoothstep((t - 0.82f) / 0.18f)
                        scrollOffsetPx = (1f - u) * 64.dp.toPx()
                        fingerY = null
                    }
                }
            }

            // Clipped scrolling list items inside feed
            clipPath(feedClip) {
                val rowH = 26.dp.toPx()
                val gap = 8.dp.toPx()
                val stride = rowH + gap
                for (i in -1..5) {
                    val y = feedTop + 10.dp.toPx() + i * stride - scrollOffsetPx
                    val rowColor = if (i % 2 == 0) {
                        colors.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        colors.surfaceContainerHigh
                    }
                    drawRoundRect(
                        color = rowColor,
                        topLeft = Offset(feedLeft + 10.dp.toPx(), y),
                        size = Size(feedW - 20.dp.toPx(), rowH),
                        cornerRadius = CornerRadius(10.dp.toPx()),
                    )
                }

                // Translucent neutral slingshot power bar over the feed while pulling
                if (slingshotPull > 0.04f) {
                    val origin = Offset(feedLeft + feedW * 0.52f, feedTop + feedH * 0.72f)
                    val end = Offset(origin.x, origin.y - slingshotPull * 46.dp.toPx())
                    drawLine(
                        color = Color(0x40808080),
                        start = origin,
                        end = end,
                        strokeWidth = 14.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = colors.primary,
                        radius = 4.dp.toPx(),
                        center = origin,
                    )
                }
            }

            if (fingerY != null) {
                val fx = railX + railW * 0.5f
                drawCircle(
                    color = colors.primary.copy(alpha = 0.25f),
                    radius = 10.dp.toPx(),
                    center = Offset(fx, fingerY),
                )
                drawCircle(
                    color = colors.primary,
                    radius = 4.5.dp.toPx(),
                    center = Offset(fx, fingerY),
                )
            }
        }
    }
}

private enum class HandleDemoKind(val caption: String) {
    HOME("Flick up → Home"),
    RECENTS("Pull & pause → Multitasking"),
    SWITCH_APPS("Swipe sideways → Switch apps"),
    MOVE_ONLY("Drag pill → Move trackpad"),
}

@Composable
fun HandleGesturesDemoCard(
    homeEnabled: Boolean,
    recentsEnabled: Boolean,
    switchAppsEnabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val sequence = remember(homeEnabled, recentsEnabled, switchAppsEnabled) {
        buildList {
            if (homeEnabled) add(HandleDemoKind.HOME)
            if (recentsEnabled) add(HandleDemoKind.RECENTS)
            if (switchAppsEnabled) add(HandleDemoKind.SWITCH_APPS)
            if (isEmpty()) add(HandleDemoKind.MOVE_ONLY)
        }
    }

    var currentIndex by remember(sequence) { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(sequence) {
        currentIndex = 0
        while (true) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2500, easing = LinearEasing),
            )
            currentIndex = (currentIndex + 1) % sequence.size
        }
    }

    val activeDemo = sequence[currentIndex.coerceIn(0, sequence.lastIndex)]
    val t = progress.value

    SettingsDemoContainer(caption = activeDemo.caption) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Mini phone frame centered slightly right so caption pill has breathing room
            val phoneW = 148.dp.toPx()
            val phoneH = 112.dp.toPx()
            val phoneLeft = (w - phoneW) * 0.5f
            val phoneTop = 14.dp.toPx()
            val phoneRect = Rect(phoneLeft, phoneTop, phoneLeft + phoneW, phoneTop + phoneH)
            val phoneClip = Path().apply {
                addRoundRect(RoundRect(phoneRect, CornerRadius(20.dp.toPx())))
            }

            drawRoundRect(
                color = colors.surfaceContainerLow,
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(20.dp.toPx()),
            )
            drawRoundRect(
                color = colors.outlineVariant.copy(alpha = 0.55f),
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(20.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )

            clipPath(phoneClip) {
                val appMargin = 14.dp.toPx()
                val baseAppW = phoneW - appMargin * 2
                val baseAppH = phoneH - 36.dp.toPx()
                val baseAppLeft = phoneLeft + appMargin
                val baseAppTop = phoneTop + 10.dp.toPx()

                var pillDx = 0f
                var pillDy = 0f
                var fingerPos: Offset? = null
                var pausePulse = 0f

                val pillBaseX = phoneLeft + phoneW * 0.5f
                val pillBaseY = phoneTop + phoneH - 10.dp.toPx()

                when (activeDemo) {
                    HandleDemoKind.HOME -> {
                        // Draw home screen icon dots behind the shrinking app card
                        val homeReveal = when {
                            t < 0.20f -> 0f
                            t < 0.52f -> smoothstep((t - 0.20f) / 0.32f)
                            t < 0.80f -> 1f
                            else -> 1f - smoothstep((t - 0.80f) / 0.20f)
                        }
                        for (row in 0..1) {
                            for (col in 0..3) {
                                val dotX = phoneLeft + 30.dp.toPx() + col * 29.dp.toPx()
                                val dotY = phoneTop + 28.dp.toPx() + row * 28.dp.toPx()
                                drawCircle(
                                    color = if ((row + col) % 2 == 0) {
                                        colors.primaryContainer.copy(alpha = homeReveal)
                                    } else {
                                        colors.secondaryContainer.copy(alpha = homeReveal)
                                    },
                                    radius = 8.dp.toPx(),
                                    center = Offset(dotX, dotY),
                                )
                            }
                        }

                        // Foreground app shrinks cleanly upward as flick completes
                        val appScale = 1f - 0.65f * homeReveal
                        val appAlpha = (1f - homeReveal * 1.15f).coerceIn(0f, 1f)
                        if (appAlpha > 0.02f) {
                            val aw = baseAppW * appScale
                            val ah = baseAppH * appScale
                            drawRoundRect(
                                color = colors.primaryContainer.copy(alpha = appAlpha),
                                topLeft = Offset(
                                    phoneLeft + (phoneW - aw) * 0.5f,
                                    baseAppTop - 16.dp.toPx() * homeReveal,
                                ),
                                size = Size(aw, ah),
                                cornerRadius = CornerRadius(14.dp.toPx()),
                            )
                        }

                        if (t < 0.34f) {
                            val u = smoothstep(t / 0.34f)
                            pillDy = -8.dp.toPx() * sin(u * PI).toFloat()
                            fingerPos = Offset(pillBaseX, pillBaseY - 22.dp.toPx() * u)
                        }
                    }

                    HandleDemoKind.RECENTS -> {
                        val fan = when {
                            t < 0.20f -> 0f
                            t < 0.58f -> smoothstep((t - 0.20f) / 0.38f)
                            t < 0.82f -> 1f
                            else -> 1f - smoothstep((t - 0.82f) / 0.18f)
                        }
                        val cardW = baseAppW * (1f - 0.36f * fan)
                        val cardH = baseAppH * (1f - 0.24f * fan)
                        val cardY = baseAppTop + (baseAppH - cardH) * 0.45f
                        val centerX = phoneLeft + (phoneW - cardW) * 0.5f

                        // Neighboring app cards fan in from left and right
                        if (fan > 0.05f) {
                            val sideOffset = cardW + 10.dp.toPx()
                            drawRoundRect(
                                color = colors.secondaryContainer.copy(alpha = 0.85f * fan),
                                topLeft = Offset(centerX - sideOffset, cardY + 3.dp.toPx()),
                                size = Size(cardW, cardH - 6.dp.toPx()),
                                cornerRadius = CornerRadius(12.dp.toPx()),
                            )
                            drawRoundRect(
                                color = colors.tertiaryContainer.copy(alpha = 0.85f * fan),
                                topLeft = Offset(centerX + sideOffset, cardY + 3.dp.toPx()),
                                size = Size(cardW, cardH - 6.dp.toPx()),
                                cornerRadius = CornerRadius(12.dp.toPx()),
                            )
                        }
                        drawRoundRect(
                            color = colors.primaryContainer,
                            topLeft = Offset(centerX, cardY),
                            size = Size(cardW, cardH),
                            cornerRadius = CornerRadius(12.dp.toPx()),
                        )

                        if (t < 0.65f) {
                            val lift = smoothstep((t / 0.32f).coerceIn(0f, 1f))
                            pillDy = -8.dp.toPx() * lift
                            fingerPos = Offset(pillBaseX, pillBaseY - 14.dp.toPx() * lift)
                            if (t in 0.32f..0.60f) {
                                pausePulse = (t - 0.32f) / 0.28f
                            }
                        }
                    }

                    HandleDemoKind.SWITCH_APPS -> {
                        val slide = when {
                            t < 0.16f -> 0f
                            t < 0.56f -> smoothstep((t - 0.16f) / 0.40f)
                            t < 0.80f -> 1f
                            else -> 1f - smoothstep((t - 0.80f) / 0.20f)
                        }
                        val shift = slide * (baseAppW + 14.dp.toPx())
                        // Outgoing app sliding right
                        drawRoundRect(
                            color = colors.primaryContainer,
                            topLeft = Offset(baseAppLeft + shift, baseAppTop),
                            size = Size(baseAppW, baseAppH),
                            cornerRadius = CornerRadius(14.dp.toPx()),
                        )
                        // Incoming previous app sliding in from left
                        drawRoundRect(
                            color = colors.tertiaryContainer,
                            topLeft = Offset(baseAppLeft - (baseAppW + 14.dp.toPx()) + shift, baseAppTop),
                            size = Size(baseAppW, baseAppH),
                            cornerRadius = CornerRadius(14.dp.toPx()),
                        )

                        if (t < 0.48f) {
                            val u = smoothstep(t / 0.48f)
                            pillDx = 12.dp.toPx() * sin(u * PI).toFloat()
                            fingerPos = Offset(pillBaseX - 18.dp.toPx() + 36.dp.toPx() * u, pillBaseY)
                        }
                    }

                    HandleDemoKind.MOVE_ONLY -> {
                        val move = 0.5f - 0.5f * kotlin.math.cos(t * 2.0 * PI).toFloat()
                        val padW = 54.dp.toPx()
                        val padH = 38.dp.toPx()
                        val px = phoneLeft + 18.dp.toPx() + move * (phoneW - padW - 36.dp.toPx())
                        val py = phoneTop + 34.dp.toPx()
                        drawRoundRect(
                            color = colors.primaryContainer,
                            topLeft = Offset(px, py),
                            size = Size(padW, padH),
                            cornerRadius = CornerRadius(12.dp.toPx()),
                        )
                        drawRoundRect(
                            color = colors.primary,
                            topLeft = Offset(px + padW * 0.28f, py + padH - 6.dp.toPx()),
                            size = Size(padW * 0.44f, 2.5.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                        )
                        fingerPos = Offset(px + padW * 0.5f, py + padH - 5.dp.toPx())
                    }
                }

                // Bottom navigation pill (omitted in MOVE_ONLY where the mini pad has its own pill)
                if (activeDemo != HandleDemoKind.MOVE_ONLY) {
                    val pillW = 46.dp.toPx()
                    val pillH = 3.5.dp.toPx()
                    drawRoundRect(
                        color = if (fingerPos != null) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.55f),
                        topLeft = Offset(pillBaseX - pillW * 0.5f + pillDx, pillBaseY - pillH * 0.5f + pillDy),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }

                if (pausePulse > 0f && fingerPos != null) {
                    drawCircle(
                        color = colors.primary.copy(alpha = 0.42f * (1f - pausePulse)),
                        radius = (8f + 16f * pausePulse).dp.toPx(),
                        center = fingerPos!!,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }

                if (fingerPos != null) {
                    drawCircle(
                        color = colors.primary.copy(alpha = 0.25f),
                        radius = 9.dp.toPx(),
                        center = fingerPos!!,
                    )
                    drawCircle(
                        color = colors.primary,
                        radius = 4.dp.toPx(),
                        center = fingerPos!!,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawDemoCursor(
    style: CursorStyle,
    position: Offset,
    fillColor: Color,
    outlineColor: Color,
    fillPath: Path,
    strokePath: Path,
) {
    when (style) {
        CursorStyle.POINTER -> {
            val scale = 24.dp.toPx() / 24f
            withTransform({
                translate(left = position.x, top = position.y)
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                translate(left = -4.5f, top = -3.5f)
            }) {
                withTransform({ translate(left = 0.5f, top = 1.2f) }) {
                    drawPath(strokePath, color = Color.Black.copy(alpha = 0.14f))
                }
                drawPath(fillPath, color = fillColor)
                drawPath(strokePath, color = outlineColor)
            }
        }

        CursorStyle.CIRCLE_TOUCH -> {
            val r = 10.dp.toPx()
            drawCircle(
                color = fillColor.copy(alpha = 0.36f),
                radius = r,
                center = position,
            )
            drawCircle(
                color = outlineColor,
                radius = r,
                center = position,
                style = Stroke(width = 1.8.dp.toPx()),
            )
            drawCircle(
                color = fillColor,
                radius = r - 1.3.dp.toPx(),
                center = position,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

private fun smoothstep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
