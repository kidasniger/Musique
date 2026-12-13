package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.model.Track
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.widget.MusicWidgetUpdater
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val sleepTimerRemainingMs: Long? = null,
    val audioOutputLabel: String = "Speaker"
)

class PlaybackController(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val prefsRepository: UserPreferencesRepository,
    val equalizerManager: EqualizerManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _bufferedMs = MutableStateFlow(0L)
    val bufferedMs: StateFlow<Long> = _bufferedMs.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val pendingActions = mutableListOf<(MediaController) -> Unit>()
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastRecordedTrackId: Long? = null
    private var trackPlayStartMs: Long = 0L

    private var trackById: Map<Long, Track> = emptyMap()

    init {
        refreshAudioOutput()
        connectController()
        scope.launch {
            val prefs = prefsRepository.preferencesFlow.first()
            equalizerManager.restorePreferences(
                enabled = prefs.equalizerEnabled,
                preset = prefs.equalizerPreset,
                bands = prefs.equalizerBands
            )
            _state.update {
                it.copy(
                    shuffleEnabled = prefs.shuffleEnabled,
                    repeatMode = prefs.repeatMode
                )
            }
        }
    }

    private fun runWithController(action: (MediaController) -> Unit) {
        val controller = mediaController
        if (controller != null) {
            action(controller)
        } else {
            pendingActions.add(action)
        }
    }

    private fun connectController() {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            attachPlayerListener(controller)
            scope.launch {
                val prefs = prefsRepository.preferencesFlow.first()
                controller.shuffleModeEnabled = prefs.shuffleEnabled
                controller.repeatMode = prefs.repeatMode
                val queued = pendingActions.toList()
                pendingActions.clear()
                if (queued.isNotEmpty()) {
                    if (controller.mediaItemCount == 0 && prefs.lastQueueIds.isNotEmpty()) {
                        restoreQueueIfNeeded(prefs.lastQueueIds, prefs.lastTrackId, prefs.lastPositionMs)
                    }
                    queued.forEach { it(controller) }
                } else if (controller.mediaItemCount == 0 && prefs.lastQueueIds.isNotEmpty()) {
                    restoreQueueIfNeeded(prefs.lastQueueIds, prefs.lastTrackId, prefs.lastPositionMs)
                } else {
                    syncFromController(controller)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private suspend fun restoreQueueIfNeeded(queueIds: List<Long>, lastTrackId: Long?, positionMs: Long) {
        val loaded = musicRepository.getTracksByIds(queueIds)
        val map = loaded.associateBy { it.id }
        val ordered = queueIds.mapNotNull { map[it] }
        if (ordered.isEmpty()) return
        trackById = trackById + map
        val index = ordered.indexOfFirst { it.id == lastTrackId }.coerceAtLeast(0)
        val controller = mediaController ?: return
        controller.setMediaItems(ordered.map { it.toMediaItem() }, index, positionMs)
        controller.prepare()
        _positionMs.value = positionMs.coerceAtLeast(0L)
        syncFromController(controller)
    }

    private fun attachPlayerListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    startPositionTicker()
                } else {
                    stopPositionTicker()
                    _positionMs.value = controller.currentPosition.coerceAtLeast(0L)
                    persistSnapshot()
                }
                updateWidget()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                flushPlayHistoryForPreviousTrack()
                syncFromController(controller)
                val newTrack = _state.value.currentTrack
                if (newTrack != null) {
                    lastRecordedTrackId = newTrack.id
                    trackPlayStartMs = System.currentTimeMillis()
                    scope.launch {
                        musicRepository.recordPlay(newTrack.id, 0L)
                    }
                }
                persistSnapshot()
                updateWidget()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                scope.launch { prefsRepository.setShuffleEnabled(shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.update { it.copy(repeatMode = repeatMode) }
                scope.launch { prefsRepository.setRepeatMode(repeatMode) }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncFromController(controller)
            }
        })
    }

    private fun syncFromController(controller: MediaController) {
        val queue = (0 until controller.mediaItemCount).mapNotNull { idx ->
            val id = controller.getMediaItemAt(idx).mediaId.toLongOrNull()
            id?.let { trackById[it] }
        }
        val currentIdx = controller.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val currentTrack = queue.getOrNull(currentIdx)
        val dur = controller.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        _positionMs.value = controller.currentPosition.coerceAtLeast(0L)
        _bufferedMs.value = controller.bufferedPosition.coerceAtLeast(0L)
        _state.update {
            it.copy(
                currentTrack = currentTrack,
                queue = queue,
                currentIndex = currentIdx,
                isPlaying = controller.isPlaying,
                durationMs = dur,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode
            )
        }
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (true) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val buf = controller.bufferedPosition.coerceAtLeast(0L)
                    if (_positionMs.value != pos) _positionMs.value = pos
                    if (_bufferedMs.value != buf) _bufferedMs.value = buf
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationMs
                        ?: 0L
                    if (_state.value.durationMs != dur) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    fun updateTrackMetadataInState(trackId: Long, title: String, artist: String, album: String) {
        val existing = trackById[trackId] ?: _state.value.queue.firstOrNull { it.id == trackId }
        if (existing != null) {
            val updated = existing.copy(title = title, artist = artist, album = album)
            trackById = trackById + (trackId to updated)
            _state.update { st ->
                st.copy(
                    currentTrack = if (st.currentTrack?.id == trackId) updated else st.currentTrack,
                    queue = st.queue.map { if (it.id == trackId) updated else it }
                )
            }
            updateWidget()
        }
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track)) {
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playTracks(queue, index, shuffle = false)
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        trackById = trackById + tracks.associateBy { it.id }
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        runWithController { controller ->
            controller.shuffleModeEnabled = shuffle
            controller.setMediaItems(tracks.map { it.toMediaItem() }, safeIdx, 0L)
            controller.prepare()
            controller.play()
            syncFromController(controller)
            persistSnapshot()
            updateWidget()
        }
    }

    fun togglePlayPause() {
        runWithController { controller ->
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                }
                controller.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        controller.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun seekBy(deltaMs: Long) {
        val controller = mediaController ?: return
        val args = Bundle().apply { putLong(MusicPlaybackService.ARG_DELTA_MS, deltaMs) }
        controller.sendCustomCommand(SessionCommand(MusicPlaybackService.CMD_SEEK_BY, Bundle.EMPTY), args)
        val dur = _state.value.durationMs.coerceAtLeast(1L)
        _positionMs.value = (_positionMs.value + deltaMs).coerceIn(0L, dur)
    }

    fun skipNext() {
        runWithController { controller ->
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
            } else if (controller.mediaItemCount > 0) {
                controller.seekTo(0, 0L)
            }
        }
    }

    fun skipPrevious() {
        runWithController { controller ->
            if (controller.currentPosition > 3500L) {
                controller.seekTo(0L)
                _positionMs.value = 0L
            } else if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
            } else {
                controller.seekTo(0L)
                _positionMs.value = 0L
            }
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun addToQueue(track: Track) {
        trackById = trackById + (track.id to track)
        runWithController { controller ->
            if (controller.mediaItemCount == 0) {
                playTrack(track)
            } else {
                controller.addMediaItem(track.toMediaItem())
                syncFromController(controller)
                persistSnapshot()
            }
        }
    }

    fun playNext(track: Track) {
        trackById = trackById + (track.id to track)
        runWithController { controller ->
            if (controller.mediaItemCount == 0) {
                playTrack(track)
            } else {
                val insertIdx = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
                controller.addMediaItem(insertIdx, track.toMediaItem())
                syncFromController(controller)
                persistSnapshot()
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        if (fromIndex !in 0 until controller.mediaItemCount || toIndex !in 0 until controller.mediaItemCount) return
        controller.moveMediaItem(fromIndex, toIndex)
        syncFromController(controller)
        persistSnapshot()
    }

    fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.removeMediaItem(index)
        syncFromController(controller)
        persistSnapshot()
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.seekTo(index, 0L)
        controller.play()
        syncFromController(controller)
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingMs = null) }
            return
        }
        var remaining = minutes * 60_000L
        _state.update { it.copy(sleepTimerRemainingMs = remaining) }
        sleepTimerJob = scope.launch {
            while (remaining > 0L) {
                delay(1000L)
                remaining -= 1000L
                _state.update { it.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L)) }
            }
            mediaController?.pause()
            _state.update { it.copy(sleepTimerRemainingMs = null) }
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        equalizerManager.setEnabled(enabled)
        saveEqPrefs()
    }

    fun selectEqualizerPreset(index: Int) {
        equalizerManager.selectPreset(index)
        saveEqPrefs()
    }

    fun setEqualizerBand(bandIndex: Int, levelMb: Int) {
        equalizerManager.setBandLevel(bandIndex, levelMb)
        saveEqPrefs()
    }

    private fun saveEqPrefs() {
        val eq = equalizerManager.state.value
        scope.launch {
            prefsRepository.setEqualizer(eq.enabled, eq.currentPreset, eq.bandLevels)
        }
    }

    fun refreshAudioOutput() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val preferred = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        } ?: devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        val label = when {
            preferred != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
                preferred.productName?.toString()?.takeIf { it.isNotBlank() } ?: deviceTypeName(preferred.type)
            preferred != null -> deviceTypeName(preferred.type)
            else -> "Speaker"
        }
        _state.update { it.copy(audioOutputLabel = label) }
    }

    private fun deviceTypeName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headphones"
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
        else -> "Speaker"
    }

    private fun flushPlayHistoryForPreviousTrack() {
        val prevId = lastRecordedTrackId ?: return
        val elapsed = (System.currentTimeMillis() - trackPlayStartMs).coerceIn(0L, 3_600_000L)
        if (elapsed >= 5000L) {
            scope.launch {
                musicRepository.recordPlay(prevId, elapsed)
            }
        }
    }

    private fun persistSnapshot() {
        val st = _state.value
        val ids = st.queue.map { it.id }
        val trackId = st.currentTrack?.id
        val pos = _positionMs.value
        scope.launch {
            prefsRepository.savePlaybackSnapshot(ids, trackId, pos)
        }
    }

    private fun updateWidget() {
        val st = _state.value
        scope.launch {
            MusicWidgetUpdater.update(context, st.currentTrack, st.isPlaying)
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri?.let { Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(metadata)
            .build()
    }
}
