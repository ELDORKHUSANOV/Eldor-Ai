package uz.eldor.ai.features.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import uz.eldor.ai.core.ai.AssistantEngine
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.ClickRow
import uz.eldor.ai.core.designsystem.ConfirmDialog
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.SectionHeader
import uz.eldor.ai.core.designsystem.SwitchRow
import uz.eldor.ai.core.security.SecureCredentialStore
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.data.repositories.AlarmRepository
import uz.eldor.ai.data.repositories.ConversationRepository
import uz.eldor.ai.data.repositories.MemoryRepository
import uz.eldor.ai.data.repositories.TaskRepository
import uz.eldor.ai.domain.models.AppSettings
import uz.eldor.ai.domain.models.ThemeMode
import uz.eldor.ai.features.tasks.EnumDropdown
import uz.eldor.ai.services.notifications.NotificationStore
import uz.eldor.ai.services.wakeword.WakeWordService
import uz.eldor.ai.services.work.DailyDigestWorker
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val engine: AssistantEngine,
    private val credentials: SecureCredentialStore,
    private val conversations: ConversationRepository,
    private val tasks: TaskRepository,
    private val alarms: AlarmRepository,
    private val memory: MemoryRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings> = repo.settings

    fun setTheme(t: ThemeMode) = viewModelScope.launch { repo.setTheme(t) }
    fun setSaveHistory(v: Boolean) = viewModelScope.launch { repo.setSaveHistory(v) }
    fun setUseMemory(v: Boolean) = viewModelScope.launch { repo.setUseMemory(v) }
    fun setUserName(v: String) = viewModelScope.launch { repo.setUserName(v) }

    fun setDailyDigest(context: Context, v: Boolean) = viewModelScope.launch {
        repo.setDailyDigest(v)
        if (v) DailyDigestWorker.schedule(context) else DailyDigestWorker.cancel(context)
    }

    /** Barcha shaxsiy ma'lumotlarni o'chiradi (suhbatlar, vazifalar, budilniklar, xotira, kalit, sozlamalar). */
    fun clearAll(context: Context, done: () -> Unit) = viewModelScope.launch {
        engine.newConversation()
        WakeWordService.stop(context)
        DailyDigestWorker.cancel(context)
        conversations.deleteAll()
        tasks.deleteAll()
        alarms.deleteAll()
        memory.deleteAll()
        memory.clearUsage()
        credentials.deleteGeminiKey()
        NotificationStore.clear()
        repo.clear()
        done()
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenGemini: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenAbout: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var name by remember(s.userName) { mutableStateOf(s.userName) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.Settings.TITLE, onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionHeader(Uz.Settings.SECTION_AI)
            GlassCard(Modifier.fillMaxWidth()) {
                ClickRow(Uz.Nav.GEMINI, s.model, Icons.Filled.Key, onClick = onOpenGemini)
                ClickRow(Uz.Nav.MEMORY, icon = Icons.Filled.Psychology, onClick = onOpenMemory)
                SwitchRow(Uz.Settings.USE_MEMORY, Uz.Settings.USE_MEMORY_HELP, s.useMemory) { vm.setUseMemory(it) }
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(Uz.Settings.USER_NAME) }, placeholder = { Text(Uz.Settings.USER_NAME_HINT) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (name != s.userName) {
                    OutlinedButton(onClick = { vm.setUserName(name) }, modifier = Modifier.padding(top = 6.dp)) { Text(Uz.Common.SAVE) }
                }
            }

            SectionHeader(Uz.Settings.SECTION_VOICE)
            GlassCard(Modifier.fillMaxWidth()) {
                ClickRow(Uz.Nav.VOICE_SETTINGS, s.voiceLanguage.label, Icons.Filled.RecordVoiceOver, onClick = onOpenVoice)
                ClickRow(Uz.Nav.PERMISSIONS, icon = Icons.Filled.Shield, onClick = onOpenPermissions)
            }

            SectionHeader(Uz.Settings.SECTION_APPEARANCE)
            EnumDropdown(Uz.Settings.THEME, ThemeMode.entries.toList(), s.theme, { it.label }) { vm.setTheme(it) }

            SectionHeader(Uz.Settings.SECTION_PRIVACY)
            GlassCard(Modifier.fillMaxWidth()) {
                SwitchRow(Uz.Settings.SAVE_HISTORY, Uz.Settings.SAVE_HISTORY_HELP, s.saveHistory) { vm.setSaveHistory(it) }
                SwitchRow(Uz.Settings.DAILY_DIGEST, Uz.Settings.DAILY_DIGEST_HELP, s.dailyDigest) { vm.setDailyDigest(context, it) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(Uz.Settings.CLEAR_ALL_DATA, color = MaterialTheme.colorScheme.error)
                }
            }

            SectionHeader(Uz.Settings.SECTION_OTHER)
            GlassCard(Modifier.fillMaxWidth()) {
                ClickRow(Uz.Nav.ABOUT, icon = Icons.Filled.Info, onClick = onOpenAbout)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            Uz.Settings.CLEAR_ALL_DATA, Uz.Settings.CLEAR_ALL_DATA_CONFIRM, confirmLabel = Uz.Common.DELETE, destructive = true,
            onConfirm = {
                confirmClear = false
                vm.clearAll(context) { Toast.makeText(context, Uz.Settings.DATA_CLEARED, Toast.LENGTH_SHORT).show() }
            },
            onDismiss = { confirmClear = false },
        )
    }
}
