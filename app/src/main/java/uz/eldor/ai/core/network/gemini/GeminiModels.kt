package uz.eldor.ai.core.network.gemini

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/* Gemini REST API (v1beta) uchun ma'lumot modellari. */

@Serializable
data class GenerateContentRequest(
    val contents: List<Content>,
    val systemInstruction: Content? = null,
    val tools: List<Tool>? = null,
    val toolConfig: ToolConfig? = null,
    val generationConfig: GenerationConfig? = null,
)

@Serializable
data class Content(
    val role: String? = null,
    val parts: List<Part> = emptyList(),
)

@Serializable
data class Part(
    val text: String? = null,
    val inlineData: InlineData? = null,
    val functionCall: FunctionCall? = null,
    val functionResponse: FunctionResponse? = null,
    /** Fikrlovchi modellar funksiya chaqiruvlari uchun qaytaradigan imzo. O'zgarishsiz qaytarilishi shart. */
    val thoughtSignature: String? = null,
    val thought: Boolean? = null,
)

@Serializable
data class InlineData(
    val mimeType: String,
    val data: String,
)

@Serializable
data class FunctionCall(
    val name: String,
    val args: JsonObject? = null,
    val id: String? = null,
)

@Serializable
data class FunctionResponse(
    val name: String,
    val response: JsonObject,
    val id: String? = null,
)

@Serializable
data class Tool(
    val functionDeclarations: List<FunctionDeclaration>? = null,
    @SerialName("google_search") val googleSearch: JsonObject? = null,
)

@Serializable
data class FunctionDeclaration(
    val name: String,
    val description: String,
    val parameters: JsonObject? = null,
)

@Serializable
data class ToolConfig(
    val functionCallingConfig: FunctionCallingConfig,
)

@Serializable
data class FunctionCallingConfig(
    /** AUTO, ANY yoki NONE */
    val mode: String = "AUTO",
)

@Serializable
data class GenerationConfig(
    val temperature: Float? = null,
    val maxOutputTokens: Int? = null,
)

@Serializable
data class GenerateContentResponse(
    val candidates: List<Candidate>? = null,
    val promptFeedback: PromptFeedback? = null,
)

@Serializable
data class Candidate(
    val content: Content? = null,
    val finishReason: String? = null,
    val groundingMetadata: JsonObject? = null,
)

@Serializable
data class PromptFeedback(
    val blockReason: String? = null,
)

@Serializable
data class ModelListResponse(
    val models: List<ModelInfo> = emptyList(),
    val nextPageToken: String? = null,
)

@Serializable
data class ModelInfo(
    val name: String,
    val displayName: String? = null,
    val supportedGenerationMethods: List<String> = emptyList(),
)

@Serializable
data class ApiErrorEnvelope(val error: ApiError? = null)

@Serializable
data class ApiError(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null,
)

/** Gemini xatolarining turlari. Har biriga o'zbekcha xabar mos keladi. */
enum class GeminiErrorKind { NO_KEY, INVALID_KEY, QUOTA, NETWORK, SERVER, MODEL_NOT_FOUND, BLOCKED, UNKNOWN }

class GeminiException(
    val kind: GeminiErrorKind,
    val detail: String? = null,
) : Exception(detail ?: kind.name)
