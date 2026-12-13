package uz.eldor.ai.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.eldor.ai.BuildConfig
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.AiOrb
import uz.eldor.ai.core.designsystem.ClickRow
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTopBar
import uz.eldor.ai.core.designsystem.GlassCard
import uz.eldor.ai.domain.models.AssistantState

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.About.TITLE, onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AiOrb(AssistantState.IDLE, 0f, Modifier.size(140.dp))
            Text(Uz.APP_NAME, fontSize = 26.sp, letterSpacing = 6.sp, color = EldorColors.Gold, fontWeight = FontWeight.SemiBold)
            Text(Uz.APP_TAGLINE, color = MaterialTheme.colorScheme.onSurfaceVariant)
            GlassCard(Modifier.fillMaxWidth()) {
                Text("${Uz.About.VERSION}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                Text("${Uz.About.PACKAGE}: ${BuildConfig.APPLICATION_ID}")
                Spacer(Modifier.height(8.dp))
                Text(Uz.About.DESCRIPTION, style = MaterialTheme.typography.bodyMedium)
            }
            InfoCard(Uz.About.PRIVACY_TITLE, Uz.About.PRIVACY)
            InfoCard(Uz.About.LIMITS_TITLE, Uz.About.LIMITS)
            InfoCard(Uz.About.DATA_SOURCES_TITLE, Uz.About.DATA_SOURCES)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Pastki menyudagi "Menyu": qolgan barcha bo'limlarga kirish. */
@Composable
fun MenuScreen(navigate: (String) -> Unit, routes: MenuRoutes) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        EldorTopBar(Uz.Nav.MENU)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            GlassCard(Modifier.fillMaxWidth()) {
                ClickRow(Uz.Nav.VOICE, icon = Icons.Filled.SettingsVoice) { navigate(routes.voice) }
                ClickRow(Uz.Nav.HISTORY, icon = Icons.Filled.History) { navigate(routes.history) }
                ClickRow(Uz.Nav.MEMORY, icon = Icons.Filled.Psychology) { navigate(routes.memory) }
            }
            Spacer(Modifier.height(12.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                ClickRow(Uz.Nav.GEMINI, icon = Icons.Filled.Key) { navigate(routes.gemini) }
                ClickRow(Uz.Nav.VOICE_SETTINGS, icon = Icons.Filled.RecordVoiceOver) { navigate(routes.voiceSettings) }
                ClickRow(Uz.Nav.PERMISSIONS, icon = Icons.Filled.Shield) { navigate(routes.permissions) }
                ClickRow(Uz.Nav.SETTINGS, icon = Icons.Filled.Settings) { navigate(routes.settings) }
                ClickRow(Uz.Nav.ABOUT, icon = Icons.Filled.Info) { navigate(routes.about) }
            }
        }
    }
}

data class MenuRoutes(
    val voice: String,
    val history: String,
    val memory: String,
    val gemini: String,
    val voiceSettings: String,
    val permissions: String,
    val settings: String,
    val about: String,
)
