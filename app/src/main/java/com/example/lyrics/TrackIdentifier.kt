package com.example.lyrics

import androidx.compose.runtime.Immutable
import com.example.data.model.Track
import com.example.groq.GroqRepository
import com.example.groq.GroqResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Immutable
data class CleanedTrackInfo(
    val title: String,
    val artist: String?,
    val album: String?
)

@Immutable
data class TrackMetadataCandidate(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long?,
    val source: String
)

class TrackIdentifier(
    private val musicBrainzApi: MusicBrainzApi,
    private val groqRepository: GroqRepository
) {
    private val mbRateLimitMutex = Mutex()
    private var lastMbRequestAt = 0L

    suspend fun identifyOnlineBestMatch(
        track: Track,
        allowAi: Boolean
    ): Pair<TrackMetadataCandidate?, List<TrackMetadataCandidate>> = withContext(Dispatchers.IO) {
        val cleaned = cleanMetadata(track.title, track.artist, track.album, track.folderPath)
        val candidates = mutableListOf<TrackMetadataCandidate>()

        // 1. Check MusicBrainz with cleaned local metadata if available
        if (cleaned.title.isNotBlank() && !cleaned.artist.isNullOrBlank()) {
            candidates.addAll(queryMusicBrainz(cleaned.title, cleaned.artist, track.durationMs))
        }

        // 2. If allowAi (and still no confident match or tags looked noisy/unknown), infer via gpt-oss + verify on MusicBrainz
        if (allowAi) {
            val contextHint = listOfNotNull(
                track.folderPath.takeIf { it.isNotBlank() },
                track.title
            ).joinToString(" / ")
            when (val aiRes = groqRepository.identifyTrackMetadata(track, contextHint)) {
                is GroqResult.Success -> {
                    val inferred = aiRes.data
                    val cleanAi = cleanMetadata(inferred.title, inferred.artist, inferred.album)
                    if (cleanAi.title.isNotBlank() && !cleanAi.artist.isNullOrBlank()) {
                        val verified = queryMusicBrainz(cleanAi.title, cleanAi.artist, track.durationMs)
                        if (verified.isNotEmpty()) {
                            candidates.addAll(verified)
                        } else {
                            candidates.add(
                                TrackMetadataCandidate(
                                    title = cleanAi.title,
                                    artist = cleanAi.artist,
                                    album = cleanAi.album ?: track.album.takeIf { !isUnknownValue(it) }.orEmpty(),
                                    durationMs = track.durationMs,
                                    source = "ai_guess"
                                )
                            )
                        }
                    }
                }
                else -> Unit
            }
        }

        val deduped = candidates
            .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
            .take(5)

        val autoVerified = deduped.firstOrNull { candidate ->
            candidate.source == "musicbrainz" &&
                (candidate.durationMs == null || track.durationMs <= 0L ||
                    abs(candidate.durationMs - track.durationMs) <= 3000L)
        }
        autoVerified to deduped
    }

    private suspend fun queryMusicBrainz(
        title: String,
        artist: String,
        targetDurationMs: Long
    ): List<TrackMetadataCandidate> {
        val escapedTitle = escapeLucene(title)
        val escapedArtist = escapeLucene(artist)
        val query = """recording:"$escapedTitle" AND artist:"$escapedArtist""""

        return mbRateLimitMutex.withLock {
            val now = System.currentTimeMillis()
            val wait = 1050L - (now - lastMbRequestAt)
            if (wait > 0L) delay(wait)
            lastMbRequestAt = System.currentTimeMillis()

            runCatching {
                val resp = musicBrainzApi.searchRecordings(query = query, limit = 5)
                (resp.recordings ?: emptyList())
                    .mapNotNull { rec ->
                        val recTitle = rec.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        val recArtist = rec.artistCredit
                            ?.joinToString("") { credit ->
                                credit.name ?: credit.artist?.name.orEmpty()
                            }
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?: artist
                        val recAlbum = rec.releases?.firstOrNull()?.title?.trim().orEmpty()
                        TrackMetadataCandidate(
                            title = recTitle,
                            artist = recArtist,
                            album = recAlbum,
                            durationMs = rec.length,
                            source = "musicbrainz"
                        )
                    }
                    .sortedBy { cand ->
                        if (cand.durationMs != null && targetDurationMs > 0L) {
                            abs(cand.durationMs - targetDurationMs)
                        } else {
                            Long.MAX_VALUE
                        }
                    }
            }.getOrElse { emptyList() }
        }
    }

    private fun escapeLucene(value: String): String {
        return value.replace("\"", "\\\"").trim()
    }

    companion object {
        private val extensionRegex = Regex("""\.(mp3|flac|m4a|mp4|ogg|opus|wav|aac|wma|webm)$""", RegexOption.IGNORE_CASE)
        private val leadingNumberRegex = Regex("""^\s*\d{1,3}[\s._-]+(?=\p{L}|\p{N})""")
        private val featParenRegex = Regex("""[\[(]\s*(?:feat\.?|ft\.?|featuring)\b[^\]\)]*[\])]""", RegexOption.IGNORE_CASE)
        private val featInlineRegex = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.+$""", RegexOption.IGNORE_CASE)
        private val officialJunkRegex = Regex(
            """[\[(]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric\s*video|visualizer)|lyrics?|hd|hq|4k|audio|remaster(?:ed)?(?:\s*\d{4})?|live|explicit|clean|kbps|\d{2,3}k)\s*[\])]""",
            RegexOption.IGNORE_CASE
        )
        private val remasterDashRegex = Regex("""\s*-\s*remaster(?:ed)?(?:\s*\d{4})?\s*$""", RegexOption.IGNORE_CASE)
        private val downloadNoiseRegex = Regex(
            """\b(?:y2mate(?:\.com)?|ytmp3(?:\.cc)?|mp3juices|snaptube|savemp3|pagalworld|djpunjab|mr-jatt|www\.[a-z0-9.-]+\.[a-z]{2,}|(?:64|96|128|160|192|256|320)\s*k(?:bps)?)\b""",
            RegexOption.IGNORE_CASE
        )
        private val multiSpaceRegex = Regex("""\s+""")

        fun isUnknownValue(value: String?): Boolean {
            if (value.isNullOrBlank()) return true
            val low = value.trim().lowercase()
            return low == "<unknown>" ||
                low == "unknown" ||
                low == "unknown artist" ||
                low == "unknown album" ||
                low == "artiste inconnu" ||
                low == "album inconnu" ||
                low == "various artists" ||
                low == "null"
        }

        fun cleanMetadata(
            rawTitle: String,
            rawArtist: String?,
            rawAlbum: String? = null,
            folderOrFilename: String? = null
        ): CleanedTrackInfo {
            var title = cleanSingleField(rawTitle)
            var artist = rawArtist?.takeIf { !isUnknownValue(it) }?.let { cleanSingleField(it) }?.takeIf { it.isNotBlank() }
            val album = rawAlbum?.takeIf { !isUnknownValue(it) }?.let { cleanSingleField(it) }?.takeIf { it.isNotBlank() }

            if (title.isBlank() && !folderOrFilename.isNullOrBlank()) {
                title = cleanSingleField(folderOrFilename.substringAfterLast('/'))
            }

            if (artist == null && title.contains(" - ")) {
                val parts = title.split(" - ", limit = 2)
                val candArtist = parts[0].trim()
                val candTitle = parts[1].trim()
                if (candArtist.isNotBlank() && candTitle.isNotBlank()) {
                    artist = candArtist
                    title = candTitle
                }
            }

            return CleanedTrackInfo(
                title = title,
                artist = artist,
                album = album
            )
        }

        fun cleanSingleField(raw: String): String {
            var s = raw.trim()
            s = extensionRegex.replace(s, "")
            s = s.replace('_', ' ')
            s = leadingNumberRegex.replace(s, "")
            s = featParenRegex.replace(s, " ")
            s = officialJunkRegex.replace(s, " ")
            s = remasterDashRegex.replace(s, " ")
            s = downloadNoiseRegex.replace(s, " ")
            s = featInlineRegex.replace(s, "")
            s = s.replace(Regex("""\(\s*\)|\[\s*]"""), " ")
            s = multiSpaceRegex.replace(s, " ").trim().trim('-', '|', '•').trim()
            return s
        }
    }
}
