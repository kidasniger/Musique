package com.example.groq

import com.example.data.model.Track
import com.example.data.preferences.GroqDefaults
import com.example.data.preferences.UserPreferencesRepository
import com.example.util.NetworkMonitor
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException

sealed class GroqResult<out T> {
    data class Success<T>(val data: T, val usedModel: String? = null) : GroqResult<T>()
    data object MissingApiKey : GroqResult<Nothing>()
    data object Offline : GroqResult<Nothing>()
    data class InvalidKey(val code: Int, val detail: String? = null) : GroqResult<Nothing>()
    data class QuotaExceeded(val retryAfterSec: Int?, val detail: String? = null) : GroqResult<Nothing>()
    data class PayloadTooLarge(val detail: String? = null) : GroqResult<Nothing>()
    data class ServerError(val code: Int, val detail: String? = null) : GroqResult<Nothing>()
    data class Timeout(val detail: String? = null) : GroqResult<Nothing>()
    data class ApiError(val code: Int?, val errorCode: String?, val detail: String) : GroqResult<Nothing>()
}

data class IdentifiedTrackJson(
    val artist: String,
    val title: String,
    val album: String,
    val confidence: Double
)

class GroqRepository(
    private val groqApi: GroqApi,
    private val whisperGroqApi: GroqApi,
    private val prefsRepo: UserPreferencesRepository,
    private val networkMonitor: NetworkMonitor,
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private val errorAdapter = moshi.adapter(GroqApiErrorBody::class.java)
    private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(stringListType)

    suspend fun fetchAvailableModels(): GroqResult<List<GroqModelDto>> = withContext(Dispatchers.IO) {
        val apiKey = prefsRepo.preferencesFlow.first().groqApiKey.trim()
        if (apiKey.isEmpty()) return@withContext GroqResult.MissingApiKey
        if (!networkMonitor.isOnline.value) return@withContext GroqResult.Offline

        try {
            val response = groqApi.listModels("Bearer $apiKey")
            val filtered = (response.data ?: emptyList())
                .filter { model ->
                    val idLower = model.id.lowercase()
                    !idLower.contains("guard") && !idLower.contains("tts")
                }
                .sortedBy { it.id }
            GroqResult.Success(filtered)
        } catch (e: Exception) {
            mapException(e)
        }
    }

    suspend fun testConnection(): GroqResult<String> = withContext(Dispatchers.IO) {
        val messages = listOf(
            GroqMessage(role = "user", content = "Reply with OK.")
        )
        executeChatWithFallback(messages = messages, maxTokens = 32, temperature = 0.0)
    }

    suspend fun identifyTrackMetadata(
        track: Track,
        cleanedFilename: String
    ): GroqResult<IdentifiedTrackJson> = withContext(Dispatchers.IO) {
        val prompt = buildString {
            appendLine("Identify the official song metadata for this local audio file.")
            appendLine("Filename/Folder: $cleanedFilename")
            appendLine("Tag Title: ${track.title}")
            appendLine("Tag Artist: ${track.artist}")
            appendLine("Tag Album: ${track.album}")
            appendLine("Duration seconds: ${track.durationMs / 1000L}")
            appendLine("Return ONLY valid JSON with keys: artist, title, album, confidence (0.0 to 1.0).")
            appendLine("If unsure, provide your best cleaned guess with low confidence.")
        }
        val messages = listOf(
            GroqMessage(
                role = "system",
                content = "You are a music metadata normalizer. Respond ONLY with a single JSON object."
            ),
            GroqMessage(role = "user", content = prompt)
        )
        when (val res = executeChatWithFallback(messages = messages, maxTokens = 256, temperature = 0.1)) {
            is GroqResult.Success -> {
                val parsed = parseIdentifiedTrackJson(res.data)
                    ?: return@withContext GroqResult.ApiError(null, "parse_error", "Invalid JSON from model")
                GroqResult.Success(parsed, res.usedModel)
            }
            is GroqResult.MissingApiKey -> res
            is GroqResult.Offline -> res
            is GroqResult.InvalidKey -> res
            is GroqResult.QuotaExceeded -> res
            is GroqResult.PayloadTooLarge -> res
            is GroqResult.ServerError -> res
            is GroqResult.Timeout -> res
            is GroqResult.ApiError -> res
        }
    }

    suspend fun translateLines(
        lines: List<String>,
        targetLanguageName: String
    ): GroqResult<List<String>> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext GroqResult.Success(emptyList())
        translateChunkRecursive(lines, targetLanguageName)
    }

    private suspend fun translateChunkRecursive(
        chunk: List<String>,
        targetLanguageName: String
    ): GroqResult<List<String>> {
        val inputJson = stringListAdapter.toJson(chunk)
        val messages = listOf(
            GroqMessage(
                role = "system",
                content = "Translate each lyric line into $targetLanguageName. " +
                    "Return ONLY a JSON array of strings with the EXACT SAME length (${chunk.size}) as the input array. " +
                    "Preserve empty strings as empty strings. Do not include timestamps, commentary, or markdown."
            ),
            GroqMessage(role = "user", content = inputJson)
        )

        val res = executeChatWithFallback(
            messages = messages,
            maxTokens = (chunk.size * 48).coerceIn(512, 4096),
            temperature = 0.2
        )
        return when (res) {
            is GroqResult.Success -> {
                val translated = parseJsonStringArray(res.data)
                if (translated != null && translated.size == chunk.size) {
                    GroqResult.Success(translated, res.usedModel)
                } else if (chunk.size > 5) {
                    val mid = chunk.size / 2
                    val left = translateChunkRecursive(chunk.subList(0, mid), targetLanguageName)
                    if (left !is GroqResult.Success) return left
                    val right = translateChunkRecursive(chunk.subList(mid, chunk.size), targetLanguageName)
                    if (right !is GroqResult.Success) return right
                    GroqResult.Success(left.data + right.data, right.usedModel ?: left.usedModel)
                } else if (chunk.size > 1) {
                    val out = mutableListOf<String>()
                    for (line in chunk) {
                        val single = translateChunkRecursive(listOf(line), targetLanguageName)
                        if (single !is GroqResult.Success) return single
                        out.addAll(single.data)
                    }
                    GroqResult.Success(out, res.usedModel)
                } else {
                    // Single line fallback: strip quotes/array wrappers if model gave plain text
                    val singleText = res.data.trim().removePrefix("[").removeSuffix("]").trim().trim('"')
                    if (singleText.isNotEmpty()) {
                        GroqResult.Success(listOf(singleText), res.usedModel)
                    } else {
                        GroqResult.ApiError(null, "translation_mismatch", "Translation count mismatch")
                    }
                }
            }
            is GroqResult.MissingApiKey -> res
            is GroqResult.Offline -> res
            is GroqResult.InvalidKey -> res
            is GroqResult.QuotaExceeded -> res
            is GroqResult.PayloadTooLarge -> res
            is GroqResult.ServerError -> res
            is GroqResult.Timeout -> res
            is GroqResult.ApiError -> res
        }
    }

    suspend fun transcribeAudioChunk(
        audioFile: File,
        mimeType: String,
        languageIsoCode: String?,
        promptHint: String?,
        modelOverride: String? = null
    ): GroqResult<GroqWhisperResponse> = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val apiKey = prefs.groqApiKey.trim()
        if (apiKey.isEmpty()) return@withContext GroqResult.MissingApiKey
        if (!networkMonitor.isOnline.value) return@withContext GroqResult.Offline

        val primaryModel = modelOverride ?: prefs.groqWhisperModel.ifBlank { GroqDefaults.DEFAULT_WHISPER_MODEL }
        val modelsToTry = listOf(primaryModel, GroqDefaults.DEFAULT_WHISPER_MODEL, GroqDefaults.TURBO_WHISPER_MODEL).distinct()

        var lastError: GroqResult<GroqWhisperResponse>? = null
        for ((index, model) in modelsToTry.withIndex()) {
            try {
                val textPlain = "text/plain".toMediaType()
                val fileBody = audioFile.asRequestBody(mimeType.toMediaType())
                val filePart = MultipartBody.Part.createFormData("file", audioFile.name, fileBody)
                val granularities = listOf(
                    MultipartBody.Part.createFormData("timestamp_granularities[]", null, "segment".toRequestBody(textPlain)),
                    MultipartBody.Part.createFormData("timestamp_granularities[]", null, "word".toRequestBody(textPlain))
                )
                val response = whisperGroqApi.transcribeAudio(
                    authorization = "Bearer $apiKey",
                    file = filePart,
                    model = model.toRequestBody(textPlain),
                    responseFormat = "verbose_json".toRequestBody(textPlain),
                    temperature = "0".toRequestBody(textPlain),
                    prompt = promptHint?.takeIf { it.isNotBlank() }?.toRequestBody(textPlain),
                    language = languageIsoCode?.takeIf { it.isNotBlank() }?.toRequestBody(textPlain),
                    timestampGranularities = granularities
                )
                if (index > 0) {
                    prefsRepo.setGroqWhisperModel(model)
                }
                return@withContext GroqResult.Success(response, model)
            } catch (e: HttpException) {
                val mapped = mapHttpException(e)
                if (isModelNotFoundOrDecommissioned(e.code(), mapped) && index < modelsToTry.lastIndex) {
                    lastError = mapped
                    continue
                }
                return@withContext mapped
            } catch (e: Exception) {
                return@withContext mapException(e)
            }
        }
        lastError ?: GroqResult.ApiError(null, null, "Whisper transcription failed")
    }

    suspend fun executeChatWithFallback(
        messages: List<GroqMessage>,
        maxTokens: Int = 1024,
        temperature: Double = 0.2
    ): GroqResult<String> = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val apiKey = prefs.groqApiKey.trim()
        if (apiKey.isEmpty()) return@withContext GroqResult.MissingApiKey
        if (!networkMonitor.isOnline.value) return@withContext GroqResult.Offline

        val configured = prefs.groqTextModel.ifBlank { GroqDefaults.DEFAULT_TEXT_MODEL }
        val candidates = listOf(
            configured,
            GroqDefaults.DEFAULT_TEXT_MODEL,
            GroqDefaults.FALLBACK_TEXT_MODEL
        ).distinct()

        var lastError: GroqResult<String>? = null
        for ((index, model) in candidates.withIndex()) {
            val res = callSingleModel(apiKey, model, messages, maxTokens, temperature)
            when (res) {
                is GroqResult.Success -> {
                    if (index > 0 && model != configured) {
                        prefsRepo.setGroqTextModel(model)
                    }
                    return@withContext res
                }
                is GroqResult.ApiError -> {
                    if (isModelDecommissioned(res.code, res.errorCode, res.detail) && index < candidates.lastIndex) {
                        lastError = res
                        continue
                    }
                    return@withContext res
                }
                else -> return@withContext res
            }
        }
        lastError ?: GroqResult.ApiError(null, null, "No working Groq text model available")
    }

    private suspend fun callSingleModel(
        apiKey: String,
        model: String,
        messages: List<GroqMessage>,
        maxTokens: Int,
        temperature: Double
    ): GroqResult<String> {
        val isGptOss = model.contains("gpt-oss", ignoreCase = true)
        val firstRequest = if (isGptOss) {
            GroqChatRequest(
                model = model,
                messages = messages,
                temperature = temperature,
                reasoningEffort = "low",
                maxCompletionTokens = maxTokens
            )
        } else {
            GroqChatRequest(
                model = model,
                messages = messages,
                temperature = temperature,
                maxTokens = maxTokens
            )
        }

        return try {
            val response = groqApi.chatCompletion("Bearer $apiKey", firstRequest)
            extractContent(response, model)
        } catch (e: HttpException) {
            val mapped = mapHttpException(e)
            if (e.code() == 400 && isUnsupportedReasoningOrCompletionParam(mapped)) {
                // Retry same model with minimal OpenAI-compatible payload
                try {
                    val fallbackPayload = GroqChatRequest(
                        model = model,
                        messages = messages,
                        temperature = temperature,
                        reasoningEffort = null,
                        maxCompletionTokens = null,
                        maxTokens = maxTokens
                    )
                    val response = groqApi.chatCompletion("Bearer $apiKey", fallbackPayload)
                    extractContent(response, model)
                } catch (e2: Exception) {
                    mapException(e2)
                }
            } else {
                mapped
            }
        } catch (e: Exception) {
            mapException(e)
        }
    }

    private fun extractContent(response: GroqChatResponse, model: String): GroqResult<String> {
        val rawContent = response.choices?.firstOrNull()?.message?.content
        val cleaned = rawContent?.let { stripThinkBlocks(it) }?.trim()
        return if (cleaned.isNullOrEmpty()) {
            GroqResult.ApiError(null, "empty_response", "Empty model response")
        } else {
            GroqResult.Success(cleaned, model)
        }
    }

    private fun isModelDecommissioned(code: Int?, errorCode: String?, detail: String): Boolean {
        if (code != 400 && code != 404) return false
        val ec = errorCode?.lowercase().orEmpty()
        val msg = detail.lowercase()
        return ec == "model_decommissioned" ||
            ec == "model_not_found" ||
            msg.contains("decommissioned") ||
            msg.contains("model_not_found") ||
            msg.contains("does not exist") ||
            msg.contains("not found")
    }

    private fun isModelNotFoundOrDecommissioned(code: Int, result: GroqResult<*>): Boolean {
        return result is GroqResult.ApiError && isModelDecommissioned(code, result.errorCode, result.detail)
    }

    private fun isUnsupportedReasoningOrCompletionParam(result: GroqResult<*>): Boolean {
        if (result !is GroqResult.ApiError) return false
        val msg = result.detail.lowercase()
        return msg.contains("reasoning_effort") ||
            msg.contains("max_completion_tokens") ||
            msg.contains("unsupported parameter")
    }

    private fun mapException(e: Exception): GroqResult<Nothing> = when (e) {
        is HttpException -> mapHttpException(e)
        is SocketTimeoutException -> GroqResult.Timeout(e.localizedMessage)
        is IOException -> GroqResult.Offline
        else -> GroqResult.ApiError(null, null, e.localizedMessage ?: "Unknown error")
    }

    private fun mapHttpException(e: HttpException): GroqResult<Nothing> {
        val code = e.code()
        val rawBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
        val parsed = rawBody?.let { runCatching { errorAdapter.fromJson(it) }.getOrNull() }?.error
        val message = parsed?.message?.takeIf { it.isNotBlank() } ?: "HTTP $code"
        val errorCode = parsed?.code

        return when (code) {
            401, 403 -> GroqResult.InvalidKey(code, message)
            413 -> GroqResult.PayloadTooLarge(message)
            429 -> {
                val retryAfter = e.response()?.headers()?.get("Retry-After")?.toIntOrNull()
                GroqResult.QuotaExceeded(retryAfter, message)
            }
            in 500..599 -> GroqResult.ServerError(code, message)
            else -> GroqResult.ApiError(code, errorCode, message)
        }
    }

    private fun parseJsonStringArray(raw: String): List<String>? {
        val cleaned = stripMarkdownCodeFences(raw)
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        val jsonSlice = cleaned.substring(start, end + 1)
        return runCatching { stringListAdapter.fromJson(jsonSlice) }.getOrNull()
    }

    companion object {
        private val thinkRegex = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)

        fun stripThinkBlocks(text: String): String {
            return thinkRegex.replace(text, "").trim()
        }

        fun stripMarkdownCodeFences(text: String): String {
            var s = text.trim()
            if (s.startsWith("```")) {
                val firstNewline = s.indexOf('\n')
                if (firstNewline >= 0) {
                    s = s.substring(firstNewline + 1)
                }
                if (s.endsWith("```")) {
                    s = s.removeSuffix("```")
                }
            }
            return s.trim()
        }

        fun parseIdentifiedTrackJson(raw: String): IdentifiedTrackJson? {
            val cleaned = stripMarkdownCodeFences(stripThinkBlocks(raw))
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val slice = cleaned.substring(start, end + 1)
            return runCatching {
                val json = org.json.JSONObject(slice)
                val artist = json.optString("artist", "").trim()
                val title = json.optString("title", "").trim()
                val album = json.optString("album", "").trim()
                val confidence = json.optDouble("confidence", 0.5).coerceIn(0.0, 1.0)
                if (title.isEmpty() && artist.isEmpty()) null
                else IdentifiedTrackJson(artist, title, album, confidence)
            }.getOrNull()
        }
    }
}
