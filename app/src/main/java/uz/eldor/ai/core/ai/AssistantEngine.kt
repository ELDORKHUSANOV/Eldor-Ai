package uz.eldor.ai.core.ai

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.network.gemini.Content
import uz.eldor.ai.core.network.gemini.FunctionCallingConfig
import uz.eldor.ai.core.network.gemini.FunctionResponse
import uz.eldor.ai.core.network.gemini.GeminiClient
import uz.eldor.ai.core.network.gemini.GeminiErrorKind
import uz.eldor.ai.core.network.gemini.GeminiException
import uz.eldor.ai.core.network.gemini.GenerateContentRequest
import uz.eldor.ai.core.network.gemini.InlineData
import uz.eldor.ai.core.network.gemini.Part
import uz.eldor.ai.core.network.gemini.Tool
import uz.eldor.ai.core.network.gemini.ToolConfig
import uz.eldor.ai.core.voice.SpeechEvent
import uz.eldor.ai.core.voice.SpeechRecognizerManager
import uz.eldor.ai.core.voice.TtsConfig
import uz.eldor.ai.core.voice.TtsManager
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.data.repositories.ConversationRepository
import uz.eldor.ai.data.repositories.MemoryRepository
import uz.eldor.ai.domain.models.AppSettings
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.domain.models.Attachment
import uz.eldor.ai.domain.models.MessageRole
import uz.eldor.ai.domain.models.PendingConfirmation
import uz.eldor.ai.services.commands.CommandManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Yordamchining markaziy "miyasi". Barcha ekranlar va fon xizmati shu yagona nusxadan foydalanadi.
 *
 * Kirish (matn/ovoz) → Gemini (funksiya chaqiruvlari bilan) → buyruqlarni tekshirish va bajarish →
 * natijani Gemini'ga qaytarish → yakuniy javob → (ovozli bo'lsa) TTS → (uzluksiz rejimda) yana tinglash.
 */
