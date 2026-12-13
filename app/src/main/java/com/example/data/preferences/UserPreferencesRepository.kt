package com.example.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AccentTheme { OCEAN, AMETHYST, MINT, ROSE, GRAPHITE, ARTWORK, MATERIAL_YOU }
enum class AppLanguage(val tag: String) {
    AUTO(""),
    FR("fr"),
    EN("en"),
    AR("ar"),
    HA("ha"),
    DJE("dje")
}
enum class GlassStyle { LIQUID, FROSTED }
enum class PlayerLayout { ARTWORK, VINYL, MINIMAL }
enum class SortOrder { TITLE, ARTIST, ALBUM, DATE_ADDED, DURATION }
enum class LyricsDisplayMode { ORIGINAL_ONLY, TRANSLATION_ONLY, BILINGUAL }

object GroqDefaults {
    const val DEFAULT_TEXT_MODEL = "openai/gpt-oss-120b"
    const val FALLBACK_TEXT_MODEL = "openai/gpt-oss-20b"
    const val DEFAULT_WHISPER_MODEL = "whisper-large-v3"
    const val TURBO_WHISPER_MODEL = "whisper-large-v3-turbo"
}

@Immutable
data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentTheme: AccentTheme = AccentTheme.OCEAN,
    val appLanguage: AppLanguage = AppLanguage.FR,
    val glassStyle: GlassStyle = GlassStyle.LIQUID,
    val glassBlurDp: Float = 18f,
    val glassVeilOpacity: Float = 1.0f,
    val glassRefractionEnabled: Boolean = true,
    val glassLiteMode: Boolean = false,
    val reduceTransparency: Boolean = false,
    val highContrastText: Boolean = false,
    val playerLayout: PlayerLayout = PlayerLayout.ARTWORK,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: Int = 0,
    val equalizerBands: List<Int> = listOf(0, 0, 0, 0, 0),
    val groqApiKey: String = "",
    val groqTextModel: String = GroqDefaults.DEFAULT_TEXT_MODEL,
    val groqWhisperModel: String = GroqDefaults.DEFAULT_WHISPER_MODEL,
    val lyricsLanguage: String = "auto",
    val translationLanguage: String = "fr",
    val lyricsDisplayMode: LyricsDisplayMode = LyricsDisplayMode.BILINGUAL,
    val lyricsFolderTreeUri: String? = null,
    val librarySortOrder: SortOrder = SortOrder.TITLE,
    val librarySortAscending: Boolean = true,
    val libraryMinDurationSec: Int = 0,
    val lastQueueIds: List<Long> = emptyList(),
    val lastTrackId: Long? = null,
    val lastPositionMs: Long = 0L,
    val lastUpdateCheckMs: Long = 0L
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "musicpro_preferences",
    produceMigrations = { context ->
        listOf(
            SharedPreferencesMigration(context, "musicpro_legacy_prefs"),
            AppThemeModeMigration()
        )
    }
)

private class AppThemeModeMigration : DataMigration<Preferences> {
    private val legacyIntKey = intPreferencesKey("app_theme_mode")
    private val legacyStrKey = stringPreferencesKey("app_theme_mode")
    private val targetKey = stringPreferencesKey("theme_mode")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val rawMap = currentData.asMap()
        return rawMap.keys.any { it.name == "app_theme_mode" } && !currentData.contains(targetKey)
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val mutable = currentData.toMutablePreferences()
        val mappedMode = when {
            currentData.contains(legacyStrKey) -> when (currentData[legacyStrKey]?.uppercase()) {
                "LIGHT", "1" -> ThemeMode.LIGHT.name
                "DARK", "2" -> ThemeMode.DARK.name
                else -> ThemeMode.SYSTEM.name
            }
            currentData.contains(legacyIntKey) -> when (currentData[legacyIntKey]) {
                1 -> ThemeMode.LIGHT.name
                2 -> ThemeMode.DARK.name
                else -> ThemeMode.SYSTEM.name
            }
            else -> ThemeMode.SYSTEM.name
        }
        mutable[targetKey] = mappedMode
        mutable.remove(legacyIntKey)
        mutable.remove(legacyStrKey)
        return mutable.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val GLASS_BLUR_DP = floatPreferencesKey("glass_blur_dp")
        val GLASS_VEIL_OPACITY = floatPreferencesKey("glass_veil_opacity")
        val GLASS_REFRACTION = booleanPreferencesKey("glass_refraction")
        val GLASS_LITE_MODE = booleanPreferencesKey("glass_lite_mode")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val HIGH_CONTRAST_TEXT = booleanPreferencesKey("high_contrast_text")
        val PLAYER_LAYOUT = stringPreferencesKey("player_layout")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = intPreferencesKey("equalizer_preset")
        val EQUALIZER_BANDS = stringPreferencesKey("equalizer_bands")
        val GROQ_API_KEY = stringPreferencesKey("groq_api_key")
        val GROQ_TEXT_MODEL = stringPreferencesKey("groq_text_model")
        val GROQ_WHISPER_MODEL = stringPreferencesKey("groq_whisper_model")
        val LYRICS_LANGUAGE = stringPreferencesKey("lyrics_language")
        val TRANSLATION_LANGUAGE = stringPreferencesKey("translation_language")
        val LYRICS_DISPLAY_MODE = stringPreferencesKey("lyrics_display_mode")
        val LYRICS_FOLDER_TREE_URI = stringPreferencesKey("lyrics_folder_tree_uri")
        val SORT_ORDER = stringPreferencesKey("library_sort_order")
        val SORT_ASC = booleanPreferencesKey("library_sort_ascending")
        val MIN_DURATION_SEC = intPreferencesKey("library_min_duration_sec")
        val LAST_QUEUE_IDS = stringPreferencesKey("last_queue_ids")
        val LAST_TRACK_ID = longPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val bands = prefs[Keys.EQUALIZER_BANDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 5 }
            ?: listOf(0, 0, 0, 0, 0)

