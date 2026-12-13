package com.example.ui.glass

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.preferences.GlassStyle
import com.example.data.preferences.UserPreferences
import com.example.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import kotlin.math.pow

@Immutable
data class GlassConfig(
    val style: GlassStyle = GlassStyle.LIQUID,
    val blurDp: Float = 18f,
    val veilMultiplier: Float = 1.0f,
    val refractionEnabled: Boolean = true,
    val liteMode: Boolean = false,
    val reduceTransparency: Boolean = false,
    val highContrastText: Boolean = false,
    val reduceAnimations: Boolean = false
) {
    companion object {
        fun fromPreferences(prefs: UserPreferences, reduceAnimations: Boolean): GlassConfig = GlassConfig(
            style = prefs.glassStyle,
            blurDp = prefs.glassBlurDp,
            veilMultiplier = prefs.glassVeilOpacity,
            refractionEnabled = prefs.glassRefractionEnabled,
            liteMode = prefs.glassLiteMode,
            reduceTransparency = prefs.reduceTransparency,
            highContrastText = prefs.highContrastText,
            reduceAnimations = reduceAnimations
        )
    }
}

val LocalBackdrop = compositionLocalOf<LayerBackdrop?> { null }
val LocalHazeState = compositionLocalOf<HazeState?> { null }
val LocalGlassConfig = compositionLocalOf { GlassConfig() }

fun areSystemAnimationsEnabled(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
    return runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
}

fun ensureWcagGlassFilm(
    film: Color,
    isDark: Boolean,
    veilMultiplier: Float,
    highContrastText: Boolean
): Color {
    val baseAlpha = (if (isDark) 0.05f else 0.20f) * veilMultiplier
    val targetAlpha = if (highContrastText) {
        (baseAlpha + 0.38f).coerceIn(0.45f, 0.88f)
    } else {
        val textColor = if (isDark) Color(0xFFF2F4F8) else Color(0xFF14161C)
        val estimatedBg = if (isDark) Color(0xFF0B0C10) else Color(0xFFF5F6FA)
        val blended = compositeOver(film.copy(alpha = baseAlpha.coerceIn(0.05f, 0.92f)), estimatedBg)
        val ratio = contrastRatio(textColor, blended)
        if (ratio >= 4.5f) {
            baseAlpha.coerceIn(0.05f, 0.85f)
        } else {
            (baseAlpha + 0.22f).coerceIn(0.28f, 0.88f)
        }
    }
    return film.copy(alpha = targetAlpha)
}

private fun compositeOver(fg: Color, bg: Color): Color {
    val a = fg.alpha.coerceIn(0f, 1f)
    val inv = 1f - a
    return Color(
        red = (fg.red.coerceIn(0f, 1f) * a + bg.red.coerceIn(0f, 1f) * inv).coerceIn(0f, 1f),
        green = (fg.green.coerceIn(0f, 1f) * a + bg.green.coerceIn(0f, 1f) * inv).coerceIn(0f, 1f),
        blue = (fg.blue.coerceIn(0f, 1f) * a + bg.blue.coerceIn(0f, 1f) * inv).coerceIn(0f, 1f),
        alpha = 1f
    )
}

private fun relativeLuminance(color: Color): Float {
    fun channel(c: Float): Float {
        val clamped = c.coerceIn(0f, 1f)
        return if (clamped <= 0.03928f) clamped / 12.92f else ((clamped + 0.055f) / 1.055f).pow(2.4f)
    }
    return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
}

fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    if (!l1.isFinite() || !l2.isFinite()) return 1f
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Glass surface modifier budgeted for 60fps performance:
 * - [live] = false (default) uses a lightweight translucent/bordered surface with zero backdrop RenderNodes.
 * - [live] = true enables live Backdrop blur (max 3 simultaneous per screen: nav bar, mini-player, 1 floating bar).
 * - [enableLens] = true enables optical lens refraction (reserved strictly for pill navigation bar & mini-player).
 */
