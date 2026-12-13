package com.example.lyrics

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class MusicBrainzArtistDto(
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzArtistCreditDto(
    val name: String? = null,
    val artist: MusicBrainzArtistDto? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzReleaseDto(
    val title: String? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzRecordingDto(
    val id: String? = null,
    val score: Int? = null,
    val title: String? = null,
    val length: Long? = null,
    @Json(name = "artist-credit") val artistCredit: List<MusicBrainzArtistCreditDto>? = null,
    val releases: List<MusicBrainzReleaseDto>? = null
)

@JsonClass(generateAdapter = true)
data class MusicBrainzSearchResponse(
    val recordings: List<MusicBrainzRecordingDto>? = null
)

interface MusicBrainzApi {
    @GET("ws/2/recording")
    suspend fun searchRecordings(
        @Query("query") query: String,
        @Query("fmt") format: String = "json",
        @Query("limit") limit: Int = 5
    ): MusicBrainzSearchResponse
}
