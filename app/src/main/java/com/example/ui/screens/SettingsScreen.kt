package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.preferences.AccentTheme
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.GlassStyle
import com.example.data.preferences.PlayerLayout
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.groq.GroqModelDto
import com.example.groq.GroqResult
import com.example.lyrics.BatchLyricsProgress
import com.example.ui.components.GlassTopHeader
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.viewmodel.ConnectionTestState
import com.example.updater.UpdateCheckState
import com.example.updater.UpdateInstallState

enum class SettingsSection {
    APPEARANCE_AND_GLASS,
    PLAYER,
    LYRICS,
    AI,
    LIBRARY,
    UPDATES,
    ABOUT
}

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    updateState: UpdateCheckState,
    updateInstallState: UpdateInstallState,
    trackCount: Int,
    isOnline: Boolean,
    cleanupRemovedCount: Int?,
    groqModels: List<GroqModelDto>,
    modelsLoading: Boolean,
    modelsError: GroqResult<Nothing>?,
    connectionTestState: ConnectionTestState,
    batchLyricsProgress: BatchLyricsProgress?,
    isBatchLyricsRunning: Boolean,
    batchLyricsCompletedResult: BatchLyricsProgress?,
    onBack: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentTheme: (AccentTheme) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetGlassStyle: (GlassStyle) -> Unit,
    onSetGlassBlur: (Float) -> Unit,
    onSetGlassVeil: (Float) -> Unit,
    onSetGlassRefraction: (Boolean) -> Unit,
    onSetGlassLite: (Boolean) -> Unit,
    onSetReduceTransparency: (Boolean) -> Unit,
    onSetHighContrast: (Boolean) -> Unit,
    onSetPlayerLayout: (PlayerLayout) -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onSetGroqTextModel: (String) -> Unit,
    onSetGroqWhisperModel: (String) -> Unit,
    onLoadGroqModels: () -> Unit,
    onTestGroqConnection: () -> Unit,
    onSetLyricsLanguage: (String) -> Unit,
    onSetTranslationLanguage: (String) -> Unit,
    onSetLyricsFolderUri: (String?) -> Unit,
    onStartFillMissingLyrics: () -> Unit,
    onCancelFillMissingLyrics: () -> Unit,
    onRescanLibrary: () -> Unit,
    onCleanupUnavailable: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onInstallPermissionReturned: () -> Unit
) {
    var currentSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }

    BackHandler(enabled = currentSection != null) {
        currentSection = null
    }

    Crossfade(targetState = currentSection, label = "settings_section") { section ->
        when (section) {
            null -> SettingsMainList(
                preferences = preferences,
                updateState = updateState,
                updateInstallState = updateInstallState,
                trackCount = trackCount,
                onBack = onBack,
                onOpenSection = { currentSection = it }
            )

            SettingsSection.APPEARANCE_AND_GLASS -> AppearanceAndGlassSubScreen(
                preferences = preferences,
                onBack = { currentSection = null },
                onSetThemeMode = onSetThemeMode,
                onSetAccentTheme = onSetAccentTheme,
                onSetLanguage = onSetLanguage,
                onSetGlassStyle = onSetGlassStyle,
                onSetGlassBlur = onSetGlassBlur,
                onSetGlassVeil = onSetGlassVeil,
                onSetGlassRefraction = onSetGlassRefraction,
                onSetGlassLite = onSetGlassLite,
                onSetReduceTransparency = onSetReduceTransparency,
                onSetHighContrast = onSetHighContrast
            )

            SettingsSection.PLAYER -> PlayerSubScreen(
                preferences = preferences,
                onBack = { currentSection = null },
                onSetPlayerLayout = onSetPlayerLayout
            )

            SettingsSection.LYRICS -> LyricsSettingsSubScreen(
                preferences = preferences,
                batchLyricsProgress = batchLyricsProgress,
                isBatchLyricsRunning = isBatchLyricsRunning,
                batchLyricsCompletedResult = batchLyricsCompletedResult,
                onBack = { currentSection = null },
                onSetLyricsLanguage = onSetLyricsLanguage,
                onSetTranslationLanguage = onSetTranslationLanguage,
                onSetLyricsFolderUri = onSetLyricsFolderUri,
                onStartFillMissingLyrics = onStartFillMissingLyrics,
                onCancelFillMissingLyrics = onCancelFillMissingLyrics
            )

            SettingsSection.AI -> AiSettingsSubScreen(
                preferences = preferences,
                groqModels = groqModels,
                modelsLoading = modelsLoading,
                modelsError = modelsError,
                connectionTestState = connectionTestState,
                onBack = { currentSection = null },
                onSaveGroqKey = onSaveGroqKey,
                onSetGroqTextModel = onSetGroqTextModel,
                onSetGroqWhisperModel = onSetGroqWhisperModel,
                onLoadGroqModels = onLoadGroqModels,
                onTestGroqConnection = onTestGroqConnection
            )

            SettingsSection.LIBRARY -> LibrarySettingsSubScreen(
                trackCount = trackCount,
                cleanupRemovedCount = cleanupRemovedCount,
                onBack = { currentSection = null },
                onRescanLibrary = onRescanLibrary,
                onCleanupUnavailable = onCleanupUnavailable
            )

            SettingsSection.UPDATES -> UpdatesSubScreen(
                updateState = updateState,
                updateInstallState = updateInstallState,
                onBack = { currentSection = null },
                onCheckForUpdates = onCheckForUpdates,
                onStartUpdateDownload = onStartUpdateDownload,
                onCancelUpdateDownload = onCancelUpdateDownload,
                onInstallUpdate = onInstallUpdate,
                onInstallPermissionReturned = onInstallPermissionReturned
            )

            SettingsSection.ABOUT -> AboutSubScreen(
                preferences = preferences,
                trackCount = trackCount,
                isOnline = isOnline,
                cleanupRemovedCount = cleanupRemovedCount,
                onBack = { currentSection = null },
                onRescanLibrary = onRescanLibrary,
                onCleanupUnavailable = onCleanupUnavailable
            )
        }
    }
}

