package uz.eldor.ai.services.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uz.eldor.ai.services.wakeword.WakeWordService
import uz.eldor.ai.services.work.DailyDigestWorker
import uz.eldor.ai.di.AppEntryPoint

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** goAsync() bilan qisqa fon ishini bajarish. */
private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entry = AppEntryPoint.get(context)
        val alarms = entry.alarmRepository()
        val notifications = entry.notificationHelper()
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        if (alarmId < 0) return
        when (intent.action) {
            ACTION_RING -> runAsync {
                val alarm = alarms.get(alarmId)
                alarms.onRang(alarmId)
                notifications.showAlarm(alarmId, alarm?.label ?: "")
            }
            ACTION_DISMISS -> notifications.cancelAlarm(alarmId)
            ACTION_SNOOZE -> runAsync {
                notifications.cancelAlarm(alarmId)
                alarms.snooze(alarmId)
            }
        }
    }

    companion object {
        const val ACTION_RING = "uz.eldor.ai.action.ALARM_RING"
        const val ACTION_DISMISS = "uz.eldor.ai.action.ALARM_DISMISS"
        const val ACTION_SNOOZE = "uz.eldor.ai.action.ALARM_SNOOZE"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_LABEL = "label"
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tasks = AppEntryPoint.get(context).taskRepository()
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId < 0) return
        when (intent.action) {
            ACTION_FIRE -> runAsync { tasks.onReminderFired(taskId) }
            ACTION_DONE -> runAsync { tasks.get(taskId)?.let { tasks.setCompleted(it, true) } }
        }
    }

    companion object {
        const val ACTION_FIRE = "uz.eldor.ai.action.REMINDER_FIRE"
        const val ACTION_DONE = "uz.eldor.ai.action.REMINDER_DONE"
        const val EXTRA_TASK_ID = "task_id"
    }
}

/** Qurilma qayta yoqilganda (yoki aniq budilnik ruxsati o'zgarganda) barcha rejalarni tiklaydi. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entry = AppEntryPoint.get(context)
        val tasks = entry.taskRepository()
        val alarms = entry.alarmRepository()
        val settings = entry.settingsRepository()
        runAsync {
            alarms.rescheduleAll()
            tasks.rescheduleAll()
            val s = settings.current()
            if (s.dailyDigest) DailyDigestWorker.schedule(context)
            if (intent.action == Intent.ACTION_BOOT_COMPLETED && s.wakeWordEnabled) {
                // Android 14+ da mikrofon turidagi xizmatni BOOT_COMPLETED'dan boshlash taqiqlangan bo'lishi mumkin.
                runCatching { WakeWordService.start(context) }
            }
        }
    }
}
