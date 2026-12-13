package com.example.ui.viewmodel

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MusicProApp
import com.example.data.model.LyricsEntity
import com.example.data.model.Track
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.LyricsDisplayMode
import com.example.groq.GroqResult
import com.example.groq.GroqWhisperSegment
import com.example.groq.GroqWhisperWord
import com.example.groq.WhisperLyricsProcessor
import com.example.lyrics.AudioTagWriter
import com.example.lyrics.LrcLibTrackDto
import com.example.lyrics.LrcParser
import com.example.lyrics.LyricLine
import com.example.lyrics.LyricsLoadState
import com.example.lyrics.TagUpdatePayload
import com.example.lyrics.TagWriteResult
import com.example.lyrics.TrackMetadataCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class LyricsActionStatus {
    IDLE, LOADING, SAVED, IMPORTED, OFFLINE, ERROR
}

enum class WhisperStage {
    IDLE, PREPARING, UPLOADING, TRANSCRIBING, ALIGNING, DONE, ERROR
}

@Immutable
data class WhisperUiState(
    val stage: WhisperStage = WhisperStage.IDLE,
    val progress: Float = 0f,
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val etaSeconds: Int? = null,
    val zarmaFallbackUsed: Boolean = false,
    val error: GroqResult<Nothing>? = null
)

@Immutable
sealed class EmbedUiState {
    data object Idle : EmbedUiState()
    data object Writing : EmbedUiState()
    data class RequiresPermission(val track: Track, val intentSender: IntentSender) : EmbedUiState()
    data class UnsupportedFormat(val formatLabel: String, val track: Track) : EmbedUiState()
    data class Success(val updatedFile: Boolean) : EmbedUiState()
    data class Failure(val message: String) : EmbedUiState()
}

