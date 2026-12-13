package com.example.groq

import com.example.data.preferences.GroqDefaults
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

@JsonClass(generateAdapter = true)
data class GroqMessage(
    val role: String,
    val content: String
)

@JsonClass(generateAdapter = true)
data class GroqChatRequest(
    val model: String = GroqDefaults.DEFAULT_TEXT_MODEL,
    val messages: List<GroqMessage>,
    val temperature: Double? = 0.2,
    @Json(name = "reasoning_effort") val reasoningEffort: String? = null,
    @Json(name = "max_completion_tokens") val maxCompletionTokens: Int? = null,
    @Json(name = "max_tokens") val maxTokens: Int? = null
)

@JsonClass(generateAdapter = true)
data class GroqResponseMessage(
    val role: String? = null,
    val content: String? = null,
    val reasoning: String? = null
)

@JsonClass(generateAdapter = true)
data class GroqChoice(
    val index: Int? = 0,
    val message: GroqResponseMessage? = null
)

@JsonClass(generateAdapter = true)
data class GroqChatResponse(
    val id: String? = null,
    val model: String? = null,
    val choices: List<GroqChoice>? = null
)

@JsonClass(generateAdapter = true)
data class GroqModelDto(
    val id: String,
    @Json(name = "owned_by") val ownedBy: String? = null,
    val active: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class GroqModelsResponse(
    val data: List<GroqModelDto>? = null
)

@JsonClass(generateAdapter = true)
data class GroqWhisperWord(
    val word: String? = null,
    val start: Double? = null,
    val end: Double? = null
)

@JsonClass(generateAdapter = true)
data class GroqWhisperSegment(
    val id: Int? = null,
    val start: Double? = null,
    val end: Double? = null,
    val text: String? = null,
    @Json(name = "avg_logprob") val avgLogprob: Double? = null,
    @Json(name = "compression_ratio") val compressionRatio: Double? = null,
    @Json(name = "no_speech_prob") val noSpeechProb: Double? = null
)

@JsonClass(generateAdapter = true)
data class GroqWhisperResponse(
    val text: String? = null,
    val language: String? = null,
    val duration: Double? = null,
    val segments: List<GroqWhisperSegment>? = null,
    val words: List<GroqWhisperWord>? = null
)

@JsonClass(generateAdapter = true)
data class GroqApiErrorBody(
    val error: GroqApiErrorDetail? = null
)

@JsonClass(generateAdapter = true)
data class GroqApiErrorDetail(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null
)

interface GroqApi {
    @GET("openai/v1/models")
    suspend fun listModels(
        @Header("Authorization") authorization: String
    ): GroqModelsResponse

    @POST("openai/v1/chat/completions")
    suspend fun chatCompletion(
        @Header("Authorization") authorization: String,
        @Body request: GroqChatRequest
    ): GroqChatResponse

    @Multipart
    @POST("openai/v1/audio/transcriptions")
    suspend fun transcribeAudio(
        @Header("Authorization") authorization: String,
        @Part file: MultipartBody.Part,
        @Part("model") model: RequestBody,
        @Part("response_format") responseFormat: RequestBody,
        @Part("temperature") temperature: RequestBody,
        @Part("prompt") prompt: RequestBody? = null,
        @Part("language") language: RequestBody? = null,
        @Part timestampGranularities: List<MultipartBody.Part>
    ): GroqWhisperResponse
}
