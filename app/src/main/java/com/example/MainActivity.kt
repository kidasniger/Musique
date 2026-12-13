package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.glass.FrameMetricsLiteMonitor
import com.example.ui.glass.GlassConfig
import com.example.ui.glass.LocalGlassConfig
import com.example.ui.glass.areSystemAnimationsEnabled
import com.example.ui.navigation.MusicProRoot
import com.example.ui.theme.MusicProTheme
import com.example.ui.viewmodel.LyricsAiViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SettingsViewModel

class MainActivity : AppCompatActivity() {

    private val mainViewModel: MainViewModel by viewModels()
    private val lyricsAiViewModel: LyricsAiViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    private var shortcutActionState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        shortcutActionState = intent?.action

        setContent {
            val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
            val reduceAnimations = !areSystemAnimationsEnabled()
            val glassConfig = GlassConfig.fromPreferences(preferences, reduceAnimations)

            FrameMetricsLiteMonitor(
                liteModeAlreadyEnabled = preferences.glassLiteMode,
                onEnableLiteMode = { settingsViewModel.setGlassLiteMode(true) }
            )

            CompositionLocalProvider(LocalGlassConfig provides glassConfig) {
                MusicProTheme(
                    themeMode = preferences.themeMode,
                    accentTheme = preferences.accentTheme,
                    highContrastText = preferences.highContrastText,
                    reduceAnimations = reduceAnimations
                ) {
                    MusicProRoot(
                        mainViewModel = mainViewModel,
                        lyricsAiViewModel = lyricsAiViewModel,
                        settingsViewModel = settingsViewModel,
                        initialShortcutAction = shortcutActionState
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shortcutActionState = intent.action
    }
}
