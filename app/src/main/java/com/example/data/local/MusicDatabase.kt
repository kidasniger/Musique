package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Favorite
import com.example.data.model.LyricsEntity
import com.example.data.model.LyricsTranslation
import com.example.data.model.PlayHistory
import com.example.data.model.Playlist
import com.example.data.model.PlaylistTrack
import com.example.data.model.SearchHistory
import com.example.data.model.Track

@Database(
    entities = [
        Track::class,
        Playlist::class,
        PlaylistTrack::class,
        Favorite::class,
        PlayHistory::class,
        LyricsEntity::class,
        LyricsTranslation::class,
        SearchHistory::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun searchHistoryDao(): SearchHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN dateModified INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_title ON tracks (title)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_artist ON tracks (artist)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_album ON tracks (album)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_dateAdded ON tracks (dateAdded)")
                db.execSQL("ALTER TABLE lyrics ADD COLUMN notFoundAt INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lyrics_translations (
                        trackId INTEGER NOT NULL,
                        language TEXT NOT NULL,
                        linesJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(trackId, language),
                        FOREIGN KEY(trackId) REFERENCES tracks(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_lyrics_translations_trackId ON lyrics_translations (trackId)")
            }
        }

        fun create(context: Context): MusicDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MusicDatabase::class.java,
                "musicpro.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
