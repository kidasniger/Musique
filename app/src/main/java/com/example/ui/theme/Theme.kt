package com.example.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AccentTheme
import com.example.data.preferences.ThemeMode
import com.example.ui.components.rememberArtworkPaletteColors
import com.example.ui.glass.contrastRatio
import kotlin.math.abs

val MusicProShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalAccentTheme = compositionLocalOf { AccentTheme.OCEAN }
val LocalHighContrastText = compositionLocalOf { false }
val LocalReduceAnimations = compositionLocalOf { false }

fun buildColorScheme(
    accent: AccentTheme,
    isDark: Boolean,
    context: Context? = null,
    artworkAccent: Color? = null,
    highContrastText: Boolean = false
): ColorScheme {
    val bg = if (isDark) ObsidianBackground else SnowBackground
    val surface = if (isDark) ObsidianSurface else SnowSurface
    val surfaceVariant = if (isDark) ObsidianSurfaceVariant else SnowSurfaceVariant
    val ink = if (highContrastText) {
        if (isDark) Color.White else Color.Black
    } else {
        if (isDark) ObsidianInk else SnowInk
    }
    val mutedInk = if (highContrastText) {
        if (isDark) Color(0xFFE3E7F0) else Color(0xFF242834)
    } else {
        if (isDark) ObsidianMutedInk else SnowMutedInk
    }
    val outline = if (isDark) ObsidianOutline else SnowOutline

    if (accent == AccentTheme.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context != null) {
        val dyn = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        return dyn.copy(
            background = bg,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = mutedInk,
            outline = outline,
            outlineVariant = outline,
            error = if (isDark) ErrorDark else ErrorLight,
            errorContainer = if (isDark) ErrorContainerDark else ErrorContainerLight,
            onErrorContainer = if (isDark) OnErrorContainerDark else OnErrorContainerLight
        )
    }

    val rawPrimary = when (accent) {
        AccentTheme.OCEAN -> if (isDark) AccentOceanDark else AccentOceanLight
        AccentTheme.AMETHYST -> if (isDark) AccentAmethystDark else AccentAmethystLight
        AccentTheme.MINT -> if (isDark) AccentMintDark else AccentMintLight
        AccentTheme.ROSE -> if (isDark) AccentRoseDark else AccentRoseLight
        AccentTheme.GRAPHITE -> if (isDark) AccentGraphiteDark else AccentGraphiteLight
        AccentTheme.ARTWORK -> artworkAccent ?: if (isDark) AccentOceanDark else AccentOceanLight
        AccentTheme.MATERIAL_YOU -> if (isDark) AccentOceanDark else AccentOceanLight
    }

    val primary = ensureAaContrastAgainstSurface(rawPrimary, bg, isDark)
    val onPrimary = chooseContrastingForeground(primary, light = Color.White, dark = ObsidianBackground)
    val primaryContainer = if (isDark) {
        lerp(surface, primary, 0.28f)
    } else {
        lerp(surface, primary, 0.13f)
    }
    val onPrimaryContainer = ensureAaContrastAgainstSurface(
        foreground = if (isDark) lerp(primary, Color.White, 0.45f) else lerp(primary, ObsidianBackground, 0.45f),
        background = primaryContainer,
        isDark = isDark
    )

    val secondary = ensureAaContrastAgainstSurface(
        foreground = if (isDark) lerp(primary, ObsidianInk, 0.35f) else lerp(primary, SnowInk, 0.35f),
        background = bg,
        isDark = isDark
    )
    val onSecondary = chooseContrastingForeground(secondary, light = Color.White, dark = ObsidianBackground)
    val secondaryContainer = surfaceVariant
    val onSecondaryContainer = ink

    val tertiary = ensureAaContrastAgainstSurface(
        foreground = if (isDark) SuccessDark else SuccessLight,
        background = bg,
        isDark = isDark
    )
    val onTertiary = chooseContrastingForeground(tertiary, light = Color.White, dark = ObsidianBackground)

    return if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            background = bg,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = mutedInk,
            surfaceTint = primary,
            outline = outline,
            outlineVariant = outline,
            error = ErrorDark,
            onError = Color(0xFF450A0A),
            errorContainer = ErrorContainerDark,
            onErrorContainer = OnErrorContainerDark
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            background = bg,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = mutedInk,
            surfaceTint = primary,
            outline = outline,
            outlineVariant = outline,
            error = ErrorLight,
            onError = Color.White,
            errorContainer = ErrorContainerLight,
            onErrorContainer = OnErrorContainerLight
        )
    }
}

