package com.example

import com.example.lyrics.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parseLrc_handlesBomOffsetMultiTimestampWordTagsAndSorting() {
        val raw = "\uFEFF" + """
            [ti:Test Song]
            [ar:Test Artist]
            [offset:+500]
            [00:25.123]Later <00:25.50>line
            [00:05.00][00:15.2]Repeated chorus
            [00:02]Intro line
        """.trimIndent()

        val lines = LrcParser.parseLrc(raw)
        assertEquals(4, lines.size)

        // Sorted chronologically with +500ms offset applied
        assertEquals(2_500L, lines[0].timestampMs)
        assertEquals("Intro line", lines[0].text)

        assertEquals(5_500L, lines[1].timestampMs)
        assertEquals("Repeated chorus", lines[1].text)

        assertEquals(15_700L, lines[2].timestampMs)
        assertEquals("Repeated chorus", lines[2].text)

        assertEquals(25_623L, lines[3].timestampMs)
        assertEquals("Later line", lines[3].text)
        assertTrue(lines.all { it.isSynced })
    }

    @Test
    fun parse_fallsBackToPlainAndStripsWordTags() {
        val lines = LrcParser.parse(rawLrc = null, plainLyrics = "\uFEFFHello <00:01.00>world\n\nSecond line")
        assertEquals(2, lines.size)
        assertEquals("Hello world", lines[0].text)
        assertFalse(lines[0].isSynced)
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 1_000L))
    }

    @Test
    fun findActiveLineIndex_binarySearchHandlesBoundaries() {
        val lines = LrcParser.parseLrc(
            """
            [00:10.00]One
            [00:20.00]Two
            [00:30.00]Three
            """.trimIndent()
        )
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 10_000L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 20_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 45_000L))
    }
}
