package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<Track>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAllTracksSnapshot(): List<Track>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getTrackById(id: Long): Track?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<Long>): List<Track>

    @Query("SELECT * FROM tracks WHERE albumId = :albumId ORDER BY trackNumber ASC, title COLLATE NOCASE ASC")
    fun observeTracksByAlbum(albumId: Long): Flow<List<Track>>

    @Query("SELECT * FROM tracks WHERE artist = :artistName ORDER BY album COLLATE NOCASE ASC, trackNumber ASC")
    fun observeTracksByArtist(artistName: String): Flow<List<Track>>

    @Query(
        """
        SELECT * FROM tracks
        WHERE title LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
           OR album LIKE '%' || :query || '%'
        ORDER BY title COLLATE NOCASE ASC
        """
    )
    fun searchTracks(query: String): Flow<List<Track>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<Track>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<Long>)

    @Query("UPDATE tracks SET title = :title, artist = :artist, album = :album WHERE id = :trackId")
    suspend fun updateTrackMetadata(trackId: Long, title: String, artist: String, album: String)

    @Transaction
    suspend fun applySyncChanges(toUpsert: List<Track>, toDeleteIds: List<Long>) {
        if (toUpsert.isNotEmpty()) {
            toUpsert.chunked(250).forEach { chunk ->
                upsertTracks(chunk)
            }
        }
        if (toDeleteIds.isNotEmpty()) {
            toDeleteIds.chunked(250).forEach { chunk ->
                deleteTracksByIds(chunk)
            }
        }
    }

    @Query("SELECT COUNT(*) FROM tracks")
    fun observeTrackCount(): Flow<Int>
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.description, p.createdAt, p.updatedAt, p.isAiGenerated,
               COUNT(pt.trackId) AS trackCount,
               (SELECT t.artworkUri FROM playlist_tracks pt2
                INNER JOIN tracks t ON t.id = pt2.trackId
                WHERE pt2.playlistId = p.id
                ORDER BY pt2.position ASC LIMIT 1) AS coverUri
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.updatedAt DESC
        """
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylist(playlistId: Long): Flow<Playlist?>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<Track>>

    @Query(
        """
        SELECT * FROM playlists
        WHERE name LIKE '%' || :query || '%'
        ORDER BY updatedAt DESC
        """
    )
    fun searchPlaylists(query: String): Flow<List<Playlist>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Update
    suspend fun updatePlaylist(playlist: Playlist)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(crossRef: PlaylistTrack)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(crossRefs: List<PlaylistTrack>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getNextPosition(playlistId: Long): Int

    @Transaction
    suspend fun replacePlaylistOrder(playlistId: Long, trackIds: List<Long>) {
        clearPlaylistTracks(playlistId)
        val now = System.currentTimeMillis()
        val entries = trackIds.mapIndexed { index, trackId ->
            PlaylistTrack(
                playlistId = playlistId,
                trackId = trackId,
                position = index,
                addedAt = now
            )
        }
        insertPlaylistTracks(entries)
        touchPlaylist(playlistId, now)
    }

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long)
}

@Dao
interface FavoriteDao {
    @Query("SELECT trackId FROM favorites")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN favorites f ON t.id = f.trackId
        ORDER BY f.addedAt DESC
        """
    )
    fun observeFavoriteTracks(): Flow<List<Track>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun removeFavorite(trackId: Long)
}

@Dao
interface PlayHistoryDao {
    @Insert
    suspend fun insertPlay(entry: PlayHistory)

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN (
            SELECT trackId, MAX(playedAt) AS lastPlayed
            FROM play_history
            GROUP BY trackId
        ) ph ON t.id = ph.trackId
        ORDER BY ph.lastPlayed DESC
        LIMIT :limit
        """
    )
    fun observeRecentTracks(limit: Int = 20): Flow<List<Track>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN (
            SELECT trackId, COUNT(*) AS playCount
            FROM play_history
            GROUP BY trackId
        ) ph ON t.id = ph.trackId
        ORDER BY ph.playCount DESC
        LIMIT :limit
        """
    )
    fun observeMostPlayedTracks(limit: Int = 20): Flow<List<Track>>

    @Query(
        """
        SELECT trackId, COUNT(*) AS playCount, SUM(durationListenedMs) AS totalListenedMs
        FROM play_history
        GROUP BY trackId
        ORDER BY playCount DESC
        """
    )
    fun observeTrackPlayCounts(): Flow<List<TrackPlayCount>>

    @Query("SELECT * FROM play_history ORDER BY playedAt DESC")
    fun observeAllHistory(): Flow<List<PlayHistory>>

    @Query("SELECT COUNT(*) FROM play_history")
    fun observeTotalPlays(): Flow<Int>

    @Query("SELECT COALESCE(SUM(durationListenedMs), 0) FROM play_history")
    fun observeTotalListeningMs(): Flow<Long>
}

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE trackId = :trackId LIMIT 1")
    fun observeLyrics(trackId: Long): Flow<LyricsEntity?>

    @Query("SELECT * FROM lyrics WHERE trackId = :trackId LIMIT 1")
    suspend fun getLyrics(trackId: Long): LyricsEntity?

    @Query("SELECT trackId FROM lyrics WHERE rawLrc IS NOT NULL OR plainLyrics IS NOT NULL")
    suspend fun getTrackIdsWithLyrics(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(lyrics: LyricsEntity)

    @Query("DELETE FROM lyrics WHERE trackId = :trackId")
    suspend fun deleteLyrics(trackId: Long)

    @Query("SELECT * FROM lyrics_translations WHERE trackId = :trackId AND language = :language LIMIT 1")
    fun observeTranslation(trackId: Long, language: String): Flow<LyricsTranslation?>

    @Query("SELECT * FROM lyrics_translations WHERE trackId = :trackId AND language = :language LIMIT 1")
    suspend fun getTranslation(trackId: Long, language: String): LyricsTranslation?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranslation(translation: LyricsTranslation)

    @Query("DELETE FROM lyrics_translations WHERE trackId = :trackId")
    suspend fun deleteTranslationsForTrack(trackId: Long)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 15")
    fun observeSearchHistory(): Flow<List<SearchHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearch(entry: SearchHistory)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun deleteSearch(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}
