package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.BuildConfig
import com.example.R
import com.example.data.preferences.AccentTheme
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.GlassStyle
import com.example.data.preferences.GroqDefaults
import com.example.data.preferences.PlayerLayout
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.groq.GroqModelDto
import com.example.groq.GroqResult
import com.example.lyrics.BatchLyricsProgress
import com.example.ui.components.GlassTopHeader
import com.example.ui.components.groqErrorText
import com.example.ui.glass.TopProgressiveBlurStrip
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.accentSwatchPreviewColor
import com.example.ui.viewmodel.ConnectionTestState
import com.example.updater.UpdateCheckState
import com.example.updater.UpdateInstallState
import com.example.util.DiagnosticHelper

internal val SettingsLyricsLanguageChoices = listOf(
    "auto" to null,
    "fr" to "Français",
    "en" to "English",
    "ar" to "العربية",
    "ha" to "Hausa",
    "es" to "Español",
    "de" to "Deutsch",
    "pt" to "Português",
    "it" to "Italiano",
    "ja" to "日本語"
)

private val TranslationLanguageChoices = SettingsLyricsLanguageChoices.filter { it.first != "auto" }

@Composable
internal fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            GlassTopHeader(
                title = title,
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
        TopProgressiveBlurStrip(
            height = 18.dp,
            backgroundColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
internal fun SettingsSectionCard(
    title: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(18.dp)
    ) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
        }
        content()
    }
}

