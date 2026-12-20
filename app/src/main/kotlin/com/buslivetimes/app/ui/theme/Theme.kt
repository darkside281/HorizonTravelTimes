package com.buslivetimes.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val id: String, val label: String) {
    HORIZON("horizon", "Horizon"),
    AURORA("aurora", "Aurora"),
    LIGHT("light", "Light"),
    OLED_DARK("oled_dark", "OLED Dark");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: HORIZON
    }
}

@Immutable
data class TransitColors(
    val isDark: Boolean,
    val livePositive: Color,
    val livePositiveContainer: Color,
    val delayWarning: Color,
    val delayWarningContainer: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val mapLand: Color,
    val mapPark: Color,
    val mapWater: Color,
    val mapRoadMajor: Color,
    val mapRoadMinor: Color,
    val chipSelectedBg: Color,
    val chipSelectedBorder: Color,
    val chipSelectedText: Color,
    val trackBackground: Color,
    val accentCta: Color,
    val onAccentCta: Color
)

private val LightTransitColors = TransitColors(
    isDark = false,
    livePositive = LiveGreenLight,
    livePositiveContainer = Color(0xFFD1FAE5),
    delayWarning = DelayAmberLight,
    delayWarningContainer = Color(0xFFFEF3C7),
    cardSurface = surfaceLight,
    cardElevated = Color(0xFFFFFFFF),
    cardBorder = borderLight,
    textPrimary = onSurfaceLight,
    textSecondary = onSurfaceVariantLight,
    mapLand = MapLandLight,
    mapPark = MapParkLight,
    mapWater = MapWaterLight,
    mapRoadMajor = MapRoadMajorLight,
    mapRoadMinor = MapRoadMinorLight,
    chipSelectedBg = Color(0xFFEFF6FF),
    chipSelectedBorder = primaryLight,
    chipSelectedText = primaryLight,
    trackBackground = Color(0xFFE2E8F0),
    accentCta = primaryLight,
    onAccentCta = Color.White
)

private val DarkTransitColors = TransitColors(
    isDark = true,
    livePositive = LiveMint,
    livePositiveContainer = Color(0xFF0E2F26),
    delayWarning = DelayAmber,
    delayWarningContainer = Color(0xFF312611),
    cardSurface = surfaceDark,
    cardElevated = surfaceVariantDark,
    cardBorder = borderDark,
    textPrimary = onSurfaceDark,
    textSecondary = onSurfaceVariantDark,
    mapLand = MapLandDark,
    mapPark = MapParkDark,
    mapWater = MapWaterDark,
    mapRoadMajor = MapRoadMajorDark,
    mapRoadMinor = MapRoadMinorDark,
    chipSelectedBg = Color(0xFF0F2D24),
    chipSelectedBorder = LiveMint,
    chipSelectedText = LiveMint,
    trackBackground = Color(0xFF25303E),
    accentCta = LiveMint,
    onAccentCta = Color(0xFF042218)
)

private val HorizonTransitColors = TransitColors(
    isDark = true,
    livePositive = LiveMint,
    livePositiveContainer = Color(0xFF0E3228),
    delayWarning = DelayAmber,
    delayWarningContainer = Color(0xFF312611),
    cardSurface = surfaceHorizon,
    cardElevated = surfaceVariantHorizon,
    cardBorder = borderHorizon,
    textPrimary = onSurfaceHorizon,
    textSecondary = onSurfaceVariantHorizon,
    mapLand = Color(0xFF0B1122),
    mapPark = Color(0xFF0D2421),
    mapWater = Color(0xFF0D1E36),
    mapRoadMajor = Color(0xFF1E2B4A),
    mapRoadMinor = Color(0xFF151F38),
    chipSelectedBg = Color(0xFF142744),
    chipSelectedBorder = secondaryHorizon,
    chipSelectedText = secondaryHorizon,
    trackBackground = Color(0xFF243252),
    accentCta = LiveMint,
    onAccentCta = Color(0xFF042218)
)

