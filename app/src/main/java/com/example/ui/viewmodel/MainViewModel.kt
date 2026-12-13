package com.example.ui.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MusicProApp
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.PlayHistory
import com.example.data.model.Playlist
import com.example.data.model.PlaylistWithCount
import com.example.data.model.SearchHistory
import com.example.data.model.Track
import com.example.data.model.TrackPlayCount
import com.example.data.preferences.SortOrder
import com.example.data.preferences.UserPreferences
import com.example.playback.EqualizerState
import com.example.playback.PlaybackUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class HomeFeed(
    val recentTracks: List<Track> = emptyList(),
    val favoriteTracks: List<Track> = emptyList(),
    val mostPlayedTracks: List<Track> = emptyList(),
    val suggestions: List<Track> = emptyList(),
    val mixes: List<LocalMix> = emptyList()
)

@Immutable
data class LocalMix(
    val id: String,
    val titleKey: String,
    val subtitle: String,
    val tracks: List<Track>
)

@Immutable
data class ListeningStatsUi(
    val totalPlays: Int = 0,
    val totalListeningMs: Long = 0L,
    val totalTracks: Int = 0,
    val topTracks: List<Pair<Track, TrackPlayCount>> = emptyList(),
    val topArtists: List<Pair<String, Int>> = emptyList(),
    val dailyPlaysLast7Days: List<Pair<String, Int>> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MusicProApp).container
    private val musicRepo = container.musicRepository
    private val prefsRepo = container.preferencesRepository
    val playback = container.playbackController
    val networkMonitor = container.networkMonitor

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val isPreferencesLoaded: StateFlow<Boolean> = prefsRepo.preferencesFlow
        .map { true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val playbackState: StateFlow<PlaybackUiState> = playback.state
    val positionMs: StateFlow<Long> = playback.positionMs
    val bufferedMs: StateFlow<Long> = playback.bufferedMs
    val equalizerState: StateFlow<EqualizerState> = playback.equalizerManager.state
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val isScanning: StateFlow<Boolean> = musicRepo.isScanning

    val allTracks: StateFlow<List<Track>> = musicRepo.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredSortedTracks: StateFlow<List<Track>> = combine(allTracks, preferences) { tracks, prefs ->
        val minMs = prefs.libraryMinDurationSec * 1000L
        val filtered = if (minMs > 0) tracks.filter { it.durationMs >= minMs } else tracks
        val sorted = when (prefs.librarySortOrder) {
            SortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            SortOrder.ALBUM -> filtered.sortedBy { it.album.lowercase() }
            SortOrder.DATE_ADDED -> filtered.sortedBy { it.dateAdded }
            SortOrder.DURATION -> filtered.sortedBy { it.durationMs }
        }
        if (prefs.librarySortAscending) sorted else sorted.reversed()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<AlbumSummary>> = musicRepo.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistSummary>> = musicRepo.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithCount>> = musicRepo.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<Long>> = musicRepo.favoriteIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val homeFeed: StateFlow<HomeFeed> = combine(
        musicRepo.recentTracks,
        musicRepo.favoriteTracks,
        musicRepo.mostPlayedTracks,
        allTracks
    ) { recent, favs, mostPlayed, all ->
        val recentIds = recent.map { it.id }.toSet()
        val suggestions = all.filter { it.id !in recentIds }.shuffled().take(12)
            .ifEmpty { all.take(12) }

        val mixes = buildList {
            if (all.isNotEmpty()) {
                add(
                    LocalMix(
                        id = "discovery",
                        titleKey = "discovery",
                        subtitle = "${minOf(20, all.size)}",
                        tracks = suggestions.ifEmpty { all.shuffled().take(15) }
                    )
                )
            }
            if (favs.isNotEmpty()) {
                add(
                    LocalMix(
                        id = "favorites_radio",
                        titleKey = "favorites",
                        subtitle = "${favs.size}",
                        tracks = favs.shuffled()
                    )
                )
            }
            val topArtist = all.groupBy { it.artist }.maxByOrNull { it.value.size }
            if (topArtist != null && topArtist.value.size >= 2) {
                add(
                    LocalMix(
                        id = "artist_focus",
                        titleKey = "artist_focus:${topArtist.key}",
                        subtitle = "${topArtist.value.size}",
                        tracks = topArtist.value.shuffled()
                    )
                )
            }
            val chillTracks = all.filter { it.durationMs >= 180_000L }.ifEmpty { all }
            if (chillTracks.isNotEmpty()) {
                add(
                    LocalMix(
                        id = "deep_listen",
                        titleKey = "deep_listen",
                        subtitle = "${minOf(15, chillTracks.size)}",
                        tracks = chillTracks.shuffled().take(15)
                    )
                )
            }
        }

        HomeFeed(
            recentTracks = recent,
            favoriteTracks = favs,
            mostPlayedTracks = mostPlayed,
            suggestions = suggestions,
            mixes = mixes
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeFeed())

    val statsUi: StateFlow<ListeningStatsUi> = combine(
        musicRepo.totalPlays,
        musicRepo.totalListeningMs,
        allTracks,
        musicRepo.trackPlayCounts,
        musicRepo.allPlayHistory
    ) { plays, ms, tracks, counts, history ->
        val trackMap = tracks.associateBy { it.id }
        val topTracks = counts.mapNotNull { c -> trackMap[c.trackId]?.let { it to c } }.take(10)
        val artistCounts = counts.mapNotNull { c ->
            trackMap[c.trackId]?.artist?.let { it to c.playCount }
        }.groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }
            .toList()
            .sortedByDescending { it.second }
            .take(6)

        val dayMillis = 86_400_000L
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance()
        val dayFormatter = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
        val daily = (6 downTo 0).map { daysAgo ->
            val targetStart = now - (daysAgo + 1) * dayMillis
            val targetEnd = now - daysAgo * dayMillis
            cal.timeInMillis = targetEnd
            val label = dayFormatter.format(cal.time)
            val count = history.count { it.playedAt in targetStart until targetEnd }
            label to count
        }

        ListeningStatsUi(
            totalPlays = plays,
            totalListeningMs = ms,
            totalTracks = tracks.size,
            topTracks = topTracks,
            topArtists = artistCounts,
            dailyPlaysLast7Days = daily
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStatsUi())

    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val searchHistory: StateFlow<List<SearchHistory>> = musicRepo.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchTrackResults: StateFlow<List<Track>> = _searchQuery
        .flatMapLatest { q ->
            val trimmed = q.trim()
            if (trimmed.isEmpty()) flowOf(emptyList()) else musicRepo.searchTracks(trimmed)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchPlaylistResults: StateFlow<List<Playlist>> = _searchQuery
        .flatMapLatest { q ->
            val trimmed = q.trim()
            if (trimmed.isEmpty()) flowOf(emptyList()) else musicRepo.searchPlaylists(trimmed)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchAlbumResults: StateFlow<List<AlbumSummary>> = combine(_searchQuery, albums) { q, list ->
        val trimmed = q.trim()
        if (trimmed.isEmpty()) emptyList()
        else list.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchArtistResults: StateFlow<List<ArtistSummary>> = combine(_searchQuery, artists) { q, list ->
        val trimmed = q.trim()
        if (trimmed.isEmpty()) emptyList()
        else list.filter { it.name.contains(trimmed, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _cleanupMessageCount = MutableStateFlow<Int?>(null)
    val cleanupMessageCount: StateFlow<Int?> = _cleanupMessageCount.asStateFlow()

    fun syncLibrary() {
        viewModelScope.launch {
            musicRepo.syncMediaLibrary()
        }
    }

    fun cleanupUnavailableTracks() {
        viewModelScope.launch {
            val removed = musicRepo.cleanupUnavailableTracks()
            _cleanupMessageCount.value = removed
        }
    }

    fun clearCleanupMessage() {
        _cleanupMessageCount.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun commitSearchQuery(query: String) {
        viewModelScope.launch {
            musicRepo.saveSearchQuery(query)
        }
    }

    fun deleteSearchHistory(query: String) {
        viewModelScope.launch { musicRepo.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { musicRepo.clearSearchHistory() }
    }

    fun toggleFavorite(trackId: Long) {
        viewModelScope.launch { musicRepo.toggleFavorite(trackId) }
    }

    fun setSortOrder(order: SortOrder, ascending: Boolean) {
        viewModelScope.launch { prefsRepo.setLibrarySort(order, ascending) }
    }

    fun setMinDurationSec(seconds: Int) {
        viewModelScope.launch { prefsRepo.setLibraryMinDurationSec(seconds) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
    }

    fun updateTrackMetadata(trackId: Long, title: String, artist: String, album: String) {
        viewModelScope.launch {
            musicRepo.updateTrackMetadata(trackId, title, artist, album)
            playback.updateTrackMetadataInState(trackId, title, artist, album)
        }
    }

    fun observeAlbumTracks(albumId: Long): Flow<List<Track>> = musicRepo.observeAlbumTracks(albumId)

    fun observeArtistTracks(artistName: String): Flow<List<Track>> = musicRepo.observeArtistTracks(artistName)

    fun observePlaylist(playlistId: Long): Flow<Playlist?> = musicRepo.observePlaylist(playlistId)

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> = musicRepo.observePlaylistTracks(playlistId)

    fun createPlaylist(name: String, description: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            musicRepo.createPlaylist(name, description)
        }
    }

    fun renamePlaylist(playlist: Playlist, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            musicRepo.renamePlaylist(playlist, newName)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { musicRepo.deletePlaylist(playlistId) }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch { musicRepo.addTrackToPlaylist(playlistId, trackId) }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch { musicRepo.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun reorderPlaylistTracks(playlistId: Long, orderedIds: List<Long>) {
        viewModelScope.launch { musicRepo.reorderPlaylistTracks(playlistId, orderedIds) }
    }

    fun retryNetwork() {
        networkMonitor.refresh()
    }
}
