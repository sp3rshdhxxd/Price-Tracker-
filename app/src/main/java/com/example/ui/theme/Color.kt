package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Core Rupee Ledger Editorial Palette (Light)
val SlateObsidian = Color(0xFF0F172A)
val SlateCharcoal = Color(0xFF1E293B)
val TealEmerald = Color(0xFF0D9488)
val TealBright = Color(0xFF2DD4BF)
val TealSoftContainer = Color(0xFFCCFBF1)
val TealOnSoftContainer = Color(0xFF115E59)

val AlabasterBackground = Color(0xFFFAF9F6)
val PureWhiteSurface = Color(0xFFFFFFFF)
val WarmSandContainer = Color(0xFFF2F0EB)
val WarmStoneContainerHigh = Color(0xFFEAE6DF)
val HairlineOutline = Color(0xFFE2DFD8)
val InkPrimary = Color(0xFF111827)
val InkSecondary = Color(0xFF525A65)

// Dark Theme Palette
val DarkCanvas = Color(0xFF0A0F18)
val DarkSurfaceCard = Color(0xFF121A26)
val DarkSurfaceHigh = Color(0xFF1B2536)
val DarkOutline = Color(0xFF273449)
val DarkInkPrimary = Color(0xFFF3F4F6)
val DarkInkSecondary = Color(0xFF9CA3AF)
val DarkTealContainer = Color(0xFF134E4A)

// Semantic Price Delta & Status Tokens
val InflationRedLight = Color(0xFFDC2626)
val InflationRedBgLight = Color(0xFFFEF2F2)
val InflationRedOnBgLight = Color(0xFF991B1B)

val InflationRedDark = Color(0xFFF87171)
val InflationRedBgDark = Color(0xFF3A161A)
val InflationRedOnBgDark = Color(0xFFFCA5A5)

val SavingsGreenLight = Color(0xFF059669)
val SavingsGreenBgLight = Color(0xFFECFDF5)
val SavingsGreenOnBgLight = Color(0xFF065F46)

val SavingsGreenDark = Color(0xFF34D399)
val SavingsGreenBgDark = Color(0xFF0F2E25)
val SavingsGreenOnBgDark = Color(0xFF6EE7B7)

val WarningAmberBgLight = Color(0xFFFFFBEB)
val WarningAmberOnBgLight = Color(0xFF92400E)
val WarningAmberBorderLight = Color(0xFFFDE68A)

val WarningAmberBgDark = Color(0xFF33240B)
val WarningAmberOnBgDark = Color(0xFFFCD34D)
val WarningAmberBorderDark = Color(0xFF6B4812)

// Store Badge Tokens
val AmazonBgLight = Color(0xFFFEF3C7)
val AmazonOnBgLight = Color(0xFF92400E)
val AmazonBgDark = Color(0xFF3B2809)
val AmazonOnBgDark = Color(0xFFFBBF24)

val FlipkartBgLight = Color(0xFFDBEAFE)
val FlipkartOnBgLight = Color(0xFF1D4ED8)
val FlipkartBgDark = Color(0xFF15294A)
val FlipkartOnBgDark = Color(0xFF93C5FD)

val AppleBgLight = Color(0xFFF1F5F9)
val AppleOnBgLight = Color(0xFF1E293B)
val AppleBgDark = Color(0xFF242D3D)
val AppleOnBgDark = Color(0xFFE2E8F0)

val OtherStoreBgLight = Color(0xFFCCFBF1)
val OtherStoreOnBgLight = Color(0xFF0F766E)
val OtherStoreBgDark = Color(0xFF123635)
val OtherStoreOnBgDark = Color(0xFF5EEAD4)