fun Modifier.glass(
    shape: Shape,
    film: Color,
    interactive: Boolean = true,
    overrideBackdrop: Backdrop? = null,
    live: Boolean = false,
    enableLens: Boolean = false
): Modifier = composed {
    val backdrop = overrideBackdrop ?: LocalBackdrop.current
    val config = LocalGlassConfig.current
    val isDark = LocalIsDarkTheme.current

    val effectiveFilm = ensureWcagGlassFilm(
        film = film,
        isDark = isDark,
        veilMultiplier = config.veilMultiplier,
        highContrastText = config.highContrastText
    )

    val borderBrush = if (isDark) {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.40f),
            0.45f to Color.White.copy(alpha = 0.14f),
            1f to Color.White.copy(alpha = 0.28f)
        )
    } else {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.84f),
            0.45f to Color.White.copy(alpha = 0.28f),
            1f to Color.White.copy(alpha = 0.62f)
        )
    }

    val useTouchEffects = interactive && !config.reduceAnimations && !config.liteMode
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var touchOffset by remember { mutableStateOf<Offset?>(null) }
    var originX by remember { mutableFloatStateOf(0.5f) }
    var originY by remember { mutableFloatStateOf(0.5f) }
    val scaleAnim = remember { Animatable(1f) }
    val glowAlphaAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val touchModifier = if (useTouchEffects) {
        Modifier
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull()
                        when (event.type) {
                            PointerEventType.Press -> {
                                if (change != null && boxSize.width > 0 && boxSize.height > 0) {
                                    touchOffset = change.position
                                    val nx = (change.position.x / boxSize.width).coerceIn(0f, 1f)
                                    val ny = (change.position.y / boxSize.height).coerceIn(0f, 1f)
                                    originX = (1f - nx).coerceIn(0.15f, 0.85f)
                                    originY = (1f - ny).coerceIn(0.15f, 0.85f)
                                    scope.launch {
                                        scaleAnim.animateTo(
                                            1.035f,
                                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                    scope.launch { glowAlphaAnim.animateTo(1f, spring()) }
                                }
                            }
                            PointerEventType.Move -> {
                                if (change != null && change.pressed) {
                                    touchOffset = change.position
                                }
                            }
                            PointerEventType.Release, PointerEventType.Exit -> {
                                scope.launch {
                                    scaleAnim.animateTo(
                                        1f,
                                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                                scope.launch { glowAlphaAnim.animateTo(0f, spring()) }
                            }
                        }
                    }
                }
            }
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                transformOrigin = TransformOrigin(originX, originY)
            }
    } else {
        Modifier
    }

    val glowModifier = if (useTouchEffects) {
        Modifier.drawWithContent {
            drawContent()
            val pos = touchOffset
            val alpha = glowAlphaAnim.value
            if (pos != null && alpha > 0.01f) {
                val radius = (size.maxDimension * 0.55f).coerceAtLeast(80f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (if (isDark) 0.14f else 0.24f) * alpha),
                            Color.Transparent
                        ),
                        center = pos,
                        radius = radius
                    ),
                    radius = radius,
                    center = pos
                )
            }
        }
    } else {
        Modifier
    }

    val useLightweightSurface = !live ||
        backdrop == null ||
        config.reduceTransparency ||
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S

    val surfaceModifier = if (useLightweightSurface) {
        val alpha = when {
            config.reduceTransparency -> 0.96f
            config.highContrastText -> 0.94f
            isDark -> 0.80f
            else -> 0.86f
        }
        val surfaceColor = film.copy(alpha = alpha)
        val fallbackBorder = if (isDark) Color(0x3DFFFFFF) else Color(0x80FFFFFF)
        Modifier
            .clip(shape)
            .background(surfaceColor)
            .border(0.9.dp, fallbackBorder, shape)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val applyLens = enableLens && !config.liteMode &&
            config.style == GlassStyle.LIQUID && config.refractionEnabled
        val effectiveBlurDp = (if (config.liteMode) minOf(config.blurDp, 10f) else config.blurDp).coerceIn(1f, 32f)
        val blurPx = effectiveBlurDp.dp
        Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    if (size.minDimension > 2f) {
                        vibrancy()
                        val rawPx = blurPx.toPx()
                        val safeBlur = if (rawPx.isFinite()) rawPx.coerceAtLeast(1f) else 16f
                        blur(safeBlur)
                        if (applyLens) {
                            val d = minOf(26.dp.toPx(), size.minDimension * 0.40f).coerceAtLeast(1f)
                            if (d.isFinite()) {
                                lens(
                                    refractionHeight = d,
                                    refractionAmount = d * 1.8f,
                                    depthEffect = true,
                                    chromaticAberration = false
                                )
                            }
                        }
                    }
                },
                highlight = { Highlight.Default },
                shadow = { Shadow.Default },
                innerShadow = if (config.liteMode) null else {
                    { InnerShadow.Default }
                },
                onDrawSurface = {
                    drawRect(effectiveFilm)
                    val topLight = if (isDark) 0.10f else 0.18f
                    drawRect(
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = topLight),
                            0.5f to Color.Transparent
                        )
                    )
                    val bottomLight = if (isDark) 0.04f else 0.09f
                    drawRect(
                        Brush.verticalGradient(
                            0.65f to Color.Transparent,
                            1.0f to Color.White.copy(alpha = bottomLight)
                        )
                    )
                }
            )
            .border(1.dp, borderBrush, shape)
    } else {
        val blurPx = maxOf(if (config.liteMode) 12f else config.blurDp, 16f).coerceIn(1f, 32f).dp
        Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    if (size.minDimension > 2f) {
                        colorControls(saturation = 1.8f)
                        val rawPx = blurPx.toPx()
                        blur(if (rawPx.isFinite()) rawPx.coerceAtLeast(1f) else 16f)
                    }
                },
                highlight = { Highlight.Default },
                shadow = { Shadow.Default },
                onDrawSurface = {
                    drawRect(effectiveFilm)
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.08f else 0.16f),
                            0.5f to Color.Transparent
                        )
                    )
                }
            )
            .border(1.dp, borderBrush, shape)
    }

    this
        .then(touchModifier)
        .then(surfaceModifier)
        .then(glowModifier)
}

@Composable
fun GlassContainer(
    shape: Shape,
    film: Color,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    live: Boolean = false,
    enableLens: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.glass(
            shape = shape,
            film = film,
            interactive = interactive,
            live = live,
            enableLens = enableLens
        ),
        content = content
    )
}

@Composable
fun TopProgressiveBlurStrip(
    height: Dp,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    val hazeState = LocalHazeState.current
    val config = LocalGlassConfig.current
    if (hazeState != null && !config.reduceTransparency && !config.liteMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .hazeEffect(
                    state = hazeState,
                    style = HazeDefaults.style(
                        backgroundColor = backgroundColor,
                        blurRadius = config.blurDp.dp
                    )
                ) {
                    progressive = HazeProgressive.verticalGradient(
                        startIntensity = 1f,
                        endIntensity = 0f
                    )
                }
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .background(
                    Brush.verticalGradient(
                        0f to backgroundColor.copy(alpha = 0.94f),
                        0.65f to backgroundColor.copy(alpha = 0.65f),
                        1f to Color.Transparent
                    )
                )
        )
    }
}
