package uz.eldor.ai.services.alarms

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.designsystem.AiOrb
import uz.eldor.ai.core.designsystem.EldorColors
import uz.eldor.ai.core.designsystem.EldorTheme
import uz.eldor.ai.core.designsystem.OrnamentBackground
import uz.eldor.ai.data.repositories.AlarmRepository
import uz.eldor.ai.domain.models.AssistantState
import uz.eldor.ai.services.notifications.NotificationHelper
import javax.inject.Inject

/** Budilnik chalinayotganda (qulflangan ekranda ham) ko'rsatiladigan oyna. */
@AndroidEntryPoint
class AlarmRingActivity : ComponentActivity() {
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var alarms: AlarmRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val alarmId = intent.getLongExtra(AlarmReceiver.EXTRA_ALARM_ID, -1L)
        val label = intent.getStringExtra(AlarmReceiver.EXTRA_LABEL).orEmpty().ifBlank { Uz.Reminders.ALARM_DEFAULT_LABEL }
        setContent {
            EldorTheme(darkTheme = true) {
                AlarmRingContent(
                    label = label,
                    time = TimeUtils.formatTime(System.currentTimeMillis()),
                    onDismiss = {
                        notifications.cancelAlarm(alarmId)
                        finish()
                    },
                    onSnooze = {
                        notifications.cancelAlarm(alarmId)
                        lifecycleScope.launch {
                            alarms.snooze(alarmId)
                            finish()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AlarmRingContent(label: String, time: String, onDismiss: () -> Unit, onSnooze: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        OrnamentBackground(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(time, fontSize = 64.sp, fontWeight = FontWeight.Light, color = EldorColors.Cyan)
            Text(label, fontSize = 22.sp, color = EldorColors.TextPrimary)
            Spacer(Modifier.height(32.dp))
            AiOrb(state = AssistantState.SPEAKING, level = 0.6f, modifier = Modifier.size(220.dp))
            Spacer(Modifier.height(48.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EldorColors.Cyan, contentColor = EldorColors.Navy),
            ) { Text(Uz.Reminders.DISMISS, fontSize = 18.sp) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(Uz.Reminders.SNOOZE, color = EldorColors.Gold)
            }
        }
    }
}
