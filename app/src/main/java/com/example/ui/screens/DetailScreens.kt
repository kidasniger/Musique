package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AlbumSummary
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.ArtworkImage
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.TrackRowItem
import com.example.ui.components.rememberArtworkPaletteColors
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.util.TimeFormatter

@Composable
fun AlbumDetailScreen(
    album: AlbumSummary?,
    tracks: List<Track>,
    currentTrackId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenLyrics: () -> Unit,
    onGenerateWhisperLyrics: (Track) -> Unit,
    onShareCard: (Track) -> Unit,
    bottomContentPadding: Dp
) {
    val artUri = album?.artworkUri ?: tracks.firstOrNull()?.artworkUri
    val (accent, _) = rememberArtworkPaletteColors(artUri)
    val title = album?.title ?: tracks.firstOrNull()?.album ?: stringResource(R.string.library_tab_albums)
    val artist = album?.artist ?: tracks.firstOrNull()?.artist ?: ""
    val totalDuration = tracks.sumOf { it.durationMs }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 700.dp
        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(modifier = Modifier.width(320.dp)) {
                    GlassCircleIconButton(
                        onClick = onBack,
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                    Spacer(Modifier.height(16.dp))
                    DetailHeaderCard(
                        artworkUri = artUri,
                        title = title,
                        subtitle = artist,
                        meta = "${tracks.size} • ${TimeFormatter.formatDuration(totalDuration)}",
                        accent = accent,
                        isCircleArt = false,
                        onPlay = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0, false) },
                        onShuffle = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0, true) }
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = bottomContentPadding)
                ) {
                    items(
                        items = tracks,
                        key = { it.id },
                        contentType = { "track_row" }
                    ) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            onClick = { onPlayTracks(tracks, tracks.indexOf(track), false) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onViewArtist = { onOpenArtist(track.artist) },
                            onOpenLyrics = {
                                onPlayTracks(tracks, tracks.indexOf(track), false)
                                onOpenLyrics()
                            },
                            onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                            onShareCard = { onShareCard(track) }
                        )
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomContentPadding)
                ) {
                    item(key = "album_header", contentType = "header") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            accent.copy(alpha = 0.25f),
                                            MaterialTheme.colorScheme.background
                                        )
                                    )
                                )
                                .statusBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Column {
                                GlassCircleIconButton(
                                    onClick = onBack,
                                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back)
                                )
                                Spacer(Modifier.height(14.dp))
                                DetailHeaderCard(
                                    artworkUri = artUri,
                                    title = title,
                                    subtitle = artist,
                                    meta = "${tracks.size} • ${TimeFormatter.formatDuration(totalDuration)}",
                                    accent = accent,
                                    isCircleArt = false,
                                    onPlay = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0, false) },
                                    onShuffle = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0, true) }
                                )
                            }
                        }
                    }
                    items(
                        items = tracks,
                        key = { it.id },
                        contentType = { "track_row" }
                    ) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            onClick = { onPlayTracks(tracks, tracks.indexOf(track), false) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onViewArtist = { onOpenArtist(track.artist) },
                            onOpenLyrics = {
                                onPlayTracks(tracks, tracks.indexOf(track), false)
                                onOpenLyrics()
                            },
                            onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                            onShareCard = { onShareCard(track) }
                        )
                    }
                }
                TopProgressiveBlurStrip(
                    height = 24.dp,
                    backgroundColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artistName: String,
    tracks: List<Track>,
    albums: List<AlbumSummary>,
    currentTrackId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenLyrics: () -> Unit,
    onGenerateWhisperLyrics: (Track) -> Unit,
    onShareCard: (Track) -> Unit,
    bottomContentPadding: Dp
) {
    val artistAlbums = albums.filter { it.artist == artistName }
    val artUri = tracks.firstNotNullOfOrNull { it.artworkUri }
    val (accent, _) = rememberArtworkPaletteColors(artUri)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            item(key = "artist_header", contentType = "header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column {
                        GlassCircleIconButton(
                            onClick = onBack,
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                        Spacer(Modifier.height(14.dp))
                        DetailHeaderCard(
                            artworkUri = artUri,
                            title = artistName,
                            subtitle = stringResource(
                                R.string.artist_summary_counts,
                                artistAlbums.size,
                                tracks.size
                            ),
                            meta = null,
                            accent = accent,
                            isCircleArt = true,
                            onPlay = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0, false) },
                            onShuffle = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0, true) }
                        )
                    }
                }
            }

            if (artistAlbums.isNotEmpty()) {
                item(key = "artist_albums_section", contentType = "albums_row") {
                    Text(
                        text = stringResource(R.string.library_tab_albums),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = artistAlbums,
                            key = { "${it.albumId}_${it.title}" },
                            contentType = { "album_square" }
                        ) { album ->
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { onOpenAlbum(album.albumId) }
                            ) {
                                ArtworkImage(
                                    artworkUri = album.artworkUri,
                                    contentDescription = album.title,
                                    imageSizeDp = 136.dp,
                                    modifier = Modifier.size(136.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    fallbackIcon = Icons.Rounded.Album
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = album.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            item(key = "artist_tracks_header", contentType = "section_header") {
                Text(
                    text = stringResource(R.string.library_tab_tracks),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            items(
                items = tracks,
                key = { it.id },
                contentType = { "track_row" }
            ) { track ->
                TrackRowItem(
                    track = track,
                    isCurrent = track.id == currentTrackId,
                    isPlaying = isPlaying,
                    isFavorite = track.id in favoriteIds,
                    onClick = { onPlayTracks(tracks, tracks.indexOf(track), false) },
                    onToggleFavorite = { onToggleFavorite(track.id) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onViewAlbum = { onOpenAlbum(track.albumId) },
                    onOpenLyrics = {
                        onPlayTracks(tracks, tracks.indexOf(track), false)
                        onOpenLyrics()
                    },
                    onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                    onShareCard = { onShareCard(track) }
                )
            }
        }
        TopProgressiveBlurStrip(
            height = 24.dp,
            backgroundColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist?,
    tracks: List<Track>,
    allTracks: List<Track>,
    currentTrackId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onRenamePlaylist: (Playlist, String) -> Unit,
    onAddTrackToPlaylist: (Long) -> Unit,
    onRemoveTrackFromPlaylist: (Long) -> Unit,
    onReorderTracks: (List<Long>) -> Unit,
    bottomContentPadding: Dp
) {
    val editableTracks = remember(tracks) { mutableStateListOf<Track>().apply { addAll(tracks) } }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showAddTracksSheet by remember { mutableStateOf(false) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val artUri = editableTracks.firstNotNullOfOrNull { it.artworkUri }
    val (accent, _) = rememberArtworkPaletteColors(artUri)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding)
        ) {
            item(key = "playlist_header", contentType = "header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassCircleIconButton(
                                onClick = onBack,
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (playlist != null) {
                                    GlassCircleIconButton(
                                        onClick = { showRenameDialog = true },
                                        icon = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.action_rename)
                                    )
                                }
                                GlassCircleIconButton(
                                    onClick = { showAddTracksSheet = true },
                                    icon = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.playlist_add_tracks)
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        DetailHeaderCard(
                            artworkUri = artUri,
                            title = playlist?.name ?: stringResource(R.string.library_tab_playlists),
                            subtitle = playlist?.description,
                            meta = stringResource(R.string.tracks_count, editableTracks.size),
                            accent = accent,
                            isCircleArt = false,
                            onPlay = { if (editableTracks.isNotEmpty()) onPlayTracks(editableTracks.toList(), 0, false) },
                            onShuffle = { if (editableTracks.isNotEmpty()) onPlayTracks(editableTracks.toList(), 0, true) }
                        )
                    }
                }
            }

            if (editableTracks.isEmpty()) {
                item(key = "playlist_empty", contentType = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(onClick = { showAddTracksSheet = true }, shape = CircleShape) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.playlist_add_tracks))
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = editableTracks,
                    key = { _, t -> t.id },
                    contentType = { _, _ -> "playlist_track_row" }
                ) { index, track ->
                    val isBeingDragged = index == draggingIndex
                    TrackRowItem(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        isPlaying = isPlaying,
                        isFavorite = track.id in favoriteIds,
                        onClick = { onPlayTracks(editableTracks.toList(), index, false) },
                        onToggleFavorite = {},
                        onPlayNext = {},
                        onAddToQueue = {},
                        onAddToPlaylist = {},
                        modifier = Modifier
                            .graphicsLayer {
                                if (isBeingDragged) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            }
                            .pointerInput(editableTracks.size) {
                                val rowPx = 72.dp.toPx()
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingIndex = editableTracks.indexOfFirst { it.id == track.id }
                                        dragOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                        val curIdx = draggingIndex
                                        if (curIdx != -1) {
                                            if (dragOffsetY > rowPx * 0.65f && curIdx < editableTracks.lastIndex) {
                                                val moved = editableTracks.removeAt(curIdx)
                                                editableTracks.add(curIdx + 1, moved)
                                                draggingIndex = curIdx + 1
                                                dragOffsetY -= rowPx
                                            } else if (dragOffsetY < -rowPx * 0.65f && curIdx > 0) {
                                                val moved = editableTracks.removeAt(curIdx)
                                                editableTracks.add(curIdx - 1, moved)
                                                draggingIndex = curIdx - 1
                                                dragOffsetY += rowPx
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        draggingIndex = -1
                                        dragOffsetY = 0f
                                        onReorderTracks(editableTracks.map { it.id })
                                    },
                                    onDragCancel = {
                                        draggingIndex = -1
                                        dragOffsetY = 0f
                                    }
                                )
                            },
                        trailingOverride = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val item = editableTracks.removeAt(index)
                                            editableTracks.add(index - 1, item)
                                            onReorderTracks(editableTracks.map { it.id })
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.cd_move_up))
                                }
                                IconButton(
                                    onClick = {
                                        if (index < editableTracks.lastIndex) {
                                            val item = editableTracks.removeAt(index)
                                            editableTracks.add(index + 1, item)
                                            onReorderTracks(editableTracks.map { it.id })
                                        }
                                    },
                                    enabled = index < editableTracks.lastIndex,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.cd_move_down))
                                }
                                IconButton(
                                    onClick = { onRemoveTrackFromPlaylist(track.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_remove))
                                }
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.cd_drag_reorder),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        }
                    )
                }
            }
        }
        TopProgressiveBlurStrip(
            height = 24.dp,
            backgroundColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showRenameDialog && playlist != null) {
        var newName by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.action_rename)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRenamePlaylist(playlist, newName)
                            showRenameDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showAddTracksSheet) {
        val existingIds = editableTracks.map { it.id }.toSet()
        val available = allTracks.filter { it.id !in existingIds }
        ModalBottomSheet(onDismissRequest = { showAddTracksSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.playlist_add_tracks), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    items(
                        items = available,
                        key = { it.id },
                        contentType = { "add_track_row" }
                    ) { t ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onAddTrackToPlaylist(t.id) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArtworkImage(t.artworkUri, t.title, Modifier.size(44.dp), RoundedCornerShape(10.dp), imageSizeDp = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeaderCard(
    artworkUri: String?,
    title: String,
    subtitle: String?,
    meta: String?,
    accent: androidx.compose.ui.graphics.Color,
    isCircleArt: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtworkImage(
            artworkUri = artworkUri,
            contentDescription = title,
            modifier = Modifier.size(188.dp),
            shape = if (isCircleArt) CircleShape else RoundedCornerShape(28.dp),
            fallbackIcon = if (isCircleArt) Icons.Rounded.Person else Icons.Rounded.Album
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!meta.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onPlay,
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_play))
            }
            OutlinedButton(
                onClick = onShuffle,
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_shuffle))
            }
        }
    }
}
