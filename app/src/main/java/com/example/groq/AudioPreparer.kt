package com.example.groq

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PreparedAudioChunk(
    val file: File,
    val mimeType: String,
    val offsetMs: Long,
    val durationMs: Long
)

class AudioPreparer(private val context: Context) {

    companion object {
        private const val MAX_DIRECT_BYTES = 24L * 1024L * 1024L
        private const val TARGET_SAMPLE_RATE = 16_000
        private const val TARGET_CHANNELS = 1
        private const val CHUNK_DURATION_SEC = 600L // ~10 min => ~19.2 MB mono 16kHz 16-bit WAV
        private val SUPPORTED_DIRECT_EXT = setOf("mp3", "m4a", "ogg", "opus", "flac", "wav")
        private val SUPPORTED_DIRECT_MIMES = setOf(
            "audio/mpeg", "audio/mp3", "audio/mp4", "audio/m4a", "audio/aac",
            "audio/ogg", "audio/opus", "audio/flac", "audio/x-flac", "audio/wav", "audio/x-wav"
        )
    }

    suspend fun prepareChunks(
        track: Track,
        onProgress: (Float) -> Unit = {}
    ): Pair<File, List<PreparedAudioChunk>> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "whisper_prep_${track.id}_${System.nanoTime()}").apply {
            mkdirs()
        }
        try {
            val uri = Uri.parse(track.contentUri)
            val ext = resolveExtension(track, uri)
            val mime = resolveMime(track, ext)
            val actualSize = resolveSizeBytes(uri, track.sizeBytes)

            val isSupportedDirect = (ext in SUPPORTED_DIRECT_EXT || mime in SUPPORTED_DIRECT_MIMES) &&
                actualSize in 1L..MAX_DIRECT_BYTES

            if (isSupportedDirect) {
                val safeExt = if (ext in SUPPORTED_DIRECT_EXT) ext else "mp3"
                val outFile = File(workDir, "direct_${track.id}.$safeExt")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Cannot open audio URI")
                if (outFile.length() in 1L..MAX_DIRECT_BYTES) {
                    onProgress(1f)
                    return@withContext workDir to listOf(
                        PreparedAudioChunk(
                            file = outFile,
                            mimeType = mime,
                            offsetMs = 0L,
                            durationMs = track.durationMs
                        )
                    )
                } else {
                    outFile.delete()
                }
            }

            // Decode with MediaExtractor + MediaCodec and transcode to mono 16kHz 16-bit WAV chunks (~10 min each)
            val chunks = decodeAndChunkToWav(uri, workDir, track.durationMs, onProgress)
            if (chunks.isEmpty()) error("No audio chunks produced")
            workDir to chunks
        } catch (t: Throwable) {
            workDir.deleteRecursively()
            throw t
        }
    }

    private fun resolveExtension(track: Track, uri: Uri): String {
        val displayName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val fromName = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (fromName.isNotEmpty() && fromName.length <= 6) return fromName
        return when (track.mimeType?.lowercase()) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/m4a", "audio/aac" -> "m4a"
            "audio/ogg" -> "ogg"
            "audio/opus" -> "opus"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/wav", "audio/x-wav" -> "wav"
            else -> ""
        }
    }

    private fun resolveMime(track: Track, ext: String): String {
        val raw = track.mimeType?.lowercase()?.takeIf { it.isNotBlank() }
        if (raw != null) return raw
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            else -> "audio/wav"
        }
    }

    private fun resolveSizeBytes(uri: Uri, fallback: Long): Long {
        val queried = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.takeIf { it > 0L }
            }
        }.getOrNull()
        return queried ?: fallback
    }

    private fun decodeAndChunkToWav(
        uri: Uri,
        workDir: File,
        totalDurationMs: Long,
        onProgress: (Float) -> Unit
    ): List<PreparedAudioChunk> {
        val extractor = MediaExtractor()
        val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
            ?: error("Cannot open audio descriptor")

        var codec: MediaCodec? = null
        val chunks = mutableListOf<PreparedAudioChunk>()
        try {
            extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            var audioTrackIdx = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || inputFormat == null) error("No audio track found")
            extractor.selectTrack(audioTrackIdx)

            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val maxSamplesPerChunk = CHUNK_DURATION_SEC * TARGET_SAMPLE_RATE
            var chunkIndex = 0
            var currentFile = File(workDir, "chunk_${chunkIndex}.wav")
            var currentOut = FileOutputStream(currentFile)
            writeWavHeaderPlaceholder(currentOut)
            var samplesInChunk = 0L
            var chunkOffsetMs = 0L
            var totalOutSamples = 0L

            fun finishCurrentChunk() {
                currentOut.flush()
                currentOut.close()
                val dataBytes = samplesInChunk * 2L
                if (dataBytes > 0L) {
                    patchWavHeader(currentFile, dataBytes, TARGET_SAMPLE_RATE, TARGET_CHANNELS)
                    val durMs = (samplesInChunk * 1000L) / TARGET_SAMPLE_RATE
                    chunks.add(
                        PreparedAudioChunk(
                            file = currentFile,
                            mimeType = "audio/wav",
                            offsetMs = chunkOffsetMs,
                            durationMs = durMs
                        )
                    )
                    chunkOffsetMs += durMs
                } else {
                    currentFile.delete()
                }
            }

            fun rotateChunkIfNeeded() {
                if (samplesInChunk >= maxSamplesPerChunk) {
                    finishCurrentChunk()
                    chunkIndex++
                    currentFile = File(workDir, "chunk_${chunkIndex}.wav")
                    currentOut = FileOutputStream(currentFile)
                    writeWavHeaderPlaceholder(currentOut)
                    samplesInChunk = 0L
                }
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val pcmByteAccum = ByteArrayOutputStream(8192)
            var resamplePhase = 0.0

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val raw = ByteArray(bufferInfo.size)
                            outBuf.get(raw)

                            val downsampled = downmixAndResampleTo16kMono(
                                pcm16Bytes = raw,
                                srcSampleRate = srcSampleRate,
                                srcChannels = srcChannels,
                                phaseStart = resamplePhase
                            )
                            resamplePhase = downsampled.second
                            val outBytes = downsampled.first
                            if (outBytes.isNotEmpty()) {
                                var pos = 0
                                while (pos < outBytes.size) {
                                    val remainingSamples = (maxSamplesPerChunk - samplesInChunk).toInt().coerceAtLeast(0)
                                    val remainingBytes = remainingSamples * 2
                                    val toWrite = minOf(remainingBytes, outBytes.size - pos)
                                    if (toWrite > 0) {
                                        currentOut.write(outBytes, pos, toWrite)
                                        val writtenSamples = toWrite / 2L
                                        samplesInChunk += writtenSamples
                                        totalOutSamples += writtenSamples
                                        pos += toWrite
                                    }
                                    if (samplesInChunk >= maxSamplesPerChunk) {
                                        rotateChunkIfNeeded()
                                    }
                                }
                            }
                            if (totalDurationMs > 0L) {
                                val currentMs = (totalOutSamples * 1000L) / TARGET_SAMPLE_RATE
                                onProgress((currentMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            pcmByteAccum.close()
            finishCurrentChunk()
            onProgress(1f)
            return chunks
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { afd.close() }
        }
    }

    private fun downmixAndResampleTo16kMono(
        pcm16Bytes: ByteArray,
        srcSampleRate: Int,
        srcChannels: Int,
        phaseStart: Double
    ): Pair<ByteArray, Double> {
        val channels = srcChannels.coerceAtLeast(1)
        val frameSizeBytes = 2 * channels
        val totalFrames = pcm16Bytes.size / frameSizeBytes
        if (totalFrames <= 0) return ByteArray(0) to phaseStart

        val srcMono = ShortArray(totalFrames)
        val bb = ByteBuffer.wrap(pcm16Bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (f in 0 until totalFrames) {
            var sum = 0
            for (c in 0 until channels) {
                sum += bb.short.toInt()
            }
            srcMono[f] = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        if (srcSampleRate == TARGET_SAMPLE_RATE) {
            val out = ByteArray(totalFrames * 2)
            val outBb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            for (s in srcMono) outBb.putShort(s)
            return out to 0.0
        }

        val step = srcSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        var pos = phaseStart
        val outBuf = ByteArrayOutputStream((totalFrames / step).toInt().coerceAtLeast(16) * 2)
        val samplePair = ByteArray(2)
        while (pos < totalFrames - 1) {
            val idx = pos.toInt()
            val frac = pos - idx
            val s0 = srcMono[idx].toDouble()
            val s1 = srcMono[(idx + 1).coerceAtMost(totalFrames - 1)].toDouble()
            val interp = (s0 + (s1 - s0) * frac).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            samplePair[0] = (interp and 0xFF).toByte()
            samplePair[1] = ((interp ushr 8) and 0xFF).toByte()
            outBuf.write(samplePair)
            pos += step
        }
        val nextPhase = (pos - (totalFrames - 1)).coerceAtLeast(0.0)
        return outBuf.toByteArray() to nextPhase
    }

    private fun writeWavHeaderPlaceholder(out: FileOutputStream) {
        out.write(ByteArray(44))
    }

    private fun patchWavHeader(file: File, dataBytes: Long, sampleRate: Int, channels: Int) {
        val byteRate = sampleRate * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt((36L + dataBytes).toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * 2).toShort())
            putShort(16) // bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes.toInt())
        }.array()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }
}