@Composable
internal fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .shadow(3.dp, CircleShape)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            },
            track = { sliderState ->
                val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                    .coerceAtLeast(0.0001f)
                val fraction = ((sliderState.value - sliderState.valueRange.start) / span)
                    .coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceAndGlassSubScreen(
    preferences: UserPreferences,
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
    onSetHighContrast: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val accentChoices = remember {
        buildList {
            add(AccentTheme.OCEAN)
            add(AccentTheme.AMETHYST)
            add(AccentTheme.MINT)
            add(AccentTheme.ROSE)
            add(AccentTheme.GRAPHITE)
            add(AccentTheme.ARTWORK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AccentTheme.MATERIAL_YOU)
            }
        }
    }

    SubScreenScaffold(
        title = stringResource(R.string.settings_appearance_and_glass),
        onBack = onBack
    ) {
        item(key = "sub_theme_accent") {
            SettingsSectionCard(title = stringResource(R.string.settings_theme_label)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ThemeMode.LIGHT to R.string.theme_light,
                        ThemeMode.DARK to R.string.theme_dark,
                        ThemeMode.SYSTEM to R.string.theme_auto
                    ).forEach { (mode, labelRes) ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.settings_accent_color),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    accentChoices.forEach { accent ->
                        val isSelected = preferences.accentTheme == accent
                        AccentSwatchItem(
                            accent = accent,
                            isSelected = isSelected,
                            isDark = isDark,
                            onClick = { onSetAccentTheme(accent) }
                        )
                    }
                }
            }
        }

        item(key = "sub_language") {
            SettingsSectionCard(title = stringResource(R.string.settings_language)) {
                val langs = listOf(
                    AppLanguage.FR to R.string.lang_fr,
                    AppLanguage.EN to R.string.lang_en,
                    AppLanguage.AR to R.string.lang_ar,
                    AppLanguage.HA to R.string.lang_ha,
                    AppLanguage.DJE to R.string.lang_dje,
                    AppLanguage.AUTO to R.string.lang_auto
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { (lang, resId) ->
                                FilterChip(
                                    selected = preferences.appLanguage == lang,
                                    onClick = { onSetLanguage(lang) },
                                    label = { Text(stringResource(resId)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "sub_glass") {
            SettingsSectionCard(title = stringResource(R.string.settings_glass_section_label)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = preferences.glassStyle == GlassStyle.LIQUID,
                        onClick = { onSetGlassStyle(GlassStyle.LIQUID) },
                        label = { Text(stringResource(R.string.glass_style_liquid)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = preferences.glassStyle == GlassStyle.FROSTED,
                        onClick = { onSetGlassStyle(GlassStyle.FROSTED) },
                        label = { Text(stringResource(R.string.glass_style_frosted)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(14.dp))
                SettingsSliderRow(
                    label = stringResource(R.string.glass_blur_label),
                    valueText = "${preferences.glassBlurDp.toInt()} dp",
                    value = preferences.glassBlurDp,
                    valueRange = 8f..30f,
                    onValueChange = onSetGlassBlur
                )

                Spacer(Modifier.height(8.dp))
                SettingsSliderRow(
                    label = stringResource(R.string.glass_veil_label),
                    valueText = "${(preferences.glassVeilOpacity * 100).toInt()}%",
                    value = preferences.glassVeilOpacity,
                    valueRange = 0.5f..1.5f,
                    onValueChange = onSetGlassVeil
                )

                Spacer(Modifier.height(8.dp))
                SettingsToggleRow(
                    label = stringResource(R.string.glass_refraction),
                    checked = preferences.glassRefractionEnabled,
                    onCheckedChange = onSetGlassRefraction
                )
                SettingsToggleRow(
                    label = stringResource(R.string.glass_lite_mode),
                    checked = preferences.glassLiteMode,
                    onCheckedChange = onSetGlassLite
                )
                SettingsToggleRow(
                    label = stringResource(R.string.accessibility_reduce_transparency),
                    checked = preferences.reduceTransparency,
                    onCheckedChange = onSetReduceTransparency
                )
                SettingsToggleRow(
                    label = stringResource(R.string.accessibility_high_contrast),
                    checked = preferences.highContrastText,
                    onCheckedChange = onSetHighContrast
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AccentSwatchItem(
    accent: AccentTheme,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit
) {
    val labelRes = when (accent) {
        AccentTheme.OCEAN -> R.string.accent_ocean
        AccentTheme.AMETHYST -> R.string.accent_amethyst
        AccentTheme.MINT -> R.string.accent_mint
        AccentTheme.ROSE -> R.string.accent_rose
        AccentTheme.GRAPHITE -> R.string.accent_graphite
        AccentTheme.ARTWORK -> R.string.accent_artwork
        AccentTheme.MATERIAL_YOU -> R.string.accent_material_you
    }
    val swatchColor = accentSwatchPreviewColor(accent, isDark)
    val ringColor = MaterialTheme.colorScheme.primary

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("accent_swatch_${accent.name.lowercase()}")
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .then(
                    if (isSelected) {
                        Modifier.border(2.dp, ringColor, CircleShape)
                    } else Modifier
                )
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .then(
                        when (accent) {
                            AccentTheme.ARTWORK -> Modifier.background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color(0xFF2F6BFF),
                                        Color(0xFF7C3AED),
                                        Color(0xFFD92D7A),
                                        Color(0xFF0F8B6D),
                                        Color(0xFF2F6BFF)
                                    )
                                )
                            )
                            AccentTheme.MATERIAL_YOU -> Modifier.background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                )
                            )
                            else -> Modifier.background(swatchColor)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(labelRes),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                } else if (accent == AccentTheme.ARTWORK) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (accent == AccentTheme.MATERIAL_YOU) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PlayerSubScreen(
    preferences: UserPreferences,
    onBack: () -> Unit,
    onSetPlayerLayout: (PlayerLayout) -> Unit
) {
    SubScreenScaffold(
        title = stringResource(R.string.settings_player),
        onBack = onBack
    ) {
        item(key = "sub_player_layout") {
            SettingsSectionCard(title = stringResource(R.string.player_default_layout)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        PlayerLayout.ARTWORK to R.string.layout_artwork,
                        PlayerLayout.VINYL to R.string.layout_vinyl,
                        PlayerLayout.MINIMAL to R.string.layout_minimal
                    ).forEach { (layout, resId) ->
                        FilterChip(
                            selected = preferences.playerLayout == layout,
                            onClick = { onSetPlayerLayout(layout) },
                            label = { Text(stringResource(resId)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LyricsSettingsSubScreen(
    preferences: UserPreferences,
    batchLyricsProgress: BatchLyricsProgress?,
    isBatchLyricsRunning: Boolean,
    batchLyricsCompletedResult: BatchLyricsProgress?,
    onBack: () -> Unit,
    onSetLyricsLanguage: (String) -> Unit,
    onSetTranslationLanguage: (String) -> Unit,
    onSetLyricsFolderUri: (String?) -> Unit,
    onStartFillMissingLyrics: () -> Unit,
    onCancelFillMissingLyrics: () -> Unit
) {
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSetLyricsFolderUri(uri.toString())
        }
    }

    SubScreenScaffold(
        title = stringResource(R.string.settings_lyrics),
        onBack = onBack
    ) {
        item(key = "sub_lyrics_langs") {
            SettingsSectionCard(title = stringResource(R.string.settings_lyrics_language)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsLyricsLanguageChoices.forEach { (code, label) ->
                        val chipLabel = label ?: stringResource(R.string.lang_auto)
                        FilterChip(
                            selected = preferences.lyricsLanguage == code,
                            onClick = { onSetLyricsLanguage(code) },
                            label = { Text(chipLabel) }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.settings_translation_language),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TranslationLanguageChoices.forEach { (code, label) ->
                        FilterChip(
                            selected = preferences.translationLanguage == code,
                            onClick = { onSetTranslationLanguage(code) },
                            label = { Text(label ?: code) }
                        )
                    }
                }
            }
        }

        item(key = "sub_lyrics_tools") {
            SettingsSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { folderPicker.launch(null) },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("choose_lyrics_folder_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_choose_lyrics_folder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (preferences.lyricsFolderTreeUri != null) {
                        IconButton(
                            onClick = { onSetLyricsFolderUri(null) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_clear)
                            )
                        }
                    }
                }

                preferences.lyricsFolderTreeUri?.let { folderUri ->
                    val readable = remember(folderUri) {
                        Uri.parse(folderUri).lastPathSegment ?: folderUri
                    }
                    Text(
                        text = readable,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                if (isBatchLyricsRunning) {
                    val total = batchLyricsProgress?.total ?: 0
                    val processed = batchLyricsProgress?.processed ?: 0
                    val found = batchLyricsProgress?.foundCount ?: 0
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (total > 0) {
                            LinearProgressIndicator(
                                progress = { (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = stringResource(
                                R.string.batch_lyrics_progress,
                                processed,
                                total,
                                found
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = onCancelFillMissingLyrics,
                            shape = CircleShape
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                } else {
                    Button(
                        onClick = onStartFillMissingLyrics,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fill_missing_lyrics_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_fill_missing_lyrics),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    batchLyricsCompletedResult?.let { done ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.batch_lyrics_completed,
                                done.foundCount,
                                done.total
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiSettingsSubScreen(
    preferences: UserPreferences,
    groqModels: List<GroqModelDto>,
    modelsLoading: Boolean,
    modelsError: GroqResult<Nothing>?,
    connectionTestState: ConnectionTestState,
    onBack: () -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onSetGroqTextModel: (String) -> Unit,
    onSetGroqWhisperModel: (String) -> Unit,
    onLoadGroqModels: () -> Unit,
    onTestGroqConnection: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var groqKeyDraft by remember(preferences.groqApiKey) { mutableStateOf(preferences.groqApiKey) }
    val keySavedText = stringResource(R.string.groq_key_saved)

    val textModelOptions = remember(groqModels, preferences.groqTextModel) {
        val base = linkedSetOf(
            GroqDefaults.FALLBACK_TEXT_MODEL,
            GroqDefaults.DEFAULT_TEXT_MODEL,
            preferences.groqTextModel
        )
        groqModels.forEach { m ->
            if (!m.id.contains("whisper", ignoreCase = true)) {
                base.add(m.id)
            }
        }
        base.filter { it.isNotBlank() }.toList()
    }

    val whisperModelOptions = remember(groqModels, preferences.groqWhisperModel) {
        val base = linkedSetOf(
            GroqDefaults.TURBO_WHISPER_MODEL,
            GroqDefaults.DEFAULT_WHISPER_MODEL,
            preferences.groqWhisperModel
        )
        groqModels.forEach { m ->
            if (m.id.contains("whisper", ignoreCase = true)) {
                base.add(m.id)
            }
        }
        base.filter { it.isNotBlank() }.toList()
    }

    SubScreenScaffold(
        title = stringResource(R.string.settings_groq_ai),
        onBack = onBack
    ) {
        item(key = "sub_ai_key") {
            SettingsSectionCard {
                OutlinedTextField(
                    value = groqKeyDraft,
                    onValueChange = { groqKeyDraft = it },
                    label = { Text(stringResource(R.string.groq_api_key_label)) },
                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text
                                if (!pasted.isNullOrBlank()) {
                                    groqKeyDraft = pasted.trim()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.action_paste)
                            )
                        }
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("groq_key_input")
                )

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            onSaveGroqKey(groqKeyDraft)
                            Toast.makeText(context, keySavedText, Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("save_groq_key_button")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.groq_get_key_link))
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onLoadGroqModels,
                        enabled = !modelsLoading,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (modelsLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.groq_load_models),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onTestGroqConnection,
                        enabled = connectionTestState !is ConnectionTestState.Testing,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (connectionTestState is ConnectionTestState.Testing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.groq_test_connection),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                modelsError?.let { err ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = groqErrorText(err),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                when (connectionTestState) {
                    is ConnectionTestState.Success -> {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.groq_connection_ok),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    is ConnectionTestState.Error -> {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = groqErrorText(connectionTestState.error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> Unit
                }
            }
        }

        item(key = "sub_ai_models") {
            SettingsSectionCard {
                Text(
                    text = stringResource(R.string.groq_text_model_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    textModelOptions.forEach { modelId ->
                        val label = when (modelId) {
                            GroqDefaults.FALLBACK_TEXT_MODEL -> stringResource(R.string.groq_model_fast)
                            GroqDefaults.DEFAULT_TEXT_MODEL -> stringResource(R.string.groq_model_accurate)
                            else -> modelId
                        }
                        FilterChip(
                            selected = preferences.groqTextModel == modelId,
                            onClick = { onSetGroqTextModel(modelId) },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.groq_whisper_model_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    whisperModelOptions.forEach { modelId ->
                        val label = when (modelId) {
                            GroqDefaults.TURBO_WHISPER_MODEL -> stringResource(R.string.groq_model_fast)
                            GroqDefaults.DEFAULT_WHISPER_MODEL -> stringResource(R.string.groq_model_accurate)
                            else -> modelId
                        }
                        FilterChip(
                            selected = preferences.groqWhisperModel == modelId,
                            onClick = { onSetGroqWhisperModel(modelId) },
                            label = { Text(label) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
internal fun LibrarySettingsSubScreen(
    trackCount: Int,
    cleanupRemovedCount: Int?,
    onBack: () -> Unit,
    onRescanLibrary: () -> Unit,
    onCleanupUnavailable: () -> Unit
) {
    SubScreenScaffold(
        title = stringResource(R.string.settings_library),
        onBack = onBack
    ) {
        item(key = "sub_library_actions") {
            SettingsSectionCard {
                Text(
                    text = stringResource(R.string.tracks_count, trackCount),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRescanLibrary,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_rescan), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onCleanupUnavailable,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cleanup_unavailable), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (cleanupRemovedCount != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.cleanup_result, cleanupRemovedCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun UpdatesSubScreen(
    updateState: UpdateCheckState,
    updateInstallState: UpdateInstallState,
    onBack: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onCancelUpdateDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onInstallPermissionReturned: () -> Unit
) {
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onInstallPermissionReturned()
    }

    val isChecking = updateState is UpdateCheckState.Checking
    val isDownloading = updateInstallState is UpdateInstallState.Downloading

    SubScreenScaffold(
        title = stringResource(R.string.settings_updates),
        onBack = onBack
    ) {
        item(key = "sub_updates_card") {
            SettingsSectionCard {
                Button(
                    onClick = onCheckForUpdates,
                    enabled = !isChecking && !isDownloading,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("check_updates_button")
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_check_updates))
                }

                Spacer(Modifier.height(14.dp))

                when (updateInstallState) {
                    is UpdateInstallState.Downloading -> {
                        val pct = updateInstallState.percent.coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${stringResource(R.string.update_downloading)} $pct%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(onClick = onCancelUpdateDownload) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            }
                        }
                    }

                    is UpdateInstallState.ReadyToInstall -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.update_ready_to_install),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Button(
                                onClick = onInstallUpdate,
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_action_button")
                            ) {
                                Text(stringResource(R.string.update_action_install))
                            }
                        }
                    }

                    UpdateInstallState.PermissionRequired -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.update_unknown_sources_prompt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                    Uri.parse("package:${context.packageName}")
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_action_button")
                            ) {
                                Text(stringResource(R.string.update_action_authorize))
                            }
                        }
                    }

                    UpdateInstallState.Incompatible -> {
                        Text(
                            text = stringResource(R.string.update_incompatible),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    UpdateInstallState.Failed -> {
                        Text(
                            text = stringResource(R.string.update_install_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    UpdateInstallState.Idle -> {
                        when (updateState) {
                            UpdateCheckState.Idle -> Unit
                            UpdateCheckState.Checking -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = stringResource(R.string.update_checking),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            UpdateCheckState.Offline -> {
                                Text(
                                    text = stringResource(R.string.update_offline),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            UpdateCheckState.UpToDate -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.update_up_to_date),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                            is UpdateCheckState.UpdateAvailable -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = stringResource(R.string.update_available),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Button(
                                        onClick = onStartUpdateDownload,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("update_action_button")
                                    ) {
                                        Text(stringResource(R.string.update_action_update))
                                    }
                                }
                            }
                            UpdateCheckState.Error -> {
                                Text(
                                    text = stringResource(R.string.update_error),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AboutSubScreen(
    preferences: UserPreferences,
    trackCount: Int,
    isOnline: Boolean,
    cleanupRemovedCount: Int?,
    onBack: () -> Unit,
    onRescanLibrary: () -> Unit,
    onCleanupUnavailable: () -> Unit
) {
    val context = LocalContext.current
    val diagnosticCopiedText = stringResource(R.string.diagnostic_copied)
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }

    SubScreenScaffold(
        title = stringResource(R.string.settings_about),
        onBack = onBack
    ) {
        item(key = "sub_about_identity") {
            SettingsSectionCard {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_version_line, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "sub_about_advanced") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { advancedExpanded = !advancedExpanded }
                        .padding(vertical = 4.dp)
                        .testTag("about_advanced_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_advanced),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(R.string.settings_about_advanced),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = advancedExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val diag = DiagnosticHelper.buildAnonymousDiagnostic(
                                    prefs = preferences,
                                    trackCount = trackCount,
                                    isOnline = isOnline
                                )
                                DiagnosticHelper.copyToClipboard(context, "MusicPro Diagnostic", diag)
                                Toast.makeText(context, diagnosticCopiedText, Toast.LENGTH_SHORT).show()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("copy_diagnostic_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_copy_diagnostic))
                        }

                        OutlinedButton(
                            onClick = onRescanLibrary,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_rescan))
                        }

                        OutlinedButton(
                            onClick = onCleanupUnavailable,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_cleanup_unavailable))
                        }

                        if (cleanupRemovedCount != null) {
                            Text(
                                text = stringResource(R.string.cleanup_result, cleanupRemovedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
