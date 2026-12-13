package uz.eldor.ai.core.network.gemini

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.security.SecureCredentialStore
import uz.eldor.ai.data.local.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Google Gemini REST API mijozi.
 * - Shaxsiy kalit rejimi: kalit `x-goog-api-key` sarlavhasida yuboriladi (URL'da emas, log'ga tushmasligi uchun).
 * - Proksi rejimi: so'rov foydalanuvchi serveriga yuboriladi, kalitni server o'zi qo'shadi.
 */
@Singleton
class GeminiClient @Inject constructor(
    private val http: OkHttpClient,
    private val json: Json,
    private val credentials: SecureCredentialStore,
    private val settings: SettingsRepository,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private suspend fun endpoint(): Pair<String, String?> {
        val proxy = settings.current().proxyUrl.trim().trimEnd('/')
        if (proxy.isNotEmpty()) return proxy to null
        val key = credentials.getGeminiKey() ?: throw GeminiException(GeminiErrorKind.NO_KEY)
        return DEFAULT_BASE to key
    }

    fun isConfigured(): Boolean =
        credentials.hasGeminiKey.value || settings.settings.value.proxyUrl.isNotBlank()

    private fun Request.Builder.auth(key: String?): Request.Builder =
        if (key != null) header("x-goog-api-key", key) else this

    /** Kalitni tekshiradi va mavjud Gemini modellar ro'yxatini qaytaradi. */
    suspend fun listModels(): List<String> = withContext(Dispatchers.IO) {
        val (base, key) = endpoint()
        val request = Request.Builder().url("$base/v1beta/models?pageSize=200").auth(key).get().build()
        execute(request) { body ->
            json.decodeFromString(ModelListResponse.serializer(), body).models
                .filter { "generateContent" in it.supportedGenerationMethods }
                .map { it.name.removePrefix("models/") }
                .filter { it.startsWith("gemini") && !it.contains("embedding") && !it.contains("tts") && !it.contains("image") }
                .distinct()
        }
    }

    /** Oqimsiz (bir martalik) so'rov. */
    suspend fun generate(model: String, request: GenerateContentRequest): GenerateContentResponse =
        withContext(Dispatchers.IO) {
            val (base, key) = endpoint()
            val body = json.encodeToString(GenerateContentRequest.serializer(), request).toRequestBody(jsonMedia)
            val httpRequest = Request.Builder()
                .url("$base/v1beta/models/$model:generateContent")
                .auth(key).post(body).build()
            execute(httpRequest) { json.decodeFromString(GenerateContentResponse.serializer(), it) }
        }

    /** Server-Sent Events orqali oqimli javob. Har bir bo'lak alohida GenerateContentResponse. */
    fun stream(model: String, request: GenerateContentRequest): Flow<GenerateContentResponse> = flow {
        val (base, key) = endpoint()
        val body = json.encodeToString(GenerateContentRequest.serializer(), request).toRequestBody(jsonMedia)
        val httpRequest = Request.Builder()
            .url("$base/v1beta/models/$model:streamGenerateContent?alt=sse")
            .auth(key).post(body).build()
        val call = http.newCall(httpRequest)
        val response = try {
            call.execute()
        } catch (e: IOException) {
            throw GeminiException(GeminiErrorKind.NETWORK, e.message)
        }
        response.use { res ->
            if (!res.isSuccessful) throw mapError(res.code, res.body?.string().orEmpty())
            val source = res.body?.source() ?: throw GeminiException(GeminiErrorKind.UNKNOWN)
            try {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload.isEmpty() || payload == "[DONE]") continue
                    emit(json.decodeFromString(GenerateContentResponse.serializer(), payload))
                }
            } catch (e: IOException) {
                call.cancel()
                throw GeminiException(GeminiErrorKind.NETWORK, e.message)
            }
        }
    }.flowOn(Dispatchers.IO)

    private inline fun <T> execute(request: Request, parse: (String) -> T): T {
        val response: Response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw GeminiException(GeminiErrorKind.NETWORK, e.message)
        }
        response.use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw mapError(res.code, text)
            return try {
                parse(text)
            } catch (e: Exception) {
                throw GeminiException(GeminiErrorKind.UNKNOWN, e.message)
            }
        }
    }

    private fun mapError(code: Int, body: String): GeminiException {
        val apiError = runCatching { json.decodeFromString(ApiErrorEnvelope.serializer(), body).error }.getOrNull()
        val message = apiError?.message.orEmpty()
        val kind = when {
            message.contains("API key", ignoreCase = true) || message.contains("API_KEY", ignoreCase = true) ->
                GeminiErrorKind.INVALID_KEY
            code == 401 || code == 403 -> GeminiErrorKind.INVALID_KEY
            code == 429 || apiError?.status == "RESOURCE_EXHAUSTED" -> GeminiErrorKind.QUOTA
            code == 404 -> GeminiErrorKind.MODEL_NOT_FOUND
            code >= 500 -> GeminiErrorKind.SERVER
            else -> GeminiErrorKind.UNKNOWN
        }
        return GeminiException(kind, message.ifBlank { "HTTP $code" })
    }

    companion object {
        const val DEFAULT_BASE = "https://generativelanguage.googleapis.com"

        /** Xato turini foydalanuvchiga ko'rsatiladigan o'zbekcha matnga aylantiradi. */
        fun userMessage(error: Throwable): String = when (error) {
            is GeminiException -> when (error.kind) {
                GeminiErrorKind.NO_KEY -> Uz.Gemini.NO_KEY
                GeminiErrorKind.INVALID_KEY -> Uz.Gemini.INVALID_KEY
                GeminiErrorKind.QUOTA -> Uz.Gemini.QUOTA
                GeminiErrorKind.NETWORK -> Uz.Gemini.NETWORK
                GeminiErrorKind.SERVER -> Uz.Gemini.SERVER
                GeminiErrorKind.MODEL_NOT_FOUND -> Uz.Gemini.MODEL_NOT_FOUND
                GeminiErrorKind.BLOCKED -> Uz.Gemini.BLOCKED
                GeminiErrorKind.UNKNOWN -> Uz.Gemini.UNKNOWN + (error.detail?.let { " ($it)" } ?: "")
            }
            is IOException -> Uz.Gemini.NETWORK
            else -> Uz.Errors.GENERIC
        }
    }
}
