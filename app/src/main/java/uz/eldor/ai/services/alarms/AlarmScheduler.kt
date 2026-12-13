package uz.eldor.ai.services.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import uz.eldor.ai.MainActivity
import uz.eldor.ai.core.database.AlarmEntity
import uz.eldor.ai.core.database.TaskEntity
import javax.inject.Inject
import javax.inject.Singleton

/** AlarmManager ustidan yupqa qatlam: budilniklar va eslatmalarni rejalashtiradi va tekshiradi. */
@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun exactAlarmSettingsIntent(): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else null

    private fun alarmIntent(alarmId: Long, flags: Int): PendingIntent? = PendingIntent.getBroadcast(
        context, alarmId.toInt(),
        Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_RING)
            .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId),
        flags or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun reminderIntent(taskId: Long, flags: Int): PendingIntent? = PendingIntent.getBroadcast(
        context, taskId.toInt(),
        Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_FIRE)
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId),
        flags or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Budilnikni rejalashtiradi. Aniq budilnik ruxsati bo'lsa setAlarmClock (tizim budilnik belgisini ko'rsatadi),
     * aks holda taxminiy setAndAllowWhileIdle ishlatiladi. Natija: rejalashtirilgani tasdiqlandimi va aniqmi.
     */
    fun scheduleAlarm(alarm: AlarmEntity): ScheduleResult {
        val operation = alarmIntent(alarm.id, PendingIntent.FLAG_UPDATE_CURRENT)!!
        val exact = canScheduleExact()
        try {
            if (exact) {
                val show = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(alarm.triggerAt, show), operation)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAt, operation)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAt, operation)
            return ScheduleResult(verified = isAlarmScheduled(alarm.id), exact = false)
        }
        return ScheduleResult(verified = isAlarmScheduled(alarm.id), exact = exact)
    }

    fun isAlarmScheduled(alarmId: Long): Boolean = alarmIntent(alarmId, PendingIntent.FLAG_NO_CREATE) != null

    fun cancelAlarm(alarmId: Long) {
        alarmIntent(alarmId, PendingIntent.FLAG_NO_CREATE)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    fun scheduleReminder(task: TaskEntity): ScheduleResult {
        val due = task.dueAt ?: return ScheduleResult(false, false)
        if (!task.notify || task.completed || due < System.currentTimeMillis() - 60_000) return ScheduleResult(false, false)
        val operation = reminderIntent(task.id, PendingIntent.FLAG_UPDATE_CURRENT)!!
        val exact = canScheduleExact()
        try {
            if (exact) alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, operation)
            else alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, operation)
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, operation)
            return ScheduleResult(reminderIntent(task.id, PendingIntent.FLAG_NO_CREATE) != null, false)
        }
        return ScheduleResult(reminderIntent(task.id, PendingIntent.FLAG_NO_CREATE) != null, exact)
    }

    fun cancelReminder(taskId: Long) {
        reminderIntent(taskId, PendingIntent.FLAG_NO_CREATE)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    data class ScheduleResult(val verified: Boolean, val exact: Boolean)
}
