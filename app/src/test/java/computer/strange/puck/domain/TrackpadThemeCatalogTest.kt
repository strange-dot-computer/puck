package computer.strange.puck.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackpadThemeCatalogTest {

    @Test
    fun resolveActiveResolvesAllSixCoreThemesAndFallsBackToDynamicForUnknown() {
        assertEquals(6, TrackpadThemeCatalog.coreThemes.size)
        for (theme in TrackpadThemeCatalog.coreThemes) {
            assertEquals(theme, TrackpadThemeCatalog.resolveActive(theme.id))
            assertEquals(theme, TrackpadThemeCatalog.findById(theme.id))
        }
        assertEquals(
            TrackpadThemeCatalog.dynamicTheme,
            TrackpadThemeCatalog.resolveActive("unknown_theme"),
        )
        assertEquals(
            TrackpadThemeCatalog.dynamicTheme,
            TrackpadThemeCatalog.resolveActive("default"),
        )
        assertEquals(
            TrackpadThemeCatalog.dynamicTheme,
            TrackpadThemeCatalog.resolveActive(""),
        )
    }

    @Test
    fun resolveActiveResolvesExtraFlavorThemesWhenPresentAndFallsBackWhenAbsent() {
        val firstTheme = TrackpadThemeDefinition(
            id = "fixture_one",
            name = "Fixture One",
            group = TrackpadThemeGroup.TEXTURED,
        )
        val secondTheme = TrackpadThemeDefinition(
            id = "fixture_two",
            name = "Fixture Two",
            group = TrackpadThemeGroup.TEXTURED,
        )
        val extendedCatalog = TrackpadThemeCatalog.coreThemes + listOf(firstTheme, secondTheme)

        assertEquals(
            firstTheme,
            TrackpadThemeCatalog.resolveActive("fixture_one", catalog = extendedCatalog),
        )
        assertEquals(
            secondTheme,
            TrackpadThemeCatalog.resolveActive("fixture_two", catalog = extendedCatalog),
        )

        assertEquals(
            TrackpadThemeCatalog.dynamicTheme,
            TrackpadThemeCatalog.resolveActive("fixture_one"),
        )
        assertEquals(
            TrackpadThemeCatalog.dynamicTheme,
            TrackpadThemeCatalog.resolveActive("fixture_two"),
        )
    }

    @Test
    fun resolveSurfaceTokensSeeThroughOpacityKeepsNormalAndSeeThroughTransparentAndMenuOpaque() {
        val tokens = TrackpadThemeCatalog.resolveSurfaceTokens(0.12f)

        assertEquals(0.12f, tokens.normal.surfaceAlpha, 0.0001f)
        assertEquals(0.50f, tokens.normal.borderAlpha, 0.0001f)
        assertEquals(0.62f, tokens.normal.handlePillAlpha, 0.0001f)
        assertEquals(0.10f, tokens.normal.sideBarAlpha, 0.0001f)
        assertEquals(0f, tokens.normal.tonalElevationDp, 0.0001f)

        assertEquals(0.12f, tokens.seeThrough.surfaceAlpha, 0.0001f)
        assertEquals(0f, tokens.seeThrough.tonalElevationDp, 0.0001f)

        assertEquals(0.92f, tokens.menu.surfaceAlpha, 0.0001f)
        assertEquals(0.85f, tokens.menu.borderAlpha, 0.0001f)
        assertEquals(6f, tokens.menu.tonalElevationDp, 0.0001f)
    }

    @Test
    fun resolveSurfaceTokensHighOpacityAppliesNormalOpacityAndFadesOnSeeThrough() {
        val tokens = TrackpadThemeCatalog.resolveSurfaceTokens(0.76f)

        assertEquals(0.76f, tokens.normal.surfaceAlpha, 0.0001f)
        assertEquals(0.65f, tokens.normal.borderAlpha, 0.0001f)
        assertEquals(0.58f, tokens.normal.handlePillAlpha, 0.0001f)
        assertEquals(0.12f, tokens.normal.sideBarAlpha, 0.0001f)
        assertEquals(6f, tokens.normal.tonalElevationDp, 0.0001f)

        assertEquals(0.12f, tokens.seeThrough.surfaceAlpha, 0.0001f)
        assertEquals(0.50f, tokens.seeThrough.borderAlpha, 0.0001f)
        assertEquals(0f, tokens.seeThrough.tonalElevationDp, 0.0001f)

        assertEquals(0.92f, tokens.menu.surfaceAlpha, 0.0001f)
        assertEquals(0.85f, tokens.menu.borderAlpha, 0.0001f)
    }
}
