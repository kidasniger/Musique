package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.preferences.PlayerLayout
import com.example.playback.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkImage
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.rememberArtworkPaletteColors
import com.example.ui.glass.LocalBackdrop
import com.example.ui.glass.LocalGlassConfig
import com.example.ui.glass.glass
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.TimeFormatter
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.StateFlow

@Composable
fun PlayerScreen(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    playerLayout: PlayerLayout,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onRefreshAudioOutput: () -> Unit,
    onSelectLayout: (PlayerLayout) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onShareCard: () -> Unit
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack
    val (dominantColor, mutedColor) = rememberArtworkPaletteColors(track?.artworkUri)
    val backdrop = rememberLayerBackdrop()
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Backdrop source layer: heavily blurred downsampled artwork + Palette gradient
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isDark = LocalIsDarkTheme.current
            if (!track?.artworkUri.isNullOrBlank()) {
                val bgReq = remember(track?.artworkUri) {
                    ImageRequest.Builder(context)
                        .data(track?.artworkUri)
                        .size(192, 192)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = bgReq,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(64.dp)
                        .graphicsLayer { alpha = if (isDark) 0.45f else 0.28f }
                )
            }
            val bgColor = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to if (isDark) dominantColor.copy(alpha = 0.28f) else bgColor.copy(alpha = 0.64f),
                            0.45f to if (isDark) mutedColor.copy(alpha = 0.56f) else bgColor.copy(alpha = 0.80f),
                            1f to bgColor.copy(alpha = 0.96f)
                        )
                    )
            )
        }

        // Foreground Glass UI
        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                val isLandscapeOrWide = maxWidth >= 660.dp && maxWidth > maxHeight * 1.05f

                if (isLandscapeOrWide) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PlayerTopBar(
                            audioOutput = playbackState.audioOutputLabel,
                            playerLayout = playerLayout,
                            onBack = onBack,
                            onSelectLayout = onSelectLayout,
                            onAudioOutputClick = {
                                onRefreshAudioOutput()
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                            onShareCard = onShareCard
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                PlayerVisualCenterpiece(
                                    artworkUri = track?.artworkUri,
                                    title = track?.title ?: "",
                                    artist = track?.artist ?: "",
                                    album = track?.album ?: "",
                                    isPlaying = playbackState.isPlaying,
                                    layout = playerLayout,
                                    accent = dominantColor
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                PlayerTrackMetadata(track?.title, track?.artist, track?.album)
                                Spacer(Modifier.height(16.dp))
                                PlayerProgressSection(
                                    positionMsFlow = positionMsFlow,
                                    durationMs = playbackState.durationMs,
                                    onSeekTo = onSeekTo
                                )
                                Spacer(Modifier.height(18.dp))
                                PlayerPrimaryControls(
                                    playbackState = playbackState,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSeekBy = onSeekBy,
                                    onPrevious = onPrevious,
                                    onNext = onNext,
                                    onToggleShuffle = onToggleShuffle,
                                    onCycleRepeat = onCycleRepeat
                                )
                                Spacer(Modifier.height(14.dp))
                                PlayerSecondaryGlassBar(
                                    isFavorite = isFavorite,
                                    sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                                    onToggleFavorite = onToggleFavorite,
                                    onOpenLyrics = onOpenLyrics,
                                    onOpenQueue = onOpenQueue,
                                    onOpenEqualizer = onOpenEqualizer,
                                    onOpenSleepTimer = { showSleepTimerDialog = true }
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlayerTopBar(
                            audioOutput = playbackState.audioOutputLabel,
                            playerLayout = playerLayout,
                            onBack = onBack,
                            onSelectLayout = onSelectLayout,
                            onAudioOutputClick = {
                                onRefreshAudioOutput()
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                            onShareCard = onShareCard
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            PlayerVisualCenterpiece(
                                artworkUri = track?.artworkUri,
                                title = track?.title ?: "",
                                artist = track?.artist ?: "",
                                album = track?.album ?: "",
                                isPlaying = playbackState.isPlaying,
                                layout = playerLayout,
                                accent = dominantColor
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (playerLayout != PlayerLayout.MINIMAL) {
                                PlayerTrackMetadata(track?.title, track?.artist, track?.album)
                                Spacer(Modifier.height(18.dp))
                            }

                            PlayerProgressSection(
                                positionMsFlow = positionMsFlow,
                                durationMs = playbackState.durationMs,
                                onSeekTo = onSeekTo
                            )

                            Spacer(Modifier.height(18.dp))

                            PlayerPrimaryControls(
                                playbackState = playbackState,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeekBy = onSeekBy,
                                onPrevious = onPrevious,
                                onNext = onNext,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat
                            )

                            Spacer(Modifier.height(18.dp))

                            PlayerSecondaryGlassBar(
                                isFavorite = isFavorite,
                                sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                                onToggleFavorite = onToggleFavorite,
                                onOpenLyrics = onOpenLyrics,
                                onOpenQueue = onOpenQueue,
                                onOpenEqualizer = onOpenEqualizer,
                                onOpenSleepTimer = { showSleepTimerDialog = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSleepTimerDialog) {
        val options = listOf(null, 10, 15, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text(stringResource(R.string.player_sleep_timer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { mins ->
                        val label = if (mins == null) {
                            stringResource(R.string.sleep_timer_off)
                        } else {
                            stringResource(R.string.sleep_timer_minutes, mins)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSetSleepTimer(mins)
                                    showSleepTimerDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun PlayerTopBar(
    audioOutput: String,
    playerLayout: PlayerLayout,
    onBack: () -> Unit,
    onSelectLayout: (PlayerLayout) -> Unit,
    onAudioOutputClick: () -> Unit,
    onShareCard: () -> Unit
) {
    val film = MaterialTheme.colorScheme.surface
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        GlassCircleIconButton(
            onClick = onBack,
            icon = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.cd_back),
            testTag = "player_close_button"
        )

        Row(
            modifier = Modifier
                .glass(shape = CircleShape, film = film, live = false)
                .clip(CircleShape)
                .clickable(onClick = onAudioOutputClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Speaker,
                contentDescription = stringResource(R.string.player_audio_output),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = audioOutput,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val nextLayout = when (playerLayout) {
                PlayerLayout.ARTWORK -> PlayerLayout.VINYL
                PlayerLayout.VINYL -> PlayerLayout.MINIMAL
                PlayerLayout.MINIMAL -> PlayerLayout.ARTWORK
            }
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .glass(shape = CircleShape, film = film, live = false)
                    .clip(CircleShape)
                    .clickable { onSelectLayout(nextLayout) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                val layoutLabel = when (playerLayout) {
                    PlayerLayout.ARTWORK -> stringResource(R.string.layout_artwork)
                    PlayerLayout.VINYL -> stringResource(R.string.layout_vinyl)
                    PlayerLayout.MINIMAL -> stringResource(R.string.layout_minimal)
                }
                Text(layoutLabel, style = MaterialTheme.typography.labelMedium)
            }

            GlassCircleIconButton(
                onClick = onShareCard,
                icon = Icons.Rounded.Share,
                contentDescription = stringResource(R.string.action_share_card),
                testTag = "player_share_button"
            )
        }
    }
}

@Composable
private fun PlayerVisualCenterpiece(
    artworkUri: String?,
    title: String,
    artist: String,
    album: String,
    isPlaying: Boolean,
    layout: PlayerLayout,
    accent: Color
) {
    val reduceAnimations = LocalGlassConfig.current.reduceAnimations
    when (layout) {
        PlayerLayout.ARTWORK -> {
            ArtworkImage(
                artworkUri = artworkUri,
                contentDescription = title,
                imageSizeDp = 288.dp,
                crossfade = true,
                modifier = Modifier
                    .size(288.dp)
                    .graphicsLayer {
                        shadowElevation = 24f
                    },
                shape = RoundedCornerShape(34.dp)
            )
        }
        PlayerLayout.VINYL -> {
            VinylSpinDisc(
                artworkUri = artworkUri,
                title = title,
                isPlaying = isPlaying && !reduceAnimations
            )
        }
        PlayerLayout.MINIMAL -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glass(shape = RoundedCornerShape(32.dp), film = MaterialTheme.colorScheme.surface, live = false)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedEqualizerBars(isPlaying = isPlaying, barColor = accent)
                Text(
                    text = title.ifBlank { stringResource(R.string.player_no_track) },
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (album.isNotBlank()) {
                    Text(
                        text = album,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun VinylSpinDisc(
    artworkUri: String?,
    title: String,
    isPlaying: Boolean
) {
    val spinState = if (isPlaying) {
        val inf = rememberInfiniteTransition(label = "vinyl_spin")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
            label = "vinyl_deg"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Box(
        modifier = Modifier.size(288.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = spinState.value }
        ) {
            drawCircle(color = Color(0xFF14161C))
            val grooves = listOf(0.92f, 0.84f, 0.76f, 0.68f, 0.60f)
            grooves.forEach { ratio ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = (size.minDimension / 2f) * ratio,
                    style = Stroke(width = 2f)
                )
            }
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.14f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent
                    )
                )
            )
        }
        ArtworkImage(
            artworkUri = artworkUri,
            contentDescription = title,
            imageSizeDp = 134.dp,
            crossfade = true,
            modifier = Modifier
                .size(134.dp)
                .graphicsLayer { rotationZ = spinState.value },
            shape = CircleShape
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
        )
    }
}

@Composable
fun PlayerProgressSection(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    InteractiveThinProgressBar(
        positionMs = positionMs,
        durationMs = durationMs,
        onSeekTo = onSeekTo,
        modifier = modifier
    )
}

@Composable
private fun PlayerTrackMetadata(title: String?, artist: String?, album: String?) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title ?: stringResource(R.string.player_no_track),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = listOfNotNull(artist, album).filter { it.isNotBlank() }.joinToString(" • "),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun InteractiveThinProgressBar(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val currentFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val displayedMs = if (isDragging) {
        (dragFraction * safeDuration).toLong()
    } else {
        positionMs
    }

    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag("player_progress_bar")
                .pointerInput(safeDuration, isRtl) {
                    detectTapGestures { offset ->
                        val raw = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val frac = if (isRtl) 1f - raw else raw
                        onSeekTo((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration, isRtl) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val raw = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragFraction = if (isRtl) 1f - raw else raw
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val raw = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragFraction = if (isRtl) 1f - raw else raw
                        },
                        onDragEnd = {
                            onSeekTo((dragFraction * safeDuration).toLong())
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isDragging) 6.dp else 4.dp)
            ) {
                val h = size.height
                val w = size.width
                val y = h / 2f
                drawLine(
                    color = trackColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = h
                )
                val fillEnd = if (isRtl) w * (1f - currentFraction) else w * currentFraction
                val startX = if (isRtl) w else 0f
                drawLine(
                    color = activeColor,
                    start = Offset(startX, y),
                    end = Offset(fillEnd, y),
                    strokeWidth = h
                )
                drawCircle(
                    color = activeColor,
                    radius = if (isDragging) 9.dp.toPx() else 6.dp.toPx(),
                    center = Offset(fillEnd, y)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = TimeFormatter.formatDuration(displayedMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = TimeFormatter.formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlayerPrimaryControls(
    playbackState: PlaybackUiState,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val film = MaterialTheme.colorScheme.surface
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        IconButton(
            onClick = onToggleShuffle,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.action_shuffle),
                tint = if (playbackState.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = { onSeekBy(-10_000L) },
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = stringResource(R.string.cd_rewind_10s)
            )
        }

        IconButton(
            onClick = onPrevious,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(R.string.cd_prev_track),
                modifier = Modifier.size(32.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(72.dp)
                .testTag("player_play_pause_button")
                .glass(shape = CircleShape, film = MaterialTheme.colorScheme.primaryContainer, live = false)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(
                    if (playbackState.isPlaying) R.string.action_pause else R.string.action_play
                ),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            )
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.cd_next_track),
                modifier = Modifier.size(32.dp)
            )
        }

        IconButton(
            onClick = { onSeekBy(10_000L) },
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.Forward10,
                contentDescription = stringResource(R.string.cd_forward_10s)
            )
        }

        IconButton(
            onClick = onCycleRepeat,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            val icon = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                Icons.Rounded.RepeatOne
            } else {
                Icons.Rounded.Repeat
            }
            val active = playbackState.repeatMode != Player.REPEAT_MODE_OFF
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.cd_repeat),
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlayerSecondaryGlassBar(
    isFavorite: Boolean,
    sleepTimerRemainingMs: Long?,
    onToggleFavorite: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit
) {
    val film = MaterialTheme.colorScheme.surface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(shape = CircleShape, film = film, live = true, enableLens = false)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onToggleFavorite, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = stringResource(R.string.cd_toggle_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
        IconButton(
            onClick = onOpenLyrics,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("player_lyrics_button")
        ) {
            Icon(Icons.Rounded.Lyrics, contentDescription = stringResource(R.string.action_lyrics))
        }
        IconButton(
            onClick = onOpenQueue,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("player_queue_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = stringResource(R.string.nav_queue))
        }
        IconButton(
            onClick = onOpenEqualizer,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("player_eq_button")
        ) {
            Icon(Icons.Rounded.Equalizer, contentDescription = stringResource(R.string.nav_equalizer))
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onOpenSleepTimer)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = stringResource(R.string.player_sleep_timer),
                tint = if (sleepTimerRemainingMs != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            if (sleepTimerRemainingMs != null) {
                Text(
                    text = TimeFormatter.formatDuration(sleepTimerRemainingMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
