package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Track
import com.example.ui.components.ArtworkImage
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.OfflineBanner
import com.example.ui.components.TrackRowItem
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.glass.glass
import com.example.ui.viewmodel.HomeFeed
import com.example.ui.viewmodel.LocalMix
import java.util.Calendar

@Composable
fun HomeScreen(
    feed: HomeFeed,
    allTracks: List<Track>,
    currentTrackId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    isOnline: Boolean,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    scrollToTopTrigger: Int,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onRetryNetwork: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShuffleAll: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenLyrics: () -> Unit,
    onGenerateWhisperLyrics: (Track) -> Unit,
    onShareCard: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greetingRes = when (hour) {
        in 5..11 -> R.string.greeting_morning
        in 12..17 -> R.string.greeting_afternoon
        else -> R.string.greeting_evening
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "home_header", contentType = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(greetingRes),
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassCircleIconButton(
                                onClick = onOpenStats,
                                icon = Icons.Rounded.BarChart,
                                contentDescription = stringResource(R.string.nav_stats),
                                testTag = "home_stats_button"
                            )
                            GlassCircleIconButton(
                                onClick = onOpenEqualizer,
                                icon = Icons.Rounded.Equalizer,
                                contentDescription = stringResource(R.string.nav_equalizer),
                                testTag = "home_eq_button"
                            )
                            GlassCircleIconButton(
                                onClick = onOpenSettings,
                                icon = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.nav_settings),
                                testTag = "home_settings_button"
                            )
                        }
                    }

                    if (!isOnline) {
                        Spacer(Modifier.height(10.dp))
                        OfflineBanner(onRetry = onRetryNetwork)
                    }

                    Spacer(Modifier.height(16.dp))

                    // Quick Action Pills
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            QuickActionChip(
                                label = stringResource(R.string.action_shuffle_all),
                                icon = Icons.Rounded.Shuffle,
                                onClick = onShuffleAll,
                                highlighted = true
                            )
                        }
                        item {
                            QuickActionChip(
                                label = stringResource(R.string.nav_equalizer),
                                icon = Icons.Rounded.GraphicEq,
                                onClick = onOpenEqualizer
                            )
                        }
                        item {
                            QuickActionChip(
                                label = stringResource(R.string.nav_stats),
                                icon = Icons.Rounded.BarChart,
                                onClick = onOpenStats
                            )
                        }
                        item {
                            QuickActionChip(
                                label = stringResource(R.string.action_rescan),
                                icon = Icons.Rounded.Refresh,
                                onClick = onRescan
                            )
                        }
                    }
                }
            }

            if (allTracks.isEmpty()) {
                item(key = "home_empty", contentType = "empty") {
                    EmptyLibraryCard(
                        hasPermission = hasAudioPermission,
                        isScanning = isScanning,
                        onRequestPermission = onRequestPermission,
                        onRescan = onRescan
                    )
                }
            } else {
                if (feed.mixes.isNotEmpty()) {
                    item(key = "home_mixes", contentType = "mix_section") {
                        SectionHeader(title = stringResource(R.string.home_section_mixes))
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                items = feed.mixes,
                                key = { it.id },
                                contentType = { "mix_card" }
                            ) { mix ->
                                MixCard(
                                    mix = mix,
                                    onClick = {
                                        if (mix.tracks.isNotEmpty()) {
                                            onPlayTrack(mix.tracks.first(), mix.tracks)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (feed.recentTracks.isNotEmpty()) {
                    item(key = "home_recent", contentType = "recent_section") {
                        SectionHeader(title = stringResource(R.string.home_section_recent))
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                items = feed.recentTracks.take(12),
                                key = { "rec_${it.id}" },
                                contentType = { "square_card" }
                            ) { track ->
                                TrackSquareCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, feed.recentTracks) }
                                )
                            }
                        }
                    }
                }

                if (feed.favoriteTracks.isNotEmpty()) {
                    item(key = "home_favorites", contentType = "favorites_section") {
                        SectionHeader(title = stringResource(R.string.home_section_favorites))
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                items = feed.favoriteTracks.take(12),
                                key = { "fav_${it.id}" },
                                contentType = { "square_card" }
                            ) { track ->
                                TrackSquareCard(
                                    track = track,
                                    badgeIcon = Icons.Rounded.Favorite,
                                    onClick = { onPlayTrack(track, feed.favoriteTracks) }
                                )
                            }
                        }
                    }
                }

                if (feed.mostPlayedTracks.isNotEmpty()) {
                    item(key = "home_most_played_header", contentType = "section_header") {
                        SectionHeader(title = stringResource(R.string.home_section_most_played))
                    }
                    items(
                        items = feed.mostPlayedTracks.take(6),
                        key = { "top_${it.id}" },
                        contentType = { "track_row" }
                    ) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            onClick = { onPlayTrack(track, feed.mostPlayedTracks) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onViewAlbum = { onOpenAlbum(track.albumId) },
                            onViewArtist = { onOpenArtist(track.artist) },
                            onOpenLyrics = {
                                onPlayTrack(track, feed.mostPlayedTracks)
                                onOpenLyrics()
                            },
                            onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                            onShareCard = { onShareCard(track) }
                        )
                    }
                }

                if (feed.suggestions.isNotEmpty()) {
                    item(key = "home_suggestions_header", contentType = "section_header") {
                        SectionHeader(title = stringResource(R.string.home_section_suggestions))
                    }
                    items(
                        items = feed.suggestions.take(8),
                        key = { "sug_${it.id}" },
                        contentType = { "track_row" }
                    ) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            onClick = { onPlayTrack(track, feed.suggestions) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onViewAlbum = { onOpenAlbum(track.albumId) },
                            onViewArtist = { onOpenArtist(track.artist) },
                            onOpenLyrics = {
                                onPlayTrack(track, feed.suggestions)
                                onOpenLyrics()
                            },
                            onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                            onShareCard = { onShareCard(track) }
                        )
                    }
                }
            }
        }

        TopProgressiveBlurStrip(
            height = 44.dp,
            backgroundColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = 20.dp)
    )
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    val film = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    Row(
        modifier = Modifier
            .height(48.dp)
            .glass(shape = CircleShape, film = film)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TrackSquareCard(
    track: Track,
    onClick: () -> Unit,
    badgeIcon: ImageVector? = null
) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Box {
            ArtworkImage(
                artworkUri = track.artworkUri,
                contentDescription = track.title,
                imageSizeDp = 148.dp,
                modifier = Modifier.size(148.dp),
                shape = RoundedCornerShape(22.dp)
            )
            if (badgeIcon != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MixCard(
    mix: LocalMix,
    onClick: () -> Unit
) {
    val mixTitle = when {
        mix.titleKey == "discovery" -> stringResource(R.string.mix_discovery)
        mix.titleKey == "favorites" -> stringResource(R.string.mix_favorites)
        mix.titleKey == "deep_listen" -> stringResource(R.string.mix_deep_listen)
        mix.titleKey.startsWith("artist_focus:") ->
            stringResource(R.string.mix_artist_focus, mix.titleKey.substringAfter(":"))
        else -> mix.titleKey
    }
    Box(
        modifier = Modifier
            .width(210.dp)
            .height(126.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            )
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column {
                Text(
                    text = mixTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(R.string.tracks_count, mix.tracks.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun EmptyLibraryCard(
    hasPermission: Boolean,
    isScanning: Boolean,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_music_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(
                if (hasPermission) R.string.library_empty_title else R.string.permission_needed_title
            ),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (hasPermission) R.string.library_empty_desc else R.string.permission_needed_desc
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = if (hasPermission) onRescan else onRequestPermission,
            enabled = !isScanning,
            shape = CircleShape,
            modifier = Modifier.testTag("empty_library_rescan_button")
        ) {
            Text(
                text = stringResource(
                    when {
                        !hasPermission -> R.string.action_grant_audio_permission
                        isScanning -> R.string.library_scanning
                        else -> R.string.action_rescan
                    }
                )
            )
        }
    }
}
