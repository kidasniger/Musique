package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.preferences.AccentTheme
import com.example.lyrics.LrcParser
import com.example.ui.glass.contrastRatio
import com.example.ui.glass.ensureWcagGlassFilm
import com.example.ui.theme.buildColorScheme
import com.example.util.TimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun lrcParser_parsesTimestampsAndFindsActiveLine() {
        val sample = """
            [ti:MusicPro]
            [00:10.50]First line
            [00:20.00]Second line
            [00:35.25]Third line
        """.trimIndent()
        val parsed = LrcParser.parseLrc(sample)
        assertEquals(3, parsed.size)
        assertEquals(10_500L, parsed[0].timestampMs)
        assertEquals("First line", parsed[0].text)
        assertEquals(1, LrcParser.findActiveLineIndex(parsed, 22_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(parsed, 40_000L))
    }

    @Test
    fun lrcParser_fallsBackToPlainLyrics() {
        val parsed = LrcParser.parse(rawLrc = null, plainLyrics = "Line one\n\nLine two")
        assertEquals(2, parsed.size)
        assertFalse(parsed[0].isSynced)
        assertEquals(-1, LrcParser.findActiveLineIndex(parsed, 5_000L))
    }

    @Test
    fun wcagContrastCheck_keepsGlassReadableInLightAndDark() {
        val lightFilm = ensureWcagGlassFilm(
            film = Color(0xFFECEEF4),
            isDark = false,
            veilMultiplier = 1.0f,
            highContrastText = false
        )
        assertTrue(lightFilm.alpha >= 0.20f)
        val highContrastDarkFilm = ensureWcagGlassFilm(
            film = Color(0xFF1D2027),
            isDark = true,
            veilMultiplier = 1.0f,
            highContrastText = true
        )
        assertTrue(highContrastDarkFilm.alpha >= 0.43f)
        val ratio = contrastRatio(Color(0xFF14161C), Color(0xFFF5F6FA))
        assertTrue(ratio >= 4.5f)
        val clampedRatio = contrastRatio(Color(-0.2f, 1.4f, 0.5f, 1f), Color(0.5f, 0.5f, 0.5f, 1f))
        assertTrue(clampedRatio.isFinite() && clampedRatio >= 1f)
    }

    @Test
    fun buildColorScheme_meetsAaContrastAcrossAllAccents() {
        AccentTheme.entries.forEach { accent ->
            listOf(false, true).forEach { isDark ->
                val scheme = buildColorScheme(
                    accent = accent,
                    isDark = isDark,
                    context = null,
                    artworkAccent = if (accent == AccentTheme.ARTWORK) Color(0xFF8AB4F8) else null,
                    highContrastText = false
                )
                assertTrue(
                    "onBackground contrast failed for $accent isDark=$isDark",
                    contrastRatio(scheme.onBackground, scheme.background) >= 4.5f
                )
                assertTrue(
                    "primary contrast failed for $accent isDark=$isDark",
                    contrastRatio(scheme.primary, scheme.background) >= 4.5f
                )
                assertTrue(
                    "tertiary contrast failed for $accent isDark=$isDark",
                    contrastRatio(scheme.tertiary, scheme.background) >= 4.5f
                )
            }
        }
    }

    @Test
    fun timeFormatter_formatsShortAndLongDurations() {
        assertEquals("3:45", TimeFormatter.formatDuration(225_000L))
        assertEquals("1:02:05", TimeFormatter.formatDuration(3_725_000L))
        assertEquals("0:00", TimeFormatter.formatDuration(-500L))
        assertEquals("2h 5m", TimeFormatter.formatListeningTime(125 * 60_000L))
    }
}
