package com.example.lyrics

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

sealed class TagWriteResult {
    data object Success : TagWriteResult()
    data class RequiresPermission(
        val intentSender: IntentSender,
        val preparedTempFile: File
    ) : TagWriteResult()
    data class UnsupportedFormat(val formatLabel: String) : TagWriteResult()
    data class Failure(val message: String) : TagWriteResult()
}

data class TagUpdatePayload(
    val plainLyrics: String? = null,
    val rawLrc: String? = null,
    val newTitle: String? = null,
    val newArtist: String? = null,
    val newAlbum: String? = null
)

object AudioTagWriter {

    enum class SupportedFormat { MP3, FLAC, UNSUPPORTED }

    fun detectFormat(track: Track): SupportedFormat {
        val mime = track.mimeType?.lowercase().orEmpty()
        val path = track.folderPath.lowercase()
        val title = track.title.lowercase()
        return when {
            mime == "audio/mpeg" || mime == "audio/mp3" || path.endsWith(".mp3") || title.endsWith(".mp3") ->
                SupportedFormat.MP3
            mime == "audio/flac" || mime == "audio/x-flac" || path.endsWith(".flac") || title.endsWith(".flac") ->
                SupportedFormat.FLAC
            else -> SupportedFormat.UNSUPPORTED
        }
    }

