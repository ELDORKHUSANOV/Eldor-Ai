package uz.eldor.ai

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.data.repositories.ConversationRepository
import uz.eldor.ai.services.notifications.NotificationHelper
import uz.eldor.ai.services.work.RescheduleWorker
import javax.inject.Inject

@HiltAndroidApp
class EldorApp : Application() {
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var conversations: ConversationRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        RescheduleWorker.enqueue(this)
        appScope.launch {
            // Maxfiylik: "Suhbat tarixini saqlash" o'chirilgan bo'lsa, oldingi seans suhbatlari o'chiriladi.
            if (!settings.current().saveHistory) conversations.deleteAll()
        }
    }
}
