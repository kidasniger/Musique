package com.example

import com.example.lyrics.LrcLibMatcher
import com.example.lyrics.LrcLibTrackDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcLibMatcherTest {

    @Test
    fun selectBestMatch_prioritizesSyncedWithinThreeSecondTolerance() {
        val plainExact = LrcLibTrackDto(
            id = 1L,
            trackName = "Song",
            duration = 200.0,
            plainLyrics = "Plain",
            syncedLyrics = null
        )
        val syncedClose = LrcLibTrackDto(
            id = 2L,
            trackName = "Song",
            duration = 202.0,
            plainLyrics = "Plain",
            syncedLyrics = "[00:01.00]Synced"
        )
        val syncedTooFar = LrcLibTrackDto(
            id = 3L,
            trackName = "Song",
            duration = 215.0,
            plainLyrics = "Plain",
            syncedLyrics = "[00:01.00]Wrong version"
        )

        val chosen = LrcLibMatcher.selectBestMatch(
            listOf(plainExact, syncedTooFar, syncedClose),
            targetDurationSec = 200
        )
        assertEquals(2L, chosen?.id)
    }

    @Test
    fun selectBestMatch_returnsNullWhenAllCandidatesExceedTolerance() {
        val tooLong = LrcLibTrackDto(
            id = 10L,
            trackName = "Song",
            duration = 240.0,
            syncedLyrics = "[00:01.00]Too long"
        )
        assertNull(LrcLibMatcher.selectBestMatch(listOf(tooLong), targetDurationSec = 200))
    }
}
