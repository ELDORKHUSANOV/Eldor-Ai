package uz.eldor.ai.services.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import uz.eldor.ai.MainActivity
import uz.eldor.ai.R
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.services.alarms.AlarmReceiver
import uz.eldor.ai.services.alarms.AlarmRingActivity
import uz.eldor.ai.services.alarms.ReminderReceiver
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val alarmAudio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_ASSISTANT, context.getString(R.string.channel_assistant), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CH_ALARMS, context.getString(R.string.channel_alarms), NotificationManager.IMPORTANCE_HIGH).apply {
                    // Budilnik ovozi: FLAG_INSISTENT bilan foydalanuvchi o'chirmaguncha takrorlanadi.
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarmAudio)
                    enableVibration(true)
                    setBypassDnd(true)
                },
                NotificationChannel(CH_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null)
                    enableVibration(true)
                },
                NotificationChannel(CH_GENERAL, context.getString(R.string.channel_general), NotificationManager.IMPORTANCE_DEFAULT),
            )
        )
    }

    fun canPost(): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            manager.areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        if (canPost()) manager.notify(id, builder.build())
    }

    @SuppressLint("MissingPermission")
    private fun postBuilt(id: Int, notification: android.app.Notification) {
        if (canPost()) manager.notify(id, notification)
    }

    fun cancel(id: Int) = manager.cancel(id)

    private fun openAppIntent(requestCode: Int = 0): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun showReminder(taskId: Long, title: String, text: String) {
        val doneIntent = PendingIntent.getBroadcast(
            context, taskId.toInt(),
            Intent(context, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.ACTION_DONE)
                .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CH_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_eldor)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .addAction(0, Uz.Reminders.MARK_DONE, doneIntent)
        post(REMINDER_BASE + taskId.toInt(), builder)
    }

    fun showAlarm(alarmId: Long, label: String) {
        val fullScreen = PendingIntent.getActivity(
            context, alarmId.toInt(),
            Intent(context, AlarmRingActivity::class.java)
                .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
                .putExtra(AlarmReceiver.EXTRA_LABEL, label)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismiss = PendingIntent.getBroadcast(
            context, alarmId.toInt(),
            Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_DISMISS)
                .putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CH_ALARMS)
            .setSmallIcon(R.drawable.ic_stat_eldor)
            .setContentTitle(Uz.Reminders.ALARM_RINGING)
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .addAction(0, Uz.Reminders.DISMISS, dismiss)
        if (canPost()) {
            val notification = builder.build().apply { flags = flags or android.app.Notification.FLAG_INSISTENT }
            postBuilt(ALARM_BASE + alarmId.toInt(), notification)
        }
    }

    fun cancelAlarm(alarmId: Long) = cancel(ALARM_BASE + alarmId.toInt())

    /** Android fonda boshqa ilovani ochishni taqiqlaganda foydalanuvchiga bosish uchun bildirishnoma. */
    fun showLaunchFallback(title: String, intent: Intent) {
        val pending = PendingIntent.getActivity(
            context, title.hashCode(), intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CH_GENERAL)
            .setSmallIcon(R.drawable.ic_stat_eldor)
            .setContentTitle(title)
            .setContentText(Uz.Notif.TAP_TO_OPEN)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
        post(LAUNCH_ID, builder)
    }

    fun showGeneral(id: Int, title: String, text: String) {
        val builder = NotificationCompat.Builder(context, CH_GENERAL)
            .setSmallIcon(R.drawable.ic_stat_eldor)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
        post(id, builder)
    }

    fun buildWakeWordNotification(wakeWord: String, stopIntent: PendingIntent): android.app.Notification =
        NotificationCompat.Builder(context, CH_ASSISTANT)
            .setSmallIcon(R.drawable.ic_stat_eldor)
            .setContentTitle(Uz.Voice.WAKE_NOTIFICATION_TITLE)
            .setContentText(Uz.Voice.WAKE_NOTIFICATION_TEXT.format(wakeWord))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent(1))
            .addAction(0, Uz.Voice.WAKE_STOP, stopIntent)
            .build()

    companion object {
        const val CH_ASSISTANT = "assistant"
        const val CH_ALARMS = "alarms"
        const val CH_REMINDERS = "reminders"
        const val CH_GENERAL = "general"
        const val WAKE_ID = 1001
        const val LAUNCH_ID = 1002
        const val DIGEST_ID = 1003
        const val ALARM_BASE = 20_000
        const val REMINDER_BASE = 40_000
    }
}
