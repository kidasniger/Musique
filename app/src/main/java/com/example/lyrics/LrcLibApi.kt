package com.example.lyrics

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query
import kotlin.math.abs

@JsonClass(generateAdapter = true)
data class LrcLibTrackDto(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null
)

interface LrcLibApi {
    @GET("api/get")
    suspend fun getLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String,
        @Query("album_name") albumName: String? = null,
        @Query("duration") durationSec: Int? = null
    ): Response<LrcLibTrackDto>

    @GET("api/search")
    suspend fun searchByQuery(
        @Query("q") query: String
    ): Response<List<LrcLibTrackDto>>

    @GET("api/search")
    suspend fun searchLyrics(
        @Query("track_name") trackName: String,
        @Query("artist_name") artistName: String? = null
    ): Response<List<LrcLibTrackDto>>
}

object LrcLibMatcher {
    fun selectBestMatch(
        candidates: List<LrcLibTrackDto>,
        targetDurationSec: Int
    ): LrcLibTrackDto? {
        val withContent = candidates.filter {
            !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank()
        }
        if (withContent.isEmpty()) return null

        val durationFiltered = if (targetDurationSec > 0) {
            withContent.filter { dto ->
                val d = dto.duration ?: return@filter true
                abs(d - targetDurationSec.toDouble()) <= 3.0
            }
        } else {
            withContent
        }
        if (durationFiltered.isEmpty()) return null

        return durationFiltered.sortedWith(
            compareByDescending<LrcLibTrackDto> { !it.syncedLyrics.isNullOrBlank() }
                .thenBy { dto ->
                    val d = dto.duration
                    if (d != null && targetDurationSec > 0) abs(d - targetDurationSec.toDouble()) else 999.0
                }
        ).firstOrNull()
    }
}