private fun chooseContrastingForeground(bg: Color, light: Color, dark: Color): Color {
    return if (contrastRatio(light, bg) >= contrastRatio(dark, bg)) light else dark
}

internal fun ensureAaContrastAgainstSurface(
    foreground: Color,
    background: Color,
    isDark: Boolean,
    minRatio: Float = 4.5f
): Color {
    if (contrastRatio(foreground, background) >= minRatio) return foreground
    val target = if (isDark) Color.White else ObsidianBackground
    var best = foreground
    for (step in 1..20) {
        val t = step / 20f
        val candidate = lerp(foreground, target, t)
        if (contrastRatio(candidate, background) >= minRatio) {
            best = candidate
            break
        }
        best = candidate
    }
    return best
}

@Composable
private fun animatedColorScheme(target: ColorScheme, animate: Boolean): ColorScheme {
    if (!animate) return target
    val spec = tween<Color>(durationMillis = 320)
    return target.copy(
        primary = animateColorAsState(target.primary, spec, label = "primary").value,
        onPrimary = animateColorAsState(target.onPrimary, spec, label = "onPrimary").value,
        primaryContainer = animateColorAsState(target.primaryContainer, spec, label = "primaryContainer").value,
        onPrimaryContainer = animateColorAsState(target.onPrimaryContainer, spec, label = "onPrimaryContainer").value,
        secondary = animateColorAsState(target.secondary, spec, label = "secondary").value,
        onSecondary = animateColorAsState(target.onSecondary, spec, label = "onSecondary").value,
        background = animateColorAsState(target.background, spec, label = "background").value,
        onBackground = animateColorAsState(target.onBackground, spec, label = "onBackground").value,
        surface = animateColorAsState(target.surface, spec, label = "surface").value,
        onSurface = animateColorAsState(target.onSurface, spec, label = "onSurface").value,
        surfaceVariant = animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant").value,
        onSurfaceVariant = animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant").value,
        outline = animateColorAsState(target.outline, spec, label = "outline").value
    )
}

@Composable
fun MusicProTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentTheme: AccentTheme = AccentTheme.OCEAN,
    highContrastText: Boolean = false,
    reduceAnimations: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val targetScheme = remember(accentTheme, isDark, highContrastText) {
        buildColorScheme(
            accent = accentTheme,
            isDark = isDark,
            context = context,
            artworkAccent = null,
            highContrastText = highContrastText
        )
    }
    val colorScheme = animatedColorScheme(targetScheme, animate = !reduceAnimations)
    val typography = buildMusicProTypography(highContrastText)

    CompositionLocalProvider(
        LocalIsDarkTheme provides isDark,
        LocalAccentTheme provides accentTheme,
        LocalHighContrastText provides highContrastText,
        LocalReduceAnimations provides reduceAnimations
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = MusicProShapes,
            content = content
        )
    }
}

@Composable
fun MusicProArtworkAccentScope(
    artworkUri: String?,
    content: @Composable () -> Unit
) {
    val accentTheme = LocalAccentTheme.current
    if (accentTheme != AccentTheme.ARTWORK) {
        content()
        return
    }

    val isDark = LocalIsDarkTheme.current
    val highContrast = LocalHighContrastText.current
    val reduceAnimations = LocalReduceAnimations.current
    val context = LocalContext.current

    val (extractedColor, _) = rememberArtworkPaletteColors(artworkUri)
    val extracted = extractedColor.takeIf { !artworkUri.isNullOrBlank() }
    // Avoid picking near-grey/near-black neutral fallbacks if artwork extraction fails or returns muted slate
    val validArtworkAccent = extracted?.takeIf { c ->
        val maxC = maxOf(c.red, c.green, c.blue)
        val minC = minOf(c.red, c.green, c.blue)
        abs(maxC - minC) > 0.08f
    }

    val targetScheme = remember(validArtworkAccent, isDark, highContrast) {
        buildColorScheme(
            accent = AccentTheme.ARTWORK,
            isDark = isDark,
            context = context,
            artworkAccent = validArtworkAccent,
            highContrastText = highContrast
        )
    }
    val animated = animatedColorScheme(targetScheme, animate = !reduceAnimations)

    MaterialTheme(
        colorScheme = animated,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content
    )
}
