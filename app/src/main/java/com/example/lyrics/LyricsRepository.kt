package com.example.lyrics

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import com.example.data.model.LyricsEntity
import com.example.data.model.LyricsTranslation
import com.example.data.model.Track
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.util.NetworkMonitor
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
sealed class LyricsLoadState {
    data object Idle : LyricsLoadState()
    data object Loading : LyricsLoadState()
    data class Found(val source: String) : LyricsLoadState()
    data object NotFound : LyricsLoadState()
    data class Error(val message: String? = null) : LyricsLoadState()
}

data class BatchLyricsProgress(
    val processed: Int,
    val total: Int,
    val foundCount: Int,
    val currentTitle: String
)

class LyricsRepository(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val lrcLibApi: LrcLibApi,
    private val trackIdentifier: TrackIdentifier,
    private val networkMonitor: NetworkMonitor,
    moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    companion object {
        private const val NOT_FOUND_TTL_MS = 7L * 24 * 60 * 60 * 1000L
    }

    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    fun observeLyrics(trackId: Long): Flow<LyricsEntity?> = musicRepository.observeLyrics(trackId)

    fun observeTranslation(trackId: Long, language: String): Flow<LyricsTranslation?> =
        musicRepository.observeTranslation(trackId, language)

    fun decodeTranslatedLines(translation: LyricsTranslation?): List<String> {
        if (translation == null) return emptyList()
        return runCatching { stringListAdapter.fromJson(translation.linesJson) }.getOrNull() ?: emptyList()
    }

    suspend fun saveTranslation(trackId: Long, language: String, lines: List<String>) {
        val json = stringListAdapter.toJson(lines)
        musicRepository.saveTranslation(trackId, language, json)
    }

    suspend fun saveLyrics(trackId: Long, rawLrc: String?, plainLyrics: String?, source: String) {
        musicRepository.saveLyrics(trackId, rawLrc, plainLyrics, source)
    }

    /**
     * Pipeline: (1) Room cache -> (2) Embedded audio tags -> (3) Sidecar .lrc/.txt ->
     * (4) Online LRCLIB (with cleaned/identified track names) -> (5) NotFound cache.
     */
    suspend fun resolveLyrics(
        track: Track,
        forceRefresh: Boolean = false,
        allowAiIdentification: Boolean = true
    ): LyricsLoadState = withContext(Dispatchers.IO) {
        try {
            // 1. Room cache
            val cached = musicRepository.getLyrics(track.id)
            if (!forceRefresh && cached != null) {
                if (!cached.rawLrc.isNullOrBlank() || !cached.plainLyrics.isNullOrBlank()) {
                    return@withContext LyricsLoadState.Found(cached.source)
                }
                val nfAt = cached.notFoundAt
                if (nfAt != null && (System.currentTimeMillis() - nfAt) < NOT_FOUND_TTL_MS) {
                    return@withContext LyricsLoadState.NotFound
                }
            }

            // 2. Embedded lyrics in audio file
            val embedded = EmbeddedLyricsReader.readFromUri(context, track.contentUri)
            if (embedded != null && (!embedded.rawLrc.isNullOrBlank() || !embedded.plainLyrics.isNullOrBlank())) {
                val plain = embedded.plainLyrics ?: embedded.rawLrc?.let {
                    LrcParser.parseLrc(it).joinToString("\n") { line -> line.text }
                }
                musicRepository.saveLyrics(
                    trackId = track.id,
                    rawLrc = embedded.rawLrc,
                    plainLyrics = plain,
                    source = "embedded"
                )
                return@withContext LyricsLoadState.Found("embedded")
            }

            // 3. Sidecar .lrc / .txt (neighbor folder or user-selected SAF folder)
            val sidecar = findSidecarLyrics(track)
            if (sidecar != null) {
                val isLrc = LrcParser.hasLrcTimestamps(sidecar)
                val parsed = if (isLrc) LrcParser.parseLrc(sidecar) else emptyList()
                musicRepository.saveLyrics(
                    trackId = track.id,
                    rawLrc = if (parsed.isNotEmpty()) sidecar else null,
                    plainLyrics = if (parsed.isNotEmpty()) parsed.joinToString("\n") { it.text } else sidecar,
                    source = "sidecar"
                )
                return@withContext LyricsLoadState.Found("sidecar")
            }

            // 4. Online LRCLIB (if online)
            if (networkMonitor.isOnline.value) {
                val bestDto = queryLrcLibPipeline(track, allowAiIdentification)
                if (bestDto != null) {
                    musicRepository.saveLyrics(
                        trackId = track.id,
                        rawLrc = bestDto.syncedLyrics,
                        plainLyrics = bestDto.plainLyrics,
                        source = "lrclib"
                    )
                    return@withContext LyricsLoadState.Found("lrclib")
                }
                musicRepository.saveLyricsNotFound(track.id)
                return@withContext LyricsLoadState.NotFound
            }

            // Offline and no local hit
            LyricsLoadState.NotFound
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            LyricsLoadState.Error(t.localizedMessage)
        }
    }

    private suspend fun queryLrcLibPipeline(
        track: Track,
        allowAiIdentification: Boolean
    ): LrcLibTrackDto? {
        val durationSec = (track.durationMs / 1000L).toInt()
        val cleaned = TrackIdentifier.cleanMetadata(track.title, track.artist, track.album, track.folderPath)

        // Attempt with cleaned tags first
        val firstPass = fetchBestLrcLib(
            title = cleaned.title.ifBlank { track.title },
            artist = cleaned.artist,
            album = cleaned.album,
            durationSec = durationSec
        )
        if (firstPass != null) return firstPass

        // Identify real track name via MusicBrainz / gpt-oss and re-query LRCLIB
        val (autoVerified, candidates) = trackIdentifier.identifyOnlineBestMatch(track, allowAi = allowAiIdentification)
        val candidateToTry = autoVerified ?: candidates.firstOrNull()
        if (candidateToTry != null) {
            val secondPass = fetchBestLrcLib(
                title = candidateToTry.title,
                artist = candidateToTry.artist,
                album = candidateToTry.album.takeIf { it.isNotBlank() },
                durationSec = durationSec
            )
            if (secondPass != null) return secondPass
        }
        return null
    }

    private suspend fun fetchBestLrcLib(
        title: String,
        artist: String?,
        album: String?,
        durationSec: Int
    ): LrcLibTrackDto? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return null

        // 4a. GET api/get when artist is known
        if (!artist.isNullOrBlank()) {
            val getRes = runCatching {
                lrcLibApi.getLyrics(
                    trackName = cleanTitle,
                    artistName = artist.trim(),
                    albumName = album?.takeIf { it.isNotBlank() },
                    durationSec = durationSec.takeIf { it > 0 }
                )
            }.getOrNull()
            if (getRes != null && getRes.isSuccessful) {
                val body = getRes.body()
                if (body != null && (!body.syncedLyrics.isNullOrBlank() || !body.plainLyrics.isNullOrBlank())) {
                    return body
                }
            }
        }

        // 4b. GET api/search?q=<artist title>
        if (!artist.isNullOrBlank()) {
            val qRes = runCatching {
                lrcLibApi.searchByQuery("$artist $cleanTitle")
            }.getOrNull()
            if (qRes != null && qRes.isSuccessful) {
                val best = LrcLibMatcher.selectBestMatch(qRes.body().orEmpty(), durationSec)
                if (best != null) return best
            }
        }

        // 4c. GET api/search?track_name=<title>
        val tRes = runCatching {
            lrcLibApi.searchLyrics(trackName = cleanTitle, artistName = artist)
        }.getOrNull()
        if (tRes != null && tRes.isSuccessful) {
            val best = LrcLibMatcher.selectBestMatch(tRes.body().orEmpty(), durationSec)
            if (best != null) return best
        }

        return null
    }

    suspend fun searchOnlineManual(track: Track): Result<List<LrcLibTrackDto>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = TrackIdentifier.cleanMetadata(track.title, track.artist, track.album, track.folderPath)
            val results = mutableListOf<LrcLibTrackDto>()

            val titleQuery = cleaned.title.ifBlank { track.title }
            val artistQuery = cleaned.artist

            if (!artistQuery.isNullOrBlank()) {
                runCatching { lrcLibApi.searchLyrics(trackName = titleQuery, artistName = artistQuery) }
                    .getOrNull()?.takeIf { it.isSuccessful }?.body()?.let { results.addAll(it) }
                runCatching { lrcLibApi.searchByQuery("$artistQuery $titleQuery") }
                    .getOrNull()?.takeIf { it.isSuccessful }?.body()?.let { results.addAll(it) }
            }
            if (results.isEmpty()) {
                runCatching { lrcLibApi.searchLyrics(trackName = titleQuery, artistName = null) }
                    .getOrNull()?.takeIf { it.isSuccessful }?.body()?.let { results.addAll(it) }
            }

            results
                .filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
                .distinctBy { it.id ?: "${it.trackName}|${it.artistName}|${it.duration}".hashCode().toLong() }
                .sortedByDescending { !it.syncedLyrics.isNullOrBlank() }
        }
    }

    private suspend fun findSidecarLyrics(track: Track): String? {
        val baseNames = buildCandidateBaseNames(track)

        // Try direct file system sibling (works on Android <= 10 or when legacy path is readable)
        runCatching {
            if (track.folderPath.startsWith("/")) {
                val parent = File(track.folderPath).parentFile ?: File(track.folderPath)
                if (parent.isDirectory && parent.canRead()) {
                    for (base in baseNames) {
                        for (ext in listOf("lrc", "txt")) {
                            val candidate = File(parent, "$base.$ext")
                            if (candidate.isFile && candidate.canRead()) {
                                val text = candidate.readText(Charsets.UTF_8)
                                if (text.isNotBlank()) return text
                            }
                        }
                    }
                }
            }
        }

        // Try user-chosen SAF lyrics folder via DocumentsContract (zero extra dependency)
        val treeUriStr = prefsRepo.preferencesFlow.first().lyricsFolderTreeUri ?: return null
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val targetNames = baseNames.flatMap { base ->
                listOf("${base.lowercase()}.lrc", "${base.lowercase()}.txt")
            }.toSet()

            var matchUri: Uri? = null
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol)?.lowercase() else continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else ""
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR && name in targetNames) {
                        matchUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        break
                    }
                }
            }
            val foundUri = matchUri ?: return@runCatching null
            context.contentResolver.openInputStream(foundUri)?.bufferedReader()?.use { it.readText() }
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun buildCandidateBaseNames(track: Track): List<String> {
        val out = linkedSetOf<String>()
        val displayName = runCatching {
            context.contentResolver.query(
                Uri.parse(track.contentUri),
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()

        displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        if (track.folderPath.startsWith("/")) {
            File(track.folderPath).nameWithoutExtension.takeIf { it.isNotBlank() }?.let { out.add(it) }
        }
        val cleaned = TrackIdentifier.cleanMetadata(track.title, track.artist, track.album, track.folderPath)
        if (!cleaned.artist.isNullOrBlank() && cleaned.title.isNotBlank()) {
            out.add("${cleaned.artist} - ${cleaned.title}")
        }
        if (track.artist != "Unknown Artist" && track.title.isNotBlank()) {
            out.add("${track.artist} - ${track.title}")
        }
        if (cleaned.title.isNotBlank()) out.add(cleaned.title)
        if (track.title.isNotBlank()) out.add(track.title)
        return out.toList()
    }

    suspend fun exportSidecarLrc(track: Track, content: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeArtist = track.artist.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            val safeTitle = track.title.replace(Regex("""[\\/:*?"<>|]"""), "_").trim()
            val fileName = if (safeArtist.isNotBlank() && track.artist != "Unknown Artist") {
                "$safeArtist - $safeTitle.lrc"
            } else {
                "$safeTitle.lrc"
            }

            val treeUriStr = prefsRepo.preferencesFlow.first().lyricsFolderTreeUri
            if (!treeUriStr.isNullOrBlank()) {
                val treeUri = Uri.parse(treeUriStr)
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

                // Delete any existing file with same display name so we write fresh content
                runCatching {
                    context.contentResolver.query(
                        childrenUri,
                        arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        while (cursor.moveToNext()) {
                            val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                            if (name.equals(fileName, ignoreCase = true) && idCol >= 0) {
                                val existingUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idCol))
                                DocumentsContract.deleteDocument(context.contentResolver, existingUri)
                            }
                        }
                    }
                }

                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    "application/octet-stream",
                    fileName
                )
                if (createdUri != null) {
                    context.contentResolver.openOutputStream(createdUri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot write file")
                    return@runCatching fileName
                }
            }

            // Fallback: app-external Lyrics directory
            val baseDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "Lyrics").apply {
                mkdirs()
            }
            val outFile = File(baseDir, fileName)
            outFile.writeText(content, Charsets.UTF_8)
            outFile.absolutePath
        }
    }

    suspend fun importLrcFromUri(trackId: Long, uri: Uri): Result<LyricsEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Cannot read file")
            val parsed = LrcParser.parseLrc(text)
            val entity = if (parsed.isNotEmpty()) {
                LyricsEntity(
                    trackId = trackId,
                    rawLrc = text,
                    plainLyrics = parsed.joinToString("\n") { it.text },
                    source = "lrc_import"
                )
            } else {
                LyricsEntity(
                    trackId = trackId,
                    rawLrc = null,
                    plainLyrics = text,
                    source = "text_import"
                )
            }
            musicRepository.saveLyrics(entity.trackId, entity.rawLrc, entity.plainLyrics, entity.source)
            entity
        }
    }

    suspend fun fillMissingLibraryLyrics(
        onProgress: (BatchLyricsProgress) -> Unit
    ): BatchLyricsProgress = withContext(Dispatchers.IO) {
        val allTracks = musicRepository.getAllTracksSnapshot()
        val existingIds = musicRepository.getTrackIdsWithLyrics()
        val missing = allTracks.filter { it.id !in existingIds }
        var found = 0
        for ((index, track) in missing.withIndex()) {
            onProgress(BatchLyricsProgress(index, missing.size, found, track.title))
            val res = resolveLyrics(track, forceRefresh = false, allowAiIdentification = false)
            if (res is LyricsLoadState.Found) {
                found++
            }
            if (index < missing.lastIndex && networkMonitor.isOnline.value) {
                delay(1050L)
            }
        }
        val finalProgress = BatchLyricsProgress(missing.size, missing.size, found, "")
        onProgress(finalProgress)
        finalProgress
    }

    suspend fun deleteLyrics(trackId: Long) {
        musicRepository.deleteLyrics(trackId)
    }
}
