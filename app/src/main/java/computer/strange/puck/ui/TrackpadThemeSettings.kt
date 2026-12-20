package computer.strange.puck.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import computer.strange.puck.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import computer.strange.puck.domain.CursorColorMode
import computer.strange.puck.domain.CursorStyle
import computer.strange.puck.domain.TrackpadConfig
import computer.strange.puck.domain.TrackpadNotches
import computer.strange.puck.domain.TrackpadThemeCatalog
import computer.strange.puck.domain.TrackpadThemeDefinition
import computer.strange.puck.domain.TrackpadThemeGroup
import computer.strange.puck.ui.theme.TrackpadThemePalette
import computer.strange.puck.ui.theme.availableTrackpadThemes
import computer.strange.puck.ui.theme.resolveCursorColors
import computer.strange.puck.ui.theme.resolveTrackpadThemePalette

enum class AppearanceSubPage(val title: String) {
    HUB("Appearance"),
    TRACKPAD("Trackpad"),
    CURSOR("Cursor"),
}

private const val SWATCH_SURFACE_ALPHA = 0.85f
private const val SWATCH_BORDER_ALPHA = 0.72f
private const val SWATCH_RAIL_ALPHA = 0.16f
private const val SWATCH_PILL_ALPHA = 0.62f

private val THEME_GROUP_SECTIONS: List<Pair<TrackpadThemeGroup, String>> = listOf(
    TrackpadThemeGroup.DYNAMIC to "System colors",
    TrackpadThemeGroup.CLASSIC to "Classic",
    TrackpadThemeGroup.TEXTURED to "Textured",
)

private val CURSOR_COLOR_OPTIONS: List<Pair<CursorColorMode, String>> = listOf(
    CursorColorMode.MATCH_THEME to "Trackpad theme",
    CursorColorMode.DYNAMIC to "System",
    CursorColorMode.BLACK to "Black",
    CursorColorMode.WHITE to "White",
)

private fun CursorColorMode.displayLabel(): String = when (this) {
    CursorColorMode.MATCH_THEME -> "Trackpad theme"
    CursorColorMode.DYNAMIC -> "System"
    CursorColorMode.BLACK -> "Black"
    CursorColorMode.WHITE -> "White"
}

