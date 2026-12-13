package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.Playlist
import com.example.data.model.PlaylistWithCount
import com.example.data.model.Track
import com.example.data.preferences.SortOrder
import com.example.data.preferences.UserPreferences
import com.example.ui.components.ArtworkImage
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.TrackRowItem
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.glass.glass
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    tracks: List<Track>,
    albums: List<AlbumSummary>,
    artists: List<ArtistSummary>,
    playlists: List<PlaylistWithCount>,
    preferences: UserPreferences,
    currentTrackId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    scrollToTopTrigger: Int,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onSortChange: (SortOrder, Boolean) -> Unit,
    onMinDurationChange: (Int) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Playlist, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onOpenLyrics: () -> Unit,
    onGenerateWhisperLyrics: (Track) -> Unit,
    onShareCard: (Track) -> Unit,
    bottomContentPadding: Dp
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val tracksListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsListState = rememberLazyListState()
    val playlistsListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun scrollCurrentTabToTop() {
        scope.launch {
            when (selectedSubTab) {
                0 -> tracksListState.animateScrollToItem(0)
                1 -> albumsGridState.animateScrollToItem(0)
                2 -> artistsListState.animateScrollToItem(0)
                3 -> playlistsListState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            scrollCurrentTabToTop()
        }
    }

    val subTabs = listOf(
        R.string.library_tab_tracks,
        R.string.library_tab_albums,
        R.string.library_tab_artists,
        R.string.library_tab_playlists
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.nav_library),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassCircleIconButton(
                        onClick = { showSortSheet = true },
                        icon = Icons.Rounded.FilterList,
                        contentDescription = stringResource(R.string.library_sort_filter),
                        testTag = "library_sort_button"
                    )
                    GlassCircleIconButton(
                        onClick = onRescan,
                        icon = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_rescan),
                        testTag = "library_rescan_button"
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .glass(shape = CircleShape, film = MaterialTheme.colorScheme.surface, interactive = false, live = false)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                subTabs.forEachIndexed { idx, resId ->
                    val selected = idx == selectedSubTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .then(
                                if (selected) {
                                    Modifier.background(MaterialTheme.colorScheme.primary)
                                } else Modifier
                            )
                            .clickable {
                                if (selected) scrollCurrentTabToTop() else selectedSubTab = idx
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(resId),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            when (selectedSubTab) {
                0 -> {
                    if (tracks.isEmpty()) {
                        LazyColumn(
                            state = tracksListState,
                            contentPadding = PaddingValues(bottom = bottomContentPadding)
                        ) {
                            item(key = "empty_tracks", contentType = "empty") {
                                EmptyLibraryCard(
                                    hasPermission = hasAudioPermission,
                                    isScanning = isScanning,
                                    onRequestPermission = onRequestPermission,
                                    onRescan = onRescan
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = tracksListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = bottomContentPadding)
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
                                    onClick = { onPlayTrack(track, tracks) },
                                    onToggleFavorite = { onToggleFavorite(track.id) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onViewAlbum = { onOpenAlbum(track.albumId) },
                                    onViewArtist = { onOpenArtist(track.artist) },
                                    onOpenLyrics = {
                                        onPlayTrack(track, tracks)
                                        onOpenLyrics()
                                    },
                                    onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                                    onShareCard = { onShareCard(track) }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (albums.isEmpty()) {
                        LazyColumn(contentPadding = PaddingValues(bottom = bottomContentPadding)) {
                            item(key = "empty_albums", contentType = "empty") {
                                EmptyLibraryCard(hasAudioPermission, isScanning, onRequestPermission, onRescan)
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            state = albumsGridState,
                            columns = GridCells.Adaptive(minSize = 156.dp),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = bottomContentPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(
                                items = albums,
                                key = { "${it.albumId}_${it.title}" },
                                contentType = { "album_card" }
                            ) { album ->
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(22.dp))
                                        .clickable { onOpenAlbum(album.albumId) }
                                ) {
                                    ArtworkImage(
                                        artworkUri = album.artworkUri,
                                        contentDescription = album.title,
                                        imageSizeDp = 164.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(156.dp),
                                        shape = RoundedCornerShape(22.dp),
                                        fallbackIcon = Icons.Rounded.Album
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${album.artist} • ${album.trackCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (artists.isEmpty()) {
                        LazyColumn(contentPadding = PaddingValues(bottom = bottomContentPadding)) {
                            item(key = "empty_artists", contentType = "empty") {
                                EmptyLibraryCard(hasAudioPermission, isScanning, onRequestPermission, onRescan)
                            }
                        }
                    } else {
                        LazyColumn(
                            state = artistsListState,
                            contentPadding = PaddingValues(top = 6.dp, bottom = bottomContentPadding),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(
                                items = artists,
                                key = { it.name },
                                contentType = { "artist_row" }
                            ) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { onOpenArtist(artist.name) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    ArtworkImage(
                                        artworkUri = artist.artworkUri,
                                        contentDescription = artist.name,
                                        imageSizeDp = 56.dp,
                                        modifier = Modifier.size(56.dp),
                                        shape = CircleShape,
                                        fallbackIcon = Icons.Rounded.Person
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.artist_summary_counts,
                                                artist.albumCount,
                                                artist.trackCount
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    LazyColumn(
                        state = playlistsListState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomContentPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "create_playlist_header", contentType = "header") {
                            Button(
                                onClick = { showCreatePlaylistDialog = true },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_playlist_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.playlist_create_new))
                            }
                        }

                        if (playlists.isEmpty()) {
                            item(key = "empty_playlists", contentType = "empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.playlist_empty_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(
                                items = playlists,
                                key = { it.id },
                                contentType = { "playlist_row" }
                            ) { pl ->
                                PlaylistRowItem(
                                    playlist = pl,
                                    onClick = { onOpenPlaylist(pl.id) },
                                    onRename = { newName ->
                                        onRenamePlaylist(
                                            Playlist(
                                                id = pl.id,
                                                name = pl.name,
                                                description = pl.description,
                                                createdAt = pl.createdAt,
                                                updatedAt = pl.updatedAt,
                                                isAiGenerated = pl.isAiGenerated
                                            ),
                                            newName
                                        )
                                    },
                                    onDelete = { onDeletePlaylist(pl.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        TopProgressiveBlurStrip(
            height = 24.dp,
            backgroundColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.library_sort_filter),
                    style = MaterialTheme.typography.headlineMedium
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SortOrder.entries.forEach { order ->
                        val label = when (order) {
                            SortOrder.TITLE -> stringResource(R.string.sort_title)
                            SortOrder.ARTIST -> stringResource(R.string.sort_artist)
                            SortOrder.ALBUM -> stringResource(R.string.sort_album)
                            SortOrder.DATE_ADDED -> stringResource(R.string.sort_recent)
                            SortOrder.DURATION -> stringResource(R.string.sort_duration)
                        }
                        FilterChip(
                            selected = preferences.librarySortOrder == order,
                            onClick = { onSortChange(order, preferences.librarySortAscending) },
                            label = { Text(label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = preferences.librarySortAscending,
                        onClick = { onSortChange(preferences.librarySortOrder, true) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.sort_asc)) }
                    )
                    FilterChip(
                        selected = !preferences.librarySortAscending,
                        onClick = { onSortChange(preferences.librarySortOrder, false) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.sort_desc)) }
                    )
                }
                Text(
                    text = stringResource(R.string.filter_min_duration),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 30, 60, 120).forEach { sec ->
                        FilterChip(
                            selected = preferences.libraryMinDurationSec == sec,
                            onClick = { onMinDurationChange(sec) },
                            label = {
                                Text(if (sec == 0) stringResource(R.string.filter_all) else "${sec}s+")
                            }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text(stringResource(R.string.playlist_create_new)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.playlist_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name)
                            showCreatePlaylistDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.action_create)) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun PlaylistRowItem(
    playlist: PlaylistWithCount,
    onClick: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ArtworkImage(
            artworkUri = playlist.coverUri,
            contentDescription = playlist.name,
            imageSizeDp = 56.dp,
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.tracks_count, playlist.trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.cd_track_options))
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_rename)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        showRenameDialog = true
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete)) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }

    if (showRenameDialog) {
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
                            onRename(newName)
                            showRenameDialog = false
                        }
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
