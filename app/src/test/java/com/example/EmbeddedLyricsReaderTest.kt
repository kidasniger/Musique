package com.example

import com.example.lyrics.EmbeddedLyricsReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class EmbeddedLyricsReaderTest {

    @Test
    fun parseBytes_readsId3v24UsltUtf8AndSylt() {
        val usltPayload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(Charsets.US_ASCII))
            write(0) // empty descriptor null terminator
            write("Hello embedded\nSecond line".toByteArray(Charsets.UTF_8))
        }.toByteArray()

        val syltPayload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(Charsets.US_ASCII))
            write(2) // ms timestamp format
            write(1) // lyrics content type
            write(0) // empty descriptor null terminator
            write("Sync one".toByteArray(Charsets.UTF_8))
            write(0)
            write(intToBigEndian(5_000))
            write("Sync two".toByteArray(Charsets.UTF_8))
            write(0)
            write(intToBigEndian(12_340))
        }.toByteArray()

        val frames = ByteArrayOutputStream().apply {
            write(buildId3v24Frame("USLT", usltPayload))
            write(buildId3v24Frame("SYLT", syltPayload))
        }.toByteArray()

        val mp3Bytes = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.US_ASCII))
            write(4) // v2.4
            write(0)
            write(0)
            write(encodeSyncSafe(frames.size))
            write(frames)
        }.toByteArray()

        val result = EmbeddedLyricsReader.parseBytes(mp3Bytes)
        assertNotNull(result)
        assertEquals("Hello embedded\nSecond line", result!!.plainLyrics)
        val rawLrc = result.rawLrc
        assertNotNull(rawLrc)
        assertTrue(rawLrc!!.contains("[00:05.00] Sync one"))
        assertTrue(rawLrc.contains("[00:12.34] Sync two"))
    }

    @Test
    fun parseBytes_readsId3v23UsltUtf16Bom() {
        val lyricsBytes = "Ligne accentuée".toByteArray(Charsets.UTF_16)
        val usltPayload = ByteArrayOutputStream().apply {
            write(1) // UTF-16 with BOM
            write("fra".toByteArray(Charsets.US_ASCII))
            write(0); write(0) // UTF-16 null terminator for descriptor
            write(lyricsBytes)
        }.toByteArray()

        val frame = buildId3v23Frame("USLT", usltPayload)
        val mp3Bytes = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.US_ASCII))
            write(3) // v2.3
            write(0)
            write(0)
            write(encodeSyncSafe(frame.size))
            write(frame)
        }.toByteArray()

        val result = EmbeddedLyricsReader.parseBytes(mp3Bytes)
        assertNotNull(result)
        assertEquals("Ligne accentuée", result!!.plainLyrics)
        assertNull(result.rawLrc)
    }

    @Test
    fun parseBytes_readsFlacVorbisLyrics() {
        val commentBody = ByteArrayOutputStream().apply {
            val vendor = "MusicPro".toByteArray(Charsets.UTF_8)
            write(intToLittleEndian(vendor.size))
            write(vendor)
            val entries = listOf(
                "TITLE=Track",
                "LYRICS=Plain verse",
                "SYNCEDLYRICS=[00:04.00]Synced verse"
            )
            write(intToLittleEndian(entries.size))
            entries.forEach { entry ->
                val b = entry.toByteArray(Charsets.UTF_8)
                write(intToLittleEndian(b.size))
                write(b)
            }
        }.toByteArray()

        val flac = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(Charsets.US_ASCII))
            write(0x80 or 4) // last block, type 4 = VORBIS_COMMENT
            write((commentBody.size ushr 16) and 0xFF)
            write((commentBody.size ushr 8) and 0xFF)
            write(commentBody.size and 0xFF)
            write(commentBody)
        }.toByteArray()

        val result = EmbeddedLyricsReader.parseBytes(flac)
        assertNotNull(result)
        assertEquals("Plain verse", result!!.plainLyrics)
        assertEquals("[00:04.00]Synced verse", result.rawLrc)
    }

    @Test
    fun parseBytes_readsMp4ClyrAtom() {
        val lyrics = "[00:03.00]M4A synced line".toByteArray(Charsets.UTF_8)
        val dataAtom = wrapMp4Atom("data", ByteArray(8) + lyrics)
        val clyrAtom = wrapMp4Atom(byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte()), dataAtom)
        val ilstAtom = wrapMp4Atom("ilst", clyrAtom)
        val metaAtom = wrapMp4Atom("meta", ByteArray(4) + ilstAtom)
        val udtaAtom = wrapMp4Atom("udta", metaAtom)
        val moovAtom = wrapMp4Atom("moov", udtaAtom)
        val ftypAtom = wrapMp4Atom("ftyp", "M4A ".toByteArray(Charsets.US_ASCII) + ByteArray(4))

        val result = EmbeddedLyricsReader.parseBytes(ftypAtom + moovAtom)
        assertNotNull(result)
        assertEquals("[00:03.00]M4A synced line", result!!.rawLrc)
    }

    private fun wrapMp4Atom(type: String, content: ByteArray): ByteArray =
        wrapMp4Atom(type.toByteArray(Charsets.ISO_8859_1), content)

    private fun wrapMp4Atom(typeBytes: ByteArray, content: ByteArray): ByteArray {
        val total = 8 + content.size
        return ByteBuffer.allocate(total).order(ByteOrder.BIG_ENDIAN)
            .putInt(total)
            .put(typeBytes)
            .put(content)
            .array()
    }

    private fun buildId3v24Frame(id: String, payload: ByteArray): ByteArray {
        return ByteArrayOutputStream().apply {
            write(id.toByteArray(Charsets.US_ASCII))
            write(encodeSyncSafe(payload.size))
            write(0); write(0)
            write(payload)
        }.toByteArray()
    }

    private fun buildId3v23Frame(id: String, payload: ByteArray): ByteArray {
        return ByteArrayOutputStream().apply {
            write(id.toByteArray(Charsets.US_ASCII))
            write(intToBigEndian(payload.size))
            write(0); write(0)
            write(payload)
        }.toByteArray()
    }

    private fun encodeSyncSafe(value: Int): ByteArray = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun intToBigEndian(value: Int): ByteArray = byteArrayOf(
        ((value ushr 24) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun intToLittleEndian(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )
}
