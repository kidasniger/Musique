package com.example.data.model

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
@Entity(
    tableName = "tracks",
    indices = [
        Index("title"),
        Index("artist"),
        Index("album"),
        Index("dateAdded")
    ]
)
data class Track(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val artistId: Long,
    val durationMs: Long,
    val contentUri: String,
    val artworkUri: String?,
    val folderPath: String,
    val dateAdded: Long,
    val sizeBytes: Long,
    val mimeType: String? = null,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val dateModified: Long = 0L
)

@Immutable
@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isAiGenerated: Boolean = false
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = Playlist::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Track::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId"), Index("trackId")]
)
data class PlaylistTrack(
    val playlistId: Long,
    val trackId: Long,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = Track::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Favorite(
    @PrimaryKey val trackId: Long,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "play_history",
    indices = [Index("trackId"), Index("playedAt")]
)
data class PlayHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: Long,
    val playedAt: Long = System.currentTimeMillis(),
    val durationListenedMs: Long = 0L
)

@Immutable
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val trackId: Long,
    val rawLrc: String? = null,
    val plainLyrics: String? = null,
    val source: String = "local",
    val updatedAt: Long = System.currentTimeMillis(),
    val notFoundAt: Long? = null
)

@Immutable
@Entity(
    tableName = "lyrics_translations",
    primaryKeys = ["trackId", "language"],
    foreignKeys = [
        ForeignKey(
            entity = Track::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId")]
)
data class LyricsTranslation(
    val trackId: Long,
    val language: String,
    val linesJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
@Entity(tableName = "search_history")
data class SearchHistory(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Immutable
data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val description: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val isAiGenerated: Boolean,
    val trackCount: Int,
    val coverUri: String?
)

@Immutable
data class AlbumSummary(
    val albumId: Long,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val trackCount: Int,
    val totalDurationMs: Long,
    val year: Int
)

@Immutable
data class ArtistSummary(
    val artistId: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val artworkUri: String?
)

@Immutable
data class TrackPlayCount(
    val trackId: Long,
    val playCount: Int,
    val totalListenedMs: Long
)
