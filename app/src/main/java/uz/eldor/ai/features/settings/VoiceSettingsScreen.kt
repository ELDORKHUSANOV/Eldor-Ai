package uz.eldor.ai.features.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.SectionHeader
import uz.eldor.ai.core.designsystem.StatusChip
import uz.eldor.ai.core.designsystem.SwitchRow
import uz.eldor.ai.core.voice.SpeechRecognizerManager
import uz.eldor.ai.core.voice.TtsConfig
import uz.eldor.ai.core.voice.TtsManager
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.domain.models.AppSettings
import uz.eldor.ai.domain.models.VoiceLanguage
import uz.eldor.ai.features.assistant.rememberMicAction
import uz.eldor.ai.features.tasks.EnumDropdown
import uz.eldor.ai.services.wakeword.WakeWordService
import javax.inject.Inject

data class VoiceOption(val name: String, val label: String)

@HiltViewModel
class VoiceSettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val tts: TtsManager,
    private val stt: SpeechRecognizerManager,
) : ViewModel() {
    val settings: StateFlow<AppSettings> = repo.settings
    private val _voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val voices: StateFlow<List<VoiceOption>> = _voices.asStateFlow()
    private val _uzbekTts = MutableStateFlow<Boolean?>(null)
    val uzbekTts: StateFlow<Boolean?> = _uzbekTts.asStateFlow()
    val sttAvailable: Boolean get() = stt.isAvailable()

    init {
        viewModelScope.launch {
            _uzbekTts.value = tts.isUzbekAvailable()
            _voices.value = listOf(VoiceOption("", Uz.Voice.TTS_DEFAULT)) + tts.voices().map { v ->
                val lang = v.locale.displayName
                VoiceOption(v.name, "$lang — ${v.name.substringAfterLast('#').take(28)}")
            }
        }
    }

    fun setLanguage(v: VoiceLanguage) = viewModelScope.launch { repo.setVoiceLanguage(v) }
    fun setVoice(name: String) = viewModelScope.launch { repo.setTtsVoice(name) }
    fun setRate(v: Float) = viewModelScope.launch { repo.setSpeechRate(v) }
    fun setPitch(v: Float) = viewModelScope.launch { repo.setPitch(v) }
    fun setSpeak(v: Boolean) = viewModelScope.launch { repo.setSpeakResponses(v) }
    fun setContinuous(v: Boolean) = viewModelScope.launch { repo.setContinuousMode(v) }
    fun setWakeWord(v: String) = viewModelScope.launch { repo.setWakeWord(v) }

    fun setWakeEnabled(context: Context, enabled: Boolean) = viewModelScope.launch {
        repo.setWakeWordEnabled(enabled)
        if (enabled) WakeWordService.start(context) else WakeWordService.stop(context)
    }

    private val _testResult = MutableStateFlow<String?>(null)
    val testResult: StateFlow<String?> = _testResult.asStateFlow()

    fun consumeTestResult() {
        _testResult.value = null
    }

    /** Ovozni sinaydi va natijani (ishladi / nima uchun ishlamadi) foydalanuvchiga qaytaradi. */
    fun testVoice() = viewModelScope.launch {
        val s = repo.current()
        val config = tts.configure(s.voiceLanguage.tag, s.ttsVoice, s.speechRate, s.pitch)
        _testResult.value = when (config) {
            TtsConfig.NOT_READY -> Uz.Voice.TTS_NOT_INSTALLED
            TtsConfig.NO_VOICE -> Uz.Voice.TTS_NO_VOICE
            else -> {
                val ok = tts.speak(Uz.Voice.TEST_PHRASE)
                when {
                    !ok -> Uz.Voice.TTS_FAILED
                    config == TtsConfig.FALLBACK -> Uz.Voice.TTS_FALLBACK
                    else -> Uz.Voice.TTS_TEST_OK
                }
            }
        }
    }
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

@SuppressLint("BatteryLife")
fun batteryOptimizationIntent(context: Context): Intent =
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))

