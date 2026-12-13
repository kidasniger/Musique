package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Track
import com.example.ui.components.ArtworkImage
import com.example.ui.components.GlassTopHeader
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.glass.glass
import com.example.ui.viewmodel.ListeningStatsUi
import com.example.util.TimeFormatter

@Composable
fun StatsScreen(
    stats: ListeningStatsUi,
    onBack: () -> Unit,
    onPlayTrack: (Track) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopHeader(
                title = stringResource(R.string.nav_stats),
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "stats_metrics", contentType = "metrics") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatMetricCard(
                            label = stringResource(R.string.stats_total_plays),
                            value = stats.totalPlays.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            label = stringResource(R.string.stats_listening_time),
                            value = TimeFormatter.formatListeningTime(stats.totalListeningMs),
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            label = stringResource(R.string.library_tab_tracks),
                            value = stats.totalTracks.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "stats_chart", contentType = "chart") {
                    val primary = MaterialTheme.colorScheme.primary
                    val trackBg = MaterialTheme.colorScheme.surfaceVariant
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glass(shape = RoundedCornerShape(26.dp), film = MaterialTheme.colorScheme.surface, interactive = false, live = false)
                            .padding(18.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.stats_last_7_days),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(14.dp))
                        val maxCount = (stats.dailyPlaysLast7Days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                        ) {
                            val count = stats.dailyPlaysLast7Days.size.coerceAtLeast(1)
                            val slotW = size.width / count
                            val barW = slotW * 0.45f
                            stats.dailyPlaysLast7Days.forEachIndexed { idx, (_, plays) ->
                                val ratio = plays.toFloat() / maxCount.toFloat()
                                val barH = (size.height * 0.9f * ratio).coerceAtLeast(8f)
                                val x = idx * slotW + (slotW - barW) / 2f
                                drawRoundRect(
                                    color = trackBg,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barW, size.height),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                drawRoundRect(
                                    color = primary,
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            stats.dailyPlaysLast7Days.forEach { (label, _) ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (stats.topArtists.isNotEmpty()) {
                    item(key = "stats_top_artists_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.stats_top_artists),
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    items(
                        items = stats.topArtists,
                        key = { it.first },
                        contentType = { "top_artist" }
                    ) { (artist, count) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(artist, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(
                                text = stringResource(R.string.stats_plays_suffix, count),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (stats.topTracks.isNotEmpty()) {
                    item(key = "stats_top_tracks_header", contentType = "section_header") {
                        Text(
                            text = stringResource(R.string.home_section_most_played),
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    items(
                        items = stats.topTracks,
                        key = { it.first.id },
                        contentType = { "top_track" }
                    ) { (track, count) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { onPlayTrack(track) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArtworkImage(track.artworkUri, track.title, Modifier.size(48.dp), RoundedCornerShape(12.dp), imageSizeDp = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = stringResource(R.string.stats_plays_suffix, count.playCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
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
private fun StatMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