@Singleton
class AssistantEngine @Inject constructor(
    private val gemini: GeminiClient,
    private val commands: CommandManager,
    private val conversations: ConversationRepository,
    private val memory: MemoryRepository,
    private val settings: SettingsRepository,
    private val stt: SpeechRecognizerManager,
    private val tts: TtsManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AssistantState.IDLE)
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    private val _level = MutableStateFlow(0f)
    /** Mikrofon ovoz darajasi 0..1 (to'lqin animatsiyasi uchun). */
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _partial = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partial.asStateFlow()

    private val _streaming = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streaming.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    /** Oxirgi xato yoki holat xabari (o'zbekcha). */
    val statusMessage: StateFlow<String?> = _status.asStateFlow()

    private val _conversationId = MutableStateFlow<Long?>(null)
    val conversationId: StateFlow<Long?> = _conversationId.asStateFlow()

    private val _confirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _confirmation.asStateFlow()
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    private var job: Job? = null
    private var lastRequest: Triple<String, List<Attachment>, Boolean>? = null

    val isBusy: Boolean get() = _state.value != AssistantState.IDLE && _state.value != AssistantState.ERROR

    fun newConversation() {
        stop()
        _conversationId.value = null
    }

    fun openConversation(id: Long) {
        if (_conversationId.value != id) stop()
        _conversationId.value = id
    }

    /** Matnli (yoki tanib olingan ovozli) so'rov yuborish. */
    fun send(text: String, attachments: List<Attachment> = emptyList(), fromVoice: Boolean = false, isRetry: Boolean = false): Job {
        cancelCurrent()
        val j = scope.launch { runGuarded { exchange(text.trim(), attachments, fromVoice, saveUserMessage = !isRetry) } }
        job = j
        return j
    }

    fun retryLast(): Job? = lastRequest?.let { (t, a, v) -> send(t, a, v, isRetry = true) }

    /** Mikrofonni yoqib bir marta tinglaydi va natijani yuboradi. */
    fun startListening(): Job {
        cancelCurrent()
        val j = scope.launch { runGuarded { listenAndRespond() } }
        job = j
        return j
    }

    /** Hamma narsani to'xtatish: javob generatsiyasi, nutq va tinglash. */
    fun stop() {
        cancelCurrent()
        _state.value = AssistantState.IDLE
    }

    /** Berilgan matnni ovoz chiqarib o'qish (suhbatdagi "Ovoz chiqarib o'qish" tugmasi). */
    fun speakText(text: String) {
        cancelCurrent()
        job = scope.launch {
            runGuarded {
                speak(text, settings.current())
                _state.value = AssistantState.IDLE
            }
        }
    }

    /** Faqat gapirishni to'xtatish (javob matni saqlanib qoladi). */
    fun interruptSpeech() {
        tts.stop()
    }

    fun answerConfirmation(allowed: Boolean) {
        confirmationDeferred?.complete(allowed)
    }

    fun clearStatus() {
        _status.value = null
    }

    private fun cancelCurrent() {
        job?.cancel()
        job = null
        tts.stop()
        confirmationDeferred?.complete(false)
        _confirmation.value = null
        _streaming.value = ""
        _partial.value = ""
        _level.value = 0f
    }

    private suspend fun runGuarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            _streaming.value = ""
            _level.value = 0f
            throw e
        }
    }

    /* ------------------------------ Ovoz ------------------------------ */

    private suspend fun listenOnce(languageTag: String): Pair<String?, SpeechEvent.Error?> {
        _state.value = AssistantState.LISTENING
        _partial.value = ""
        // Fon uyg'otish xizmati mikrofonni bo'shatishi uchun qisqa pauza.
        delay(250)
        var result: String? = null
        var error: SpeechEvent.Error? = null
        stt.listen(languageTag).collect { event ->
            when (event) {
                is SpeechEvent.Level -> _level.value = event.rms
                is SpeechEvent.Partial -> _partial.value = event.text
                is SpeechEvent.Final -> result = event.text
                is SpeechEvent.Error -> error = event
                SpeechEvent.Ready -> Unit
            }
        }
        _level.value = 0f
        return result to error
    }

    private suspend fun listenAndRespond() {
        val s = settings.current()
        _status.value = null
        val (text, error) = listenOnce(s.voiceLanguage.tag)
        if (text.isNullOrBlank()) {
            _partial.value = ""
            if (error != null && !SpeechRecognizerManager.isSilence(error.code)) {
                fail(error.message, speak = false)
            } else {
                _status.value = error?.message ?: Uz.Voice.ERR_NO_MATCH
                _state.value = AssistantState.IDLE
            }
            return
        }
        _partial.value = text
        exchange(text, emptyList(), fromVoice = true)
    }

    /** Matnni ovoz chiqarib o'qiydi. Ovoz chiqmasa, sababini holat xabarida ko'rsatadi (jim qolmaydi). */
    private suspend fun speak(text: String, s: AppSettings): Boolean {
        val clean = PromptBuilder.stripMarkdown(text)
        if (clean.isBlank()) return true
        val config = tts.configure(s.voiceLanguage.tag, s.ttsVoice, s.speechRate, s.pitch)
        when (config) {
            TtsConfig.NOT_READY -> { _status.value = Uz.Voice.TTS_NOT_INSTALLED; return false }
            TtsConfig.NO_VOICE -> { _status.value = Uz.Voice.TTS_NO_VOICE; return false }
            else -> Unit
        }
        _state.value = AssistantState.SPEAKING
        val ok = tts.speak(clean)
        if (!ok && _state.value == AssistantState.SPEAKING) _status.value = Uz.Voice.TTS_FAILED
        return ok
    }

    /* ------------------------------ Tasdiqlash ------------------------------ */

    private suspend fun confirm(title: String, text: String, byVoice: Boolean, s: AppSettings): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        confirmationDeferred = deferred
        _confirmation.value = PendingConfirmation(System.currentTimeMillis(), title, text)
        val previous = _state.value
        val voiceJob = if (byVoice) scope.launch {
            speak("$text Ha yoki yo'q deng.", s)
            val (answer, _) = listenOnce(s.voiceLanguage.tag)
            parseYesNo(answer)?.let { deferred.complete(it) }
        } else null
        return try {
            deferred.await()
        } finally {
            voiceJob?.cancel()
            tts.stop()
            _confirmation.value = null
            confirmationDeferred = null
            _state.value = previous
        }
    }

    /* ------------------------------ Asosiy oqim ------------------------------ */

    private suspend fun ensureConversation(firstText: String): Long {
        _conversationId.value?.let { if (conversations.exists(it)) return it }
        val title = firstText.lineSequence().firstOrNull()?.take(50)?.ifBlank { null } ?: Uz.Chat.NEW_CHAT
        return conversations.create(title).also { _conversationId.value = it }
    }

    private suspend fun exchange(
        text: String,
        attachments: List<Attachment>,
        fromVoice: Boolean,
        saveUserMessage: Boolean = true,
    ) {
        if (text.isBlank() && attachments.isEmpty()) {
            _state.value = AssistantState.IDLE
            return
        }
        lastRequest = Triple(text, attachments, fromVoice)
        _status.value = null
        val s = settings.current()
        val convId = ensureConversation(text.ifBlank { attachments.first().displayName })
        if (saveUserMessage) {
            conversations.addMessage(
                convId, MessageRole.USER, text,
                attachments.takeIf { it.isNotEmpty() }?.joinToString { it.displayName },
            )
        }

        if (!gemini.isConfigured()) {
            val local = LocalIntentParser.parse(text)
            if (local != null) runLocal(local, convId, fromVoice, s)
            else fail(Uz.Gemini.NO_KEY, convId = convId, speak = true)
            return
        }

        _state.value = AssistantState.THINKING
        try {
            val answer = askGemini(text, attachments, convId, fromVoice, s, userMessageSaved = saveUserMessage)
            conversations.addMessage(convId, MessageRole.ASSISTANT, answer)
            _streaming.value = ""
            if (s.speakResponses) {
                // Ovozli so'rovdan keyin mikrofon to'liq yopilishini kutamiz (aks holda ba'zi telefonlarda TTS jim qoladi).
                if (fromVoice) delay(400)
                speak(answer, s)
            }
            _state.value = AssistantState.IDLE
            if (fromVoice && s.continuousMode) {
                delay(300)
                listenAndRespond()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _streaming.value = ""
            val network = e is GeminiException && e.kind == GeminiErrorKind.NETWORK
            val local = if (network) LocalIntentParser.parse(text) else null
            if (local != null) runLocal(local, convId, fromVoice, s)
            else fail(GeminiClient.userMessage(e), convId = convId, speak = true)
        }
    }

    /** Gemini bilan ko'p bosqichli suhbat: funksiya chaqiruvlari tugaguncha davom etadi. */
    private suspend fun askGemini(
        text: String,
        attachments: List<Attachment>,
        convId: Long,
        fromVoice: Boolean,
        s: AppSettings,
        userMessageSaved: Boolean,
    ): String {
        val recent = conversations.recentMessages(convId, HISTORY_LIMIT + 1)
        val history = (if (userMessageSaved) recent.dropLast(1) else recent.dropLastWhile { it.role != MessageRole.USER.name }.dropLast(1))
            .filter { it.role == MessageRole.USER.name || it.role == MessageRole.ASSISTANT.name }
            .map { m ->
                Content(
                    role = if (m.role == MessageRole.USER.name) "user" else "model",
                    parts = listOf(Part(text = m.text.ifBlank { m.attachmentLabel ?: "…" })),
                )
            }
        val userParts = attachments.map { a ->
            Part(inlineData = InlineData(a.mimeType, Base64.encodeToString(a.bytes, Base64.NO_WRAP)))
        } + Part(text = text.ifBlank { Uz.Chat.DOC_PROMPT_DEFAULT })
        val contents = (history + Content("user", userParts)).toMutableList()
        val memories = if (s.useMemory) memory.latest(30) else emptyList()
        val system = Content(parts = listOf(Part(text = PromptBuilder.systemPrompt(s, memories, fromVoice))))
        val tools = listOf(Tool(functionDeclarations = commands.declarations))
        var lastCommandMessage: String? = null

        repeat(MAX_STEPS) {
            val request = GenerateContentRequest(
                contents = contents,
                systemInstruction = system,
                tools = tools,
                toolConfig = ToolConfig(FunctionCallingConfig("AUTO")),
            )
            val modelParts = mutableListOf<Part>()
            val textBuilder = StringBuilder()
            gemini.stream(s.model, request).collect { chunk ->
                if (chunk.promptFeedback?.blockReason != null) throw GeminiException(GeminiErrorKind.BLOCKED)
                val candidate = chunk.candidates?.firstOrNull() ?: return@collect
                if (candidate.finishReason == "SAFETY") throw GeminiException(GeminiErrorKind.BLOCKED)
                candidate.content?.parts.orEmpty().forEach { part ->
                    modelParts += part
                    if (part.text != null && part.thought != true) {
                        textBuilder.append(part.text)
                        _streaming.value = textBuilder.toString()
                        if (_state.value == AssistantState.THINKING) _state.value = AssistantState.SPEAKING
                    }
                }
            }
            val calls = modelParts.mapNotNull { it.functionCall }
            if (calls.isEmpty()) {
                val answer = textBuilder.toString().trim()
                return answer.ifBlank { lastCommandMessage ?: Uz.Gemini.UNKNOWN }
            }
            contents += Content("model", modelParts.filter { it.thought != true || it.thoughtSignature != null })
            _state.value = AssistantState.EXECUTING
            _streaming.value = ""
            val responses = calls.map { call ->
                val args = call.args ?: JsonObject(emptyMap())
                val result = commands.execute(call.name, args) { title, body -> confirm(title, body, fromVoice, s) }
                lastCommandMessage = result.message
                conversations.addMessage(
                    convId, MessageRole.COMMAND,
                    "${CommandManager.displayName(call.name)}: ${result.message}",
                )
                Part(functionResponse = FunctionResponse(name = call.name, response = result.toJson(), id = call.id))
            }
            contents += Content("user", responses)
            _state.value = AssistantState.THINKING
        }
        return lastCommandMessage ?: Uz.Errors.TOO_MANY_STEPS
    }

    private suspend fun runLocal(local: LocalIntent, convId: Long, fromVoice: Boolean, s: AppSettings) {
        _state.value = AssistantState.EXECUTING
        val result = commands.execute(local.function, local.args) { title, body -> confirm(title, body, fromVoice, s) }
        conversations.addMessage(convId, MessageRole.COMMAND, "${CommandManager.displayName(local.function)}: ${result.message}")
        conversations.addMessage(convId, MessageRole.ASSISTANT, result.message)
        if (s.speakResponses) {
            if (fromVoice) delay(400)
            speak(result.message, s)
        }
        _state.value = AssistantState.IDLE
    }

    private suspend fun fail(message: String, convId: Long? = null, speak: Boolean) {
        _status.value = message
        _state.value = AssistantState.ERROR
        convId?.let { conversations.addMessage(it, MessageRole.ERROR, message) }
        if (speak) {
            val s = settings.current()
            if (s.speakResponses) speak(message, s)
            _status.value = message
            _state.value = AssistantState.ERROR
        }
        delay(2500)
        if (_state.value == AssistantState.ERROR) _state.value = AssistantState.IDLE
    }

    companion object {
        private const val HISTORY_LIMIT = 20
        private const val MAX_STEPS = 6

        private val YES = Regex("\\b(ha|xa|haa|albatta|mayli|tasdiqlayman|roziman|yes|yeah|да|конечно|ok|okay)\\b")
        private val NO = Regex("(yo'q|yoq|yo‘q|yo`q|kerak emas|bekor|\\bno\\b|нет|не надо)")

        fun parseYesNo(answer: String?): Boolean? {
            val a = answer?.lowercase()?.trim() ?: return null
            if (NO.containsMatchIn(a)) return false
            if (YES.containsMatchIn(a)) return true
            return null
        }
    }
}
