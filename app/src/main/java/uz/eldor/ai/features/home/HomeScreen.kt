package uz.eldor.ai.features.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.AiOrb
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.core.designsystem.SectionHeader
import uz.eldor.ai.core.designsystem.StatusChip
import uz.eldor.ai.core.designsystem.VoiceWaveform
import uz.eldor.ai.core.designsystem.color
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.features.assistant.AssistantViewModel
import uz.eldor.ai.features.assistant.rememberIsOnline
import uz.eldor.ai.features.assistant.rememberMicAction
import uz.eldor.ai.features.assistant.rememberPhotoCapture
import java.time.LocalTime

private data class QuickAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

@Composable
fun HomeScreen(
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenGemini: () -> Unit,
    vm: AssistantViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    val partial by vm.partial.collectAsStateWithLifecycle()
    val streaming by vm.streaming.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val lastAnswer by vm.lastAnswer.collectAsStateWithLifecycle()
    val configured by vm.isConfigured.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val recent by vm.recentConversations.collectAsStateWithLifecycle()
    val recording by vm.recording.collectAsStateWithLifecycle()
    val online = rememberIsOnline()
    var input by rememberSaveable { mutableStateOf("") }

    val micAction = rememberMicAction { vm.toggleMic() }
    val voiceNoteAction = rememberMicAction { vm.toggleVoiceNote() }
    val capture = rememberPhotoCapture { att ->
        vm.send(Uz.Chat.IMAGE_PROMPT_DEFAULT, listOf(att))
        onOpenChat()
    }

    fun submit(text: String) {
        if (text.isBlank()) return
        vm.send(text)
        input = ""
    }

    val actions = listOf(
        QuickAction(Icons.Filled.Alarm, Uz.Home.QA_ALARM) { submit(Uz.Home.QA_ALARM_PROMPT) },
        QuickAction(Icons.Filled.Today, Uz.Home.QA_TODAY) { submit(Uz.Home.QA_TODAY_PROMPT) },
        QuickAction(Icons.Filled.WbSunny, Uz.Home.QA_WEATHER) { submit(Uz.Home.QA_WEATHER_PROMPT) },
        QuickAction(Icons.Filled.Translate, Uz.Home.QA_TRANSLATE) { input = Uz.Home.QA_TRANSLATE_PROMPT },
        QuickAction(Icons.Filled.CameraAlt, Uz.Home.QA_CAMERA) { capture() },
        QuickAction(Icons.Filled.CurrencyExchange, Uz.Home.QA_CURRENCY) { submit(Uz.Home.QA_CURRENCY_PROMPT) },
        QuickAction(Icons.Filled.FlashlightOn, Uz.Home.QA_FLASHLIGHT) { submit(Uz.Home.QA_FLASHLIGHT_PROMPT) },
        QuickAction(Icons.Filled.RecordVoiceOver, if (recording) Uz.Common.STOP else Uz.Home.QA_VOICE_NOTE) { voiceNoteAction() },
    )

    val greeting = when (LocalTime.now().hour) {
        in 5..10 -> Uz.Home.GREETING_MORNING
        in 11..17 -> Uz.Home.GREETING_DAY
        else -> Uz.Home.GREETING_EVENING
    } + if (settings.userName.isNotBlank()) ", ${settings.userName}" else ""

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Sarlavha: logotip, nom, holat, sozlamalar
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AiOrb(AssistantState.IDLE, 0f, Modifier.size(40.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    Uz.APP_NAME, color = EldorColors.Gold, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 4.sp, fontSize = 18.sp,
                )
                Text(greeting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = Uz.Nav.SETTINGS) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(
                if (online) Uz.State.ONLINE else Uz.State.OFFLINE,
                if (online) EldorColors.Success else EldorColors.Error,
            )
            StatusChip(state.label, state.color())
        }

        // Markaziy orb
        Box(Modifier.padding(top = 16.dp).size(250.dp).clickable { micAction() }, contentAlignment = Alignment.Center) {
            AiOrb(state, level, Modifier.fillMaxSize())
        }

        // Transkripsiya / javob
        val shown = when {
            state == AssistantState.LISTENING -> partial.ifBlank { Uz.Voice.LISTEN_HINT }
            streaming.isNotBlank() -> streaming
            status != null -> status!!
            state == AssistantState.IDLE && lastAnswer != null -> lastAnswer!!.text
            else -> Uz.Home.TAP_TO_SPEAK
        }
        Text(
            shown,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).animateContentSize().clickable { if (lastAnswer != null) onOpenChat() },
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            color = if (status != null && state != AssistantState.LISTENING) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )

        VoiceWaveform(
            level = level,
            active = state == AssistantState.LISTENING || state == AssistantState.SPEAKING,
            color = state.color(),
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(vertical = 8.dp),
        )

        // Mikrofon tugmasi
        val busy = state != AssistantState.IDLE && state != AssistantState.ERROR
        Surface(
            onClick = { micAction() },
            shape = CircleShape,
            color = if (busy) EldorColors.Error.copy(alpha = 0.9f) else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
            shadowElevation = 8.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (busy) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (busy) Uz.Common.STOP else Uz.Nav.VOICE,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        TextButton(onClick = onOpenVoice) { Text(Uz.Nav.VOICE) }

        // Matn kiritish
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(Uz.Home.INPUT_HINT) },
            shape = RoundedCornerShape(28.dp),
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit(input) }),
            trailingIcon = {
                IconButton(onClick = { submit(input) }, enabled = input.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = Uz.Common.SEND, tint = MaterialTheme.colorScheme.primary)
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
            ),
        )

        AnimatedVisibility(!configured) {
            GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp), onClick = onOpenGemini, accent = EldorColors.Gold) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = EldorColors.Gold)
                    Spacer(Modifier.width(10.dp))
                    Text(Uz.Home.SETUP_KEY_TITLE, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(Uz.Home.SETUP_KEY_TEXT, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Tezkor amallar
        SectionHeader(Uz.Home.QUICK_ACTIONS, Modifier.fillMaxWidth())
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(actions) { a ->
                Surface(
                    onClick = a.onClick,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier.width(104.dp).height(96.dp),
                ) {
                    Column(
                        Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            Modifier.size(38.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(a.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        Spacer(Modifier.height(6.dp))
                        Text(a.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }

        // Suhbatlar yorlig'i
        SectionHeader(Uz.Home.CONVERSATIONS, Modifier.fillMaxWidth())
        GlassCard(Modifier.fillMaxWidth()) {
            if (recent.isEmpty()) {
                Text(Uz.History.EMPTY, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            recent.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.openConversation(c.id); onOpenChat() }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(c.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(TimeUtils.formatFriendly(c.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onOpenHistory) { Text(Uz.History.TITLE) }
                TextButton(onClick = { vm.newChat(); onOpenChat() }) { Text(Uz.Chat.NEW_CHAT) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.background(Color.Transparent).height(8.dp))
    }
}
