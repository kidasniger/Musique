package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.playback.EqualizerState
import com.example.playback.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkImage
import com.example.ui.components.GlassTopHeader
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.glass.glass
import com.example.util.TimeFormatter

@Composable
fun QueueScreen(
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit
) {
    var draggingIdx by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopHeader(
                title = stringResource(R.string.nav_queue),
                subtitle = stringResource(R.string.tracks_count, playbackState.queue.size),
                onBack = onBack
            )

            if (playbackState.queue.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.queue_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp)
                ) {
                    itemsIndexed(
                        items = playbackState.queue,
                        key = { idx, t -> "${idx}_${t.id}" },
                        contentType = { _, _ -> "queue_item" }
                    ) { index, track ->
                        val isCurrent = index == playbackState.currentIndex
                        val isDragging = index == draggingIdx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable { onJumpToIndex(index) }
                                .pointerInput(playbackState.queue.size) {
                                    val rowPx = 70.dp.toPx()
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingIdx = index
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount.y
                                            val cur = draggingIdx
                                            if (cur != -1) {
                                                if (dragOffsetY > rowPx * 0.65f && cur < playbackState.queue.lastIndex) {
                                                    onMoveItem(cur, cur + 1)
                                                    draggingIdx = cur + 1
                                                    dragOffsetY -= rowPx
                                                } else if (dragOffsetY < -rowPx * 0.65f && cur > 0) {
                                                    onMoveItem(cur, cur - 1)
                                                    draggingIdx = cur - 1
                                                    dragOffsetY += rowPx
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggingIdx = -1
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingIdx = -1
                                            dragOffsetY = 0f
                                        }
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtworkImage(
                                artworkUri = track.artworkUri,
                                contentDescription = track.title,
                                imageSizeDp = 46.dp,
                                modifier = Modifier.size(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} • ${TimeFormatter.formatDuration(track.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCurrent) {
                                AnimatedEqualizerBars(isPlaying = playbackState.isPlaying)
                            }
                            IconButton(
                                onClick = { if (index > 0) onMoveItem(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.cd_move_up))
                            }
                            IconButton(
                                onClick = { if (index < playbackState.queue.lastIndex) onMoveItem(index, index + 1) },
                                enabled = index < playbackState.queue.lastIndex,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.cd_move_down))
                            }
                            IconButton(
                                onClick = { onRemoveItem(index) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_remove))
                            }
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = stringResource(R.string.cd_drag_reorder),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        TopProgressiveBlurStrip(
            height = 18.dp,
            backgroundColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
fun EqualizerScreen(
    eqState: EqualizerState,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onChangeBand: (Int, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        GlassTopHeader(
            title = stringResource(R.string.nav_equalizer),
            onBack = onBack,
            trailing = {
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("eq_master_switch")
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Presets
            Text(
                text = stringResource(R.string.eq_presets),
                style = MaterialTheme.typography.titleMedium
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(
                    items = eqState.presetNames,
                    key = { idx, _ -> idx },
                    contentType = { _, _ -> "eq_preset" }
                ) { idx, name ->
                    FilterChip(
                        selected = eqState.currentPreset == idx,
                        onClick = { onSelectPreset(idx) },
                        label = { Text(name) }
                    )
                }
            }

            // Animated visualizers per band (drawn in Canvas to avoid relayout)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .glass(shape = RoundedCornerShape(28.dp), film = MaterialTheme.colorScheme.surface, live = false)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                val range = (eqState.maxBandLevelMb - eqState.minBandLevelMb).coerceAtLeast(1)
                val primaryColor = MaterialTheme.colorScheme.primary
                val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer
                val barTrackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                eqState.bandLevels.forEachIndexed { idx, level ->
                    val normalized = ((level - eqState.minBandLevelMb).toFloat() / range.toFloat()).coerceIn(0.08f, 1f)
                    val animatedHeightState = animateFloatAsState(
                        targetValue = if (eqState.enabled) normalized else 0.25f,
                        animationSpec = spring(dampingRatio = 0.6f),
                        label = "eq_bar_$idx"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .width(22.dp)
                        ) {
                            val h = size.height * animatedHeightState.value
                            val corner = CornerRadius(size.width / 2f, size.width / 2f)
                            drawRoundRect(
                                color = barTrackColor,
                                cornerRadius = corner
                            )
                            drawRoundRect(
                                brush = Brush.verticalGradient(listOf(primaryColor, primaryContainerColor)),
                                topLeft = Offset(0f, size.height - h),
                                size = Size(size.width, h),
                                cornerRadius = corner
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = eqState.bandFreqLabels.getOrElse(idx) { "" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Band Sliders
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                eqState.bandLevels.forEachIndexed { idx, levelMb ->
                    val db = levelMb / 100f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = eqState.bandFreqLabels.getOrElse(idx) { "" },
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(52.dp)
                        )
                        Slider(
                            value = levelMb.toFloat(),
                            onValueChange = { onChangeBand(idx, it.toInt()) },
                            valueRange = eqState.minBandLevelMb.toFloat()..eqState.maxBandLevelMb.toFloat(),
                            enabled = eqState.enabled,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%+.1fdB", db),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(56.dp)
                        )
                    }
                }
            }
        }
    }
}
