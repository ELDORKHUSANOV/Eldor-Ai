package uz.eldor.ai.features.gemini

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.ConfirmDialog
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.SectionHeader
import uz.eldor.ai.core.designsystem.StatusChip
import uz.eldor.ai.core.network.gemini.GeminiClient
import uz.eldor.ai.core.security.SecureCredentialStore
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.domain.models.AppSettings
import javax.inject.Inject

enum class ConnectionStatus { NOT_TESTED, TESTING, OK, FAILED }

data class GeminiUiState(
    val status: ConnectionStatus = ConnectionStatus.NOT_TESTED,
    val message: String = Uz.Gemini.NOT_TESTED,
)

@HiltViewModel
class GeminiSettingsViewModel @Inject constructor(
    private val credentials: SecureCredentialStore,
    private val gemini: GeminiClient,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {
    val hasKey: StateFlow<Boolean> = credentials.hasGeminiKey
    val settings: StateFlow<AppSettings> = settingsRepo.settings

    private val _ui = MutableStateFlow(GeminiUiState())
    val ui: StateFlow<GeminiUiState> = _ui.asStateFlow()

    private fun message(text: String, status: ConnectionStatus = ConnectionStatus.NOT_TESTED) {
        _ui.value = GeminiUiState(status, text)
    }

    /** Kalitni saqlaydi; format tekshiruvi yumshoq (faqat ogohlantirish). */
    fun saveKey(raw: String) {
        val key = raw.trim()
        if (key.isEmpty()) return message(Uz.Gemini.KEY_EMPTY, ConnectionStatus.FAILED)
        if (key.any { it.isWhitespace() } || key.length < 20) return message(Uz.Gemini.KEY_FORMAT, ConnectionStatus.FAILED)
        credentials.saveGeminiKey(key)
        message(Uz.Gemini.KEY_SAVED + if (!key.startsWith("AIza")) " " + Uz.Gemini.KEY_FORMAT else "")
        test()
    }

    fun deleteKey() {
        credentials.deleteGeminiKey()
        message(Uz.Gemini.KEY_DELETED)
    }

    fun test() {
        _ui.value = GeminiUiState(ConnectionStatus.TESTING, Uz.Gemini.TESTING)
        viewModelScope.launch {
            try {
                val models = gemini.listModels()
                if (models.isNotEmpty()) {
                    settingsRepo.setAvailableModels(models)
                    val current = settingsRepo.current().model
                    if (current !in models) {
                        settingsRepo.setModel(models.firstOrNull { it == AppSettings.DEFAULT_MODEL } ?: models.first())
                    }
                }
                message(Uz.Gemini.SUCCESS, ConnectionStatus.OK)
            } catch (e: Exception) {
                message(GeminiClient.userMessage(e), ConnectionStatus.FAILED)
            }
        }
    }

    fun selectModel(model: String) = viewModelScope.launch { settingsRepo.setModel(model) }

    fun saveProxy(url: String) {
        val u = url.trim()
        if (u.isNotEmpty() && !u.startsWith("https://")) return message(Uz.Gemini.PROXY_INVALID, ConnectionStatus.FAILED)
        viewModelScope.launch {
            settingsRepo.setProxyUrl(u)
            message(Uz.Gemini.PROXY_SAVED)
        }
    }
}

@Composable
fun GeminiSettingsScreen(onBack: () -> Unit, vm: GeminiSettingsViewModel = hiltViewModel()) {
    val hasKey by vm.hasKey.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var keyInput by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var proxy by remember(settings.proxyUrl) { mutableStateOf(settings.proxyUrl) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.Gemini.TITLE, onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Uz.Gemini.STATUS, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (ui.status == ConnectionStatus.TESTING) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(8.dp))
                StatusChip(
                    if (hasKey) Uz.Gemini.KEY_STORED else Uz.Gemini.KEY_NOT_STORED,
                    if (hasKey) EldorColors.Success else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    ui.message,
                    color = when (ui.status) {
                        ConnectionStatus.OK -> EldorColors.Success
                        ConnectionStatus.FAILED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text(Uz.Gemini.KEY_LABEL) },
                placeholder = { Text(Uz.Gemini.KEY_HINT) },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.saveKey(keyInput); keyInput = "" },
                enabled = keyInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(Uz.Gemini.SAVE_KEY) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.test() },
                    enabled = (hasKey || settings.proxyUrl.isNotBlank()) && ui.status != ConnectionStatus.TESTING,
                    modifier = Modifier.weight(1f),
                ) { Text(Uz.Gemini.TEST) }
                OutlinedButton(onClick = { confirmDelete = true }, enabled = hasKey, modifier = Modifier.weight(1f)) {
                    Text(Uz.Gemini.DELETE_KEY, color = if (hasKey) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Uz.Gemini.AI_STUDIO_URL))) }
            }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(Uz.Gemini.GET_KEY)
            }

            SectionHeader(Uz.Gemini.MODEL)
            GlassCard(Modifier.fillMaxWidth()) {
                settings.availableModels.forEach { m ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = settings.model == m, onClick = { vm.selectModel(m) })
                        Text(m, modifier = Modifier.weight(1f))
                    }
                }
                Text(Uz.Gemini.MODEL_HINT, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            GlassCard(Modifier.fillMaxWidth(), accent = EldorColors.Gold) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = EldorColors.Gold)
                    Spacer(Modifier.width(8.dp))
                    Text(Uz.Gemini.SECURITY_WARNING_TITLE, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(Uz.Gemini.SECURITY_WARNING, style = MaterialTheme.typography.bodyMedium)
            }

            SectionHeader(Uz.Gemini.PROXY_TITLE)
            Text(Uz.Gemini.PROXY_HELP, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = proxy, onValueChange = { proxy = it }, singleLine = true,
                label = { Text(Uz.Gemini.PROXY_LABEL) }, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            OutlinedButton(onClick = { vm.saveProxy(proxy) }, modifier = Modifier.fillMaxWidth()) { Text(Uz.Common.SAVE) }
            Spacer(Modifier.height(32.dp))
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            Uz.Gemini.DELETE_KEY, Uz.Common.ARE_YOU_SURE, confirmLabel = Uz.Common.DELETE, destructive = true,
            onConfirm = { vm.deleteKey(); confirmDelete = false }, onDismiss = { confirmDelete = false },
        )
    }
}
