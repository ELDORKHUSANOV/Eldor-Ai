package uz.eldor.ai.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import uz.eldor.ai.domain.models.AppSettings
import uz.eldor.ai.domain.models.ThemeMode
import uz.eldor.ai.domain.models.VoiceLanguage
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "eldor_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val store = context.settingsStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsFlow: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            model = p[MODEL] ?: AppSettings.DEFAULT_MODEL,
            voiceLanguage = VoiceLanguage.from(p[VOICE_LANG]),
            ttsVoice = p[TTS_VOICE] ?: "",
            speechRate = p[SPEECH_RATE] ?: 1.0f,
            pitch = p[PITCH] ?: 1.0f,
            speakResponses = p[SPEAK_RESPONSES] ?: true,
            continuousMode = p[CONTINUOUS] ?: false,
            wakeWordEnabled = p[WAKE_ENABLED] ?: false,
            wakeWord = p[WAKE_WORD]?.takeIf { it.isNotBlank() } ?: AppSettings().wakeWord,
            theme = ThemeMode.from(p[THEME]),
            proxyUrl = p[PROXY_URL] ?: "",
            saveHistory = p[SAVE_HISTORY] ?: true,
            useMemory = p[USE_MEMORY] ?: true,
            dailyDigest = p[DAILY_DIGEST] ?: false,
            userName = p[USER_NAME] ?: "",
            availableModels = p[MODELS]?.split(',')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
                ?: AppSettings.DEFAULT_MODELS,
        )
    }

    val settings: StateFlow<AppSettings> = settingsFlow.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    suspend fun current(): AppSettings = settingsFlow.first()

    suspend fun setModel(value: String) = store.edit { it[MODEL] = value }
    suspend fun setAvailableModels(models: List<String>) = store.edit { it[MODELS] = models.joinToString(",") }
    suspend fun setVoiceLanguage(value: VoiceLanguage) = store.edit { it[VOICE_LANG] = value.tag }
    suspend fun setTtsVoice(value: String) = store.edit { it[TTS_VOICE] = value }
    suspend fun setSpeechRate(value: Float) = store.edit { it[SPEECH_RATE] = value.coerceIn(0.5f, 2.0f) }
    suspend fun setPitch(value: Float) = store.edit { it[PITCH] = value.coerceIn(0.5f, 2.0f) }
    suspend fun setSpeakResponses(value: Boolean) = store.edit { it[SPEAK_RESPONSES] = value }
    suspend fun setContinuousMode(value: Boolean) = store.edit { it[CONTINUOUS] = value }
    suspend fun setWakeWordEnabled(value: Boolean) = store.edit { it[WAKE_ENABLED] = value }
    suspend fun setWakeWord(value: String) = store.edit { it[WAKE_WORD] = value.trim() }
    suspend fun setTheme(value: ThemeMode) = store.edit { it[THEME] = value.name }
    suspend fun setProxyUrl(value: String) = store.edit { it[PROXY_URL] = value.trim() }
    suspend fun setSaveHistory(value: Boolean) = store.edit { it[SAVE_HISTORY] = value }
    suspend fun setUseMemory(value: Boolean) = store.edit { it[USE_MEMORY] = value }
    suspend fun setDailyDigest(value: Boolean) = store.edit { it[DAILY_DIGEST] = value }
    suspend fun setUserName(value: String) = store.edit { it[USER_NAME] = value.trim() }

    suspend fun clear() = store.edit { it.clear() }

    private companion object {
        val MODEL = stringPreferencesKey("model")
        val MODELS = stringPreferencesKey("available_models")
        val VOICE_LANG = stringPreferencesKey("voice_language")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("pitch")
        val SPEAK_RESPONSES = booleanPreferencesKey("speak_responses")
        val CONTINUOUS = booleanPreferencesKey("continuous_mode")
        val WAKE_ENABLED = booleanPreferencesKey("wake_enabled")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val THEME = stringPreferencesKey("theme")
        val PROXY_URL = stringPreferencesKey("proxy_url")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val USE_MEMORY = booleanPreferencesKey("use_memory")
        val DAILY_DIGEST = booleanPreferencesKey("daily_digest")
        val USER_NAME = stringPreferencesKey("user_name")
    }
}
