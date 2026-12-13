package com.example

import com.example.groq.GroqWhisperSegment
import com.example.groq.GroqWhisperWord
import com.example.groq.WhisperLyricsProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperLyricsProcessorTest {

    @Test
    fun filterHallucinatedSegments_removesBadMetricsAndExcessiveRepeats() {
        val segments = listOf(
            GroqWhisperSegment(start = 0.0, end = 2.0, text = "Silence hallucination", noSpeechProb = 0.85),
            GroqWhisperSegment(start = 2.0, end = 4.0, text = "Low prob", avgLogprob = -1.5),
            GroqWhisperSegment(start = 4.0, end = 6.0, text = "Compressed spam", compressionRatio = 3.0),
            GroqWhisperSegment(start = 6.0, end = 8.0, text = "La la"),
            GroqWhisperSegment(start = 8.0, end = 10.0, text = "La la"),
            GroqWhisperSegment(start = 10.0, end = 12.0, text = "La la"),
            GroqWhisperSegment(start = 12.0, end = 14.0, text = "La la"), // 4th repeat -> dropped
            GroqWhisperSegment(start = 14.0, end = 16.0, text = "Real verse")
        )
        val kept = WhisperLyricsProcessor.filterHallucinatedSegments(segments)
        assertEquals(4, kept.size)
        assertEquals("Real verse", kept.last().text)
    }

    @Test
    fun buildLrcFromWhisper_splitsLongSegmentUsingWordPauses() {
        val segments = listOf(
            GroqWhisperSegment(start = 0.0, end = 12.0, text = "First phrase here second phrase now")
        )
        val words = listOf(
            GroqWhisperWord("First", 0.5, 0.9),
            GroqWhisperWord("phrase", 1.0, 1.4),
            GroqWhisperWord("here", 1.5, 2.0),
            GroqWhisperWord("second", 4.0, 4.4),
            GroqWhisperWord("phrase", 4.5, 4.9),
            GroqWhisperWord("now", 5.0, 5.5)
        )
        val lrc = WhisperLyricsProcessor.buildLrcFromWhisper(segments, words)
        assertTrue(lrc.contains("[00:00.50] First phrase here"))
        assertTrue(lrc.contains("[00:04.00] second phrase now"))
    }

    @Test
    fun alignPlainLyricsWithWords_producesSyncedLrcForPlainLyrics() {
        val plain = """
            Bonjour le monde
            La musique continue
            Sous les étoiles
        """.trimIndent()
        val words = listOf(
            GroqWhisperWord("Bonjour", 1.2, 1.6),
            GroqWhisperWord("le", 1.7, 1.9),
            GroqWhisperWord("monde", 2.0, 2.5),
            GroqWhisperWord("La", 5.0, 5.2),
            GroqWhisperWord("musique", 5.3, 5.8),
            GroqWhisperWord("continue", 5.9, 6.4),
            GroqWhisperWord("Sous", 9.0, 9.3),
            GroqWhisperWord("les", 9.4, 9.6),
            GroqWhisperWord("etoiles", 9.7, 10.2)
        )
        val aligned = WhisperLyricsProcessor.alignPlainLyricsWithWords(plain, words)
        assertNotNull(aligned)
        assertTrue(aligned!!.contains("[00:01.20] Bonjour le monde"))
        assertTrue(aligned.contains("[00:05.00] La musique continue"))
        assertTrue(aligned.contains("[00:09.00] Sous les étoiles"))
    }
}