@Composable
fun AppearanceHubPage(
    config: TrackpadConfig,
    includeNavBarPadding: Boolean,
    onOpenTrackpadTheme: () -> Unit,
    onOpenCursor: () -> Unit,
    catalog: List<TrackpadThemeDefinition> = availableTrackpadThemes(),
) {
    val colors = MaterialTheme.colorScheme
    val activeTheme = TrackpadThemeCatalog.resolveActive(config.themeId, catalog)
    val opacityLabel = TrackpadNotches.opacityLabels[
        TrackpadNotches.nearestIndex(TrackpadNotches.trackpadOpacity, config.trackpadOpacity),
    ]
    val cursorShapeLabel = if (config.cursorStyle == CursorStyle.POINTER) "Pointer" else "Circle"
    val cursorColorLabel = config.cursorColorMode.displayLabel()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TrackpadThemePreviewStage(
            theme = activeTheme,
            config = config,
        )

        SettingsGroup {
            SettingsNavigationRow(
                icon = Icons.Rounded.NearMe,
                title = "Cursor",
                summary = "$cursorShapeLabel · $cursorColorLabel",
                position = GroupPosition.FIRST,
                badgeContainerColor = colors.primaryContainer,
                badgeIconColor = colors.onPrimaryContainer,
                onClick = onOpenCursor,
            )
            SettingsNavigationRow(
                icon = ImageVector.vectorResource(R.drawable.ic_tile_trackpad),
                title = "Trackpad",
                summary = "${activeTheme.name} · $opacityLabel",
                position = GroupPosition.LAST,
                badgeContainerColor = colors.tertiaryContainer,
                badgeIconColor = colors.onTertiaryContainer,
                onClick = onOpenTrackpadTheme,
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun CursorAppearanceSettingsPage(
    config: TrackpadConfig,
    onConfigChange: (TrackpadConfig) -> Unit,
    includeNavBarPadding: Boolean,
    catalog: List<TrackpadThemeDefinition> = availableTrackpadThemes(),
) {
    val colors = MaterialTheme.colorScheme
    val activeTheme = TrackpadThemeCatalog.resolveActive(config.themeId, catalog)
    val activePalette = resolveTrackpadThemePalette(activeTheme.id, colors)
    val resolvedCursor = resolveCursorColors(config.cursorColorMode, activePalette, colors.primary)
    val cursorFillColor by animateColorAsState(
        targetValue = resolvedCursor.fill,
        label = "cursorSettingsFillColor",
    )
    val cursorOutlineColor by animateColorAsState(
        targetValue = resolvedCursor.outline,
        label = "cursorSettingsOutlineColor",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CursorPreviewStage(
            palette = activePalette,
            config = config,
            cursorFillColor = cursorFillColor,
            cursorOutlineColor = cursorOutlineColor,
        )

        SettingsGroup {
            CursorAppearanceCard(
                selected = config.cursorStyle,
                position = GroupPosition.FIRST,
                cursorFillColor = cursorFillColor,
                cursorOutlineColor = cursorOutlineColor,
                onSelect = { onConfigChange(config.copy(cursorStyle = it)) },
            )
            CursorColorCard(
                selected = config.cursorColorMode,
                activePalette = activePalette,
                position = GroupPosition.LAST,
                onSelect = { onConfigChange(config.copy(cursorColorMode = it)) },
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun TrackpadThemeSettingsPage(
    config: TrackpadConfig,
    onConfigChange: (TrackpadConfig) -> Unit,
    includeNavBarPadding: Boolean,
    catalog: List<TrackpadThemeDefinition> = availableTrackpadThemes(),
) {
    val activeTheme = TrackpadThemeCatalog.resolveActive(config.themeId, catalog)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .let { if (includeNavBarPadding) it.navigationBarsPadding() else it }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TrackpadThemePreviewStage(
            theme = activeTheme,
            config = config,
        )

        SettingsGroup {
            SettingsSliderRow(
                label = "Opacity",
                levels = TrackpadNotches.trackpadOpacity,
                levelLabels = TrackpadNotches.opacityLabels,
                currentValue = config.trackpadOpacity,
                position = GroupPosition.SINGLE,
                onValueSelected = { onConfigChange(config.copy(trackpadOpacity = it)) },
            )
        }

        TrackpadThemeGrid(
            catalog = catalog,
            activeThemeId = activeTheme.id,
            config = config,
            onSelectTheme = { theme ->
                if (theme.id != activeTheme.id) {
                    onConfigChange(config.copy(themeId = theme.id))
                }
            },
        )

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TrackpadThemePreviewStage(
    theme: TrackpadThemeDefinition,
    config: TrackpadConfig,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    val previewedPalette = resolveTrackpadThemePalette(theme.id, colors)
    val tokens = TrackpadThemeCatalog.resolveSurfaceTokens(config.trackpadOpacity).normal
    val resolvedCursor = resolveCursorColors(config.cursorColorMode, previewedPalette, colors.primary)

    val surfaceAlpha by animateFloatAsState(
        targetValue = tokens.surfaceAlpha,
        label = "previewTrackpadSurfaceAlpha",
    )
    val borderAlpha by animateFloatAsState(
        targetValue = tokens.borderAlpha,
        label = "previewTrackpadBorderAlpha",
    )
    val handlePillAlpha by animateFloatAsState(
        targetValue = tokens.handlePillAlpha,
        label = "previewTrackpadPillAlpha",
    )
    val sideBarAlpha by animateFloatAsState(
        targetValue = tokens.sideBarAlpha,
        label = "previewTrackpadSideBarAlpha",
    )
    val tonalElevation by animateDpAsState(
        targetValue = if (previewedPalette.useTonalElevation) tokens.tonalElevationDp.dp else 0.dp,
        label = "previewTrackpadTonalElevation",
    )
    val surfaceColor by animateColorAsState(
        targetValue = previewedPalette.surface,
        label = "previewTrackpadSurfaceColor",
    )
    val borderColor by animateColorAsState(
        targetValue = previewedPalette.border,
        label = "previewTrackpadBorderColor",
    )
    val chromeColor by animateColorAsState(
        targetValue = previewedPalette.chrome,
        label = "previewTrackpadChromeColor",
    )
    val cursorFillColor by animateColorAsState(
        targetValue = resolvedCursor.fill,
        label = "previewCursorFillColor",
    )
    val cursorOutlineColor by animateColorAsState(
        targetValue = resolvedCursor.outline,
        label = "previewCursorOutlineColor",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("theme_preview_stage"),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLowest,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val backdropBase = if (isDark) colors.surface else colors.surfaceContainerLow
            val backdropShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .height(204.dp)
                    .clip(backdropShape)
                    .background(backdropBase)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.35f), backdropShape),
            ) {
                SkeletonContentBackdrop(
                    isDark = isDark,
                    modifier = Modifier.fillMaxSize(),
                )

                MiniatureFloatingTrackpad(
                    surfaceColor = surfaceColor,
                    borderColor = borderColor,
                    chromeColor = chromeColor,
                    backgroundDrawableRes = previewedPalette.backgroundDrawableRes,
                    surfaceAlpha = surfaceAlpha,
                    borderAlpha = borderAlpha,
                    handlePillAlpha = handlePillAlpha,
                    sideBarAlpha = sideBarAlpha,
                    tonalElevation = tonalElevation,
                    flippedLayout = config.flippedLayout,
                    showHoldSquare = config.shizukuEnabled,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(196.dp)
                        .height(128.dp),
                )

                CursorVisualGraphic(
                    style = config.cursorStyle,
                    fillColor = cursorFillColor,
                    outlineColor = cursorOutlineColor,
                    sizeDp = 28.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 28.dp, top = 16.dp),
                )
            }

        }
    }
}

@Composable
private fun SkeletonContentBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val blockColor = colors.onSurfaceVariant.copy(alpha = if (isDark) 0.34f else 0.28f)
    val primaryLineColor = colors.onSurfaceVariant.copy(alpha = if (isDark) 0.30f else 0.24f)
    val secondaryLineColor = colors.onSurfaceVariant.copy(alpha = if (isDark) 0.18f else 0.15f)

    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(blockColor),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(primaryLineColor),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(secondaryLineColor),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth(0.74f)
                .height(12.dp)
                .clip(CircleShape)
                .background(secondaryLineColor),
        )
    }
}

