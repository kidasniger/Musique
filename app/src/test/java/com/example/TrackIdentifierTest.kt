package com.example

import com.example.lyrics.TrackIdentifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackIdentifierTest {

    @Test
    fun cleanMetadata_removesNoiseAndExtractsArtistFromDashTitle() {
        val cleaned = TrackIdentifier.cleanMetadata(
            rawTitle = "01_Daft_Punk - Instant Crush (feat. Julian Casablancas) [Official Video] y2mate.com 128k.mp3",
            rawArtist = "<unknown>",
            rawAlbum = "Unknown Album"
        )
        assertEquals("Daft Punk", cleaned.artist)
        assertEquals("Instant Crush", cleaned.title)
        assertNull(cleaned.album)
    }

    @Test
    fun cleanMetadata_preservesRealArtistAndCleansRemasterSuffix() {
        val cleaned = TrackIdentifier.cleanMetadata(
            rawTitle = "Bohemian Rhapsody - Remastered 2011",
            rawArtist = "Queen",
            rawAlbum = "A Night at the Opera (Deluxe)"
        )
        assertEquals("Bohemian Rhapsody", cleaned.title)
        assertEquals("Queen", cleaned.artist)
        assertEquals("A Night at the Opera (Deluxe)", cleaned.album)
        assertTrue(TrackIdentifier.isUnknownValue("Artiste inconnu"))
    }
}
