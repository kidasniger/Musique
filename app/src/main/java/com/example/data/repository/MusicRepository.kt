package com.example.data.repository

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.example.data.local.FavoriteDao
import com.example.data.local.LyricsDao
import com.example.data.local.PlayHistoryDao
import com.example.data.local.PlaylistDao
import com.example.data.local.SearchHistoryDao
import com.example.data.local.TrackDao
import com.example.data.media.MediaStoreScanner
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.Favorite
import com.example.data.model.LyricsEntity
import com.example.data.model.LyricsTranslation
import com.example.data.model.PlayHistory
import com.example.data.model.Playlist
import com.example.data.model.PlaylistTrack
import com.example.data.model.PlaylistWithCount
import com.example.data.model.SearchHistory
import com.example.data.model.Track
import com.example.data.model.TrackPlayCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ScanCleanupResult(
    val totalScanned: Int,
    val removedUnavailable: Int
)

@OptIn(FlowPreview::class)
class MusicRepository(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val favoriteDao: FavoriteDao,
    private val playHistoryDao: PlayHistoryDao,
    private val lyricsDao: LyricsDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val scanner: MediaStoreScanner
) {
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val syncMutex = Mutex()
    private val mediaChangeTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var observerRegistered = false

    val allTracks: Flow<List<Track>> = trackDao.observeAllTracks()
    val trackCount: Flow<Int> = trackDao.observeTrackCount()
    val playlists: Flow<List<PlaylistWithCount>> = playlistDao.observePlaylistsWithCount()
    val favoriteIds: Flow<Set<Long>> = favoriteDao.observeFavoriteIds().map { it.toSet() }
    val favoriteTracks: Flow<List<Track>> = favoriteDao.observeFavoriteTracks()
    val recentTracks: Flow<List<Track>> = playHistoryDao.observeRecentTracks(20)
    val mostPlayedTracks: Flow<List<Track>> = playHistoryDao.observeMostPlayedTracks(20)
    val trackPlayCounts: Flow<List<TrackPlayCount>> = playHistoryDao.observeTrackPlayCounts()
    val allPlayHistory: Flow<List<PlayHistory>> = playHistoryDao.observeAllHistory()
    val totalPlays: Flow<Int> = playHistoryDao.observeTotalPlays()
    val totalListeningMs: Flow<Long> = playHistoryDao.observeTotalListeningMs()
    val searchHistory: Flow<List<SearchHistory>> = searchHistoryDao.observeSearchHistory()

    val albums: Flow<List<AlbumSummary>> = allTracks.map { tracks ->
        tracks.groupBy { it.albumId to it.album }
            .map { (key, list) ->
                AlbumSummary(
                    albumId = key.first,
                    title = key.second,
                    artist = list.first().artist,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri },
                    trackCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs },
                    year = list.maxOfOrNull { it.year } ?: 0
                )
            }
            .sortedBy { it.title.lowercase() }
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    val artists: Flow<List<ArtistSummary>> = allTracks.map { tracks ->
        tracks.groupBy { it.artist }
            .map { (name, list) ->
                ArtistSummary(
                    artistId = list.first().artistId,
                    name = name,
                    trackCount = list.size,
                    albumCount = list.map { it.albumId }.distinct().size,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .sortedBy { it.name.lowercase() }
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    fun startMediaStoreObserver(context: Context, scope: CoroutineScope) {
        if (observerRegistered) return
        observerRegistered = true
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                mediaChangeTrigger.tryEmit(Unit)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        }
        scope.launch(Dispatchers.IO) {
            mediaChangeTrigger
                .debounce(1500L)
                .collect {
                    syncMediaLibrary()
                }
        }
    }

    suspend fun syncMediaLibrary(): ScanCleanupResult = syncMutex.withLock {
        _isScanning.value = true
        return@withLock withContext(Dispatchers.IO) {
            try {
                val scanned = scanner.scanDeviceAudio()
                val scannedIds = scanned.mapTo(HashSet(scanned.size)) { it.id }
                val existing = trackDao.getAllTracksSnapshot()
                val existingById = existing.associateBy { it.id }

                val toUpsert = scanned.filter { candidate ->
                    val prev = existingById[candidate.id]
                    prev == null ||
                        prev.dateModified != candidate.dateModified ||
                        prev.sizeBytes != candidate.sizeBytes ||
                        prev.contentUri != candidate.contentUri ||
                        prev.artworkUri != candidate.artworkUri
                }
                val missingFromMediaStore = existing.filter { it.id !in scannedIds }.map { it.id }

                if (toUpsert.isNotEmpty() || missingFromMediaStore.isNotEmpty()) {
                    trackDao.applySyncChanges(toUpsert, missingFromMediaStore)
                }

                ScanCleanupResult(
                    totalScanned = scanned.size,
                    removedUnavailable = missingFromMediaStore.size
                )
            } finally {
                _isScanning.value = false
            }
        }
    }

    suspend fun cleanupUnavailableTracks(): Int = withContext(Dispatchers.IO) {
        val existing = trackDao.getAllTracksSnapshot()
        val unavailableIds = mutableListOf<Long>()
        for (track in existing) {
            if (!scanner.isTrackAccessible(track.contentUri)) {
                unavailableIds.add(track.id)
            }
        }
        if (unavailableIds.isNotEmpty()) {
            trackDao.applySyncChanges(emptyList(), unavailableIds)
        }
        unavailableIds.size
    }

    suspend fun getAllTracksSnapshot(): List<Track> = withContext(Dispatchers.IO) {
        trackDao.getAllTracksSnapshot()
    }

    suspend fun getTrackById(id: Long): Track? = trackDao.getTrackById(id)

    suspend fun getTracksByIds(ids: List<Long>): List<Track> = trackDao.getTracksByIds(ids)

    suspend fun updateTrackMetadata(trackId: Long, title: String, artist: String, album: String) {
        trackDao.updateTrackMetadata(trackId, title.trim(), artist.trim(), album.trim())
    }

    fun observeAlbumTracks(albumId: Long): Flow<List<Track>> = trackDao.observeTracksByAlbum(albumId)

    fun observeArtistTracks(artistName: String): Flow<List<Track>> = trackDao.observeTracksByArtist(artistName)

    fun observePlaylist(playlistId: Long): Flow<Playlist?> = playlistDao.observePlaylist(playlistId)

    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> = playlistDao.observePlaylistTracks(playlistId)

    fun searchTracks(query: String): Flow<List<Track>> = trackDao.searchTracks(query)

    fun searchPlaylists(query: String): Flow<List<Playlist>> = playlistDao.searchPlaylists(query)

    suspend fun toggleFavorite(trackId: Long) {
        if (favoriteDao.isFavorite(trackId)) {
            favoriteDao.removeFavorite(trackId)
        } else {
            favoriteDao.addFavorite(Favorite(trackId = trackId))
        }
    }

    suspend fun recordPlay(trackId: Long, durationListenedMs: Long) {
        playHistoryDao.insertPlay(
            PlayHistory(
                trackId = trackId,
                playedAt = System.currentTimeMillis(),
                durationListenedMs = durationListenedMs
            )
        )
    }

    suspend fun createPlaylist(name: String, description: String? = null, isAiGenerated: Boolean = false): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            Playlist(
                name = name.trim(),
                description = description?.trim(),
                createdAt = now,
                updatedAt = now,
                isAiGenerated = isAiGenerated
            )
        )
    }

    suspend fun renamePlaylist(playlist: Playlist, newName: String) {
        playlistDao.updatePlaylist(
            playlist.copy(
                name = newName.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePlaylist(playlistId: Long) = playlistDao.deletePlaylist(playlistId)

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val pos = playlistDao.getNextPosition(playlistId)
        playlistDao.insertPlaylistTrack(
            PlaylistTrack(
                playlistId = playlistId,
                trackId = trackId,
                position = pos
            )
        )
        playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<Long>) {
        playlistDao.replacePlaylistOrder(playlistId, orderedTrackIds)
    }

    fun observeLyrics(trackId: Long): Flow<LyricsEntity?> = lyricsDao.observeLyrics(trackId)

    suspend fun getLyrics(trackId: Long): LyricsEntity? = lyricsDao.getLyrics(trackId)

    suspend fun getTrackIdsWithLyrics(): Set<Long> = lyricsDao.getTrackIdsWithLyrics().toHashSet()

    suspend fun saveLyrics(trackId: Long, rawLrc: String?, plainLyrics: String?, source: String) {
        lyricsDao.upsertLyrics(
            LyricsEntity(
                trackId = trackId,
                rawLrc = rawLrc,
                plainLyrics = plainLyrics,
                source = source,
                updatedAt = System.currentTimeMillis(),
                notFoundAt = null
            )
        )
    }

    suspend fun saveLyricsNotFound(trackId: Long) {
        val now = System.currentTimeMillis()
        lyricsDao.upsertLyrics(
            LyricsEntity(
                trackId = trackId,
                rawLrc = null,
                plainLyrics = null,
                source = "not_found",
                updatedAt = now,
                notFoundAt = now
            )
        )
    }

    suspend fun deleteLyrics(trackId: Long) {
        lyricsDao.deleteLyrics(trackId)
        lyricsDao.deleteTranslationsForTrack(trackId)
    }

    fun observeTranslation(trackId: Long, language: String): Flow<LyricsTranslation?> =
        lyricsDao.observeTranslation(trackId, language)

    suspend fun getTranslation(trackId: Long, language: String): LyricsTranslation? =
        lyricsDao.getTranslation(trackId, language)

    suspend fun saveTranslation(trackId: Long, language: String, linesJson: String) {
        lyricsDao.upsertTranslation(
            LyricsTranslation(
                trackId = trackId,
                language = language,
                linesJson = linesJson,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            searchHistoryDao.upsertSearch(SearchHistory(query = trimmed))
        }
    }

    suspend fun deleteSearchQuery(query: String) = searchHistoryDao.deleteSearch(query)

    suspend fun clearSearchHistory() = searchHistoryDao.clearAll()
}