@Composable
private fun TrackpadThemeGrid(
    catalog: List<TrackpadThemeDefinition>,
    activeThemeId: String,
    config: TrackpadConfig,
    onSelectTheme: (TrackpadThemeDefinition) -> Unit,
) {
    val view = LocalView.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        THEME_GROUP_SECTIONS.forEach { (group, headerTitle) ->
            val groupThemes = catalog.filter { it.group == group }
            if (groupThemes.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsSectionHeader(headerTitle)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        groupThemes.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowItems.forEach { theme ->
                                    val isActive = theme.id == activeThemeId
                                    TrackpadThemeTile(
                                        theme = theme,
                                        flippedLayout = config.flippedLayout,
                                        isActive = isActive,
                                        onClick = {
                                            if (!isActive) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                            onSelectTheme(theme)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackpadThemeTile(
    theme: TrackpadThemeDefinition,
    flippedLayout: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    val palette = resolveTrackpadThemePalette(theme.id, colors)
    val tileShape = RoundedCornerShape(20.dp)
    val previewShape = RoundedCornerShape(14.dp)

    val containerColor = when {
        isActive -> colors.primaryContainer.copy(alpha = 0.45f)
        else -> colors.surfaceContainerLowest
    }
    val borderStroke = when {
        isActive -> BorderStroke(2.dp, colors.primary)
        else -> BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    }

    val stateDescription = if (isActive) "Selected" else "Available"

    Surface(
        modifier = modifier
            .clip(tileShape)
            .testTag("theme_tile_${theme.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = "${theme.name} theme, $stateDescription"
                selected = isActive
            }
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = tileShape,
        color = containerColor,
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(previewShape)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.35f), previewShape),
            ) {
                TwoToneDiagonalBackdrop(
                    isDark = isDark,
                    modifier = Modifier.fillMaxSize(),
                )

                SwatchTrackpadSilhouette(
                    palette = palette,
                    flippedLayout = flippedLayout,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.76f)
                        .fillMaxHeight(0.72f),
                )

                if (isActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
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

            Text(
                text = theme.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isActive) colors.onPrimaryContainer else colors.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun TwoToneDiagonalBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val baseColor = if (isDark) colors.surface else colors.surfaceContainer
    val diagonalColor = if (isDark) {
        colors.primaryContainer.copy(alpha = 0.45f)
    } else {
        colors.primaryContainer.copy(alpha = 0.65f)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val basePath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = basePath, color = baseColor)

        val diagonalPath = Path().apply {
            moveTo(0f, h * 0.25f)
            lineTo(w * 0.78f, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = diagonalPath, color = diagonalColor)
    }
}

@Composable
private fun SwatchTrackpadSilhouette(
    palette: TrackpadThemePalette,
    flippedLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (palette.backgroundDrawableRes != null) {
            Color.Transparent
        } else {
            palette.surface.copy(alpha = SWATCH_SURFACE_ALPHA)
        },
        tonalElevation = if (palette.useTonalElevation) 4.dp else 0.dp,
        border = BorderStroke(1.dp, palette.border.copy(alpha = SWATCH_BORDER_ALPHA)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (palette.backgroundDrawableRes != null) {
                Image(
                    painter = painterResource(palette.backgroundDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(SWATCH_SURFACE_ALPHA),
                )
            }

            // Tiny side scroll rail
            Box(
                modifier = Modifier
                    .align(if (flippedLayout) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(
                        start = if (flippedLayout) 4.dp else 0.dp,
                        end = if (flippedLayout) 0.dp else 4.dp,
                        top = 6.dp,
                        bottom = 6.dp,
                    )
                    .width(5.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(palette.chrome.copy(alpha = SWATCH_RAIL_ALPHA)),
            )

            // Bottom nav pill
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .width(24.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.chrome.copy(alpha = SWATCH_PILL_ALPHA)),
            )
        }
    }
}

@Composable
private fun MiniatureFloatingTrackpad(
    surfaceColor: Color,
    borderColor: Color,
    chromeColor: Color,
    backgroundDrawableRes: Int?,
    surfaceAlpha: Float,
    borderAlpha: Float,
    handlePillAlpha: Float,
    sideBarAlpha: Float,
    tonalElevation: Dp,
    flippedLayout: Boolean,
    showHoldSquare: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = if (backgroundDrawableRes != null) {
            Color.Transparent
        } else {
            surfaceColor.copy(alpha = surfaceAlpha)
        },
        tonalElevation = tonalElevation,
        border = BorderStroke(1.dp, borderColor.copy(alpha = borderAlpha)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (backgroundDrawableRes != null) {
                Image(
                    painter = painterResource(backgroundDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(surfaceAlpha),
                )
            }

            // Side scroll rail
            Box(
                modifier = Modifier
                    .align(if (flippedLayout) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(
                        start = if (flippedLayout) 9.dp else 0.dp,
                        end = if (flippedLayout) 0.dp else 9.dp,
                        top = 11.dp,
                        bottom = 11.dp,
                    )
                    .width(12.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(chromeColor.copy(alpha = sideBarAlpha)),
            )

            // Corner click-and-hold square (Shizuku enabled)
            if (showHoldSquare) {
                Box(
                    modifier = Modifier
                        .align(if (flippedLayout) Alignment.BottomEnd else Alignment.BottomStart)
                        .padding(
                            start = if (flippedLayout) 0.dp else 9.dp,
                            end = if (flippedLayout) 9.dp else 0.dp,
                            bottom = 9.dp,
                        )
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(chromeColor.copy(alpha = sideBarAlpha)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(chromeColor.copy(alpha = 0.45f)),
                    )
                }
            }

            // Bottom Pixel navigation pill
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .width(64.dp)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(chromeColor.copy(alpha = handlePillAlpha)),
            )
        }
    }
}

@Composable
private fun CursorPreviewStage(
    palette: TrackpadThemePalette,
    config: TrackpadConfig,
    cursorFillColor: Color,
    cursorOutlineColor: Color,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    val tokens = TrackpadThemeCatalog.resolveSurfaceTokens(config.trackpadOpacity).normal
    val tonalElevation = if (palette.useTonalElevation) tokens.tonalElevationDp.dp else 0.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cursor_preview_stage"),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerLowest,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f)),
    ) {
        val backdropBase = if (isDark) colors.surface else colors.surfaceContainerLow
        val backdropShape = RoundedCornerShape(24.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .height(204.dp)
                .clip(backdropShape)
                .background(backdropBase)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.35f), backdropShape),
        ) {
            SkeletonContentBackdrop(
                isDark = isDark,
                modifier = Modifier.fillMaxSize(),
            )

            // Bottom-right corner (~45-50%) of the active themed trackpad peeking into view
            MiniatureFloatingTrackpad(
                surfaceColor = palette.surface,
                borderColor = palette.border,
                chromeColor = palette.chrome,
                backgroundDrawableRes = palette.backgroundDrawableRes,
                surfaceAlpha = tokens.surfaceAlpha,
                borderAlpha = tokens.borderAlpha,
                handlePillAlpha = tokens.handlePillAlpha,
                sideBarAlpha = tokens.sideBarAlpha,
                tonalElevation = tonalElevation,
                flippedLayout = config.flippedLayout,
                showHoldSquare = config.shizukuEnabled,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 64.dp, y = 38.dp)
                    .width(196.dp)
                    .height(128.dp),
            )

            // Prominent ~1.35x cursor preview positioned near center-left over the skeleton backdrop
            CursorVisualGraphic(
                style = config.cursorStyle,
                fillColor = cursorFillColor,
                outlineColor = cursorOutlineColor,
                sizeDp = 40.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 52.dp),
            )
        }
    }
}

@Composable
private fun CursorColorCard(
    selected: CursorColorMode,
    activePalette: TrackpadThemePalette,
    position: GroupPosition,
    onSelect: (CursorColorMode) -> Unit,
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
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Cursor color",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Normal,
                color = colors.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CURSOR_COLOR_OPTIONS.forEach { (mode, label) ->
                    val swatchColors = resolveCursorColors(mode, activePalette, colors.primary)
                    CursorColorSwatchTile(
                        mode = mode,
                        label = label,
                        fillColor = swatchColors.fill,
                        outlineColor = swatchColors.outline,
                        selected = mode == selected,
                        onClick = {
                            if (mode != selected) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelect(mode)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CursorColorSwatchTile(
    mode: CursorColorMode,
    label: String,
    fillColor: Color,
    outlineColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(18.dp)

    Surface(
        modifier = modifier
            .clip(tileShape)
            .testTag("cursor_color_${mode.name.lowercase()}")
            .semantics(mergeDescendants = true) {
                contentDescription = "$label cursor color, ${if (selected) "Selected" else "Available"}"
                this.selected = selected
            }
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = tileShape,
        color = if (selected) colors.primaryContainer.copy(alpha = 0.45f) else colors.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Crisp ringed color dot showing both cursor fill and outline contrast
                Canvas(modifier = Modifier.size(30.dp)) {
                    val radius = size.minDimension * 0.42f
                    val ringStroke = 2.5.dp.toPx()
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.14f),
                        radius = radius + 1.5.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = fillColor,
                        radius = radius,
                        center = center,
                    )
                    drawCircle(
                        color = outlineColor,
                        radius = radius,
                        center = center,
                        style = Stroke(width = ringStroke),
                    )
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    minLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}
