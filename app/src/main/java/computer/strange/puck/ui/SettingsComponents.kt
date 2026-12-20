package computer.strange.puck.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import computer.strange.puck.domain.CursorStyle
import computer.strange.puck.domain.TrackpadNotches
import kotlin.math.roundToInt

enum class GroupPosition {
    SINGLE,
    FIRST,
    MIDDLE,
    LAST,
}

fun groupItemShape(position: GroupPosition, pill: Boolean = false): Shape {
    if (pill) return RoundedCornerShape(50)
    return when (position) {
        GroupPosition.SINGLE -> RoundedCornerShape(24.dp)
        GroupPosition.FIRST -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
        GroupPosition.MIDDLE -> RoundedCornerShape(4.dp)
        GroupPosition.LAST -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    }
}

@Composable
fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
    )
}

@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

@Composable
private fun LeadingIcon(
    icon: ImageVector,
    badgeContainerColor: Color?,
    iconTint: Color,
) {
    if (badgeContainerColor != null) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeContainerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    summary: String,
    position: GroupPosition,
    onClick: () -> Unit,
    selected: Boolean = false,
    showChevron: Boolean = true,
    badgeContainerColor: Color? = null,
    badgeIconColor: Color? = null,
) {
    // Selected left-pane items morph into a full capsule pill just like Android 16 Pixel Settings.
    val shape = groupItemShape(position, pill = selected)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val resolvedContainer = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    } else {
        containerColor
    }
    val titleColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = resolvedContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeadingIcon(
                icon = icon,
                badgeContainerColor = badgeContainerColor,
                iconTint = badgeIconColor ?: secondaryColor,
            )
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = titleColor,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryColor,
                )
            }
            if (showChevron) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = secondaryColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun BetaBadge(
    label: String = "Beta",
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    position: GroupPosition,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    badgeContainerColor: Color? = null,
    badgeIconColor: Color? = null,
    badge: String? = null,
    enabled: Boolean = true,
) {
    val shape = groupItemShape(position)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.52f)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                LeadingIcon(
                    icon = icon,
                    badgeContainerColor = badgeContainerColor,
                    iconTint = badgeIconColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                    )
                    if (badge != null) {
                        BetaBadge(label = badge)
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

@Composable
fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    summary: String,
    position: GroupPosition,
    onClick: () -> Unit,
    badgeContainerColor: Color? = null,
    badgeIconColor: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val shape = groupItemShape(position)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.52f)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LeadingIcon(
                icon = icon,
                badgeContainerColor = badgeContainerColor,
                iconTint = badgeIconColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Normal,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SettingsSegmentedCard(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    position: GroupPosition,
    onSelect: (T) -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val shape = groupItemShape(position)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.55f)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Normal,
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = value == selected,
                        onClick = { onSelect(value) },
                        enabled = enabled,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        label = { Text(label) },
                    )
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun SettingsSliderRow(
    label: String,
    levels: FloatArray,
    levelLabels: Array<String>,
    currentValue: Float,
    position: GroupPosition,
    enabled: Boolean = true,
    onValueSelected: (Float) -> Unit,
) {
    val view = LocalView.current
    val selectedIndex = TrackpadNotches.nearestIndex(levels, currentValue)
    val maxIndex = (levels.size - 1).coerceAtLeast(1)
    val shape = groupItemShape(position)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Normal,
                )
                Text(
                    text = levelLabels.getOrElse(selectedIndex) { "${selectedIndex + 1} / ${levels.size}" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = selectedIndex.toFloat(),
                enabled = enabled,
                onValueChange = { raw ->
                    val nextIndex = raw.roundToInt().coerceIn(0, maxIndex)
                    if (nextIndex != selectedIndex) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onValueSelected(levels[nextIndex])
                    }
                },
                valueRange = 0f..maxIndex.toFloat(),
                steps = (levels.size - 2).coerceAtLeast(0),
            )
        }
    }
}