@Composable
private fun SettingsMainList(
    preferences: UserPreferences,
    updateState: UpdateCheckState,
    updateInstallState: UpdateInstallState,
    trackCount: Int,
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit
) {
    val themeValue = when (preferences.themeMode) {
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.SYSTEM -> stringResource(R.string.theme_auto)
    }
    val playerLayoutValue = when (preferences.playerLayout) {
        PlayerLayout.ARTWORK -> stringResource(R.string.layout_artwork)
        PlayerLayout.VINYL -> stringResource(R.string.layout_vinyl)
        PlayerLayout.MINIMAL -> stringResource(R.string.layout_minimal)
    }
    val lyricsLangValue = SettingsLyricsLanguageChoices
        .firstOrNull { it.first == preferences.lyricsLanguage }
        ?.second
        ?: stringResource(R.string.lang_auto)

    val aiValue = if (preferences.groqApiKey.isNotBlank()) {
        stringResource(R.string.settings_value_configured)
    } else {
        stringResource(R.string.settings_value_not_configured)
    }
    val hasUpdateBadge = updateState is UpdateCheckState.UpdateAvailable ||
        updateInstallState is UpdateInstallState.ReadyToInstall
    val updateValue = when {
        updateInstallState is UpdateInstallState.ReadyToInstall -> stringResource(R.string.settings_value_ready)
        updateState is UpdateCheckState.UpdateAvailable -> stringResource(R.string.settings_value_available)
        else -> null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            GlassTopHeader(
                title = stringResource(R.string.nav_settings),
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "group_personalize") {
                    SettingsGroupCard {
                        SettingsNavRow(
                            icon = Icons.Rounded.Palette,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_appearance_and_glass),
                            value = themeValue,
                            onClick = { onOpenSection(SettingsSection.APPEARANCE_AND_GLASS) },
                            testTag = "settings_row_appearance"
                        )
                        SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Headphones,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_player),
                            value = playerLayoutValue,
                            onClick = { onOpenSection(SettingsSection.PLAYER) },
                            testTag = "settings_row_player"
                        )
                    }
                }

                item(key = "group_content") {
                    SettingsGroupCard {
                        SettingsNavRow(
                            icon = Icons.Rounded.Lyrics,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_lyrics),
                            value = lyricsLangValue,
                            onClick = { onOpenSection(SettingsSection.LYRICS) },
                            testTag = "settings_row_lyrics"
                        )
                        SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.AutoAwesome,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_groq_ai),
                            value = aiValue,
                            onClick = { onOpenSection(SettingsSection.AI) },
                            testTag = "settings_row_ai"
                        )
                        SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.LibraryMusic,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_library),
                            value = stringResource(R.string.tracks_count, trackCount),
                            onClick = { onOpenSection(SettingsSection.LIBRARY) },
                            testTag = "settings_row_library"
                        )
                    }
                }

                item(key = "group_system") {
                    SettingsGroupCard {
                        SettingsNavRow(
                            icon = Icons.Rounded.SystemUpdate,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_updates),
                            value = updateValue,
                            showDot = hasUpdateBadge,
                            onClick = { onOpenSection(SettingsSection.UPDATES) },
                            testTag = "settings_row_updates"
                        )
                        SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.Info,
                            iconContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_about),
                            value = BuildConfig.VERSION_NAME,
                            onClick = { onOpenSection(SettingsSection.ABOUT) },
                            testTag = "settings_row_about"
                        )
                    }
                    Spacer(Modifier.height(24.dp))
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
private fun SettingsGroupCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        content()
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconContainerColor: Color,
    iconTint: Color,
    title: String,
    value: String? = null,
    showDot: Boolean = false,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (showDot) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}
