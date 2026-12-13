package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.preferences.AccentTheme

// Neutral Light Palette
val SnowBackground = Color(0xFFF5F6FA)
val SnowSurface = Color(0xFFFFFFFF)
val SnowSurfaceVariant = Color(0xFFECEEF4)
val SnowInk = Color(0xFF14161C)
val SnowMutedInk = Color(0xFF5A6072)
val SnowOutline = Color(0xFFD9DCE6)

// Neutral Dark Palette
val ObsidianBackground = Color(0xFF0B0C10)
val ObsidianSurface = Color(0xFF14161C)
val ObsidianSurfaceVariant = Color(0xFF1D2027)
val ObsidianInk = Color(0xFFF2F4F8)
val ObsidianMutedInk = Color(0xFFA3A9B8)
val ObsidianOutline = Color(0xFF2A2E38)

// Accent Swatches
val AccentOceanLight = Color(0xFF2F6BFF)
val AccentOceanDark = Color(0xFF7AA2FF)

val AccentAmethystLight = Color(0xFF7C3AED)
val AccentAmethystDark = Color(0xFFB48EFF)

val AccentMintLight = Color(0xFF0F8B6D)
val AccentMintDark = Color(0xFF4ED9B3)

val AccentRoseLight = Color(0xFFD92D7A)
val AccentRoseDark = Color(0xFFFF7EB6)

val AccentGraphiteLight = Color(0xFF3D4454)
val AccentGraphiteDark = Color(0xFFB5BCCB)

// Semantic Status Colors (never orange/brown/beige)
val SuccessLight = Color(0xFF15803D)
val SuccessDark = Color(0xFF4ADE80)
val ErrorLight = Color(0xFFB91C1C)
val ErrorContainerLight = Color(0xFFFEE2E2)
val OnErrorContainerLight = Color(0xFF7F1D1D)
val ErrorDark = Color(0xFFFCA5A5)
val ErrorContainerDark = Color(0xFF7F1D1D)
val OnErrorContainerDark = Color(0xFFFEE2E2)

fun accentSwatchPreviewColor(accent: AccentTheme, isDark: Boolean): Color = when (accent) {
    AccentTheme.OCEAN -> if (isDark) AccentOceanDark else AccentOceanLight
    AccentTheme.AMETHYST -> if (isDark) AccentAmethystDark else AccentAmethystLight
    AccentTheme.MINT -> if (isDark) AccentMintDark else AccentMintLight
    AccentTheme.ROSE -> if (isDark) AccentRoseDark else AccentRoseLight
    AccentTheme.GRAPHITE -> if (isDark) AccentGraphiteDark else AccentGraphiteLight
    AccentTheme.ARTWORK -> if (isDark) AccentOceanDark else AccentOceanLight
    AccentTheme.MATERIAL_YOU -> if (isDark) AccentOceanDark else AccentOceanLight
}