private val AuroraTransitColors = TransitColors(
    isDark = true,
    livePositive = primaryAurora,
    livePositiveContainer = Color(0xFF112D32),
    delayWarning = DelayAmber,
    delayWarningContainer = Color(0xFF312611),
    cardSurface = surfaceAurora,
    cardElevated = surfaceVariantAurora,
    cardBorder = borderAurora,
    textPrimary = onSurfaceAurora,
    textSecondary = onSurfaceVariantAurora,
    mapLand = Color(0xFF0E0D1B),
    mapPark = Color(0xFF10242A),
    mapWater = Color(0xFF121836),
    mapRoadMajor = Color(0xFF252142),
    mapRoadMinor = Color(0xFF18152E),
    chipSelectedBg = Color(0xFF211C3F),
    chipSelectedBorder = secondaryAurora,
    chipSelectedText = tertiaryAurora,
    trackBackground = Color(0xFF2D274D),
    accentCta = primaryAurora,
    onAccentCta = Color(0xFF0A0F1E)
)

private val AuroraColorScheme = darkColorScheme(
    primary = primaryAurora,
    onPrimary = Color(0xFF0A0F1E),
    primaryContainer = primaryContainerAurora,
    secondary = secondaryAurora,
    tertiary = tertiaryAurora,
    background = backgroundAurora,
    surface = surfaceAurora,
    surfaceVariant = surfaceVariantAurora,
    onBackground = onSurfaceAurora,
    onSurface = onSurfaceAurora,
    onSurfaceVariant = onSurfaceVariantAurora,
    outline = borderAurora
)

private val HorizonColorScheme = darkColorScheme(
    primary = primaryHorizon,
    onPrimary = Color(0xFF042218),
    primaryContainer = primaryContainerHorizon,
    secondary = secondaryHorizon,
    tertiary = tertiaryHorizon,
    background = backgroundHorizon,
    surface = surfaceHorizon,
    surfaceVariant = surfaceVariantHorizon,
    onBackground = onSurfaceHorizon,
    onSurface = onSurfaceHorizon,
    onSurfaceVariant = onSurfaceVariantHorizon,
    outline = borderHorizon
)

val LocalTransitColors = staticCompositionLocalOf { HorizonTransitColors }

object TransitTheme {
    val colors: TransitColors
        @Composable get() = LocalTransitColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = primaryDark,
    onPrimary = Color(0xFF042218),
    primaryContainer = primaryContainerDark,
    secondary = secondaryDark,
    tertiary = tertiaryDark,
    background = backgroundDark,
    surface = surfaceDark,
    surfaceVariant = surfaceVariantDark,
    onBackground = onSurfaceDark,
    onSurface = onSurfaceDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = borderDark
)

private val LightColorScheme = lightColorScheme(
    primary = primaryLight,
    onPrimary = Color.White,
    primaryContainer = primaryContainerLight,
    secondary = secondaryLight,
    tertiary = tertiaryLight,
    background = backgroundLight,
    surface = surfaceLight,
    surfaceVariant = surfaceVariantLight,
    onBackground = onSurfaceLight,
    onSurface = onSurfaceLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = borderLight
)

@Composable
fun BusLiveTimesTheme(
    themeMode: AppThemeMode = AppThemeMode.HORIZON,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val resolvedMode = if (themeMode == AppThemeMode.LIGHT && darkTheme) {
        AppThemeMode.LIGHT
    } else {
        themeMode
    }
    val colorScheme = when (resolvedMode) {
        AppThemeMode.HORIZON -> HorizonColorScheme
        AppThemeMode.AURORA -> AuroraColorScheme
        AppThemeMode.LIGHT -> LightColorScheme
        AppThemeMode.OLED_DARK -> DarkColorScheme
    }
    val transitColors = when (resolvedMode) {
        AppThemeMode.HORIZON -> HorizonTransitColors
        AppThemeMode.AURORA -> AuroraTransitColors
        AppThemeMode.LIGHT -> LightTransitColors
        AppThemeMode.OLED_DARK -> DarkTransitColors
    }

    CompositionLocalProvider(LocalTransitColors provides transitColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
