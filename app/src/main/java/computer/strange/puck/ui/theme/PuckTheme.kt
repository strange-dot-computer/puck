package computer.strange.puck.ui.theme

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun resolveSystemFontFamily(vararg candidates: String): FontFamily {
    val defaultTypeface = Typeface.DEFAULT
    val matched = candidates.firstOrNull { familyName ->
        val resolved = Typeface.create(familyName, Typeface.NORMAL)
        resolved != null && resolved != defaultTypeface
    } ?: return FontFamily.Default

    val deviceFamily = DeviceFontFamilyName(matched)
    return FontFamily(
        Font(deviceFamily, weight = FontWeight.Normal),
        Font(deviceFamily, weight = FontWeight.Medium),
        Font(deviceFamily, weight = FontWeight.SemiBold),
        Font(deviceFamily, weight = FontWeight.Bold),
    )
}

private fun buildPixelTypography(): Typography {
    val displayFamily = resolveSystemFontFamily("google-sans-flex", "google-sans")
    val bodyFamily = resolveSystemFontFamily("google-sans-flex", "google-sans-text", "google-sans")
    val base = Typography()

    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = displayFamily, letterSpacing = (-0.25).sp),
        displayMedium = base.displayMedium.copy(fontFamily = displayFamily, letterSpacing = 0.sp),
        displaySmall = base.displaySmall.copy(fontFamily = displayFamily, letterSpacing = 0.sp),
        headlineLarge = base.headlineLarge.copy(
            fontFamily = displayFamily,
            fontSize = 32.sp,
            lineHeight = 40.sp,
            letterSpacing = 0.sp,
        ),
        headlineMedium = base.headlineMedium.copy(
            fontFamily = displayFamily,
            fontSize = 28.sp,
            lineHeight = 36.sp,
            letterSpacing = 0.sp,
        ),
        headlineSmall = base.headlineSmall.copy(
            fontFamily = displayFamily,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            letterSpacing = 0.sp,
        ),
        titleLarge = base.titleLarge.copy(
            fontFamily = displayFamily,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp,
        ),
        titleMedium = base.titleMedium.copy(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.5.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
        ),
        titleSmall = base.titleSmall.copy(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
        ),
        bodyLarge = base.bodyLarge.copy(
            fontFamily = bodyFamily,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
        ),
        bodyMedium = base.bodyMedium.copy(
            fontFamily = bodyFamily,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            letterSpacing = 0.sp,
        ),
        bodySmall = base.bodySmall.copy(
            fontFamily = bodyFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
        ),
        labelLarge = base.labelLarge.copy(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
        ),
        labelMedium = base.labelMedium.copy(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp,
        ),
        labelSmall = base.labelSmall.copy(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp,
        ),
    )
}

@Composable
fun PuckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val typography = remember { buildPixelTypography() }
    val colorScheme = if (darkTheme) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content,
    )
}
