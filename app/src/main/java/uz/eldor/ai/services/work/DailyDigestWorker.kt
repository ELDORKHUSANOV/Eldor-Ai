package uz.eldor.ai.services.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.di.AppEntryPoint
import uz.eldor.ai.services.notifications.NotificationHelper
import java.util.concurrent.TimeUnit

/** Har kuni ertalab bugungi vazifalar haqida qisqa bildirishnoma (WorkManager). */
class DailyDigestWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val entry = AppEntryPoint.get(applicationContext)
        if (!entry.settingsRepository().current().dailyDigest) return Result.success()
        val tasks = entry.taskRepository().forDay(System.currentTimeMillis()).filter { !it.completed }
        val text = if (tasks.isEmpty()) Uz.Notif.DIGEST_EMPTY else {
            Uz.Notif.DIGEST_COUNT.format(tasks.size) + "\n" +
                tasks.take(6).joinToString("\n") { t -> "• " + (t.dueAt?.let { TimeUtils.formatTime(it) + " " } ?: "") + t.title }
        }
        entry.notificationHelper().showGeneral(NotificationHelper.DIGEST_ID, Uz.Notif.DIGEST_TITLE, text)
        return Result.success()
    }

    companion object {
        private const val NAME = "daily_digest"

        fun schedule(context: Context) {
            val now = System.currentTimeMillis()
            val next = TimeUtils.nextOccurrence(8, 0, now)
            val request = PeriodicWorkRequestBuilder<DailyDigestWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(next - now, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}

/** Ilova ishga tushganda budilnik va eslatmalarni tiklash (masalan, yangilanishdan keyin). */
class RescheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = AppEntryPoint.get(applicationContext)
        entry.alarmRepository().rescheduleAll()
        entry.taskRepository().rescheduleAll()
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "reschedule", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RescheduleWorker>().build(),
            )
        }
    }
}
