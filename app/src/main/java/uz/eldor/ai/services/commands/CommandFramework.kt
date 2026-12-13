package uz.eldor.ai.services.commands

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import uz.eldor.ai.services.notifications.NotificationHelper
import javax.inject.Inject
import javax.inject.Singleton

/** Buyruq bajarilishi natijasi. `message` o'zbek tilida; Gemini uni foydalanuvchiga yetkazadi. */
data class CommandResult(
    val success: Boolean,
    val message: String,
    val data: JsonElement? = null,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("success", success)
        put("message", message)
        if (data != null) put("data", data)
    }

    companion object {
        fun ok(message: String, data: JsonElement? = null) = CommandResult(true, message, data)
        fun fail(message: String) = CommandResult(false, message)
    }
}

/**
 * Bitta oldindan belgilangan, tekshiriladigan funksiya. Gemini faqat shu ro'yxatdagi funksiyalarni so'ray oladi —
 * ixtiyoriy kod hech qachon bajarilmaydi.
 */
class CommandFunction(
    val name: String,
    val description: String,
    val parameters: JsonObject,
    /** Ish vaqti ruxsatlari (barchasi kerak). */
    val permissions: List<String> = emptyList(),
    /** Parametrlarni tekshiradi; xato bo'lsa o'zbekcha matn, aks holda null. */
    val validate: (JsonObject) -> String? = { null },
    /** Tasdiq kerak bo'lsa, foydalanuvchiga ko'rsatiladigan matn; kerak bo'lmasa null. */
    val confirmation: suspend (JsonObject) -> String? = { null },
    val execute: suspend (JsonObject) -> CommandResult,
)

interface CommandModule {
    val functions: List<CommandFunction>
}

/* ---------- JSON sxema quruvchisi ---------- */

class SchemaBuilder {
    private val props = LinkedHashMap<String, JsonObject>()
    private val required = mutableListOf<String>()

    private fun add(name: String, type: String, description: String, isRequired: Boolean, enum: List<String>? = null) {
        props[name] = buildJsonObject {
            put("type", type.uppercase())
            put("description", description)
            if (enum != null) put("enum", JsonArray(enum.map { JsonPrimitive(it) }))
        }
        if (isRequired) required += name
    }

    fun string(name: String, description: String, required: Boolean = false, enum: List<String>? = null) =
        add(name, "string", description, required, enum)
    fun integer(name: String, description: String, required: Boolean = false) = add(name, "integer", description, required)
    fun number(name: String, description: String, required: Boolean = false) = add(name, "number", description, required)
    fun boolean(name: String, description: String, required: Boolean = false) = add(name, "boolean", description, required)

    fun build(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        put("properties", JsonObject(props))
        if (required.isNotEmpty()) put("required", JsonArray(required.map { JsonPrimitive(it) }))
    }
}

fun schema(block: SchemaBuilder.() -> Unit = {}): JsonObject = SchemaBuilder().apply(block).build()

/* ---------- Parametr o'quvchilar ---------- */

fun JsonObject.str(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

fun JsonObject.num(name: String): Double? = (this[name] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }

fun JsonObject.int(name: String): Int? = num(name)?.let { if (it % 1.0 == 0.0) it.toInt() else null }

fun JsonObject.bool(name: String): Boolean? = (this[name] as? JsonPrimitive)?.let {
    it.booleanOrNull ?: when (it.contentOrNull?.lowercase()) { "true", "ha", "1" -> true; "false", "yo'q", "0" -> false; else -> null }
}

fun JsonObject.has(name: String): Boolean = this[name]?.let { it !is JsonPrimitive || it.jsonPrimitive.contentOrNull != null } == true

/* ---------- UI hodisalari (kamera kabi ekran talab qiladigan amallar uchun) ---------- */

sealed interface AssistantUiEvent {
    data class CapturePhoto(val prompt: String) : AssistantUiEvent
    data class Toast(val text: String) : AssistantUiEvent
}

@Singleton
class AssistantEvents @Inject constructor() {
    private val _events = MutableSharedFlow<AssistantUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AssistantUiEvent> = _events.asSharedFlow()
    var uiSubscribers: Int = 0
    fun emit(event: AssistantUiEvent): Boolean = _events.tryEmit(event)
}

/* ---------- Ilovalarni xavfsiz ochish ---------- */

enum class LaunchOutcome { OPENED, NOT_FOUND, NOTIFIED_BACKGROUND }

/**
 * Activity ochadi. Ilova fonda bo'lsa (Android 10+ fon cheklovlari), ochishni soxta "muvaffaqiyat" deb ko'rsatmasdan,
 * foydalanuvchi bosishi uchun bildirishnoma yuboradi.
 */
@Singleton
class IntentLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notifications: NotificationHelper,
) {
    fun isAppInForeground(): Boolean =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    fun canHandle(intent: Intent): Boolean = intent.resolveActivity(context.packageManager) != null

    fun launch(intent: Intent, title: String): LaunchOutcome {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!isAppInForeground()) {
            if (!canHandle(intent)) return LaunchOutcome.NOT_FOUND
            notifications.showLaunchFallback(title, intent)
            return LaunchOutcome.NOTIFIED_BACKGROUND
        }
        return try {
            context.startActivity(intent)
            LaunchOutcome.OPENED
        } catch (e: ActivityNotFoundException) {
            LaunchOutcome.NOT_FOUND
        } catch (e: SecurityException) {
            LaunchOutcome.NOT_FOUND
        }
    }
}