@Composable
fun SettingsGestureRow(
    gesture: String,
    effect: String,
    position: GroupPosition,
) {
    val shape = groupItemShape(position)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = gesture,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Normal,
            )
            Text(
                text = effect,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val PREVIEW_POINTER_FILL_PATH =
    "M16.34 11.18 6.77 4.02a1.78 1.78 0 0 0-1.88-.17c-.63.31-1 .91-1 1.6l.01 11.96" +
        "c0 .9.6 1.46 1.15 1.67a1.74 1.74 0 0 0 1.98-.45l2.96-3.19" +
        "c.3-.32.7-.52 1.13-.56l4.33-.47a1.8 1.8 0 0 0 .89-3.23z"

private const val PREVIEW_POINTER_STROKE_PATH =
    "M16.94 10.38 7.37 3.22a2.77 2.77 0 0 0-2.93-.27 2.75 2.75 0 0 0-1.55 2.51l.01 11.95" +
        "a2.78 2.78 0 0 0 2.82 2.8c.77 0 1.5-.32 2.03-.9l2.97-3.19" +
        "a.8.8 0 0 1 .5-.25l4.34-.46a2.76 2.76 0 0 0 2.4-2.05 2.8 2.8 0 0 0-1.02-2.98z" +
        "M17 13.1a1.77 1.77 0 0 1-1.55 1.31l-4.33.47a1.8 1.8 0 0 0-1.13.56l-2.97 3.2" +
        "c-.4.42-.86.57-1.3.57-.24 0-.48-.05-.68-.13a1.77 1.77 0 0 1-1.14-1.67V5.46" +
        "a1.81 1.81 0 0 1 1.8-1.8c.38 0 .75.11 1.07.36l9.57 7.16c.72.54.81 1.35.66 1.92z"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CursorAppearanceCard(
    selected: CursorStyle,
    position: GroupPosition,
    onSelect: (CursorStyle) -> Unit,
    cursorFillColor: Color = MaterialTheme.colorScheme.primary,
    cursorOutlineColor: Color = Color.White,
    options: List<Pair<CursorStyle, String>> = listOf(
        CursorStyle.POINTER to "Pointer",
        CursorStyle.CIRCLE_TOUCH to "Circle",
    ),
) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val shape = groupItemShape(position)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Cursor shape",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Normal,
                color = colors.onSurface,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                options.forEach { (style, label) ->
                    CursorStyleOptionCard(
                        style = style,
                        label = label,
                        selected = style == selected,
                        cursorFillColor = cursorFillColor,
                        cursorOutlineColor = cursorOutlineColor,
                        onClick = {
                            if (style != selected) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelect(style)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CursorStyleOptionCard(
    style: CursorStyle,
    label: String,
    selected: Boolean,
    cursorFillColor: Color,
    cursorOutlineColor: Color,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(20.dp)
    val previewShape = RoundedCornerShape(14.dp)

    Surface(
        modifier = Modifier
            .width(104.dp)
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        color = if (selected) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Neutral tonal preview stage so both light and dark cursor colors have clear contrast
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                shape = previewShape,
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f)),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CursorVisualGraphic(
                        style = style,
                        fillColor = cursorFillColor,
                        outlineColor = cursorOutlineColor,
                        sizeDp = 30.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(colors.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
fun CursorVisualGraphic(
    style: CursorStyle,
    fillColor: Color,
    outlineColor: Color,
    sizeDp: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    val fillPath = remember { PathParser.createPathFromPathData(PREVIEW_POINTER_FILL_PATH).asComposePath() }
    val strokePath = remember { PathParser.createPathFromPathData(PREVIEW_POINTER_STROKE_PATH).asComposePath() }

    Canvas(
        modifier = modifier.defaultMinSize(
            minWidth = sizeDp + 8.dp,
            minHeight = sizeDp + 8.dp,
        ),
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f

        when (style) {
            CursorStyle.POINTER -> {
                val scale = sizeDp.toPx() / 24f
                withTransform({
                    translate(left = cx, top = cy)
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                    // Center optical centroid (9.6, 11.4) cleanly inside the canvas
                    translate(left = -9.6f, top = -11.4f)
                }) {
                    withTransform({ translate(left = 0.5f, top = 1.3f) }) {
                        drawPath(strokePath, color = Color.Black.copy(alpha = 0.12f))
                    }
                    withTransform({ translate(left = 0.25f, top = 0.7f) }) {
                        drawPath(strokePath, color = Color.Black.copy(alpha = 0.16f))
                    }
                    drawPath(fillPath, color = fillColor)
                    drawPath(strokePath, color = outlineColor)
                }
            }

            CursorStyle.CIRCLE_TOUCH -> {
                val scaleRatio = sizeDp.value / 30f
                val radius = 12.5.dp.toPx() * scaleRatio
                val haloStroke = 2.0.dp.toPx() * scaleRatio
                val rimStroke = 2.2.dp.toPx() * scaleRatio
                drawCircle(
                    color = Color.Black.copy(alpha = 0.12f),
                    radius = radius + 1.5.dp.toPx() * scaleRatio,
                    center = Offset(cx, cy + 1.5.dp.toPx() * scaleRatio),
                )
                drawCircle(
                    color = fillColor.copy(alpha = 0.36f),
                    radius = radius,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = outlineColor,
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = haloStroke),
                )
                drawCircle(
                    color = fillColor,
                    radius = radius - 1.4.dp.toPx() * scaleRatio,
                    center = Offset(cx, cy),
                    style = Stroke(width = rimStroke),
                )
            }
        }
    }
}