        val queueIds = prefs[Keys.LAST_QUEUE_IDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?: emptyList()

        val storedTextModel = prefs[Keys.GROQ_TEXT_MODEL]?.takeIf { it.isNotBlank() }
            ?: GroqDefaults.DEFAULT_TEXT_MODEL
        val safeTextModel = if (storedTextModel == "llama-3.3-70b-versatile") {
            GroqDefaults.DEFAULT_TEXT_MODEL
        } else {
            storedTextModel
        }

        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            accentTheme = prefs[Keys.ACCENT_THEME]?.let { runCatching { AccentTheme.valueOf(it) }.getOrNull() }
                ?: AccentTheme.OCEAN,
            appLanguage = prefs[Keys.APP_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.FR,
            glassStyle = prefs[Keys.GLASS_STYLE]?.let { runCatching { GlassStyle.valueOf(it) }.getOrNull() }
                ?: GlassStyle.LIQUID,
            glassBlurDp = (prefs[Keys.GLASS_BLUR_DP] ?: 18f).coerceIn(6f, 32f),
            glassVeilOpacity = (prefs[Keys.GLASS_VEIL_OPACITY] ?: 1.0f).coerceIn(0.4f, 1.6f),
            glassRefractionEnabled = prefs[Keys.GLASS_REFRACTION] ?: true,
            glassLiteMode = prefs[Keys.GLASS_LITE_MODE] ?: false,
            reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
            highContrastText = prefs[Keys.HIGH_CONTRAST_TEXT] ?: false,
            playerLayout = prefs[Keys.PLAYER_LAYOUT]?.let { runCatching { PlayerLayout.valueOf(it) }.getOrNull() }
                ?: PlayerLayout.ARTWORK,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: 0,
            equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: false,
            equalizerPreset = prefs[Keys.EQUALIZER_PRESET] ?: 0,
            equalizerBands = bands,
            groqApiKey = prefs[Keys.GROQ_API_KEY] ?: "",
            groqTextModel = safeTextModel,
            groqWhisperModel = prefs[Keys.GROQ_WHISPER_MODEL]?.takeIf { it.isNotBlank() }
                ?: GroqDefaults.DEFAULT_WHISPER_MODEL,
            lyricsLanguage = prefs[Keys.LYRICS_LANGUAGE] ?: "auto",
            translationLanguage = prefs[Keys.TRANSLATION_LANGUAGE] ?: "fr",
            lyricsDisplayMode = prefs[Keys.LYRICS_DISPLAY_MODE]
                ?.let { runCatching { LyricsDisplayMode.valueOf(it) }.getOrNull() }
                ?: LyricsDisplayMode.BILINGUAL,
            lyricsFolderTreeUri = prefs[Keys.LYRICS_FOLDER_TREE_URI]?.takeIf { it.isNotBlank() },
            librarySortOrder = prefs[Keys.SORT_ORDER]?.let { runCatching { SortOrder.valueOf(it) }.getOrNull() }
                ?: SortOrder.TITLE,
            librarySortAscending = prefs[Keys.SORT_ASC] ?: true,
            libraryMinDurationSec = prefs[Keys.MIN_DURATION_SEC] ?: 0,
            lastQueueIds = queueIds,
            lastTrackId = prefs[Keys.LAST_TRACK_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentTheme(accent: AccentTheme) {
        context.dataStore.edit { it[Keys.ACCENT_THEME] = accent.name }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = timestampMs }
    }

    suspend fun setGlassStyle(style: GlassStyle) {
        context.dataStore.edit { it[Keys.GLASS_STYLE] = style.name }
    }

    suspend fun setGlassBlurDp(blurDp: Float) {
        context.dataStore.edit { it[Keys.GLASS_BLUR_DP] = blurDp.coerceIn(6f, 32f) }
    }

    suspend fun setGlassVeilOpacity(opacity: Float) {
        context.dataStore.edit { it[Keys.GLASS_VEIL_OPACITY] = opacity.coerceIn(0.4f, 1.6f) }
    }

    suspend fun setGlassRefractionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GLASS_REFRACTION] = enabled }
    }

    suspend fun setGlassLiteMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GLASS_LITE_MODE] = enabled }
    }

    suspend fun setReduceTransparency(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_TRANSPARENCY] = enabled }
    }

    suspend fun setHighContrastText(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIGH_CONTRAST_TEXT] = enabled }
    }

    suspend fun setPlayerLayout(layout: PlayerLayout) {
        context.dataStore.edit { it[Keys.PLAYER_LAYOUT] = layout.name }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun setRepeatMode(mode: Int) {
        context.dataStore.edit { it[Keys.REPEAT_MODE] = mode }
    }

    suspend fun setEqualizer(enabled: Boolean, preset: Int, bands: List<Int>) {
        context.dataStore.edit {
            it[Keys.EQUALIZER_ENABLED] = enabled
            it[Keys.EQUALIZER_PRESET] = preset
            it[Keys.EQUALIZER_BANDS] = bands.joinToString(",")
        }
    }

    suspend fun setGroqApiKey(key: String) {
        context.dataStore.edit { it[Keys.GROQ_API_KEY] = key.trim() }
    }

    suspend fun setGroqTextModel(model: String) {
        val trimmed = model.trim()
        if (trimmed.isNotEmpty()) {
            context.dataStore.edit { it[Keys.GROQ_TEXT_MODEL] = trimmed }
        }
    }

    suspend fun setGroqWhisperModel(model: String) {
        val trimmed = model.trim()
        if (trimmed.isNotEmpty()) {
            context.dataStore.edit { it[Keys.GROQ_WHISPER_MODEL] = trimmed }
        }
    }

    suspend fun setLyricsLanguage(languageCode: String) {
        context.dataStore.edit { it[Keys.LYRICS_LANGUAGE] = languageCode.trim().ifEmpty { "auto" } }
    }

    suspend fun setTranslationLanguage(languageCode: String) {
        context.dataStore.edit { it[Keys.TRANSLATION_LANGUAGE] = languageCode.trim().ifEmpty { "fr" } }
    }

    suspend fun setLyricsDisplayMode(mode: LyricsDisplayMode) {
        context.dataStore.edit { it[Keys.LYRICS_DISPLAY_MODE] = mode.name }
    }

    suspend fun setLyricsFolderTreeUri(uri: String?) {
        context.dataStore.edit {
            if (uri.isNullOrBlank()) {
                it.remove(Keys.LYRICS_FOLDER_TREE_URI)
            } else {
                it[Keys.LYRICS_FOLDER_TREE_URI] = uri
            }
        }
    }

    suspend fun setLibrarySort(order: SortOrder, ascending: Boolean) {
        context.dataStore.edit {
            it[Keys.SORT_ORDER] = order.name
            it[Keys.SORT_ASC] = ascending
        }
    }

    suspend fun setLibraryMinDurationSec(seconds: Int) {
        context.dataStore.edit { it[Keys.MIN_DURATION_SEC] = seconds.coerceAtLeast(0) }
    }

    suspend fun savePlaybackSnapshot(queueIds: List<Long>, trackId: Long?, positionMs: Long) {
        context.dataStore.edit {
            it[Keys.LAST_QUEUE_IDS] = queueIds.joinToString(",")
            if (trackId != null) {
                it[Keys.LAST_TRACK_ID] = trackId
            }
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }
}
