package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.Playlist
import com.example.data.model.SearchHistory
import com.example.data.model.Track
import com.example.ui.components.ArtworkImage
import com.example.ui.components.TrackRowItem
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.glass.glass

@Composable
fun SearchScreen(
    query: String,
    searchHistory: List<SearchHistory>,
    trackResults: List<Track>,
    albumResults: List<AlbumSummary>,
    artistResults: List<ArtistSummary>,
    playlistResults: List<Playlist>,
    suggestedTracks: List<Track>,
    currentTrackId: Long?,
    isPlaying: Boolean,
    favoriteIds: Set<Long>,
    scrollToTopTrigger: Int,
    onQueryChange: (String) -> Unit,
    onCommitQuery: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenLyrics: () -> Unit,
    onGenerateWhisperLyrics: (Track) -> Unit,
    onShareCard: (Track) -> Unit,
    bottomContentPadding: Dp
) {
    var activeFilter by rememberSaveable { mutableIntStateOf(0) } // 0=All, 1=Tracks, 2=Albums, 3=Artists, 4=Playlists
    val listState = rememberLazyListState()

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) listState.animateScrollToItem(0)
    }

    val filterLabels = listOf(
        R.string.filter_all,
        R.string.library_tab_tracks,
        R.string.library_tab_albums,
        R.string.library_tab_artists,
        R.string.library_tab_playlists
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "search_header", contentType = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.nav_search),
                        style = MaterialTheme.typography.displayMedium,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    // Glass search bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .glass(shape = CircleShape, film = MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onCommitQuery(query) }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_input")
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_clear)
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            items = filterLabels.indices.toList(),
                            key = { it },
                            contentType = { "filter_chip" }
                        ) { idx ->
                            FilterChip(
                                selected = activeFilter == idx,
                                onClick = { activeFilter = idx },
                                label = { Text(stringResource(filterLabels[idx])) }
                            )
                        }
                    }
                }
            }

            if (query.isBlank()) {
                if (searchHistory.isNotEmpty()) {
                    item(key = "search_recent_header", contentType = "section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.search_recent),
                                style = MaterialTheme.typography.titleLarge
                            )
                            TextButton(onClick = onClearHistory) {
                                Text(stringResource(R.string.action_clear))
                            }
                        }
                    }
                    items(
                        items = searchHistory,
                        key = { it.query },
                        contentType = { "history_row" }
                    ) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onQueryChange(item.query) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = item.query,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteHistory(item.query) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    }
                }

                if (suggestedTracks.isNotEmpty()) {
                    item(key = "search_suggestions_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.home_section_suggestions),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                    items(
                        items = suggestedTracks.take(8),
                        key = { "ss_${it.id}" },
                        contentType = { "track_row" }
                    ) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            onClick = { onPlayTrack(track, suggestedTracks) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onViewAlbum = { onOpenAlbum(track.albumId) },
                            onViewArtist = { onOpenArtist(track.artist) },
                            onOpenLyrics = {
                                onPlayTrack(track, suggestedTracks)
                                onOpenLyrics()
                            },
                            onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                            onShareCard = { onShareCard(track) }
                        )
                    }
                }
            } else {
                val showTracks = activeFilter == 0 || activeFilter == 1
                val showAlbums = activeFilter == 0 || activeFilter == 2
                val showArtists = activeFilter == 0 || activeFilter == 3
                val showPlaylists = activeFilter == 0 || activeFilter == 4

                if (showTracks && trackResults.isNotEmpty()) {
                    item(key = "search_tracks_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.library_tab_tracks),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                    items(
                        items = trackResults,
                        key = { "tr_${it.id}" },
                        contentType = { "track_row" }
                    ) { track ->
                        TrackRowItem(
                            track = track,
                            isCurrent = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            isFavorite = track.id in favoriteIds,
                            onClick = {
                                onCommitQuery(query)
                                onPlayTrack(track, trackResults)
                            },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onViewAlbum = { onOpenAlbum(track.albumId) },
                            onViewArtist = { onOpenArtist(track.artist) },
                            onOpenLyrics = {
                                onPlayTrack(track, trackResults)
                                onOpenLyrics()
                            },
                            onGenerateWhisperLyrics = { onGenerateWhisperLyrics(track) },
                            onShareCard = { onShareCard(track) }
                        )
                    }
                }

                if (showAlbums && albumResults.isNotEmpty()) {
                    item(key = "search_albums_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.library_tab_albums),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                    items(
                        items = albumResults,
                        key = { "al_${it.albumId}_${it.title}" },
                        contentType = { "album_row" }
                    ) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    onCommitQuery(query)
                                    onOpenAlbum(album.albumId)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArtworkImage(
                                artworkUri = album.artworkUri,
                                contentDescription = album.title,
                                imageSizeDp = 50.dp,
                                modifier = Modifier.size(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                fallbackIcon = Icons.Rounded.Album
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(album.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(album.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (showArtists && artistResults.isNotEmpty()) {
                    item(key = "search_artists_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.library_tab_artists),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                    items(
                        items = artistResults,
                        key = { "ar_${it.name}" },
                        contentType = { "artist_row" }
                    ) { artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    onCommitQuery(query)
                                    onOpenArtist(artist.name)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArtworkImage(
                                artworkUri = artist.artworkUri,
                                contentDescription = artist.name,
                                imageSizeDp = 50.dp,
                                modifier = Modifier.size(50.dp),
                                shape = CircleShape,
                                fallbackIcon = Icons.Rounded.Person
                            )
                            Text(artist.name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }

                if (showPlaylists && playlistResults.isNotEmpty()) {
                    item(key = "search_playlists_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.library_tab_playlists),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                    items(
                        items = playlistResults,
                        key = { "pl_${it.id}" },
                        contentType = { "playlist_row" }
                    ) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    onCommitQuery(query)
                                    onOpenPlaylist(pl.id)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(pl.name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }

                val hasAnyResult = (showTracks && trackResults.isNotEmpty()) ||
                    (showAlbums && albumResults.isNotEmpty()) ||
                    (showArtists && artistResults.isNotEmpty()) ||
                    (showPlaylists && playlistResults.isNotEmpty())

                if (!hasAnyResult) {
                    item(key = "search_no_results", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.search_no_results),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
}
