package uz.eldor.ai.di

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.data.repositories.AlarmRepository
import uz.eldor.ai.data.repositories.TaskRepository
import uz.eldor.ai.services.notifications.NotificationHelper

/**
 * BroadcastReceiver va Worker'lar uchun bog'liqliklarga kirish nuqtasi.
 * (Receiver'larda @AndroidEntryPoint o'rniga aniq va ishonchli usul.)
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun alarmRepository(): AlarmRepository
    fun taskRepository(): TaskRepository
    fun notificationHelper(): NotificationHelper
    fun settingsRepository(): SettingsRepository

    companion object {
        fun get(context: Context): AppEntryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, AppEntryPoint::class.java)
    }
}
