package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.LyricsEntity
import com.example.data.model.Track
import com.example.data.preferences.LyricsDisplayMode
import com.example.groq.GroqResult
import com.example.lyrics.LrcLibTrackDto
import com.example.lyrics.LrcParser
import com.example.lyrics.LyricLine
import com.example.lyrics.LyricsLoadState
import com.example.lyrics.TrackMetadataCandidate
import com.example.playback.PlaybackUiState
import com.example.ui.components.GlassCircleIconButton
import com.example.ui.components.groqErrorText
import com.example.ui.components.rememberArtworkPaletteColors
import com.example.ui.glass.LocalGlassConfig
import com.example.ui.glass.glass
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.viewmodel.EmbedUiState
import com.example.ui.viewmodel.LyricsActionStatus
import com.example.ui.viewmodel.TrackIdentifyUiState
import com.example.ui.viewmodel.WhisperStage
import com.example.ui.viewmodel.WhisperUiState
import com.example.util.TimeFormatter
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LyricsScreen(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    lyricsEntity: LyricsEntity?,
    lines: List<LyricLine>,
    lyricsLoadState: LyricsLoadState,
    karaokeMode: Boolean,
    displayMode: LyricsDisplayMode,
    translatedLines: List<String>,
    isTranslating: Boolean,
    translationError: GroqResult<Nothing>?,
    whisperState: WhisperUiState,
    embedState: EmbedUiState,
    identifyState: TrackIdentifyUiState,
    status: LyricsActionStatus,
    onlineResults: List<LrcLibTrackDto>,
    onBack: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleKaraoke: () -> Unit,
    onRetryLoad: (Track) -> Unit,
    onImportLrcUri: (Long, Uri) -> Unit,
    onSaveManualLyrics: (Long, String) -> Unit,
    onSearchOnline: (Track) -> Unit,
    onApplyOnlineResult: (Long, LrcLibTrackDto) -> Unit,
    onGenerateWhisper: (Track) -> Unit,
    onCancelWhisper: () -> Unit,
    onClearWhisper: () -> Unit,
    onTranslate: (Track) -> Unit,
    onSelectDisplayMode: (LyricsDisplayMode) -> Unit,
    onClearTranslationError: () -> Unit,
    onEmbedLyrics: (Track) -> Unit,
    onEmbedPermissionResult: (Boolean) -> Unit,
    onExportSidecar: (Track) -> Unit,
    onResetEmbedState: () -> Unit,
    onIdentifyTrack: (Track) -> Unit,
    onApplyCandidate: (Track, TrackMetadataCandidate, Boolean) -> Unit,
    onDismissIdentify: () -> Unit,
    onClearStatus: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack
    val (dominant, muted) = rememberArtworkPaletteColors(track?.artworkUri)

    var showEditDialog by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showEmbedConfirmDialog by remember { mutableStateOf(false) }

    val lrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && track != null) {
            onImportLrcUri(track.id, uri)
        }
    }

    val embedPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        onEmbedPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(embedState) {
        if (embedState is EmbedUiState.RequiresPermission) {
            runCatching {
                embedPermissionLauncher.launch(
                    IntentSenderRequest.Builder(embedState.intentSender).build()
                )
            }.onFailure {
                onEmbedPermissionResult(false)
            }
        }
    }

    val glassConfig = LocalGlassConfig.current
    val hasTranslation = translatedLines.isNotEmpty() && translatedLines.size == lines.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isDark = LocalIsDarkTheme.current
        if (!track?.artworkUri.isNullOrBlank()) {
            val bgReq = remember(track.artworkUri) {
                ImageRequest.Builder(context)
                    .data(track.artworkUri)
                    .size(96, 96)
                    .crossfade(false)
                    .build()
            }
            val blurMod = if (!glassConfig.liteMode && !glassConfig.reduceTransparency && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(20.dp)
            } else {
                Modifier
            }
            AsyncImage(
                model = bgReq,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurMod)
                    .graphicsLayer { alpha = if (isDark) 0.36f else 0.24f }
            )
        }
        val bgColor = MaterialTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to if (isDark) dominant.copy(alpha = 0.22f) else bgColor.copy(alpha = 0.72f),
                        0.45f to if (isDark) muted.copy(alpha = 0.56f) else bgColor.copy(alpha = 0.84f),
                        1f to bgColor.copy(alpha = 0.96f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassCircleIconButton(
                        onClick = onBack,
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.title ?: stringResource(R.string.action_lyrics),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (track != null) {
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            if (lyricsLoadState is LyricsLoadState.Found) {
                                LyricsSourceBadge(source = lyricsLoadState.source)
                            }
                        }
                    }
                    FilterChip(
                        selected = karaokeMode,
                        onClick = onToggleKaraoke,
                        leadingIcon = { Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.lyrics_karaoke)) }
                    )
                }

                // Wrapped Action Tools (no horizontal clipping)
                if (track != null) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onGenerateWhisper(track) },
                            enabled = whisperState.stage !in setOf(
                                WhisperStage.PREPARING,
                                WhisperStage.UPLOADING,
                                WhisperStage.TRANSCRIBING,
                                WhisperStage.ALIGNING
                            ),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.lyrics_whisper_generate),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (lines.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onTranslate(track) },
                                enabled = !isTranslating,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                if (isTranslating) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    stringResource(R.string.lyrics_translate),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onSearchOnline(track)
                                showSearchSheet = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.lyrics_search_online),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onIdentifyTrack(track) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.track_identify_action),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (lines.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showEmbedConfirmDialog = true },
                                enabled = embedState !is EmbedUiState.Writing,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.DownloadDone, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    stringResource(R.string.lyrics_embed_audio),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { lrcPicker.launch(arrayOf("*/*")) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.lyrics_import_lrc),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        GlassCircleIconButton(
                            onClick = { showEditDialog = true },
                            icon = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.lyrics_edit),
                            size = 48.dp
                        )
                    }
                }

                // Translation Display Mode Selector when translations exist
                if (hasTranslation) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            LyricsDisplayMode.ORIGINAL_ONLY to R.string.lyrics_mode_original,
                            LyricsDisplayMode.TRANSLATION_ONLY to R.string.lyrics_mode_translation,
                            LyricsDisplayMode.BILINGUAL to R.string.lyrics_mode_bilingual
                        ).forEach { (mode, resId) ->
                            FilterChip(
                                selected = displayMode == mode,
                                onClick = { onSelectDisplayMode(mode) },
                                label = { Text(stringResource(resId)) }
                            )
                        }
                    }
                }

                // Whisper progress & disclaimer banner
                if (whisperState.stage != WhisperStage.IDLE) {
                    Spacer(Modifier.height(6.dp))
                    WhisperStatusBanner(
                        state = whisperState,
                        onCancel = onCancelWhisper,
                        onDismiss = onClearWhisper,
                        onOpenSettings = onOpenSettings
                    )
                }

                // Translation error banner
                if (translationError != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = groqErrorText(translationError),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (translationError is GroqResult.MissingApiKey || translationError is GroqResult.InvalidKey) {
                            TextButton(onClick = onOpenSettings) {
                                Text(stringResource(R.string.nav_settings))
                            }
                        }
                        TextButton(onClick = onClearTranslationError) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                }

                // Embed feedback banner
                when (embedState) {
                    is EmbedUiState.Writing -> {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(stringResource(R.string.lyrics_embed_writing), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is EmbedUiState.Success -> {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (embedState.updatedFile) R.string.lyrics_embed_success else R.string.lyrics_export_lrc_success
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onResetEmbedState) { Text(stringResource(R.string.action_close)) }
                        }
                    }
                    is EmbedUiState.Failure -> {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = embedState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onResetEmbedState) { Text(stringResource(R.string.action_close)) }
                        }
                    }
                    else -> Unit
                }

                // General LyricsActionStatus feedback
                if (status != LyricsActionStatus.IDLE) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (status == LyricsActionStatus.LOADING) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                        val statusText = when (status) {
                            LyricsActionStatus.LOADING -> stringResource(R.string.lyrics_loading)
                            LyricsActionStatus.SAVED -> stringResource(R.string.lyrics_saved)
                            LyricsActionStatus.IMPORTED -> stringResource(R.string.lyrics_imported)
                            LyricsActionStatus.OFFLINE -> stringResource(R.string.groq_offline_short)
                            LyricsActionStatus.ERROR -> stringResource(R.string.lyrics_error)
                            LyricsActionStatus.IDLE -> ""
                        }
                        Text(statusText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        if (status != LyricsActionStatus.LOADING) {
                            TextButton(onClick = onClearStatus) {
                                Text(stringResource(R.string.action_close))
                            }
                        }
                    }
                }

                // Main Lyrics Content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        track == null -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.player_no_track), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        lyricsLoadState is LyricsLoadState.Loading && lines.isEmpty() -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.lyrics_auto_searching),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        lines.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = when (lyricsLoadState) {
                                        is LyricsLoadState.Error -> stringResource(R.string.lyrics_error)
                                        is LyricsLoadState.NotFound -> stringResource(R.string.lyrics_not_found_title)
                                        else -> stringResource(R.string.lyrics_empty_title)
                                    },
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.lyrics_empty_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(16.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onGenerateWhisper(track) },
                                        shape = CircleShape
                                    ) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.lyrics_whisper_generate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onSearchOnline(track)
                                            showSearchSheet = true
                                        },
                                        shape = CircleShape
                                    ) {
                                        Text(stringResource(R.string.lyrics_search_online), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { onIdentifyTrack(track) },
                                        shape = CircleShape
                                    ) {
                                        Text(stringResource(R.string.track_identify_action), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { onRetryLoad(track) },
                                        shape = CircleShape
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_retry), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        else -> {
                            LyricsListContent(
                                lines = lines,
                                translatedLines = if (hasTranslation) translatedLines else emptyList(),
                                displayMode = if (hasTranslation) displayMode else LyricsDisplayMode.ORIGINAL_ONLY,
                                positionMsFlow = positionMsFlow,
                                karaokeMode = karaokeMode,
                                onSeekTo = onSeekTo
                            )
                        }
                    }
                }

                // Bottom player bar (lightweight non-interactive container to avoid nested LayerBackdrop & gesture conflicts)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glass(
                            shape = RoundedCornerShape(26.dp),
                            film = MaterialTheme.colorScheme.surface,
                            interactive = false,
                            live = false,
                            enableLens = false
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCircleIconButton(
                        onClick = onTogglePlayPause,
                        icon = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (playbackState.isPlaying) R.string.action_pause else R.string.action_play
                        ),
                        size = 48.dp
                    )
                    PlayerProgressSection(
                        positionMsFlow = positionMsFlow,
                        durationMs = playbackState.durationMs,
                        onSeekTo = onSeekTo,
                        modifier = Modifier.weight(1f)
                    )
                }
        }
    }

    // Manual edit dialog
    if (showEditDialog && track != null) {
        var text by remember(lyricsEntity) {
            mutableStateOf(lyricsEntity?.rawLrc ?: lyricsEntity?.plainLyrics ?: "")
        }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(stringResource(R.string.lyrics_edit)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.lyrics_edit_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveManualLyrics(track.id, text)
                        showEditDialog = false
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Online LRCLIB search modal sheet
    if (showSearchSheet && track != null) {
        ModalBottomSheet(
            onDismissRequest = { showSearchSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text(stringResource(R.string.lyrics_search_online), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(10.dp))
                if (status == LyricsActionStatus.LOADING) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else if (onlineResults.isEmpty()) {
                    Text(
                        text = stringResource(R.string.lyrics_no_online_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(
                            items = onlineResults,
                            key = { idx, item -> item.id ?: idx.toLong() },
                            contentType = { _, _ -> "online_lyric_result" }
                        ) { _, item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        onApplyOnlineResult(track.id, item)
                                        showSearchSheet = false
                                    }
                                    .padding(14.dp)
                            ) {
                                Text(item.trackName ?: track.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${item.artistName ?: track.artist} • ${if (!item.syncedLyrics.isNullOrBlank()) "LRC" else "TXT"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Confirmation dialog before writing tags to audio file
    if (showEmbedConfirmDialog && track != null) {
        AlertDialog(
            onDismissRequest = { showEmbedConfirmDialog = false },
            title = { Text(stringResource(R.string.lyrics_embed_confirm_title)) },
            text = { Text(stringResource(R.string.lyrics_embed_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmbedConfirmDialog = false
                        onEmbedLyrics(track)
                    }
                ) { Text(stringResource(R.string.lyrics_embed_audio)) }
            },
            dismissButton = {
                TextButton(onClick = { showEmbedConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Unsupported format fallback -> export .lrc
    if (embedState is EmbedUiState.UnsupportedFormat) {
        AlertDialog(
            onDismissRequest = onResetEmbedState,
            title = { Text(stringResource(R.string.lyrics_embed_unsupported_title)) },
            text = {
                Text(stringResource(R.string.lyrics_embed_unsupported_message, embedState.formatLabel))
            },
            confirmButton = {
                TextButton(
                    onClick = { onExportSidecar(embedState.track) }
                ) { Text(stringResource(R.string.lyrics_export_lrc_action)) }
            },
            dismissButton = {
                TextButton(onClick = onResetEmbedState) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    // TrackIdentifier candidates sheet
    if (identifyState !is TrackIdentifyUiState.Idle) {
        ModalBottomSheet(
            onDismissRequest = onDismissIdentify,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            var alsoFixFileTags by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.track_identify_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                when (identifyState) {
                    is TrackIdentifyUiState.Loading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.track_identify_searching))
                        }
                    }
                    is TrackIdentifyUiState.Empty -> {
                        Text(
                            text = stringResource(R.string.track_identify_no_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is TrackIdentifyUiState.Error -> {
                        Text(
                            text = identifyState.message ?: stringResource(R.string.groq_generic_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is TrackIdentifyUiState.Candidates -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { alsoFixFileTags = !alsoFixFileTags }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = alsoFixFileTags,
                                onCheckedChange = { alsoFixFileTags = it }
                            )
                            Text(
                                text = stringResource(R.string.track_identify_also_fix_tags),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = identifyState.items,
                                key = { idx, c -> "${idx}_${c.title}_${c.artist}" },
                                contentType = { _, _ -> "candidate_row" }
                            ) { _, candidate ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            onApplyCandidate(identifyState.track, candidate, alsoFixFileTags)
                                        }
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val metaParts = buildList {
                                        add(candidate.artist)
                                        if (candidate.album.isNotBlank()) add(candidate.album)
                                        candidate.durationMs?.let { add(TimeFormatter.formatDuration(it)) }
                                    }.joinToString(" • ")
                                    Text(
                                        text = metaParts,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = candidate.source.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    TrackIdentifyUiState.Idle -> Unit
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun LyricsListContent(
    lines: List<LyricLine>,
    translatedLines: List<String>,
    displayMode: LyricsDisplayMode,
    positionMsFlow: StateFlow<Long>,
    karaokeMode: Boolean,
    onSeekTo: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    var activeIdx by remember(lines) { mutableIntStateOf(-1) }

    LaunchedEffect(lines, positionMsFlow) {
        positionMsFlow.collect { pos ->
            val nextIdx = LrcParser.findActiveLineIndex(lines, pos)
            if (nextIdx != activeIdx) {
                activeIdx = nextIdx
            }
        }
    }

    LaunchedEffect(activeIdx, lines) {
        if (activeIdx in lines.indices) {
            listState.animateScrollToItem(index = (activeIdx - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("lyrics_list"),
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(
            items = lines,
            key = { index, line -> "${index}_${line.timestampMs}" },
            contentType = { _, _ -> "lyric_line" }
        ) { index, line ->
            val isActive = index == activeIdx
            val nextTimestamp = lines.getOrNull(index + 1)?.timestampMs ?: (line.timestampMs + 4000L)
            val lineDuration = (nextTimestamp - line.timestampMs).coerceAtLeast(500L)
            val translated = translatedLines.getOrNull(index)

            val primaryText = when (displayMode) {
                LyricsDisplayMode.TRANSLATION_ONLY -> translated?.takeIf { it.isNotBlank() } ?: line.text
                else -> line.text
            }
            val secondaryText = if (displayMode == LyricsDisplayMode.BILINGUAL) {
                translated?.takeIf { it.isNotBlank() }
            } else null

            LyricLineRow(
                line = line,
                primaryText = primaryText,
                secondaryText = secondaryText,
                isActive = isActive,
                karaokeActive = isActive && karaokeMode && line.isSynced,
                lineDurationMs = lineDuration,
                positionMsFlow = positionMsFlow,
                onClick = { if (line.isSynced) onSeekTo(line.timestampMs) }
            )
        }
    }
}

@Composable
private fun LyricLineRow(
    line: LyricLine,
    primaryText: String,
    secondaryText: String?,
    isActive: Boolean,
    karaokeActive: Boolean,
    lineDurationMs: Long,
    positionMsFlow: StateFlow<Long>,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.04f else 1f,
        label = "lyric_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = line.isSynced, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (karaokeActive) {
            val positionMs by positionMsFlow.collectAsStateWithLifecycle()
            val lineProgress = ((positionMs - line.timestampMs).toFloat() / lineDurationMs.toFloat())
                .coerceIn(0f, 1f)
            val splitIdx = (primaryText.length * lineProgress).toInt().coerceIn(0, primaryText.length)
            val annotated = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(primaryText.substring(0, splitIdx))
                }
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(primaryText.substring(splitIdx))
                }
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.headlineLarge
            )
        } else {
            Text(
                text = primaryText,
                style = if (isActive) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
                }
            )
        }

        if (secondaryText != null) {
            Text(
                text = secondaryText,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.44f)
                }
            )
        }
    }
}

@Composable
private fun LyricsSourceBadge(source: String) {
    val label = when (source.lowercase()) {
        "embedded" -> stringResource(R.string.lyrics_source_embedded)
        "sidecar" -> stringResource(R.string.lyrics_source_sidecar)
        "lrclib" -> stringResource(R.string.lyrics_source_lrclib)
        "whisper" -> stringResource(R.string.lyrics_source_whisper)
        "whisper_aligned" -> stringResource(R.string.lyrics_source_whisper_aligned)
        else -> stringResource(R.string.lyrics_source_manual)
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun WhisperStatusBanner(
    state: WhisperUiState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isRunning = state.stage in setOf(
        WhisperStage.PREPARING,
        WhisperStage.UPLOADING,
        WhisperStage.TRANSCRIBING,
        WhisperStage.ALIGNING
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (state.stage == WhisperStage.ERROR) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val stageText = when (state.stage) {
                WhisperStage.PREPARING -> stringResource(R.string.whisper_stage_preparing)
                WhisperStage.UPLOADING -> stringResource(R.string.whisper_stage_uploading)
                WhisperStage.TRANSCRIBING -> stringResource(R.string.whisper_stage_transcribing)
                WhisperStage.ALIGNING -> stringResource(R.string.whisper_stage_aligning)
                WhisperStage.DONE -> stringResource(R.string.whisper_stage_done)
                WhisperStage.ERROR -> stringResource(R.string.lyrics_error)
                WhisperStage.IDLE -> ""
            }
            val chunkSuffix = if (isRunning && state.totalChunks > 1) {
                " (${state.currentChunk}/${state.totalChunks})"
            } else ""
            val etaSuffix = if (isRunning && state.etaSeconds != null && state.etaSeconds > 0) {
                " • ~${state.etaSeconds}s"
            } else ""

            Text(
                text = stageText + chunkSuffix + etaSuffix,
                style = MaterialTheme.typography.labelLarge,
                color = if (state.stage == WhisperStage.ERROR) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (isRunning) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.action_cancel))
                }
            } else {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (isRunning) {
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.zarmaFallbackUsed) {
            Text(
                text = stringResource(R.string.whisper_zarma_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (state.stage == WhisperStage.ERROR && state.error != null) {
            Text(
                text = groqErrorText(state.error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (state.error is GroqResult.MissingApiKey || state.error is GroqResult.InvalidKey) {
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.action_configure_groq_key))
                }
            }
        } else {
            Text(
                text = stringResource(R.string.whisper_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
