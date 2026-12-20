package computer.strange.puck.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import computer.strange.puck.domain.CursorColorMode
import computer.strange.puck.domain.TrackpadThemeCatalog
import computer.strange.puck.domain.TrackpadThemeDefinition
import computer.strange.puck.domain.TrackpadThemeId

data class ResolvedCursorColors(
    val fill: Color,
    val outline: Color,
)

data class TrackpadThemePalette(
    val surface: Color,
    val border: Color,
    val chrome: Color,
    val activeAccent: Color,
    val menuActionContainer: Color,
    val menuActionContent: Color,
    val menuBackContainer: Color,
    val menuBackContent: Color,
    val menuCloseContainer: Color,
    val menuCloseContent: Color,
    val menuGrip: Color,
    val cursorFill: Color,
    val cursorOutline: Color,
    val useTonalElevation: Boolean,
    @DrawableRes val backgroundDrawableRes: Int? = null,
)

fun resolveCursorColors(
    mode: CursorColorMode,
    palette: TrackpadThemePalette,
    dynamicAccent: Color,
): ResolvedCursorColors = when (mode) {
    CursorColorMode.MATCH_THEME -> ResolvedCursorColors(
        fill = palette.cursorFill,
        outline = palette.cursorOutline,
    )

    CursorColorMode.DYNAMIC -> ResolvedCursorColors(
        fill = dynamicAccent,
        outline = Color.White,
    )

    CursorColorMode.BLACK -> ResolvedCursorColors(
        fill = Color(0xFF111317),
        outline = Color.White,
    )

    CursorColorMode.WHITE -> ResolvedCursorColors(
        fill = Color(0xFFFFFFFF),
        outline = Color(0xFF1B1E24),
    )
}

fun availableTrackpadThemes(): List<TrackpadThemeDefinition> =
    TrackpadThemeCatalog.coreThemes + FlavorTrackpadThemes.extraThemes

fun resolveTrackpadThemePalette(
    themeId: String,
    colorScheme: ColorScheme,
): TrackpadThemePalette {
    FlavorTrackpadThemes.resolvePalette(themeId)?.let { return it }
    return when (themeId) {
    TrackpadThemeId.TINTED -> TrackpadThemePalette(
        surface = colorScheme.primaryContainer,
        border = colorScheme.primary,
        chrome = colorScheme.onPrimaryContainer,
        activeAccent = colorScheme.primary,
        menuActionContainer = colorScheme.primary,
        menuActionContent = colorScheme.onPrimary,
        menuBackContainer = colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
        menuBackContent = colorScheme.onPrimaryContainer,
        menuCloseContainer = colorScheme.errorContainer,
        menuCloseContent = colorScheme.onErrorContainer,
        menuGrip = colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
        cursorFill = colorScheme.primary,
        cursorOutline = Color.White,
        useTonalElevation = false,
    )

    TrackpadThemeId.ACCENT -> TrackpadThemePalette(
        surface = colorScheme.tertiaryContainer,
        border = colorScheme.tertiary,
        chrome = colorScheme.onTertiaryContainer,
        activeAccent = colorScheme.tertiary,
        menuActionContainer = colorScheme.tertiary,
        menuActionContent = colorScheme.onTertiary,
        menuBackContainer = colorScheme.onTertiaryContainer.copy(alpha = 0.14f),
        menuBackContent = colorScheme.onTertiaryContainer,
        menuCloseContainer = colorScheme.errorContainer,
        menuCloseContent = colorScheme.onErrorContainer,
        menuGrip = colorScheme.onTertiaryContainer.copy(alpha = 0.65f),
        cursorFill = colorScheme.tertiary,
        cursorOutline = Color.White,
        useTonalElevation = false,
    )

    TrackpadThemeId.WHITE -> TrackpadThemePalette(
        surface = Color(0xFFFFFFFF),
        border = Color(0xFFC8CDD6),
        chrome = Color(0xFF4A4F59),
        activeAccent = Color(0xFF1C1F26),
        menuActionContainer = Color(0xFFEEF1F6),
        menuActionContent = Color(0xFF1B1E24),
        menuBackContainer = Color(0xFFF1F3F6),
        menuBackContent = Color(0xFF3C4049),
        menuCloseContainer = Color(0xFFFDE2E1),
        menuCloseContent = Color(0xFF93000A),
        menuGrip = Color(0xFF5F6368),
        cursorFill = Color(0xFFFFFFFF),
        cursorOutline = Color(0xFF1B1E24),
        useTonalElevation = false,
    )

    TrackpadThemeId.GREY -> TrackpadThemePalette(
        surface = Color(0xFF5E626A),
        border = Color(0xFF9DA3AE),
        chrome = Color(0xFFF2F4F7),
        activeAccent = Color(0xFFFFFFFF),
        menuActionContainer = Color(0xFF727780),
        menuActionContent = Color(0xFFFFFFFF),
        menuBackContainer = Color(0xFF4C5058),
        menuBackContent = Color(0xFFF2F4F7),
        menuCloseContainer = Color(0xFFF2B8B5),
        menuCloseContent = Color(0xFF601410),
        menuGrip = Color(0xFFE0E3E8),
        cursorFill = Color(0xFF5E626A),
        cursorOutline = Color.White,
        useTonalElevation = false,
    )

    TrackpadThemeId.BLACK -> TrackpadThemePalette(
        surface = Color(0xFF0F1114),
        border = Color(0xFF3A3E46),
        chrome = Color(0xFFD8DCE3),
        activeAccent = Color(0xFFFFFFFF),
        menuActionContainer = Color(0xFF22252B),
        menuActionContent = Color(0xFFF2F4F8),
        menuBackContainer = Color(0xFF1C1F24),
        menuBackContent = Color(0xFFC4C8D0),
        menuCloseContainer = Color(0xFF8C1D18),
        menuCloseContent = Color(0xFFF9DEDC),
        menuGrip = Color(0xFF9AA0A8),
        cursorFill = Color(0xFF111317),
        cursorOutline = Color.White,
        useTonalElevation = false,
    )

    else -> TrackpadThemePalette(
        surface = colorScheme.surfaceContainerHigh,
        border = colorScheme.outlineVariant,
        chrome = colorScheme.onSurfaceVariant,
        activeAccent = colorScheme.primary,
        menuActionContainer = colorScheme.secondaryContainer,
        menuActionContent = colorScheme.onSecondaryContainer,
        menuBackContainer = colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
        menuBackContent = colorScheme.onSurfaceVariant,
        menuCloseContainer = colorScheme.errorContainer,
        menuCloseContent = colorScheme.onErrorContainer,
        menuGrip = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        cursorFill = colorScheme.primary,
        cursorOutline = Color.White,
        useTonalElevation = true,
    )
    }
}
