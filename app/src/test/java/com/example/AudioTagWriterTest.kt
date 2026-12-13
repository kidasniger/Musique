package com.example

import com.example.lyrics.AudioTagWriter
import com.example.lyrics.EmbeddedLyricsReader
import com.example.lyrics.TagUpdatePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class AudioTagWriterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writeMp3File_preservesApicAndRoundTripsLyrics() {
        val apicPayload = byteArrayOf(0) + "image/jpeg".toByteArray(Charsets.US_ASCII) + byteArrayOf(0, 3, 0) + byteArrayOf(1, 2, 3, 4)
        val oldTitlePayload = byteArrayOf(3) + "Old Title".toByteArray(Charsets.UTF_8)

        val frames = ByteArrayOutputStream().apply {
            write(buildId3v24Frame("APIC", apicPayload))
            write(buildId3v24Frame("TIT2", oldTitlePayload))
        }.toByteArray()

        val srcFile = tempFolder.newFile("sample.mp3")
        val dstFile = tempFolder.newFile("output.mp3")
        srcFile.writeBytes(
            ByteArrayOutputStream().apply {
                write("ID3".toByteArray(Charsets.US_ASCII))
                write(4); write(0); write(0)
                write(encodeSyncSafe(frames.size))
                write(frames)
                write(ByteArray(256) { 0xFF.toByte() }) // mock audio frames
            }.toByteArray()
        )

        AudioTagWriter.writeMp3File(
            sourceFile = srcFile,
            destFile = dstFile,
            payload = TagUpdatePayload(
                plainLyrics = "First line\nSecond line",
                rawLrc = "[00:01.00]First line\n[00:05.50]Second line",
                newTitle = "New Title",
                newArtist = "New Artist",
                newAlbum = "New Album"
            )
        )

        val bytes = dstFile.readBytes()
        assertTrue(String(bytes, Charsets.ISO_8859_1).contains("APIC"))
        assertTrue(String(bytes, Charsets.ISO_8859_1).contains("New Title"))

        val reread = EmbeddedLyricsReader.parseFile(dstFile)
        assertNotNull(reread)
        assertEquals("First line\nSecond line", reread!!.plainLyrics)
        val rawLrc = reread.rawLrc
        assertNotNull(rawLrc)
        assertTrue(rawLrc!!.contains("[00:01.00] First line"))
        assertTrue(rawLrc.contains("[00:05.50] Second line"))
    }

    @Test
    fun writeFlacFile_preservesStreamInfoAndRoundTripsLyrics() {
        val streamInfo = ByteArray(34) { 0x11 }
        val srcFile = tempFolder.newFile("sample.flac")
        val dstFile = tempFolder.newFile("output.flac")

        srcFile.writeBytes(
            ByteArrayOutputStream().apply {
                write("fLaC".toByteArray(Charsets.US_ASCII))
                write(0x80 or 0) // last block, STREAMINFO type 0
                write(0); write(0); write(34)
                write(streamInfo)
                write(ByteArray(128) { 0x22 }) // mock audio frames
            }.toByteArray()
        )

        AudioTagWriter.writeFlacFile(
            sourceFile = srcFile,
            destFile = dstFile,
            payload = TagUpdatePayload(
                plainLyrics = "Flac lyric",
                rawLrc = "[00:02.00]Flac lyric",
                newTitle = "Flac Title"
            )
        )

        val reread = EmbeddedLyricsReader.parseFile(dstFile)
        assertNotNull(reread)
        assertEquals("Flac lyric", reread!!.plainLyrics)
        assertEquals("[00:02.00]Flac lyric", reread.rawLrc)
    }

    private fun buildId3v24Frame(id: String, payload: ByteArray): ByteArray {
        return ByteArrayOutputStream().apply {
            write(id.toByteArray(Charsets.US_ASCII))
            write(encodeSyncSafe(payload.size))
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
}
