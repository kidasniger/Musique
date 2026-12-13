package com.example.lyrics

import android.content.Context
import android.net.Uri
import com.example.groq.WhisperLyricsProcessor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.charset.Charset

data class EmbeddedLyricsResult(
    val rawLrc: String?,
    val plainLyrics: String?
)

object EmbeddedLyricsReader {
    private const val MAX_HEADER_READ_BYTES = 2 * 1024 * 1024 // ~2 MB

    fun readFromUri(context: Context, contentUri: String): EmbeddedLyricsResult? {
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(contentUri))?.use { stream ->
                parseStream(stream)
            }
        }.getOrNull()
    }

    fun parseFile(file: File): EmbeddedLyricsResult? {
        return runCatching {
            FileInputStream(file).use { stream -> parseStream(stream) }
        }.getOrNull()
    }

    fun parseStream(stream: InputStream): EmbeddedLyricsResult? {
        val bytes = readCappedBytes(stream, MAX_HEADER_READ_BYTES)
        return parseBytes(bytes)
    }

    fun parseBytes(bytes: ByteArray): EmbeddedLyricsResult? {
        if (bytes.size < 12) return null
        return runCatching {
            when {
                bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte() ->
                    parseId3v2(bytes)
                bytes[0] == 'f'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'a'.code.toByte() && bytes[3] == 'C'.code.toByte() ->
                    parseFlac(bytes)
                bytes[0] == 'O'.code.toByte() && bytes[1] == 'g'.code.toByte() && bytes[2] == 'g'.code.toByte() && bytes[3] == 'S'.code.toByte() ->
                    parseOgg(bytes)
                bytes.size >= 8 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() && bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte() ->
                    parseMp4(bytes)
                else -> null
            }
        }.getOrNull()
    }

    private fun readCappedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(16 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val n = stream.read(buffer, 0, toRead)
            if (n <= 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    // ==================== MP3 ID3v2.2 / v2.3 / v2.4 ====================

    private fun parseId3v2(rawBytes: ByteArray): EmbeddedLyricsResult? {
        if (rawBytes.size < 10) return null
        val majorVersion = rawBytes[3].toInt() and 0xFF
        if (majorVersion !in 2..4) return null
        val flags = rawBytes[5].toInt() and 0xFF
        val tagSize = readSyncSafeInt(rawBytes, 6)
        val tagEnd = minOf(rawBytes.size, 10 + tagSize)
        if (tagEnd <= 10) return null

        val tagHasUnsync = (flags and 0x80) != 0
        val data = if (tagHasUnsync && majorVersion <= 3) {
            unsyncDecode(rawBytes, 10, tagEnd)
        } else {
            rawBytes.copyOfRange(10, tagEnd)
        }

        var pos = 0
        if (majorVersion >= 3 && (flags and 0x40) != 0 && pos + 4 <= data.size) {
            val extSize = if (majorVersion == 4) {
                readSyncSafeInt(data, pos)
            } else {
                readBigEndianInt(data, pos) + 4
            }
            pos += extSize.coerceAtLeast(4)
        }

        var foundSynced: String? = null
        var foundPlain: String? = null

        while (pos < data.size) {
            if (data[pos] == 0.toByte()) break // padding

            val frameId: String
            val frameSize: Int
            var frameFlags = 0
            if (majorVersion == 2) {
                if (pos + 6 > data.size) break
                frameId = String(data, pos, 3, Charsets.US_ASCII)
                frameSize = ((data[pos + 3].toInt() and 0xFF) shl 16) or
                    ((data[pos + 4].toInt() and 0xFF) shl 8) or
                    (data[pos + 5].toInt() and 0xFF)
                pos += 6
            } else {
                if (pos + 10 > data.size) break
                frameId = String(data, pos, 4, Charsets.US_ASCII)
                frameSize = if (majorVersion == 4) {
                    readSyncSafeInt(data, pos + 4)
                } else {
                    readBigEndianInt(data, pos + 4)
                }
                frameFlags = ((data[pos + 8].toInt() and 0xFF) shl 8) or (data[pos + 9].toInt() and 0xFF)
                pos += 10
            }

            if (frameSize <= 0 || pos + frameSize > data.size) break
            var payload = data.copyOfRange(pos, pos + frameSize)
            pos += frameSize

            if (majorVersion == 4) {
                val hasUnsync = (frameFlags and 0x0002) != 0 || tagHasUnsync
                val hasDataLengthIndicator = (frameFlags and 0x0001) != 0
                if (hasDataLengthIndicator && payload.size >= 4) {
                    payload = payload.copyOfRange(4, payload.size)
                }
                if (hasUnsync) {
                    payload = unsyncDecode(payload, 0, payload.size)
                }
            }

            when (frameId) {
                "USLT", "ULT" -> {
                    val text = decodeUsltFrame(payload)
                    if (!text.isNullOrBlank()) {
                        if (LrcParser.hasLrcTimestamps(text)) {
                            foundSynced = foundSynced ?: text
                        } else {
                            foundPlain = foundPlain ?: text
                        }
                    }
                }
                "SYLT", "SLT" -> {
                    val lrc = decodeSyltFrame(payload)
                    if (!lrc.isNullOrBlank()) {
                        foundSynced = lrc
                    }
                }
                "TXXX", "TXX" -> {
                    val (desc, value) = decodeTxxxFrame(payload) ?: continue
                    val dUpper = desc.trim().uppercase()
                    if (dUpper in setOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS")) {
                        if (value.isNotBlank()) {
                            if (LrcParser.hasLrcTimestamps(value)) {
                                foundSynced = foundSynced ?: value
                            } else {
                                foundPlain = foundPlain ?: value
                            }
                        }
                    }
                }
            }
        }

        return if (foundSynced != null || foundPlain != null) {
            EmbeddedLyricsResult(rawLrc = foundSynced, plainLyrics = foundPlain)
        } else null
    }

    private fun decodeUsltFrame(payload: ByteArray): String? {
        if (payload.size < 5) return null
        val enc = payload[0].toInt() and 0xFF
        // bytes 1..3 = 3-byte language code
        val descEnd = findNullTerminator(payload, 4, enc)
        val textStart = descEnd + terminatorWidth(enc)
        if (textStart >= payload.size) return null
        return decodeId3Text(payload, textStart, payload.size, enc).trim().takeIf { it.isNotEmpty() }
    }

    private fun decodeSyltFrame(payload: ByteArray): String? {
        if (payload.size < 7) return null
        val enc = payload[0].toInt() and 0xFF
        // bytes 1..3 = language, byte 4 = timestamp format, byte 5 = content type
        val tsFormat = payload[4].toInt() and 0xFF
        val descEnd = findNullTerminator(payload, 6, enc)
        var cursor = descEnd + terminatorWidth(enc)
        val entries = mutableListOf<Pair<Long, String>>()
        val termW = terminatorWidth(enc)

        while (cursor < payload.size) {
            val textEnd = findNullTerminator(payload, cursor, enc)
            val text = decodeId3Text(payload, cursor, textEnd, enc)
            val tsPos = textEnd + termW
            if (tsPos + 4 > payload.size) break
            val rawTs = readBigEndianInt(payload, tsPos).toLong() and 0xFFFFFFFFL
            val ms = if (tsFormat == 1) rawTs * 26L else rawTs
            entries.add(ms to text)
            cursor = tsPos + 4
        }

        if (entries.isEmpty()) return null

        val hasNewlines = entries.any { it.second.contains('\n') || it.second.contains('\r') }
        val lines = mutableListOf<Pair<Long, String>>()
        if (!hasNewlines) {
            for ((ms, t) in entries) {
                val clean = t.trim()
                if (clean.isNotEmpty()) lines.add(ms to clean)
            }
        } else {
            val currentText = StringBuilder()
            var lineStartMs = entries.first().first
            for ((ms, token) in entries) {
                if (currentText.isEmpty()) {
                    lineStartMs = ms
                }
                val normalized = token.replace("\r\n", "\n").replace("\r", "\n")
                val parts = normalized.split('\n')
                for (i in parts.indices) {
                    if (i > 0) {
                        val flushed = currentText.toString().trim()
                        if (flushed.isNotEmpty()) {
                            lines.add(lineStartMs to flushed)
                        }
                        currentText.clear()
                        lineStartMs = ms
                    }
                    currentText.append(parts[i])
                }
            }
            val tail = currentText.toString().trim()
            if (tail.isNotEmpty()) {
                lines.add(lineStartMs to tail)
            }
        }

        if (lines.isEmpty()) return null
        return lines.joinToString("\n") { (ms, text) ->
            "${WhisperLyricsProcessor.formatLrcTimestamp(ms)} $text"
        }
    }

    private fun decodeTxxxFrame(payload: ByteArray): Pair<String, String>? {
        if (payload.size < 2) return null
        val enc = payload[0].toInt() and 0xFF
        val descEnd = findNullTerminator(payload, 1, enc)
        val desc = decodeId3Text(payload, 1, descEnd, enc)
        val valStart = descEnd + terminatorWidth(enc)
        if (valStart > payload.size) return null
        val value = decodeId3Text(payload, valStart, payload.size, enc).trim()
        return desc to value
    }

    private fun terminatorWidth(enc: Int): Int = if (enc == 1 || enc == 2) 2 else 1

    private fun findNullTerminator(data: ByteArray, start: Int, enc: Int): Int {
        if (enc == 1 || enc == 2) {
            var i = start
            while (i + 1 < data.size) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
            return data.size
        } else {
            var i = start
            while (i < data.size) {
                if (data[i] == 0.toByte()) return i
                i++
            }
            return data.size
        }
    }

    private fun decodeId3Text(data: ByteArray, start: Int, end: Int, enc: Int): String {
        if (start >= end || start < 0 || end > data.size) return ""
        val slice = data.copyOfRange(start, end)
        val text = when (enc) {
            0 -> String(slice, Charsets.ISO_8859_1)
            1 -> {
                if (slice.size >= 2) {
                    val b0 = slice[0].toInt() and 0xFF
                    val b1 = slice[1].toInt() and 0xFF
                    when {
                        b0 == 0xFF && b1 == 0xFE -> String(slice, 2, slice.size - 2, Charsets.UTF_16LE)
                        b0 == 0xFE && b1 == 0xFF -> String(slice, 2, slice.size - 2, Charsets.UTF_16BE)
                        else -> String(slice, Charsets.UTF_16)
                    }
                } else ""
            }
            2 -> String(slice, Charsets.UTF_16BE)
            3 -> String(slice, Charsets.UTF_8)
            else -> String(slice, Charsets.UTF_8)
        }
        return text.trimEnd('\u0000')
    }

    private fun unsyncDecode(bytes: ByteArray, start: Int, end: Int): ByteArray {
        val out = ByteArrayOutputStream(end - start)
        var i = start
        while (i < end) {
            val b = bytes[i]
            out.write(b.toInt() and 0xFF)
            if (b == 0xFF.toByte() && i + 1 < end && bytes[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    // ==================== FLAC Vorbis Comments ====================

    private fun parseFlac(bytes: ByteArray): EmbeddedLyricsResult? {
        var pos = 4 // skip "fLaC"
        while (pos + 4 <= bytes.size) {
            val headerByte = bytes[pos].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val blockLen = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + blockLen > bytes.size) break
            if (blockType == 4) { // VORBIS_COMMENT
                return parseVorbisCommentBlock(bytes, pos, pos + blockLen)
            }
            pos += blockLen
            if (isLast) break
        }
        return null
    }

    // ==================== OGG / OPUS Vorbis Comments ====================

    private fun parseOgg(bytes: ByteArray): EmbeddedLyricsResult? {
        // Reassemble Ogg packets across pages until we inspect the comment header packet
        val packetBuf = ByteArrayOutputStream()
        var pos = 0
        var pagesRead = 0
        while (pos + 27 <= bytes.size && pagesRead < 32) {
            if (bytes[pos] != 'O'.code.toByte() || bytes[pos + 1] != 'g'.code.toByte() ||
                bytes[pos + 2] != 'g'.code.toByte() || bytes[pos + 3] != 'S'.code.toByte()
            ) {
                break
            }
            val numSegments = bytes[pos + 26].toInt() and 0xFF
            if (pos + 27 + numSegments > bytes.size) break
            val segTableStart = pos + 27
            var bodyOffset = segTableStart + numSegments
            pagesRead++

            for (s in 0 until numSegments) {
                val segLen = bytes[segTableStart + s].toInt() and 0xFF
                if (bodyOffset + segLen > bytes.size) return null
                packetBuf.write(bytes, bodyOffset, segLen)
                bodyOffset += segLen

                if (segLen < 255) {
                    // Complete packet
                    val packet = packetBuf.toByteArray()
                    packetBuf.reset()
                    val parsed = tryParseOggCommentPacket(packet)
                    if (parsed != null) return parsed
                }
            }
            pos = bodyOffset
        }
        return null
    }

    private fun tryParseOggCommentPacket(packet: ByteArray): EmbeddedLyricsResult? {
        // Vorbis: 0x03 + "vorbis"
        if (packet.size > 7 && packet[0] == 0x03.toByte() &&
            String(packet, 1, 6, Charsets.US_ASCII) == "vorbis"
        ) {
            return parseVorbisCommentBlock(packet, 7, packet.size)
        }
        // Opus: "OpusTags"
        if (packet.size > 8 && String(packet, 0, 8, Charsets.US_ASCII) == "OpusTags") {
            return parseVorbisCommentBlock(packet, 8, packet.size)
        }
        return null
    }

    internal fun parseVorbisCommentBlock(data: ByteArray, start: Int, end: Int): EmbeddedLyricsResult? {
        var pos = start
        if (pos + 4 > end) return null
        val vendorLen = readLittleEndianInt(data, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen + 4 > end) return null
        pos += vendorLen
        val count = readLittleEndianInt(data, pos)
        pos += 4
        if (count <= 0 || count > 5000) return null

        var synced: String? = null
        var plain: String? = null
        for (i in 0 until count) {
            if (pos + 4 > end) break
            val len = readLittleEndianInt(data, pos)
            pos += 4
            if (len < 0 || pos + len > end) break
            val entry = String(data, pos, len, Charsets.UTF_8)
            pos += len
            val eqIdx = entry.indexOf('=')
            if (eqIdx <= 0) continue
            val key = entry.substring(0, eqIdx).trim().uppercase()
            val value = entry.substring(eqIdx + 1).trim()
            if (value.isEmpty()) continue
            when (key) {
                "SYNCEDLYRICS" -> synced = synced ?: value
                "LYRICS", "UNSYNCEDLYRICS" -> {
                    if (LrcParser.hasLrcTimestamps(value)) {
                        synced = synced ?: value
                    } else {
                        plain = plain ?: value
                    }
                }
            }
        }
        return if (synced != null || plain != null) {
            EmbeddedLyricsResult(rawLrc = synced, plainLyrics = plain)
        } else null
    }

    // ==================== M4A / MP4 ©lyr Atom ====================

    private fun parseMp4(bytes: ByteArray): EmbeddedLyricsResult? {
        return walkMp4Boxes(bytes, 0, bytes.size, depth = 0)
    }

    private fun walkMp4Boxes(bytes: ByteArray, start: Int, end: Int, depth: Int): EmbeddedLyricsResult? {
        if (depth > 8) return null
        var pos = start
        while (pos + 8 <= end) {
            val size32 = readBigEndianInt(bytes, pos).toLong() and 0xFFFFFFFFL
            val type = String(bytes, pos + 4, 4, Charset.forName("ISO-8859-1"))
            var headerLen = 8
            val boxSize: Long = when (size32) {
                0L -> (end - pos).toLong()
                1L -> {
                    if (pos + 16 > end) return null
                    headerLen = 16
                    readBigEndianLong(bytes, pos + 8)
                }
                else -> size32
            }
            if (boxSize < headerLen) break
            val boxEnd = minOf(end.toLong(), pos + boxSize).toInt()
            val payloadStart = pos + headerLen

            when (type) {
                "moov", "udta", "ilst", "\u00A9lyr" -> {
                    val res = walkMp4Boxes(bytes, payloadStart, boxEnd, depth + 1)
                    if (res != null) return res
                }
                "meta" -> {
                    if (payloadStart + 4 <= boxEnd) {
                        val res = walkMp4Boxes(bytes, payloadStart + 4, boxEnd, depth + 1)
                        if (res != null) return res
                    }
                }
                "data" -> {
                    // 8 bytes: 4-byte type indicator + 4-byte locale
                    if (payloadStart + 8 < boxEnd) {
                        val text = String(bytes, payloadStart + 8, boxEnd - (payloadStart + 8), Charsets.UTF_8).trim()
                        if (text.isNotEmpty()) {
                            return if (LrcParser.hasLrcTimestamps(text)) {
                                EmbeddedLyricsResult(rawLrc = text, plainLyrics = null)
                            } else {
                                EmbeddedLyricsResult(rawLrc = null, plainLyrics = text)
                            }
                        }
                    }
                }
            }
            pos = boxEnd
        }
        return null
    }

    // ==================== Byte Helpers ====================

    private fun readSyncSafeInt(b: ByteArray, off: Int): Int {
        return ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)
    }

    private fun readBigEndianInt(b: ByteArray, off: Int): Int {
        return ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)
    }

    private fun readBigEndianLong(b: ByteArray, off: Int): Long {
        return ((b[off].toLong() and 0xFF) shl 56) or
            ((b[off + 1].toLong() and 0xFF) shl 48) or
            ((b[off + 2].toLong() and 0xFF) shl 40) or
            ((b[off + 3].toLong() and 0xFF) shl 32) or
            ((b[off + 4].toLong() and 0xFF) shl 24) or
            ((b[off + 5].toLong() and 0xFF) shl 16) or
            ((b[off + 6].toLong() and 0xFF) shl 8) or
            (b[off + 7].toLong() and 0xFF)
    }

    private fun readLittleEndianInt(b: ByteArray, off: Int): Int {
        return (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)
    }
}