@Immutable
data class PriceTrackerExtendedColors(
    val heroStart: Color,
    val heroEnd: Color,
    val heroGlow: Color,
    val heroOnPrimary: Color,
    val heroOnSecondary: Color,
    val heroDivider: Color,
    val heroChipSurface: Color,
    val priceUpAccent: Color,
    val priceUpContainer: Color,
    val onPriceUpContainer: Color,
    val priceDownAccent: Color,
    val priceDownContainer: Color,
    val onPriceDownContainer: Color,
    val heroPriceUpBg: Color,
    val heroPriceUpText: Color,
    val heroPriceDownBg: Color,
    val heroPriceDownText: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val warningBorder: Color,
    val amazonBg: Color,
    val amazonOnBg: Color,
    val flipkartBg: Color,
    val flipkartOnBg: Color,
    val appleBg: Color,
    val appleOnBg: Color,
    val otherStoreBg: Color,
    val otherStoreOnBg: Color,
)

val LightExtendedColors = PriceTrackerExtendedColors(
    heroStart = Color(0xFF0F172A),
    heroEnd = Color(0xFF1A263C),
    heroGlow = Color(0xFF14B8A6),
    heroOnPrimary = Color(0xFFF8FAFC),
    heroOnSecondary = Color(0xFF94A3B8),
    heroDivider = Color(0xFF273549),
    heroChipSurface = Color(0xFF1E2D42),
    priceUpAccent = InflationRedLight,
    priceUpContainer = InflationRedBgLight,
    onPriceUpContainer = InflationRedOnBgLight,
    priceDownAccent = SavingsGreenLight,
    priceDownContainer = SavingsGreenBgLight,
    onPriceDownContainer = SavingsGreenOnBgLight,
    heroPriceUpBg = Color(0xFF3E1820),
    heroPriceUpText = Color(0xFFFCA5A5),
    heroPriceDownBg = Color(0xFF10352B),
    heroPriceDownText = Color(0xFF6EE7B7),
    warningContainer = WarningAmberBgLight,
    onWarningContainer = WarningAmberOnBgLight,
    warningBorder = WarningAmberBorderLight,
    amazonBg = AmazonBgLight,
    amazonOnBg = AmazonOnBgLight,
    flipkartBg = FlipkartBgLight,
    flipkartOnBg = FlipkartOnBgLight,
    appleBg = AppleBgLight,
    appleOnBg = AppleOnBgLight,
    otherStoreBg = OtherStoreBgLight,
    otherStoreOnBg = OtherStoreOnBgLight,
)

val DarkExtendedColors = PriceTrackerExtendedColors(
    heroStart = Color(0xFF131D2E),
    heroEnd = Color(0xFF1D2B42),
    heroGlow = Color(0xFF2DD4BF),
    heroOnPrimary = Color(0xFFF8FAFC),
    heroOnSecondary = Color(0xFF94A3B8),
    heroDivider = Color(0xFF2C3B52),
    heroChipSurface = Color(0xFF23334B),
    priceUpAccent = InflationRedDark,
    priceUpContainer = InflationRedBgDark,
    onPriceUpContainer = InflationRedOnBgDark,
    priceDownAccent = SavingsGreenDark,
    priceDownContainer = SavingsGreenBgDark,
    onPriceDownContainer = SavingsGreenOnBgDark,
    heroPriceUpBg = Color(0xFF451922),
    heroPriceUpText = Color(0xFFFCA5A5),
    heroPriceDownBg = Color(0xFF123B30),
    heroPriceDownText = Color(0xFF6EE7B7),
    warningContainer = WarningAmberBgDark,
    onWarningContainer = WarningAmberOnBgDark,
    warningBorder = WarningAmberBorderDark,
    amazonBg = AmazonBgDark,
    amazonOnBg = AmazonOnBgDark,
    flipkartBg = FlipkartBgDark,
    flipkartOnBg = FlipkartOnBgDark,
    appleBg = AppleBgDark,
    appleOnBg = AppleOnBgDark,
    otherStoreBg = OtherStoreBgDark,
    otherStoreOnBg = OtherStoreOnBgDark,
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
