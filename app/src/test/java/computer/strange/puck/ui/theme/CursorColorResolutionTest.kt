package computer.strange.puck.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import computer.strange.puck.domain.CursorColorMode
import computer.strange.puck.domain.TrackpadThemeId
import org.junit.Assert.assertEquals
import org.junit.Test

class CursorColorResolutionTest {

    private val testColorScheme = lightColorScheme(
        primary = Color(0xFF1A73E8),
        tertiary = Color(0xFF8E24AA),
    )

    @Test
    fun matchThemeFollowsCoreThemeFillAndOutlineIncludingDarkOutlineForWhiteTheme() {
        val dynamicPalette = resolveTrackpadThemePalette(TrackpadThemeId.DYNAMIC, testColorScheme)
        assertEquals(
            ResolvedCursorColors(fill = testColorScheme.primary, outline = Color.White),
            resolveCursorColors(CursorColorMode.MATCH_THEME, dynamicPalette, testColorScheme.primary),
        )

        val tintedPalette = resolveTrackpadThemePalette(TrackpadThemeId.TINTED, testColorScheme)
        assertEquals(
            ResolvedCursorColors(fill = testColorScheme.primary, outline = Color.White),
            resolveCursorColors(CursorColorMode.MATCH_THEME, tintedPalette, testColorScheme.primary),
        )

        val accentPalette = resolveTrackpadThemePalette(TrackpadThemeId.ACCENT, testColorScheme)
        assertEquals(
            ResolvedCursorColors(fill = testColorScheme.tertiary, outline = Color.White),
            resolveCursorColors(CursorColorMode.MATCH_THEME, accentPalette, testColorScheme.primary),
        )

        val whitePalette = resolveTrackpadThemePalette(TrackpadThemeId.WHITE, testColorScheme)
        assertEquals(
            ResolvedCursorColors(fill = Color(0xFFFFFFFF), outline = Color(0xFF1B1E24)),
            resolveCursorColors(CursorColorMode.MATCH_THEME, whitePalette, testColorScheme.primary),
        )

        val greyPalette = resolveTrackpadThemePalette(TrackpadThemeId.GREY, testColorScheme)
        assertEquals(
            ResolvedCursorColors(fill = Color(0xFF5E626A), outline = Color.White),
            resolveCursorColors(CursorColorMode.MATCH_THEME, greyPalette, testColorScheme.primary),
        )

        val blackPalette = resolveTrackpadThemePalette(TrackpadThemeId.BLACK, testColorScheme)
        assertEquals(
            ResolvedCursorColors(fill = Color(0xFF111317), outline = Color.White),
            resolveCursorColors(CursorColorMode.MATCH_THEME, blackPalette, testColorScheme.primary),
        )
    }

    @Test
    fun dynamicModeUsesDynamicAccentWithWhiteOutlineRegardlessOfTheme() {
        val whitePalette = resolveTrackpadThemePalette(TrackpadThemeId.WHITE, testColorScheme)
        val dynamicAccent = Color(0xFF006D77)

        assertEquals(
            ResolvedCursorColors(fill = dynamicAccent, outline = Color.White),
            resolveCursorColors(CursorColorMode.DYNAMIC, whitePalette, dynamicAccent),
        )
    }

    @Test
    fun blackModeUsesDarkFillWithWhiteOutlineRegardlessOfTheme() {
        val whitePalette = resolveTrackpadThemePalette(TrackpadThemeId.WHITE, testColorScheme)

        assertEquals(
            ResolvedCursorColors(fill = Color(0xFF111317), outline = Color.White),
            resolveCursorColors(CursorColorMode.BLACK, whitePalette, testColorScheme.primary),
        )
    }

    @Test
    fun whiteModeUsesWhiteFillWithDarkOutlineRegardlessOfTheme() {
        val blackPalette = resolveTrackpadThemePalette(TrackpadThemeId.BLACK, testColorScheme)

        assertEquals(
            ResolvedCursorColors(fill = Color(0xFFFFFFFF), outline = Color(0xFF1B1E24)),
            resolveCursorColors(CursorColorMode.WHITE, blackPalette, testColorScheme.primary),
        )
    }
}