@Immutable
sealed class TrackIdentifyUiState {
    data object Idle : TrackIdentifyUiState()
    data object Loading : TrackIdentifyUiState()
    data class Candidates(val track: Track, val items: List<TrackMetadataCandidate>) : TrackIdentifyUiState()
    data object Empty : TrackIdentifyUiState()
    data class Error(val message: String?) : TrackIdentifyUiState()
}

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsAiViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MusicProApp).container
    private val lyricsRepo = container.lyricsRepository
    private val groqRepo = container.groqRepository
    private val musicRepo = container.musicRepository
    private val prefsRepo = container.preferencesRepository
    private val audioPreparer = container.audioPreparer
    private val trackIdentifier = container.trackIdentifier
    private val playback = container.playbackController

    val currentLyricsEntity: StateFlow<LyricsEntity?> = playback.state
        .map { it.currentTrack?.id }
        .distinctUntilChanged()
        .flatMapLatest { trackId ->
            if (trackId == null) flowOf(null) else lyricsRepo.observeLyrics(trackId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val parsedLyrics: StateFlow<List<LyricLine>> = currentLyricsEntity
        .map { entity -> LrcParser.parse(entity?.rawLrc, entity?.plainLyrics) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lyricsDisplayMode: StateFlow<LyricsDisplayMode> = prefsRepo.preferencesFlow
        .map { it.lyricsDisplayMode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, LyricsDisplayMode.BILINGUAL)

    val translatedLines: StateFlow<List<String>> = combine(
        playback.state.map { it.currentTrack?.id }.distinctUntilChanged(),
        prefsRepo.preferencesFlow.map { it.translationLanguage }.distinctUntilChanged()
    ) { trackId, lang -> trackId to lang }
        .flatMapLatest { (trackId, lang) ->
            if (trackId == null) flowOf(emptyList())
            else lyricsRepo.observeTranslation(trackId, lang).map { lyricsRepo.decodeTranslatedLines(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _lyricsLoadState = MutableStateFlow<LyricsLoadState>(LyricsLoadState.Idle)
    val lyricsLoadState: StateFlow<LyricsLoadState> = _lyricsLoadState.asStateFlow()

    private val _onlineSearchResults = MutableStateFlow<List<LrcLibTrackDto>>(emptyList())
    val onlineSearchResults: StateFlow<List<LrcLibTrackDto>> = _onlineSearchResults.asStateFlow()

    private val _lyricsStatus = MutableStateFlow(LyricsActionStatus.IDLE)
    val lyricsStatus: StateFlow<LyricsActionStatus> = _lyricsStatus.asStateFlow()

    private val _karaokeMode = MutableStateFlow(false)
    val karaokeMode: StateFlow<Boolean> = _karaokeMode.asStateFlow()

    private val _whisperState = MutableStateFlow(WhisperUiState())
    val whisperState: StateFlow<WhisperUiState> = _whisperState.asStateFlow()

    private val _isTranslating = MutableStateFlow(false)
    val isTranslating: StateFlow<Boolean> = _isTranslating.asStateFlow()

    private val _translationError = MutableStateFlow<GroqResult<Nothing>?>(null)
    val translationError: StateFlow<GroqResult<Nothing>?> = _translationError.asStateFlow()

    private val _embedState = MutableStateFlow<EmbedUiState>(EmbedUiState.Idle)
    val embedState: StateFlow<EmbedUiState> = _embedState.asStateFlow()

    private val _identifyState = MutableStateFlow<TrackIdentifyUiState>(TrackIdentifyUiState.Idle)
    val identifyState: StateFlow<TrackIdentifyUiState> = _identifyState.asStateFlow()

    private var whisperJob: Job? = null
    private var translateJob: Job? = null
    private var identifyJob: Job? = null
    private var pendingTempFile: File? = null
    private var pendingPermissionTrack: Track? = null
    private var activeResolveJob: Job? = null

    init {
        viewModelScope.launch {
            playback.state
                .map { it.currentTrack }
                .distinctUntilChangedBy { it?.id }
                .collectLatest { track ->
                    _onlineSearchResults.value = emptyList()
                    _translationError.value = null
                    _identifyState.value = TrackIdentifyUiState.Idle
                    clearPendingTempFile()
                    _embedState.value = EmbedUiState.Idle

                    if (track == null) {
                        _lyricsLoadState.value = LyricsLoadState.Idle
                    } else {
                        _lyricsLoadState.value = LyricsLoadState.Loading
                        _lyricsLoadState.value = lyricsRepo.resolveLyrics(track, forceRefresh = false)
                    }
                }
        }
    }

    fun toggleKaraokeMode() {
        _karaokeMode.value = !_karaokeMode.value
    }

    fun retryLoadLyrics(track: Track) {
        activeResolveJob?.cancel()
        activeResolveJob = viewModelScope.launch {
            _lyricsLoadState.value = LyricsLoadState.Loading
            _lyricsLoadState.value = lyricsRepo.resolveLyrics(track, forceRefresh = true)
        }
    }

    fun importLrcFile(trackId: Long, uri: Uri) {
        viewModelScope.launch {
            _lyricsStatus.value = LyricsActionStatus.LOADING
            val result = lyricsRepo.importLrcFromUri(trackId, uri)
            if (result.isSuccess) {
                val entity = result.getOrNull()
                _lyricsLoadState.value = LyricsLoadState.Found(entity?.source ?: "lrc_import")
                _lyricsStatus.value = LyricsActionStatus.IMPORTED
            } else {
                _lyricsStatus.value = LyricsActionStatus.ERROR
            }
        }
    }

    fun saveManualLyrics(trackId: Long, text: String) {
        viewModelScope.launch {
            val parsed = LrcParser.parseLrc(text)
            val source = if (parsed.isNotEmpty()) {
                lyricsRepo.saveLyrics(trackId, rawLrc = text, plainLyrics = parsed.joinToString("\n") { it.text }, source = "manual_lrc")
                "manual_lrc"
            } else {
                lyricsRepo.saveLyrics(trackId, rawLrc = null, plainLyrics = text, source = "manual_plain")
                "manual_plain"
            }
            _lyricsLoadState.value = LyricsLoadState.Found(source)
            _lyricsStatus.value = LyricsActionStatus.SAVED
        }
    }

    fun searchOnlineLyrics(track: Track) {
        viewModelScope.launch {
            if (!container.networkMonitor.isOnline.value) {
                _lyricsStatus.value = LyricsActionStatus.OFFLINE
                return@launch
            }
            _lyricsStatus.value = LyricsActionStatus.LOADING
            val res = lyricsRepo.searchOnlineManual(track)
            res.onSuccess { list ->
                _onlineSearchResults.value = list
                _lyricsStatus.value = LyricsActionStatus.IDLE
            }.onFailure {
                _lyricsStatus.value = LyricsActionStatus.ERROR
            }
        }
    }

    fun applyOnlineLyrics(trackId: Long, dto: LrcLibTrackDto) {
        viewModelScope.launch {
            lyricsRepo.saveLyrics(
                trackId = trackId,
                rawLrc = dto.syncedLyrics,
                plainLyrics = dto.plainLyrics,
                source = "lrclib"
            )
            _onlineSearchResults.value = emptyList()
            _lyricsLoadState.value = LyricsLoadState.Found("lrclib")
            _lyricsStatus.value = LyricsActionStatus.SAVED
        }
    }

    fun clearOnlineResults() {
        _onlineSearchResults.value = emptyList()
    }

    fun clearLyricsStatus() {
        _lyricsStatus.value = LyricsActionStatus.IDLE
    }

    fun generateWhisperLyrics(track: Track) {
        whisperJob?.cancel()
        whisperJob = viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            val selectedLyricsLang = prefs.lyricsLanguage.trim().lowercase()
            val isZarmaFallback = selectedLyricsLang == "dje" ||
                (selectedLyricsLang == "auto" && prefs.appLanguage == AppLanguage.DJE)
            val whisperLangParam: String? = when {
                selectedLyricsLang == "auto" || selectedLyricsLang == "dje" -> null
                else -> selectedLyricsLang
            }

            val initialEtaSec = ((track.durationMs / 1000L) / 8L).coerceIn(6L, 180L).toInt()
            _whisperState.value = WhisperUiState(
                stage = WhisperStage.PREPARING,
                progress = 0.05f,
                etaSeconds = initialEtaSec,
                zarmaFallbackUsed = isZarmaFallback
            )

            var workDir: File? = null
            val startedMs = System.currentTimeMillis()
            try {
                val (dir, chunks) = audioPreparer.prepareChunks(track) { prepProg ->
                    _whisperState.value = _whisperState.value.copy(
                        stage = WhisperStage.PREPARING,
                        progress = (0.05f + prepProg * 0.2f).coerceIn(0f, 0.25f)
                    )
                }
                workDir = dir

                val combinedSegments = mutableListOf<GroqWhisperSegment>()
                val combinedWords = mutableListOf<GroqWhisperWord>()
                val promptHint = listOfNotNull(
                    track.artist.takeIf { it.isNotBlank() && it != "Unknown Artist" },
                    track.title.takeIf { it.isNotBlank() }
                ).joinToString(" - ").takeIf { it.isNotBlank() }

                for ((idx, chunk) in chunks.withIndex()) {
                    _whisperState.value = _whisperState.value.copy(
                        stage = WhisperStage.UPLOADING,
                        currentChunk = idx + 1,
                        totalChunks = chunks.size,
                        progress = 0.25f + (idx.toFloat() / chunks.size) * 0.6f
                    )

                    _whisperState.value = _whisperState.value.copy(stage = WhisperStage.TRANSCRIBING)

                    when (
                        val res = groqRepo.transcribeAudioChunk(
                            audioFile = chunk.file,
                            mimeType = chunk.mimeType,
                            languageIsoCode = whisperLangParam,
                            promptHint = promptHint
                        )
                    ) {
                        is GroqResult.Success -> {
                            val offsetSec = chunk.offsetMs / 1000.0
                            res.data.segments.orEmpty().forEach { seg ->
                                combinedSegments.add(
                                    seg.copy(
                                        start = seg.start?.plus(offsetSec),
                                        end = seg.end?.plus(offsetSec)
                                    )
                                )
                            }
                            res.data.words.orEmpty().forEach { w ->
                                combinedWords.add(
                                    w.copy(
                                        start = w.start?.plus(offsetSec),
                                        end = w.end?.plus(offsetSec)
                                    )
                                )
                            }
                            val elapsedSec = ((System.currentTimeMillis() - startedMs) / 1000.0).coerceAtLeast(1.0)
                            val doneFraction = (idx + 1).toDouble() / chunks.size.toDouble()
                            val remainingEta = if (doneFraction > 0.0 && idx < chunks.lastIndex) {
                                ((elapsedSec / doneFraction) * (1.0 - doneFraction)).toInt().coerceAtLeast(1)
                            } else 1
                            _whisperState.value = _whisperState.value.copy(
                                etaSeconds = remainingEta,
                                progress = 0.25f + ((idx + 1).toFloat() / chunks.size) * 0.65f
                            )
                        }
                        is GroqResult.MissingApiKey -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.Offline -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.InvalidKey -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.QuotaExceeded -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.PayloadTooLarge -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.ServerError -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.Timeout -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                        is GroqResult.ApiError -> {
                            _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ERROR, error = res)
                            return@launch
                        }
                    }
                }

                // Check if plain-only lyrics already exist for forced alignment
                val existing = musicRepo.getLyrics(track.id)
                val existingPlain = existing?.plainLyrics?.takeIf { it.isNotBlank() }
                val hasExistingSync = existing?.rawLrc?.let { LrcParser.hasLrcTimestamps(it) } == true

                val alignedLrc = if (!hasExistingSync && existingPlain != null && combinedWords.isNotEmpty()) {
                    _whisperState.value = _whisperState.value.copy(stage = WhisperStage.ALIGNING, progress = 0.92f)
                    WhisperLyricsProcessor.alignPlainLyricsWithWords(existingPlain, combinedWords)
                } else null

                if (alignedLrc != null) {
                    lyricsRepo.saveLyrics(
                        trackId = track.id,
                        rawLrc = alignedLrc,
                        plainLyrics = existingPlain,
                        source = "whisper_aligned"
                    )
                    _lyricsLoadState.value = LyricsLoadState.Found("whisper_aligned")
                } else {
                    val lrcText = WhisperLyricsProcessor.buildLrcFromWhisper(combinedSegments, combinedWords)
                    if (lrcText.isBlank()) {
                        _whisperState.value = _whisperState.value.copy(
                            stage = WhisperStage.ERROR,
                            error = GroqResult.ApiError(null, "empty_whisper", "No speech detected in audio")
                        )
                        return@launch
                    }
                    val plainText = LrcParser.parseLrc(lrcText).joinToString("\n") { it.text }
                    lyricsRepo.saveLyrics(
                        trackId = track.id,
                        rawLrc = lrcText,
                        plainLyrics = plainText,
                        source = "whisper"
                    )
                    _lyricsLoadState.value = LyricsLoadState.Found("whisper")
                }

                _whisperState.value = WhisperUiState(
                    stage = WhisperStage.DONE,
                    progress = 1f,
                    currentChunk = chunks.size,
                    totalChunks = chunks.size,
                    etaSeconds = 0,
                    zarmaFallbackUsed = isZarmaFallback
                )
            } catch (ce: CancellationException) {
                _whisperState.value = WhisperUiState(stage = WhisperStage.IDLE)
                throw ce
            } catch (t: Throwable) {
                _whisperState.value = _whisperState.value.copy(
                    stage = WhisperStage.ERROR,
                    error = GroqResult.ApiError(null, null, t.localizedMessage ?: "Whisper error")
                )
            } finally {
                withContext(NonCancellable) {
                    workDir?.deleteRecursively()
                }
            }
        }
    }

    fun cancelWhisper() {
        whisperJob?.cancel()
        whisperJob = null
        _whisperState.value = WhisperUiState(stage = WhisperStage.IDLE)
    }

    fun clearWhisperState() {
        _whisperState.value = WhisperUiState(stage = WhisperStage.IDLE)
    }

    fun translateCurrentLyrics(track: Track) {
        val lines = parsedLyrics.value.map { it.text }
        if (lines.isEmpty()) return

        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            _isTranslating.value = true
            _translationError.value = null
            try {
                val prefs = prefsRepo.preferencesFlow.first()
                val targetCode = prefs.translationLanguage.ifBlank { "fr" }
                val targetName = languageDisplayName(targetCode)

                when (val res = groqRepo.translateLines(lines, targetName)) {
                    is GroqResult.Success -> {
                        lyricsRepo.saveTranslation(track.id, targetCode, res.data)
                        if (prefs.lyricsDisplayMode == LyricsDisplayMode.ORIGINAL_ONLY) {
                            prefsRepo.setLyricsDisplayMode(LyricsDisplayMode.BILINGUAL)
                        }
                    }
                    is GroqResult.MissingApiKey -> _translationError.value = res
                    is GroqResult.Offline -> _translationError.value = res
                    is GroqResult.InvalidKey -> _translationError.value = res
                    is GroqResult.QuotaExceeded -> _translationError.value = res
                    is GroqResult.PayloadTooLarge -> _translationError.value = res
                    is GroqResult.ServerError -> _translationError.value = res
                    is GroqResult.Timeout -> _translationError.value = res
                    is GroqResult.ApiError -> _translationError.value = res
                }
            } finally {
                _isTranslating.value = false
            }
        }
    }

    fun setDisplayMode(mode: LyricsDisplayMode) {
        viewModelScope.launch { prefsRepo.setLyricsDisplayMode(mode) }
    }

    fun clearTranslationError() {
        _translationError.value = null
    }

    fun embedLyricsIntoAudio(track: Track) {
        viewModelScope.launch {
            val entity = currentLyricsEntity.value
            if (entity == null || (entity.rawLrc.isNullOrBlank() && entity.plainLyrics.isNullOrBlank())) {
                return@launch
            }
            _embedState.value = EmbedUiState.Writing
            val payload = TagUpdatePayload(
                plainLyrics = entity.plainLyrics,
                rawLrc = entity.rawLrc
            )
            handleTagWriteResult(
                track = track,
                res = AudioTagWriter.embedTagsIntoTrack(getApplication(), track, payload)
            )
        }
    }

    fun onEmbedWritePermissionResult(granted: Boolean) {
        val track = pendingPermissionTrack
        val tempFile = pendingTempFile
        pendingPermissionTrack = null
        pendingTempFile = null

        if (!granted || track == null || tempFile == null) {
            tempFile?.delete()
            _embedState.value = EmbedUiState.Idle
            return
        }

        viewModelScope.launch {
            _embedState.value = EmbedUiState.Writing
            when (val res = AudioTagWriter.finalizeTempFileAfterPermission(getApplication(), track, tempFile)) {
                is TagWriteResult.Success -> _embedState.value = EmbedUiState.Success(updatedFile = true)
                is TagWriteResult.Failure -> _embedState.value = EmbedUiState.Failure(res.message)
                else -> _embedState.value = EmbedUiState.Failure("Permission denied")
            }
        }
    }

    fun exportSidecarLrc(track: Track) {
        viewModelScope.launch {
            val entity = currentLyricsEntity.value ?: return@launch
            val content = entity.rawLrc?.takeIf { it.isNotBlank() }
                ?: entity.plainLyrics?.takeIf { it.isNotBlank() }
                ?: return@launch
            _embedState.value = EmbedUiState.Writing
            val res = lyricsRepo.exportSidecarLrc(track, content)
            _embedState.value = if (res.isSuccess) {
                EmbedUiState.Success(updatedFile = false)
            } else {
                EmbedUiState.Failure(res.exceptionOrNull()?.localizedMessage ?: "Export error")
            }
        }
    }

    fun resetEmbedState() {
        clearPendingTempFile()
        _embedState.value = EmbedUiState.Idle
    }

    fun identifyTrack(track: Track) {
        identifyJob?.cancel()
        identifyJob = viewModelScope.launch {
            _identifyState.value = TrackIdentifyUiState.Loading
            try {
                val (best, list) = trackIdentifier.identifyOnlineBestMatch(track, allowAi = true)
                val merged = buildList {
                    best?.let { add(it) }
                    list.forEach { cand ->
                        if (none { it.title.equals(cand.title, true) && it.artist.equals(cand.artist, true) }) {
                            add(cand)
                        }
                    }
                }.take(5)
                _identifyState.value = if (merged.isEmpty()) {
                    TrackIdentifyUiState.Empty
                } else {
                    TrackIdentifyUiState.Candidates(track, merged)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _identifyState.value = TrackIdentifyUiState.Error(t.localizedMessage)
            }
        }
    }

    fun applyIdentifiedCandidate(
        track: Track,
        candidate: TrackMetadataCandidate,
        alsoWriteFileTags: Boolean
    ) {
        viewModelScope.launch {
            val finalAlbum = candidate.album.ifBlank { track.album }
            musicRepo.updateTrackMetadata(track.id, candidate.title, candidate.artist, finalAlbum)
            playback.updateTrackMetadataInState(track.id, candidate.title, candidate.artist, finalAlbum)
            _identifyState.value = TrackIdentifyUiState.Idle

            val updatedTrack = track.copy(
                title = candidate.title,
                artist = candidate.artist,
                album = finalAlbum
            )
            if (alsoWriteFileTags) {
                val cur = musicRepo.getLyrics(track.id)
                _embedState.value = EmbedUiState.Writing
                val res = AudioTagWriter.embedTagsIntoTrack(
                    context = getApplication(),
                    track = updatedTrack,
                    payload = TagUpdatePayload(
                        plainLyrics = cur?.plainLyrics,
                        rawLrc = cur?.rawLrc,
                        newTitle = candidate.title,
                        newArtist = candidate.artist,
                        newAlbum = finalAlbum.takeIf { it.isNotBlank() && it != "Unknown Album" }
                    )
                )
                handleTagWriteResult(updatedTrack, res)
            }

            _lyricsLoadState.value = LyricsLoadState.Loading
            _lyricsLoadState.value = lyricsRepo.resolveLyrics(
                track = updatedTrack,
                forceRefresh = true,
                allowAiIdentification = false
            )
        }
    }

    fun dismissIdentify() {
        identifyJob?.cancel()
        _identifyState.value = TrackIdentifyUiState.Idle
    }

    private fun handleTagWriteResult(track: Track, res: TagWriteResult) {
        when (res) {
            is TagWriteResult.Success -> _embedState.value = EmbedUiState.Success(updatedFile = true)
            is TagWriteResult.RequiresPermission -> {
                clearPendingTempFile()
                pendingPermissionTrack = track
                pendingTempFile = res.preparedTempFile
                _embedState.value = EmbedUiState.RequiresPermission(track, res.intentSender)
            }
            is TagWriteResult.UnsupportedFormat -> {
                _embedState.value = EmbedUiState.UnsupportedFormat(res.formatLabel, track)
            }
            is TagWriteResult.Failure -> {
                _embedState.value = EmbedUiState.Failure(res.message)
            }
        }
    }

    private fun clearPendingTempFile() {
        pendingTempFile?.delete()
        pendingTempFile = null
        pendingPermissionTrack = null
    }

    private fun languageDisplayName(code: String): String = when (code.lowercase()) {
        "fr" -> "French"
        "en" -> "English"
        "ar" -> "Arabic"
        "ha" -> "Hausa"
        "es" -> "Spanish"
        "de" -> "German"
        "pt" -> "Portuguese"
        "it" -> "Italian"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        else -> code
    }

    override fun onCleared() {
        super.onCleared()
        clearPendingTempFile()
    }
}
