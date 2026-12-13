package com.example.groq

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object WhisperLyricsProcessor {

    private val whitespaceRegex = Regex("""\s+""")
    private val nonWordRegex = Regex("""[^\p{L}\p{N}\s]""")

    fun filterHallucinatedSegments(segments: List<GroqWhisperSegment>): List<GroqWhisperSegment> {
        val result = mutableListOf<GroqWhisperSegment>()
        var prevNormalized = ""
        var repeatCount = 0

        for (seg in segments) {
            val text = seg.text?.trim().orEmpty()
            if (text.isEmpty()) continue
            if ((seg.noSpeechProb ?: 0.0) > 0.6) continue
            if ((seg.avgLogprob ?: 0.0) < -1.0) continue
            if ((seg.compressionRatio ?: 0.0) > 2.4) continue

            val norm = normalizeText(text)
            if (norm.isEmpty()) continue
            if (norm == prevNormalized) {
                repeatCount++
                if (repeatCount > 3) {
                    continue
                }
            } else {
                prevNormalized = norm
                repeatCount = 1
            }
            result.add(seg)
        }
        return result
    }

    fun buildLrcFromWhisper(
        segments: List<GroqWhisperSegment>,
        words: List<GroqWhisperWord>,
        timeOffsetMs: Long = 0L
    ): String {
        val filtered = filterHallucinatedSegments(segments)
        if (filtered.isEmpty()) return ""

        val cleanWords = words.filter { !it.word.isNullOrBlank() && it.start != null }
        val lines = mutableListOf<Pair<Long, String>>()

        for (seg in filtered) {
            val segStartSec = seg.start ?: 0.0
            val segEndSec = seg.end ?: (segStartSec + 4.0)
            val segText = seg.text?.trim().orEmpty()
            val segDuration = segEndSec - segStartSec

            val segWords = cleanWords.filter { w ->
                val ws = w.start ?: return@filter false
                ws >= segStartSec - 0.12 && ws <= segEndSec + 0.12
            }

            val hasLongPause = segWords.zipWithNext().any { (a, b) ->
                val aEnd = a.end ?: a.start ?: 0.0
                val bStart = b.start ?: aEnd
                (bStart - aEnd) > 0.6
            }

            if (segWords.size >= 4 && (segDuration > 8.0 || hasLongPause)) {
                val subLines = splitWordsIntoVerseLines(segWords)
                if (subLines.isNotEmpty()) {
                    for ((startSec, lineText) in subLines) {
                        val tsMs = (startSec * 1000.0).toLong() + timeOffsetMs
                        lines.add(tsMs.coerceAtLeast(0L) to lineText)
                    }
                    continue
                }
            }

            val tsMs = (segStartSec * 1000.0).toLong() + timeOffsetMs
            lines.add(tsMs.coerceAtLeast(0L) to segText)
        }

        return lines.joinToString("\n") { (ts, text) ->
            "${formatLrcTimestamp(ts)} $text"
        }
    }

    private fun splitWordsIntoVerseLines(words: List<GroqWhisperWord>): List<Pair<Double, String>> {
        val out = mutableListOf<Pair<Double, String>>()
        val currentWords = mutableListOf<GroqWhisperWord>()
        var lineStartSec = words.first().start ?: 0.0

        for (i in words.indices) {
            val word = words[i]
            if (currentWords.isEmpty()) {
                lineStartSec = word.start ?: lineStartSec
            }
            currentWords.add(word)

            val next = words.getOrNull(i + 1)
            val currentEnd = word.end ?: word.start ?: lineStartSec
            val gapToNext = if (next?.start != null) next.start - currentEnd else 0.0
            val lineSpan = currentEnd - lineStartSec
            val rawWord = word.word.orEmpty().trim()
            val endsSentence = rawWord.endsWith(",") || rawWord.endsWith(".") || rawWord.endsWith("!") || rawWord.endsWith("?")

            val shouldBreak = next == null ||
                (gapToNext > 0.6 && currentWords.size >= 2) ||
                (lineSpan > 7.5 && currentWords.size >= 3) ||
                (currentWords.size >= 10 && endsSentence)

            if (shouldBreak && currentWords.isNotEmpty()) {
                val joined = joinWhisperTokens(currentWords)
                if (joined.isNotBlank()) {
                    out.add(lineStartSec to joined)
                }
                currentWords.clear()
            }
        }
        return out
    }

    private fun joinWhisperTokens(tokens: List<GroqWhisperWord>): String {
        val sb = StringBuilder()
        for (token in tokens) {
            val w = token.word?.trim().orEmpty()
            if (w.isEmpty()) continue
            if (sb.isNotEmpty() && w.firstOrNull() !in setOf(',', '.', '!', '?', ';', ':', '\'', '’')) {
                sb.append(' ')
            }
            sb.append(w)
        }
        return sb.toString().trim()
    }

    fun alignPlainLyricsWithWords(
        plainLyrics: String,
        words: List<GroqWhisperWord>,
        timeOffsetMs: Long = 0L
    ): String? {
        val plainLines = plainLyrics.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (plainLines.isEmpty()) return null

        val wordEntries = words.mapNotNull { w ->
            val start = w.start ?: return@mapNotNull null
            val norm = normalizeText(w.word.orEmpty())
            if (norm.isEmpty()) null else norm to ((start * 1000.0).toLong() + timeOffsetMs).coerceAtLeast(0L)
        }
        if (wordEntries.isEmpty()) return null

        val assignedTimestamps = MutableList<Long?>(plainLines.size) { null }
        var wordCursor = 0
        var matchedLines = 0

        for (lineIdx in plainLines.indices) {
            val lineTokens = tokenizeNormalized(plainLines[lineIdx])
            if (lineTokens.isEmpty()) continue

            val firstToken = lineTokens.first()
            val secondToken = lineTokens.getOrNull(1)
            val searchLimit = min(wordEntries.size, wordCursor + 32)
            var bestIdx = -1
            var bestScore = 0.0

            for (wi in wordCursor until searchLimit) {
                val score1 = wordSimilarity(firstToken, wordEntries[wi].first)
                if (score1 < 0.72) continue
                val score2 = if (secondToken != null && wi + 1 < wordEntries.size) {
                    wordSimilarity(secondToken, wordEntries[wi + 1].first)
                } else 1.0
                val combined = (score1 + score2) / 2.0
                if (combined > bestScore) {
                    bestScore = combined
                    bestIdx = wi
                }
                if (score1 >= 0.95 && score2 >= 0.85) break
            }

            if (bestIdx != -1) {
                assignedTimestamps[lineIdx] = wordEntries[bestIdx].second
                wordCursor = (bestIdx + lineTokens.size.coerceAtLeast(1)).coerceAtMost(wordEntries.size)
                matchedLines++
            }
        }

        if (matchedLines == 0 || matchedLines.toDouble() / plainLines.size < 0.2) {
            return null
        }

        // Interpolate unmatched lines linearly between matched anchors
        val totalSpanEnd = (wordEntries.last().second + 2500L)
        var lastAnchorIdx = -1
        for (i in assignedTimestamps.indices) {
            if (assignedTimestamps[i] != null) {
                if (lastAnchorIdx == -1 && i > 0) {
                    // Extrapolate leading unmatched lines
                    val firstTs = assignedTimestamps[i]!!
                    val step = (firstTs / (i + 1)).coerceIn(500L, 4000L)
                    for (k in 0 until i) {
                        assignedTimestamps[k] = (firstTs - (i - k) * step).coerceAtLeast(0L)
                    }
                } else if (lastAnchorIdx != -1 && i - lastAnchorIdx > 1) {
                    val startTs = assignedTimestamps[lastAnchorIdx]!!
                    val endTs = assignedTimestamps[i]!!
                    val gapCount = i - lastAnchorIdx
                    for (k in (lastAnchorIdx + 1) until i) {
                        val frac = (k - lastAnchorIdx).toDouble() / gapCount.toDouble()
                        assignedTimestamps[k] = startTs + ((endTs - startTs) * frac).toLong()
                    }
                }
                lastAnchorIdx = i
            }
        }
        if (lastAnchorIdx in 0 until assignedTimestamps.lastIndex) {
            val anchorTs = assignedTimestamps[lastAnchorIdx]!!
            val remaining = assignedTimestamps.lastIndex - lastAnchorIdx
            val step = ((totalSpanEnd - anchorTs) / remaining.coerceAtLeast(1)).coerceIn(1000L, 5000L)
            for (k in (lastAnchorIdx + 1) until assignedTimestamps.size) {
                assignedTimestamps[k] = anchorTs + (k - lastAnchorIdx) * step
            }
        }

        return plainLines.indices.joinToString("\n") { idx ->
            val ts = assignedTimestamps[idx] ?: (idx * 3000L)
            "${formatLrcTimestamp(ts)} ${plainLines[idx]}"
        }
    }

    fun formatLrcTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        val centis = (safe % 1000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", min, sec, centis)
    }

    private fun tokenizeNormalized(text: String): List<String> {
        return normalizeText(text).split(' ').filter { it.isNotBlank() }
    }

    private fun normalizeText(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
        return nonWordRegex.replace(decomposed, " ")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    private fun wordSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val dist = levenshtein(a, b)
        val maxLen = max(a.length, b.length)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
