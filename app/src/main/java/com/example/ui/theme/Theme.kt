package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = TealEmerald,
    onPrimary = Color.White,
    primaryContainer = TealSoftContainer,
    onPrimaryContainer = TealOnSoftContainer,
    secondary = SlateCharcoal,
    onSecondary = Color.White,
    secondaryContainer = WarmSandContainer,
    onSecondaryContainer = InkPrimary,
    tertiary = SlateObsidian,
    onTertiary = Color.White,
    background = AlabasterBackground,
    onBackground = InkPrimary,
    surface = PureWhiteSurface,
    onSurface = InkPrimary,
    surfaceVariant = WarmSandContainer,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLow = PureWhiteSurface,
    surfaceContainer = WarmSandContainer,
    surfaceContainerHigh = WarmStoneContainerHigh,
    outline = HairlineOutline,
    outlineVariant = HairlineOutline,
    error = InflationRedLight,
    onError = Color.White,
    errorContainer = InflationRedBgLight,
    onErrorContainer = InflationRedOnBgLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = TealBright,
    onPrimary = SlateObsidian,
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = TealSoftContainer,
    secondary = Color(0xFF94A3B8),
    onSecondary = SlateObsidian,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = DarkInkPrimary,
    tertiary = TealBright,
    onTertiary = SlateObsidian,
    background = DarkCanvas,
    onBackground = DarkInkPrimary,
    surface = DarkSurfaceCard,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLow = DarkSurfaceCard,
    surfaceContainer = DarkSurfaceHigh,
    surfaceContainerHigh = Color(0xFF233044),
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = InflationRedDark,
    onError = SlateObsidian,
    errorContainer = InflationRedBgDark,
    onErrorContainer = InflationRedOnBgDark,
)

@Composable
fun PriceTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}

object PriceTrackerThemeTokens {
    val extended: PriceTrackerExtendedColors
        @Composable
        get() = LocalExtendedColors.current
}
