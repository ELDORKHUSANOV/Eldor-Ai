package uz.eldor.ai.features.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.AiOrb
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.MarkdownText
import uz.eldor.ai.core.designsystem.StatusChip
import uz.eldor.ai.core.designsystem.VoiceWaveform
import uz.eldor.ai.core.designsystem.color
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.services.wakeword.WakeWordService

/** To'liq ekranli ovozli yordamchi rejimi (JARVIS uslubi). */
@Composable
fun VoiceAssistantScreen(
    onBack: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    autoStart: Boolean = false,
    vm: AssistantViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    val partial by vm.partial.collectAsStateWithLifecycle()
    val streaming by vm.streaming.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val lastAnswer by vm.lastAnswer.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val wakeRunning by WakeWordService.running.collectAsStateWithLifecycle()
    val micAction = rememberMicAction { vm.toggleMic() }
    val startAction = rememberMicAction { vm.startListening() }

    LaunchedEffect(autoStart) {
        if (autoStart && state == AssistantState.IDLE) startAction()
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EldorTopBar(Uz.Nav.VOICE, onBack = onBack) {
            IconButton(onClick = onOpenVoiceSettings) { Icon(Icons.Filled.Tune, contentDescription = Uz.Nav.VOICE_SETTINGS) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(state.label, state.color())
            StatusChip(
                if (wakeRunning) "\"${settings.wakeWord}\"" else Uz.Voice.WAKE_INACTIVE,
                if (wakeRunning) EldorColors.Turquoise else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier.padding(top = 12.dp).fillMaxWidth(0.85f).widthIn(max = 380.dp).aspectRatio(1f).clickable { micAction() },
            contentAlignment = Alignment.Center,
        ) {
            AiOrb(state, level, Modifier.fillMaxSize())
        }
        VoiceWaveform(
            level, active = state == AssistantState.LISTENING || state == AssistantState.SPEAKING, color = state.color(),
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 24.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                state == AssistantState.LISTENING -> Text(
                    partial.ifBlank { Uz.Voice.LISTEN_HINT }, style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center, color = EldorColors.Turquoise,
                )
                streaming.isNotBlank() -> MarkdownText(streaming)
                status != null -> Text(status!!, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                lastAnswer != null -> MarkdownText(lastAnswer!!.text)
                else -> Text(Uz.Home.TAP_TO_SPEAK, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = settings.continuousMode,
                onClick = { vm.setContinuous(!settings.continuousMode) },
                label = { Text(Uz.Voice.CONTINUOUS) },
            )
            val busy = state != AssistantState.IDLE && state != AssistantState.ERROR
            Surface(
                onClick = { micAction() },
                shape = CircleShape,
                color = if (busy) EldorColors.Error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(80.dp),
                shadowElevation = 10.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (busy) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (busy) Uz.Common.STOP else Uz.Nav.VOICE,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            IconButton(onClick = { vm.interrupt() }, enabled = state == AssistantState.SPEAKING) {
                Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = Uz.Voice.INTERRUPT)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
