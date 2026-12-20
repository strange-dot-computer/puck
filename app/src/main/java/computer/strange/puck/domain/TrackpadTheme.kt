package computer.strange.puck.domain

object TrackpadThemeId {
    const val DYNAMIC = "dynamic"
    const val TINTED = "tinted"
    const val ACCENT = "accent"
    const val WHITE = "white"
    const val GREY = "grey"
    const val BLACK = "black"
    const val DEFAULT = DYNAMIC
}

enum class TrackpadThemeGroup {
    DYNAMIC,
    CLASSIC,
    TEXTURED,
}

data class TrackpadSurfaceTokens(
    val surfaceAlpha: Float,
    val borderAlpha: Float,
    val handlePillAlpha: Float,
    val handlePillPressedAlpha: Float,
    val sideBarAlpha: Float,
    val sideBarActiveAlpha: Float,
    val tonalElevationDp: Float,
)

data class TrackpadThemeTokens(
    val normal: TrackpadSurfaceTokens,
    val seeThrough: TrackpadSurfaceTokens,
    val menu: TrackpadSurfaceTokens,
)

data class TrackpadThemeDefinition(
    val id: String,
    val name: String,
    val group: TrackpadThemeGroup,
)

object TrackpadThemeCatalog {
    val dynamicTheme = TrackpadThemeDefinition(
        id = TrackpadThemeId.DYNAMIC,
        name = "System",
        group = TrackpadThemeGroup.DYNAMIC,
    )

    val tintedTheme = TrackpadThemeDefinition(
        id = TrackpadThemeId.TINTED,
        name = "Tinted",
        group = TrackpadThemeGroup.DYNAMIC,
    )

    val accentTheme = TrackpadThemeDefinition(
        id = TrackpadThemeId.ACCENT,
        name = "Accent",
        group = TrackpadThemeGroup.DYNAMIC,
    )

    val whiteTheme = TrackpadThemeDefinition(
        id = TrackpadThemeId.WHITE,
        name = "White",
        group = TrackpadThemeGroup.CLASSIC,
    )

    val greyTheme = TrackpadThemeDefinition(
        id = TrackpadThemeId.GREY,
        name = "Grey",
        group = TrackpadThemeGroup.CLASSIC,
    )

    val blackTheme = TrackpadThemeDefinition(
        id = TrackpadThemeId.BLACK,
        name = "Black",
        group = TrackpadThemeGroup.CLASSIC,
    )

    val coreThemes: List<TrackpadThemeDefinition> = listOf(
        dynamicTheme,
        tintedTheme,
        accentTheme,
        whiteTheme,
        greyTheme,
        blackTheme,
    )

    fun findById(
        id: String,
        catalog: List<TrackpadThemeDefinition> = coreThemes,
    ): TrackpadThemeDefinition? {
        val normalizedId = if (id == "default") TrackpadThemeId.DYNAMIC else id
        return catalog.firstOrNull { it.id == normalizedId }
    }

    fun resolveActive(
        themeId: String,
        catalog: List<TrackpadThemeDefinition> = coreThemes,
    ): TrackpadThemeDefinition = findById(themeId, catalog) ?: dynamicTheme

    fun resolveSurfaceTokens(opacity: Float): TrackpadThemeTokens {
        val clamped = opacity.coerceIn(0.12f, 0.94f)
        val isSeeThrough = clamped <= 0.14f
        val normal = TrackpadSurfaceTokens(
            surfaceAlpha = clamped,
            borderAlpha = if (isSeeThrough) 0.50f else 0.65f,
            handlePillAlpha = if (isSeeThrough) 0.62f else 0.58f,
            handlePillPressedAlpha = 0.88f,
            sideBarAlpha = if (isSeeThrough) 0.10f else 0.12f,
            sideBarActiveAlpha = 0.26f,
            tonalElevationDp = if (isSeeThrough) 0f else 6f,
        )
        val seeThrough = TrackpadSurfaceTokens(
            surfaceAlpha = minOf(clamped, 0.12f),
            borderAlpha = 0.50f,
            handlePillAlpha = 0.62f,
            handlePillPressedAlpha = 0.88f,
            sideBarAlpha = 0.10f,
            sideBarActiveAlpha = 0.26f,
            tonalElevationDp = 0f,
        )
        val menu = TrackpadSurfaceTokens(
            surfaceAlpha = 0.92f,
            borderAlpha = 0.85f,
            handlePillAlpha = 0.58f,
            handlePillPressedAlpha = 0.88f,
            sideBarAlpha = 0.12f,
            sideBarActiveAlpha = 0.26f,
            tonalElevationDp = 6f,
        )
        return TrackpadThemeTokens(
            normal = normal,
            seeThrough = seeThrough,
            menu = menu,
        )
    }
}
