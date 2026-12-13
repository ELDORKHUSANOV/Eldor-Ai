package uz.eldor.ai.domain.models

import uz.eldor.ai.core.common.Uz

/** Yordamchining haqiqiy ish holati. Orb animatsiyasi shu holatga bog'langan. */
enum class AssistantState(val label: String) {
    IDLE(Uz.State.IDLE),
    LISTENING(Uz.State.LISTENING),
    THINKING(Uz.State.THINKING),
    SPEAKING(Uz.State.SPEAKING),
    EXECUTING(Uz.State.EXECUTING),
    ERROR(Uz.State.ERROR),
}

enum class MessageRole { USER, ASSISTANT, COMMAND, ERROR }

enum class TaskType(val label: String) {
    TASK(Uz.Tasks.TYPE_TASK),
    REMINDER(Uz.Tasks.TYPE_REMINDER),
    EVENT(Uz.Tasks.TYPE_EVENT),
    BIRTHDAY(Uz.Tasks.TYPE_BIRTHDAY),
    IMPORTANT_DATE(Uz.Tasks.TYPE_DATE);

    companion object {
        fun from(value: String?): TaskType = entries.firstOrNull { it.name.equals(value, true) } ?: TASK
    }
}

enum class RepeatRule(val label: String) {
    NONE(Uz.Tasks.REPEAT_NONE),
    DAILY(Uz.Tasks.REPEAT_DAILY),
    WEEKLY(Uz.Tasks.REPEAT_WEEKLY),
    MONTHLY(Uz.Tasks.REPEAT_MONTHLY),
    YEARLY(Uz.Tasks.REPEAT_YEARLY);

    companion object {
        fun from(value: String?): RepeatRule = entries.firstOrNull { it.name.equals(value, true) } ?: NONE
    }
}

enum class MemoryCategory(val label: String) {
    PREFERENCE(Uz.Memory.CAT_PREFERENCE),
    NOTE(Uz.Memory.CAT_NOTE),
    ROUTINE(Uz.Memory.CAT_ROUTINE),
    FACT(Uz.Memory.CAT_FACT);

    companion object {
        fun from(value: String?): MemoryCategory = entries.firstOrNull { it.name.equals(value, true) } ?: FACT
    }
}

enum class VoiceLanguage(val tag: String, val label: String) {
    UZBEK("uz-UZ", Uz.Voice.UZBEK),
    RUSSIAN("ru-RU", Uz.Voice.RUSSIAN),
    ENGLISH("en-US", Uz.Voice.ENGLISH);

    companion object {
        fun from(tag: String?): VoiceLanguage = entries.firstOrNull { it.tag == tag } ?: UZBEK
    }
}

enum class ThemeMode(val label: String) {
    DARK(Uz.Settings.THEME_DARK),
    LIGHT(Uz.Settings.THEME_LIGHT),
    SYSTEM(Uz.Settings.THEME_SYSTEM);

    companion object {
        fun from(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: DARK
    }
}

/** Gemini'ga yuboriladigan biriktirma (rasm, PDF, audio yoki matnli hujjat). */
data class Attachment(
    val mimeType: String,
    val bytes: ByteArray,
    val displayName: String,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
    override fun equals(other: Any?): Boolean =
        other is Attachment && other.displayName == displayName && other.bytes.contentEquals(bytes)
    override fun hashCode(): Int = displayName.hashCode() * 31 + bytes.contentHashCode()
}

data class AppSettings(
    val model: String = DEFAULT_MODEL,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.UZBEK,
    val ttsVoice: String = "",
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val speakResponses: Boolean = true,
    val continuousMode: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = Uz.Voice.WAKE_WORD_DEFAULT,
    val theme: ThemeMode = ThemeMode.DARK,
    val proxyUrl: String = "",
    val saveHistory: Boolean = true,
    val useMemory: Boolean = true,
    val dailyDigest: Boolean = false,
    val userName: String = "",
    val availableModels: List<String> = DEFAULT_MODELS,
) {
    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        val DEFAULT_MODELS = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.5-flash-lite")
    }
}

/** Foydalanuvchi tasdiqlashini kutayotgan amal. */
data class PendingConfirmation(
    val id: Long,
    val title: String,
    val text: String,
)
