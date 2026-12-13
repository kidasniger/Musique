package com.example.lyrics

import androidx.compose.runtime.Immutable

@Immutable
data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val isSynced: Boolean = true
)

object LrcParser {
    private val timeRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val inlineWordTagRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private val offsetTagRegex = Regex("""^\s*\[offset:\s*([+-]?\d+)\s*]\s*$""", RegexOption.IGNORE_CASE)
    private val metadataTagRegex = Regex("""^\s*\[(?:ar|ti|al|au|by|length|re|ve|la|id):[^\]]*]\s*$""", RegexOption.IGNORE_CASE)

    fun parse(rawLrc: String?, plainLyrics: String?): List<LyricLine> {
        if (!rawLrc.isNullOrBlank()) {
            val parsed = parseLrc(rawLrc)
            if (parsed.isNotEmpty()) return parsed
        }
        if (!plainLyrics.isNullOrBlank()) {
            return plainLyrics.removePrefix("\uFEFF")
                .lines()
                .map { inlineWordTagRegex.replace(it, "").trim() }
                .filter { it.isNotEmpty() }
                .mapIndexed { idx, line ->
                    LyricLine(timestampMs = idx * 4000L, text = line, isSynced = false)
                }
        }
        return emptyList()
    }

    fun hasLrcTimestamps(raw: String): Boolean {
        return timeRegex.containsMatchIn(raw.removePrefix("\uFEFF"))
    }

    fun parseLrc(raw: String): List<LyricLine> {
        val cleanRaw = raw.removePrefix("\uFEFF")
        val rawLines = cleanRaw.lines()

        var offsetMs = 0L
        for (line in rawLines) {
            val offMatch = offsetTagRegex.matchEntire(line)
            if (offMatch != null) {
                offsetMs = offMatch.groupValues[1].toLongOrNull() ?: 0L
                break
            }
        }

        val result = mutableListOf<LyricLine>()
        for (rawLine in rawLines) {
            val trimmedLine = rawLine.trim()
            if (trimmedLine.isEmpty()) continue
            if (offsetTagRegex.matches(trimmedLine)) continue
            if (metadataTagRegex.matches(trimmedLine)) continue

            val matches = timeRegex.findAll(trimmedLine).toList()
            if (matches.isEmpty()) continue

            val withoutTimes = timeRegex.replace(trimmedLine, "")
            val text = inlineWordTagRegex.replace(withoutTimes, "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (text.isEmpty()) continue

            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = (min * 60_000L + sec * 1_000L + ms + offsetMs).coerceAtLeast(0L)
                result.add(LyricLine(timestampMs = totalMs, text = text, isSynced = true))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (!lines.first().isSynced) return -1
        val target = positionMs + 150L
        var low = 0
        var high = lines.lastIndex
        var active = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= target) {
                active = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return active
    }
}