@Composable
fun VoiceSettingsScreen(onBack: () -> Unit, vm: VoiceSettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val voices by vm.voices.collectAsStateWithLifecycle()
    val uzbek by vm.uzbekTts.collectAsStateWithLifecycle()
    val testResult by vm.testResult.collectAsStateWithLifecycle()
    val wakeRunning by WakeWordService.running.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var batteryOk by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var wakeText by remember(s.wakeWord) { mutableStateOf(s.wakeWord) }
    var rate by remember(s.speechRate) { mutableStateOf(s.speechRate) }
    var pitch by remember(s.pitch) { mutableStateOf(s.pitch) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { batteryOk = isIgnoringBatteryOptimizations(context) }
    val enableWake = rememberMicAction { vm.setWakeEnabled(context, true) }

    // Sozlama yoqilgan, lekin xizmat to'xtab qolgan bo'lsa (masalan, qayta yuklashdan keyin) — qayta ishga tushirish.
    LaunchedEffect(s.wakeWordEnabled) {
        if (s.wakeWordEnabled && !wakeRunning) runCatching { WakeWordService.start(context) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.Voice.TITLE, onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!vm.sttAvailable) {
                Text(Uz.Voice.STT_UNAVAILABLE, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            }
            SectionHeader(Uz.Voice.LANGUAGE)
            EnumDropdown(Uz.Voice.LANGUAGE, VoiceLanguage.entries.toList(), s.voiceLanguage, { it.label }) { vm.setLanguage(it) }

            SectionHeader(Uz.Voice.TTS_VOICE)
            uzbek?.let { ok ->
                Text(
                    if (ok) Uz.Voice.TTS_UZ_OK else Uz.Voice.TTS_UZ_MISSING,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ok) EldorColors.Success else EldorColors.Gold,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (voices.isNotEmpty()) {
                val selected = voices.firstOrNull { it.name == s.ttsVoice } ?: voices.first()
                EnumDropdown(Uz.Voice.TTS_VOICE, voices, selected, { it.label }) { vm.setVoice(it.name) }
            }
            Text("${Uz.Voice.SPEED}: ${"%.1f".format(rate)}x", modifier = Modifier.padding(top = 12.dp))
            Slider(value = rate, onValueChange = { rate = it }, onValueChangeFinished = { vm.setRate(rate) }, valueRange = 0.5f..2f, steps = 14)
            Text("${Uz.Voice.PITCH}: ${"%.1f".format(pitch)}")
            Slider(value = pitch, onValueChange = { pitch = it }, onValueChangeFinished = { vm.setPitch(pitch) }, valueRange = 0.5f..2f, steps = 14)
            OutlinedButton(onClick = { vm.testVoice() }, modifier = Modifier.fillMaxWidth()) { Text(Uz.Voice.TEST_VOICE) }
            testResult?.let { msg ->
                Text(
                    msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (msg == Uz.Voice.TTS_TEST_OK) EldorColors.Success else EldorColors.Gold,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            SwitchRow(Uz.Voice.SPEAK_RESPONSES, Uz.Voice.SPEAK_RESPONSES_HELP, s.speakResponses) { vm.setSpeak(it) }
            SwitchRow(Uz.Voice.CONTINUOUS, Uz.Voice.CONTINUOUS_HELP, s.continuousMode) { vm.setContinuous(it) }

            SectionHeader(Uz.Voice.WAKE_WORD)
            GlassCard(Modifier.fillMaxWidth()) {
                StatusChip(
                    if (wakeRunning) Uz.Voice.WAKE_ACTIVE else Uz.Voice.WAKE_INACTIVE,
                    if (wakeRunning) EldorColors.Success else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SwitchRow(Uz.Voice.WAKE_WORD_ENABLE, checked = s.wakeWordEnabled) { on ->
                    if (on) enableWake() else vm.setWakeEnabled(context, false)
                }
                OutlinedTextField(
                    value = wakeText, onValueChange = { wakeText = it }, singleLine = true,
                    label = { Text(Uz.Voice.WAKE_WORD_LABEL) }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { vm.setWakeWord(wakeText) }, enabled = wakeText.isNotBlank() && wakeText != s.wakeWord) {
                    Text(Uz.Common.SAVE)
                }
                Spacer(Modifier.height(8.dp))
                Text(Uz.Voice.WAKE_WORD_HELP, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionHeader(Uz.Voice.BATTERY)
            GlassCard(Modifier.fillMaxWidth()) {
                Row {
                    StatusChip(
                        if (batteryOk) Uz.Voice.BATTERY_IGNORED else Uz.Voice.BATTERY_OPTIMIZED,
                        if (batteryOk) EldorColors.Success else EldorColors.Gold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(Uz.Voice.BATTERY_HELP, style = MaterialTheme.typography.bodyMedium)
                if (!batteryOk) {
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(batteryOptimizationIntent(context)) }
                                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text(Uz.Voice.BATTERY_OPEN) }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