    suspend fun embedTagsIntoTrack(
        context: Context,
        track: Track,
        payload: TagUpdatePayload
    ): TagWriteResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(track.contentUri)
        val sourceCopy = File(context.cacheDir, "tag_src_${track.id}_${System.nanoTime()}")
        val destTemp = File(context.cacheDir, "tag_dst_${track.id}_${System.nanoTime()}")

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(sourceCopy).use { out -> input.copyTo(out) }
            } ?: return@withContext TagWriteResult.Failure("Cannot read original audio file")

            val originalSize = sourceCopy.length()
            if (originalSize <= 0L) {
                return@withContext TagWriteResult.Failure("Original audio file is empty")
            }

            // Detect format from magic bytes first, then fallback to track metadata
            val magic = ByteArray(4)
            FileInputStream(sourceCopy).use { it.read(magic) }
            val actualFormat = when {
                magic[0] == 'f'.code.toByte() && magic[1] == 'L'.code.toByte() && magic[2] == 'a'.code.toByte() && magic[3] == 'C'.code.toByte() ->
                    SupportedFormat.FLAC
                magic[0] == 'I'.code.toByte() && magic[1] == 'D'.code.toByte() && magic[2] == '3'.code.toByte() ->
                    SupportedFormat.MP3
                else -> detectFormat(track)
            }

            if (actualFormat == SupportedFormat.UNSUPPORTED) {
                val label = track.mimeType?.substringAfter('/')?.uppercase() ?: "AUDIO"
                return@withContext TagWriteResult.UnsupportedFormat(label)
            }

            when (actualFormat) {
                SupportedFormat.MP3 -> writeMp3File(sourceCopy, destTemp, payload)
                SupportedFormat.FLAC -> writeFlacFile(sourceCopy, destTemp, payload)
                SupportedFormat.UNSUPPORTED -> Unit
            }

            // Sanity verification before touching original
            if (!destTemp.exists() || destTemp.length() < (originalSize * 0.5).toLong()) {
                return@withContext TagWriteResult.Failure("Tag verification failed: unexpected output size")
            }

            if (payload.rawLrc != null || payload.plainLyrics != null) {
                val reread = EmbeddedLyricsReader.parseFile(destTemp)
                    ?: return@withContext TagWriteResult.Failure("Tag verification failed: written lyrics unreadable")
                if (payload.rawLrc != null && LrcParser.hasLrcTimestamps(payload.rawLrc) && reread.rawLrc.isNullOrBlank()) {
                    return@withContext TagWriteResult.Failure("Tag verification failed: synced lyrics missing")
                }
            }

            // Try writing directly first
            val writeAttempt = commitTempFileToUri(context, uri, destTemp)
            when (writeAttempt) {
                is CommitOutcome.Written -> {
                    destTemp.delete()
                    TagWriteResult.Success
                }
                is CommitOutcome.NeedsRecoverableConsent -> {
                    TagWriteResult.RequiresPermission(writeAttempt.intentSender, destTemp)
                }
                is CommitOutcome.NeedsMediaStoreWriteRequest -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pendingIntent = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                        TagWriteResult.RequiresPermission(pendingIntent.intentSender, destTemp)
                    } else {
                        destTemp.delete()
                        TagWriteResult.Failure("Write permission denied")
                    }
                }
                is CommitOutcome.Failed -> {
                    destTemp.delete()
                    TagWriteResult.Failure(writeAttempt.message)
                }
            }
        } catch (t: Throwable) {
            destTemp.delete()
            TagWriteResult.Failure(t.localizedMessage ?: "Failed to embed tags")
        } finally {
            sourceCopy.delete()
        }
    }

    suspend fun finalizeTempFileAfterPermission(
        context: Context,
        track: Track,
        preparedTempFile: File
    ): TagWriteResult = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(track.contentUri)
            when (val res = commitTempFileToUri(context, uri, preparedTempFile)) {
                is CommitOutcome.Written -> TagWriteResult.Success
                is CommitOutcome.Failed -> TagWriteResult.Failure(res.message)
                else -> TagWriteResult.Failure("Write permission still denied")
            }
        } finally {
            preparedTempFile.delete()
        }
    }

    private sealed class CommitOutcome {
        data object Written : CommitOutcome()
        data class NeedsRecoverableConsent(val intentSender: IntentSender) : CommitOutcome()
        data object NeedsMediaStoreWriteRequest : CommitOutcome()
        data class Failed(val message: String) : CommitOutcome()
    }

    private fun commitTempFileToUri(context: Context, uri: Uri, tempFile: File): CommitOutcome {
        return try {
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "wt" else "w"
            context.contentResolver.openFileDescriptor(uri, mode)?.use { pfd ->
                FileOutputStream(pfd.fileDescriptor).use { out ->
                    out.channel.truncate(0L)
                    FileInputStream(tempFile).use { input ->
                        input.copyTo(out)
                    }
                    out.flush()
                }
            } ?: return CommitOutcome.Failed("Cannot open audio destination")
            CommitOutcome.Written
        } catch (se: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                CommitOutcome.NeedsMediaStoreWriteRequest
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && se is RecoverableSecurityException) {
                CommitOutcome.NeedsRecoverableConsent(se.userAction.actionIntent.intentSender)
            } else {
                CommitOutcome.Failed(se.localizedMessage ?: "Permission denied")
            }
        } catch (t: Throwable) {
            CommitOutcome.Failed(t.localizedMessage ?: "Write error")
        }
    }

    // ==================== MP3 ID3v2.4 Writer ====================

    fun writeMp3File(sourceFile: File, destFile: File, payload: TagUpdatePayload) {
        val header = ByteArray(10)
        val hasId3 = FileInputStream(sourceFile).use { it.read(header) == 10 } &&
            header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()

        var audioStartOffset = 0L
        val preservedFrames = mutableListOf<Pair<String, ByteArray>>()

        if (hasId3) {
            val major = header[3].toInt() and 0xFF
            val flags = header[5].toInt() and 0xFF
            val tagSize = readSyncSafeInt(header, 6)
            audioStartOffset = 10L + tagSize

            if (major in 2..4 && tagSize > 0 && tagSize < 25 * 1024 * 1024) {
                val tagBody = ByteArray(tagSize)
                FileInputStream(sourceFile).use { inp ->
                    inp.skip(10L)
                    readFully(inp, tagBody)
                }
                val decodedBody = if ((flags and 0x80) != 0 && major <= 3) {
                    unsyncDecode(tagBody)
                } else tagBody

                var pos = 0
                if (major >= 3 && (flags and 0x40) != 0 && pos + 4 <= decodedBody.size) {
                    val extSize = if (major == 4) readSyncSafeInt(decodedBody, pos) else readBigEndianInt(decodedBody, pos) + 4
                    pos += extSize.coerceAtLeast(4)
                }

                val skipIds = buildSet {
                    add("USLT"); add("ULT"); add("SYLT"); add("SLT")
                    if (!payload.newTitle.isNullOrBlank()) { add("TIT2"); add("TT2") }
                    if (!payload.newArtist.isNullOrBlank()) { add("TPE1"); add("TP1") }
                    if (!payload.newAlbum.isNullOrBlank()) { add("TALB"); add("TAL") }
                }

                while (pos < decodedBody.size) {
                    if (decodedBody[pos] == 0.toByte()) break
                    val fid: String
                    val fsize: Int
                    var fflags = 0
                    if (major == 2) {
                        if (pos + 6 > decodedBody.size) break
                        fid = String(decodedBody, pos, 3, Charsets.US_ASCII)
                        fsize = ((decodedBody[pos + 3].toInt() and 0xFF) shl 16) or
                            ((decodedBody[pos + 4].toInt() and 0xFF) shl 8) or
                            (decodedBody[pos + 5].toInt() and 0xFF)
                        pos += 6
                    } else {
                        if (pos + 10 > decodedBody.size) break
                        fid = String(decodedBody, pos, 4, Charsets.US_ASCII)
                        fsize = if (major == 4) readSyncSafeInt(decodedBody, pos + 4) else readBigEndianInt(decodedBody, pos + 4)
                        fflags = ((decodedBody[pos + 8].toInt() and 0xFF) shl 8) or (decodedBody[pos + 9].toInt() and 0xFF)
                        pos += 10
                    }
                    if (fsize <= 0 || pos + fsize > decodedBody.size) break
                    var fPayload = decodedBody.copyOfRange(pos, pos + fsize)
                    pos += fsize

                    if (major == 4 && (fflags and 0x0002) != 0) {
                        if ((fflags and 0x0001) != 0 && fPayload.size >= 4) {
                            fPayload = fPayload.copyOfRange(4, fPayload.size)
                        }
                        fPayload = unsyncDecode(fPayload)
                    }

                    if (fid in skipIds) continue
                    if (fid == "TXXX" || fid == "TXX") {
                        // Drop old LYRICS/UNSYNCEDLYRICS/SYNCEDLYRICS TXXX
                        val enc = fPayload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                        val descEnd = findNullTerminator(fPayload, 1, enc)
                        val desc = decodeTextSlice(fPayload, 1, descEnd, enc).trim().uppercase()
                        if (desc in setOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS")) {
                            continue
                        }
                    }

                    val mappedId = when (fid) {
                        "TT2" -> "TIT2"
                        "TP1" -> "TPE1"
                        "TAL" -> "TALB"
                        "TYE" -> "TDRC"
                        else -> if (fid.length == 4) fid else null
                    }
                    if (mappedId != null) {
                        preservedFrames.add(mappedId to fPayload)
                    }
                }
            }
        }

        val allFramesOut = ByteArrayOutputStream()
        for ((fid, fPayload) in preservedFrames) {
            writeId3v24Frame(allFramesOut, fid, fPayload)
        }

        payload.newTitle?.takeIf { it.isNotBlank() }?.let {
            writeId3v24Frame(allFramesOut, "TIT2", buildUtf8TextFramePayload(it))
        }
        payload.newArtist?.takeIf { it.isNotBlank() }?.let {
            writeId3v24Frame(allFramesOut, "TPE1", buildUtf8TextFramePayload(it))
        }
        payload.newAlbum?.takeIf { it.isNotBlank() }?.let {
            writeId3v24Frame(allFramesOut, "TALB", buildUtf8TextFramePayload(it))
        }

        val plainToEmbed = payload.plainLyrics?.takeIf { it.isNotBlank() }
            ?: payload.rawLrc?.let { LrcParser.parseLrc(it).joinToString("\n") { line -> line.text } }?.takeIf { it.isNotBlank() }
        if (plainToEmbed != null) {
            writeId3v24Frame(allFramesOut, "USLT", buildUsltPayload(plainToEmbed))
        }

        payload.rawLrc?.takeIf { LrcParser.hasLrcTimestamps(it) }?.let { rawLrc ->
            val parsedLines = LrcParser.parseLrc(rawLrc)
            if (parsedLines.isNotEmpty()) {
                writeId3v24Frame(allFramesOut, "SYLT", buildSyltPayload(parsedLines))
            }
        }

        // Add 256 bytes of zero padding
        allFramesOut.write(ByteArray(256))
        val tagPayload = allFramesOut.toByteArray()

        FileOutputStream(destFile).use { out ->
            out.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 4, 0, 0))
            out.write(encodeSyncSafeInt(tagPayload.size))
            out.write(tagPayload)
            FileInputStream(sourceFile).use { inp ->
                skipFully(inp, audioStartOffset)
                inp.copyTo(out)
            }
        }
    }

    private fun writeId3v24Frame(out: OutputStream, frameId: String, payload: ByteArray) {
        val idBytes = frameId.toByteArray(Charsets.US_ASCII)
        if (idBytes.size != 4) return
        out.write(idBytes)
        out.write(encodeSyncSafeInt(payload.size))
        out.write(byteArrayOf(0, 0))
        out.write(payload)
    }

    private fun buildUtf8TextFramePayload(text: String): ByteArray {
        val textBytes = text.toByteArray(Charsets.UTF_8)
        return byteArrayOf(0x03) + textBytes
    }

    private fun buildUsltPayload(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x03) // UTF-8
        out.write("und".toByteArray(Charsets.US_ASCII))
        out.write(0x00) // empty descriptor
        out.write(text.toByteArray(Charsets.UTF_8))
        return out.toByteArray()
    }

    private fun buildSyltPayload(lines: List<LyricLine>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x03) // UTF-8
        out.write("und".toByteArray(Charsets.US_ASCII))
        out.write(0x02) // millisecond timestamps
        out.write(0x01) // lyrics content type
        out.write(0x00) // empty descriptor
        for ((idx, line) in lines.withIndex()) {
            val lineStr = if (idx < lines.lastIndex) "${line.text}\n" else line.text
            out.write(lineStr.toByteArray(Charsets.UTF_8))
            out.write(0x00)
            val ts = line.timestampMs.coerceAtLeast(0L)
            out.write(((ts ushr 24) and 0xFF).toInt())
            out.write(((ts ushr 16) and 0xFF).toInt())
            out.write(((ts ushr 8) and 0xFF).toInt())
            out.write((ts and 0xFF).toInt())
        }
        return out.toByteArray()
    }

    // ==================== FLAC Vorbis Comment Writer ====================

    fun writeFlacFile(sourceFile: File, destFile: File, payload: TagUpdatePayload) {
        FileInputStream(sourceFile).use { inp ->
            val magic = ByteArray(4)
            readFully(inp, magic)
            require(
                magic[0] == 'f'.code.toByte() && magic[1] == 'L'.code.toByte() &&
                    magic[2] == 'a'.code.toByte() && magic[3] == 'C'.code.toByte()
            ) { "Not a FLAC file" }

            val preservedBlocks = mutableListOf<Pair<Int, ByteArray>>()
            var vendor = "MusicPro"
            val comments = mutableListOf<Pair<String, String>>()

            while (true) {
                val hdr = ByteArray(4)
                if (inp.read(hdr) != 4) break
                val isLast = (hdr[0].toInt() and 0x80) != 0
                val blockType = hdr[0].toInt() and 0x7F
                val blockLen = ((hdr[1].toInt() and 0xFF) shl 16) or
                    ((hdr[2].toInt() and 0xFF) shl 8) or
                    (hdr[3].toInt() and 0xFF)
                val blockData = ByteArray(blockLen)
                readFully(inp, blockData)

                when (blockType) {
                    1 -> Unit // drop old padding, we write fresh padding at end
                    4 -> {
                        val parsed = parseExistingVorbisComments(blockData)
                        vendor = parsed.first
                        comments.addAll(parsed.second)
                    }
                    else -> preservedBlocks.add(blockType to blockData)
                }
                if (isLast) break
            }

            // Filter out old lyrics / replaced metadata tags
            val keysToRemove = buildSet {
                add("LYRICS"); add("UNSYNCEDLYRICS"); add("SYNCEDLYRICS")
                if (!payload.newTitle.isNullOrBlank()) add("TITLE")
                if (!payload.newArtist.isNullOrBlank()) add("ARTIST")
                if (!payload.newAlbum.isNullOrBlank()) add("ALBUM")
            }
            val updatedComments = comments.filterNot { it.first.uppercase() in keysToRemove }.toMutableList()

            payload.newTitle?.takeIf { it.isNotBlank() }?.let { updatedComments.add("TITLE" to it) }
            payload.newArtist?.takeIf { it.isNotBlank() }?.let { updatedComments.add("ARTIST" to it) }
            payload.newAlbum?.takeIf { it.isNotBlank() }?.let { updatedComments.add("ALBUM" to it) }

            val plainToEmbed = payload.plainLyrics?.takeIf { it.isNotBlank() }
                ?: payload.rawLrc?.let { LrcParser.parseLrc(it).joinToString("\n") { l -> l.text } }?.takeIf { it.isNotBlank() }
            plainToEmbed?.let { updatedComments.add("LYRICS" to it) }
            payload.rawLrc?.takeIf { LrcParser.hasLrcTimestamps(it) }?.let { updatedComments.add("SYNCEDLYRICS" to it) }

            val vorbisBlock = buildVorbisCommentBlock(vendor, updatedComments)
            val paddingBlock = ByteArray(256)

            FileOutputStream(destFile).use { out ->
                out.write("fLaC".toByteArray(Charsets.US_ASCII))
                for ((type, data) in preservedBlocks) {
                    writeFlacBlock(out, isLast = false, blockType = type, data = data)
                }
                writeFlacBlock(out, isLast = false, blockType = 4, data = vorbisBlock)
                writeFlacBlock(out, isLast = true, blockType = 1, data = paddingBlock)
                inp.copyTo(out)
            }
        }
    }

    private fun parseExistingVorbisComments(data: ByteArray): Pair<String, List<Pair<String, String>>> {
        if (data.size < 8) return "MusicPro" to emptyList()
        var pos = 0
        val vendorLen = readLittleEndianInt(data, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen + 4 > data.size) return "MusicPro" to emptyList()
        val vendor = String(data, pos, vendorLen, Charsets.UTF_8)
        pos += vendorLen
        val count = readLittleEndianInt(data, pos)
        pos += 4
        val list = mutableListOf<Pair<String, String>>()
        for (i in 0 until count.coerceAtMost(5000)) {
            if (pos + 4 > data.size) break
            val len = readLittleEndianInt(data, pos)
            pos += 4
            if (len < 0 || pos + len > data.size) break
            val entry = String(data, pos, len, Charsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                list.add(entry.substring(0, eq) to entry.substring(eq + 1))
            }
        }
        return vendor to list
    }

    private fun buildVorbisCommentBlock(vendor: String, comments: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        out.write(encodeLittleEndianInt(vendorBytes.size))
        out.write(vendorBytes)
        out.write(encodeLittleEndianInt(comments.size))
        for ((k, v) in comments) {
            val entryBytes = "$k=$v".toByteArray(Charsets.UTF_8)
            out.write(encodeLittleEndianInt(entryBytes.size))
            out.write(entryBytes)
        }
        return out.toByteArray()
    }

    private fun writeFlacBlock(out: OutputStream, isLast: Boolean, blockType: Int, data: ByteArray) {
        val header0 = (if (isLast) 0x80 else 0x00) or (blockType and 0x7F)
        out.write(header0)
        out.write((data.size ushr 16) and 0xFF)
        out.write((data.size ushr 8) and 0xFF)
        out.write(data.size and 0xFF)
        out.write(data)
    }

    // ==================== Binary Utilities ====================

    private fun encodeSyncSafeInt(value: Int): ByteArray = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun readSyncSafeInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

    private fun readBigEndianInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun readLittleEndianInt(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun encodeLittleEndianInt(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 24) and 0xFF).toByte()
    )

    private fun unsyncDecode(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i]
            out.write(b.toInt() and 0xFF)
            if (b == 0xFF.toByte() && i + 1 < bytes.size && bytes[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    private fun findNullTerminator(data: ByteArray, start: Int, enc: Int): Int {
        if (enc == 1 || enc == 2) {
            var i = start
            while (i + 1 < data.size) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
            return data.size
        }
        var i = start
        while (i < data.size) {
            if (data[i] == 0.toByte()) return i
            i++
        }
        return data.size
    }

    private fun decodeTextSlice(data: ByteArray, start: Int, end: Int, enc: Int): String {
        if (start >= end || start < 0 || end > data.size) return ""
        val slice = data.copyOfRange(start, end)
        return when (enc) {
            0 -> String(slice, Charsets.ISO_8859_1)
            1 -> String(slice, Charsets.UTF_16)
            2 -> String(slice, Charsets.UTF_16BE)
            else -> String(slice, Charsets.UTF_8)
        }.trimEnd('\u0000')
    }

    private fun readFully(inp: InputStream, dst: ByteArray) {
        var offset = 0
        while (offset < dst.size) {
            val n = inp.read(dst, offset, dst.size - offset)
            if (n <= 0) break
            offset += n
        }
    }

    private fun skipFully(inp: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val buf = ByteArray(8192)
        while (remaining > 0L) {
            val skipped = inp.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = inp.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n <= 0) break
                remaining -= n
            }
        }
    }
}
