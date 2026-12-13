package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.playback.PlaybackUiState
import com.example.ui.glass.LocalGlassConfig
import com.example.ui.glass.glass
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class NavTab(val labelRes: Int, val icon: ImageVector, val testTag: String) {
    HOME(R.string.nav_home, Icons.Rounded.Home, "nav_home"),
    LIBRARY(R.string.nav_library, Icons.Rounded.LibraryMusic, "nav_library"),
    SEARCH(R.string.nav_search, Icons.Rounded.Search, "nav_search")
}

@Composable
fun FloatingPillNavigationBar(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    onReselectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = NavTab.entries
    val film = MaterialTheme.colorScheme.surface
    val capsuleFilm = MaterialTheme.colorScheme.primaryContainer
    val reduceAnimations = LocalGlassConfig.current.reduceAnimations
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedTab.ordinal.toFloat()) }

    val capsulePosAnim = remember { Animatable(selectedTab.ordinal.toFloat()) }
    val scaleXAnim = remember { Animatable(1f) }
    val scaleYAnim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedTab, isDragging) {
        if (!isDragging) {
            val target = selectedTab.ordinal.toFloat()
            if (reduceAnimations) {
                capsulePosAnim.snapTo(target)
                scaleXAnim.snapTo(1f)
                scaleYAnim.snapTo(1f)
            } else {
                launch {
                    scaleXAnim.animateTo(1.10f, tween(90))
                    scaleXAnim.animateTo(0.96f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                    scaleXAnim.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
                }
                launch {
                    scaleYAnim.animateTo(1.07f, tween(90))
                    scaleYAnim.animateTo(0.94f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                    scaleYAnim.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
                }
                capsulePosAnim.animateTo(
                    target,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(68.dp)
            .glass(shape = CircleShape, film = film, interactive = true, live = true, enableLens = true)
            .onSizeChanged { barWidthPx = it.width.toFloat() }
            .pointerInput(tabs.size, isRtl) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        if (barWidthPx <= 0f) return@detectDragGesturesAfterLongPress
                        isDragging = true
                        val tabWidth = barWidthPx / tabs.size
                        val rawIdx = (offset.x / tabWidth).coerceIn(0f, (tabs.size - 1).toFloat())
                        dragFraction = if (isRtl) (tabs.size - 1) - rawIdx else rawIdx
                        scope.launch {
                            capsulePosAnim.snapTo(dragFraction)
                            scaleXAnim.animateTo(1.06f, spring())
                            scaleYAnim.animateTo(1.06f, spring())
                        }
                    },
                    onDrag = { change, _ ->
                        if (barWidthPx <= 0f) return@detectDragGesturesAfterLongPress
                        change.consume()
                        val tabWidth = barWidthPx / tabs.size
                        val rawIdx = (change.position.x / tabWidth).coerceIn(0f, (tabs.size - 1).toFloat())
                        dragFraction = if (isRtl) (tabs.size - 1) - rawIdx else rawIdx
                        scope.launch { capsulePosAnim.snapTo(dragFraction) }
                    },
                    onDragEnd = {
                        val chosenIndex = dragFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                        isDragging = false
                        val chosen = tabs[chosenIndex]
                        if (chosen == selectedTab) onReselectTab(chosen) else onSelectTab(chosen)
                    },
                    onDragCancel = {
                        isDragging = false
                    }
                )
            }
            .padding(6.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val slotWidth = maxWidth / tabs.size
            val slotWidthPx = with(density) { slotWidth.toPx() }
            val currentPos = if (isDragging) dragFraction else capsulePosAnim.value
            val offsetPx = if (isRtl) {
                ((tabs.size - 1 - currentPos) * slotWidthPx).roundToInt()
            } else {
                (currentPos * slotWidthPx).roundToInt()
            }

            // Sliding raised capsule (lightweight inner glass to avoid nested live backdrops)
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetPx, 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = scaleXAnim.value
                        scaleY = scaleYAnim.value
                    }
                    .glass(shape = CircleShape, film = capsuleFilm, interactive = false, live = false)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .testTag(tab.testTag)
                            .clickable {
                                if (isSelected) onReselectTab(tab) else onSelectTab(tab)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingMiniPlayer(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val film = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(64.dp)
            .testTag("mini_player_pill")
            .glass(shape = CircleShape, film = film, interactive = true, live = true, enableLens = true)
            .clip(CircleShape)
            .clickable(onClick = onOpenPlayer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MiniPlayerSpinningArtwork(
                artworkUri = track.artworkUri,
                title = track.title,
                isPlaying = playbackState.isPlaying
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("mini_player_play_pause")
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (playbackState.isPlaying) R.string.action_pause else R.string.action_play
                    ),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("mini_player_next")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next_track),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        MiniPlayerProgressBar(
            positionMsFlow = positionMsFlow,
            durationMs = playbackState.durationMs,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(3.dp)
        )
    }
}

@Composable
private fun MiniPlayerSpinningArtwork(
    artworkUri: String?,
    title: String,
    isPlaying: Boolean
) {
    val reduceAnimations = LocalGlassConfig.current.reduceAnimations
    if (isPlaying && !reduceAnimations) {
        val transition = rememberInfiniteTransition(label = "mini_art_spin")
        val angleState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart),
            label = "spin"
        )
        ArtworkImage(
            artworkUri = artworkUri,
            contentDescription = title,
            imageSizeDp = 44.dp,
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer { rotationZ = angleState.value },
            shape = CircleShape
        )
    } else {
        ArtworkImage(
            artworkUri = artworkUri,
            contentDescription = title,
            imageSizeDp = 44.dp,
            modifier = Modifier.size(44.dp),
            shape = CircleShape
        )
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val activeColor = MaterialTheme.colorScheme.primary
    val safeDuration = durationMs.coerceAtLeast(1L)

    Canvas(modifier = modifier) {
        val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        val y = size.height / 2f
        val stroke = size.height
        drawLine(
            color = trackColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        if (progress > 0f) {
            drawLine(
                color = activeColor,
                start = Offset(0f, y),
                end = Offset(size.width * progress, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun GlassNavigationRail(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    onReselectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val film = MaterialTheme.colorScheme.surface
    Column(
        modifier = modifier
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .width(88.dp)
            .fillMaxHeight()
            .glass(shape = RoundedCornerShape(30.dp), film = film, interactive = false, live = true, enableLens = false)
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "M",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        NavTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .then(
                        if (selected) {
                            Modifier.glass(
                                shape = RoundedCornerShape(18.dp),
                                film = MaterialTheme.colorScheme.primaryContainer,
                                interactive = false,
                                live = false
                            )
                        } else Modifier
                    )
                    .clickable {
                        if (selected) onReselectTab(tab) else onSelectTab(tab)
                    }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = stringResource(tab.labelRes),
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
