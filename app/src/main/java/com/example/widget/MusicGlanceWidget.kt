package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R
import com.example.data.model.Track
import com.example.playback.MusicPlaybackService

object WidgetKeys {
    val TITLE = stringPreferencesKey("widget_title")
    val ARTIST = stringPreferencesKey("widget_artist")
    val IS_PLAYING = booleanPreferencesKey("widget_is_playing")
}

object MusicWidgetUpdater {
    suspend fun update(context: Context, track: Track?, isPlaying: Boolean) {
        runCatching {
            val manager = GlanceAppWidgetManager(context)
            val ids = manager.getGlanceIds(MusicGlanceWidget::class.java)
            ids.forEach { id ->
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetKeys.TITLE] = track?.title ?: context.getString(R.string.widget_idle_title)
                        this[WidgetKeys.ARTIST] = track?.artist ?: context.getString(R.string.widget_idle_subtitle)
                        this[WidgetKeys.IS_PLAYING] = isPlaying
                    }
                }
                MusicGlanceWidget().update(context, id)
            }
        }
    }
}

class MusicGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                val prefs = currentState<Preferences>()
                val title = prefs[WidgetKeys.TITLE] ?: context.getString(R.string.widget_idle_title)
                val artist = prefs[WidgetKeys.ARTIST] ?: context.getString(R.string.widget_idle_subtitle)
                val isPlaying = prefs[WidgetKeys.IS_PLAYING] ?: false
                WidgetContent(title = title, artist = artist, isPlaying = isPlaying, context = context)
            }
        }
    }

    @Composable
    private fun WidgetContent(
        title: String,
        artist: String,
        isPlaying: Boolean,
        context: Context
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFFF5F6FA)))
                .cornerRadius(24.dp)
                .padding(14.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(44.dp)
                            .cornerRadius(14.dp)
                            .background(ColorProvider(Color(0xFF2F6BFF))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "M",
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFFFFFFF)),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(GlanceModifier.width(12.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = title,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF14161C)),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = artist,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF5A6072)),
                                fontSize = 12.sp
                            )
                        )
                    }
                }

                Spacer(GlanceModifier.height(10.dp))

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetControlButton(
                        label = context.getString(R.string.widget_prev),
                        onClick = actionRunCallback<PrevActionCallback>(),
                        isPrimary = false
                    )
                    Spacer(GlanceModifier.width(10.dp))
                    WidgetControlButton(
                        label = if (isPlaying) context.getString(R.string.action_pause) else context.getString(R.string.action_play),
                        onClick = actionRunCallback<TogglePlayActionCallback>(),
                        isPrimary = true
                    )
                    Spacer(GlanceModifier.width(10.dp))
                    WidgetControlButton(
                        label = context.getString(R.string.widget_next),
                        onClick = actionRunCallback<NextActionCallback>(),
                        isPrimary = false
                    )
                }
            }
        }
    }

    @Composable
    private fun WidgetControlButton(
        label: String,
        onClick: androidx.glance.action.Action,
        isPrimary: Boolean
    ) {
        Box(
            modifier = GlanceModifier
                .cornerRadius(16.dp)
                .background(
                    ColorProvider(
                        if (isPrimary) Color(0xFF2F6BFF) else Color(0xFFECEEF4)
                    )
                )
                .clickable(onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(
                        if (isPrimary) Color(0xFFFFFFFF) else Color(0xFF14161C)
                    ),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

class TogglePlayActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            val app = context.applicationContext as? com.example.MusicProApp ?: return@withContext
            app.container.playbackController.togglePlayPause()
        }
    }
}

class NextActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            val app = context.applicationContext as? com.example.MusicProApp ?: return@withContext
            app.container.playbackController.skipNext()
        }
    }
}

class PrevActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            val app = context.applicationContext as? com.example.MusicProApp ?: return@withContext
            app.container.playbackController.skipPrevious()
        }
    }
}

class MusicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicGlanceWidget()
}
