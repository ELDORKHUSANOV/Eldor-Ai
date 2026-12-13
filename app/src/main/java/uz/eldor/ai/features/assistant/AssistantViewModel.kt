package uz.eldor.ai.features.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uz.eldor.ai.core.ai.AssistantEngine
import uz.eldor.ai.core.database.ConversationSummary
import uz.eldor.ai.core.database.MessageEntity
import uz.eldor.ai.core.security.SecureCredentialStore
import uz.eldor.ai.core.voice.VoiceNoteRecorder
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.data.repositories.ConversationRepository
import uz.eldor.ai.domain.models.AppSettings
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.domain.models.Attachment
import uz.eldor.ai.core.common.Uz
import javax.inject.Inject

/** Bosh sahifa, suhbat va ovozli yordamchi ekranlari uchun umumiy ViewModel (yagona AssistantEngine ustida). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AssistantViewModel @Inject constructor(
    val engine: AssistantEngine,
    private val conversations: ConversationRepository,
    private val credentials: SecureCredentialStore,
    private val recorder: VoiceNoteRecorder,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val state: StateFlow<AssistantState> = engine.state
    val level: StateFlow<Float> = engine.level
    val partial: StateFlow<String> = engine.partialTranscript
    val streaming: StateFlow<String> = engine.streamingText
    val status: StateFlow<String?> = engine.statusMessage
    val conversationId: StateFlow<Long?> = engine.conversationId
    val settings: StateFlow<AppSettings> = settingsRepository.settings

    val isConfigured: StateFlow<Boolean> = combine(credentials.hasGeminiKey, settingsRepository.settings) { key, s ->
        key || s.proxyUrl.isNotBlank()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, credentials.hasGeminiKey.value)

    val messages: StateFlow<List<MessageEntity>> = engine.conversationId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else conversations.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lastAnswer: StateFlow<MessageEntity?> = conversations.observeLastAssistantMessage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val recentConversations: StateFlow<List<ConversationSummary>> = conversations.observeSummaries()
        .map { it.take(3) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _recording = kotlinx.coroutines.flow.MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording

    fun send(text: String, attachments: List<Attachment> = emptyList()) {
        if (text.isBlank() && attachments.isEmpty()) return
        engine.send(text, attachments)
    }

    fun toggleMic() {
        when (engine.state.value) {
            AssistantState.LISTENING, AssistantState.SPEAKING, AssistantState.THINKING, AssistantState.EXECUTING -> engine.stop()
            else -> engine.startListening()
        }
    }

    fun startListening() = engine.startListening()
    fun stop() = engine.stop()
    fun interrupt() = engine.interruptSpeech()
    fun speak(text: String) = engine.speakText(text)
    fun retry() = engine.retryLast()
    fun newChat() = engine.newConversation()
    fun openConversation(id: Long) = engine.openConversation(id)
    fun clearStatus() = engine.clearStatus()

    fun setContinuous(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setContinuousMode(enabled) }
    }

    fun deleteCurrentConversation() {
        val id = engine.conversationId.value ?: return
        engine.newConversation()
        viewModelScope.launch { conversations.delete(id) }
    }

    /** Ovozli qayd: birinchi bosishda yozish, ikkinchisida to'xtatib Gemini orqali matnga aylantirish. */
    fun toggleVoiceNote(): Boolean {
        return if (recorder.isRecording) {
            _recording.value = false
            val bytes = recorder.stop()
            if (bytes != null && bytes.isNotEmpty()) {
                engine.send(Uz.Chat.VOICE_NOTE_PROMPT, listOf(Attachment("audio/aac", bytes, "ovozli_qayd.aac")))
            }
            true
        } else {
            val ok = recorder.start()
            _recording.value = ok
            ok
        }
    }

    override fun onCleared() {
        if (recorder.isRecording) recorder.stop()
        _recording.value = false
        super.onCleared()
    }
}
