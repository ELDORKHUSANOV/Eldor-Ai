package uz.eldor.ai.services.commands

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.network.gemini.FunctionDeclaration
import uz.eldor.ai.data.repositories.MemoryRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android buyruqlar menejeri. Ish tartibi:
 * Gemini funksiya chaqiruvi → nomni tekshirish → parametrlarni tekshirish → ruxsatni tekshirish →
 * (kerak bo'lsa) foydalanuvchi tasdig'i → native Android API → natija.
 */
@Singleton
class CommandManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val memory: MemoryRepository,
    alarm: AlarmCommand,
    reminder: ReminderCommand,
    calendar: CalendarCommand,
    appLaunch: AppLaunchCommand,
    call: CallCommand,
    sms: SmsCommand,
    settings: SettingsCommand,
    bluetooth: BluetoothCommand,
    camera: CameraCommand,
    location: LocationCommand,
    info: InfoCommand,
    memoryCommand: MemoryCommand,
    notification: NotificationCommand,
) {
    private val modules: List<CommandModule> = listOf(
        alarm, reminder, calendar, appLaunch, call, sms, settings, bluetooth, camera, location, info, memoryCommand, notification,
    )

    private val registry: Map<String, CommandFunction> = modules.flatMap { it.functions }.associateBy { it.name }

    val declarations: List<FunctionDeclaration> = registry.values.map {
        FunctionDeclaration(name = it.name, description = it.description, parameters = it.parameters)
    }

    fun isKnown(name: String): Boolean = name in registry

    private fun permissionLabel(permission: String): String = when (permission) {
        Manifest.permission.READ_CONTACTS -> Uz.Permissions.CONTACTS
        Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION -> Uz.Permissions.LOCATION
        Manifest.permission.BLUETOOTH_CONNECT -> Uz.Permissions.BLUETOOTH
        Manifest.permission.READ_CALENDAR -> Uz.Permissions.CALENDAR
        Manifest.permission.RECORD_AUDIO -> Uz.Permissions.MIC
        else -> permission.substringAfterLast('.')
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * @param confirm foydalanuvchidan tasdiq so'raydigan funksiya (UI dialogi yoki ovozli "ha/yo'q").
     */
    suspend fun execute(
        name: String,
        args: JsonObject,
        confirm: suspend (title: String, text: String) -> Boolean,
    ): CommandResult {
        val fn = registry[name] ?: return CommandResult.fail(Uz.Errors.COMMAND_UNKNOWN + " ($name)")
        fn.validate(args)?.let { return CommandResult.fail(Uz.Errors.INVALID_ARGS.format(it)) }
        fn.permissions.firstOrNull { !granted(it) }?.let { missing ->
            return CommandResult.fail(Uz.Permissions.NEEDED.format(permissionLabel(missing)))
        }
        fn.confirmation(args)?.let { text ->
            if (!confirm(Uz.Confirm.TITLE, text)) return CommandResult.fail(Uz.Confirm.DENIED_RESULT)
        }
        return try {
            val result = withContext(Dispatchers.IO) { fn.execute(args) }
            runCatching { memory.recordCommand(name) }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            CommandResult.fail(Uz.Errors.COMMAND_FAILED.format("ruxsat yetarli emas"))
        } catch (e: Exception) {
            CommandResult.fail(Uz.Errors.COMMAND_FAILED.format(e.message ?: e.javaClass.simpleName))
        }
    }

    companion object {
        /** Foydalanuvchiga ko'rsatiladigan buyruq nomlari. */
        fun displayName(name: String): String = when (name) {
            "set_alarm" -> "Budilnik o'rnatish"
            "cancel_alarm" -> "Budilnikni o'chirish"
            "list_alarms" -> "Budilniklar ro'yxati"
            "create_reminder" -> "Eslatma yaratish"
            "add_task" -> "Vazifa qo'shish"
            "list_tasks" -> "Vazifalar ro'yxati"
            "complete_task" -> "Vazifani bajarish"
            "add_calendar_event" -> "Kalendarga qo'shish"
            "get_schedule" -> "Kun rejasi"
            "open_app" -> "Ilovani ochish"
            "find_contact" -> "Kontakt qidirish"
            "call_contact" -> "Qo'ng'iroq"
            "prepare_sms" -> "SMS tayyorlash"
            "open_settings" -> "Sozlamalarni ochish"
            "set_volume" -> "Ovoz balandligi"
            "get_battery_status" -> "Batareya holati"
            "bluetooth_status" -> "Bluetooth holati"
            "list_paired_devices" -> "Bluetooth qurilmalar"
            "open_bluetooth_settings" -> "Bluetooth sozlamalari"
            "open_camera" -> "Kamerani ochish"
            "take_photo_for_analysis" -> "Rasm tahlili"
            "toggle_flashlight" -> "Chiroq"
            "get_current_location" -> "Joylashuv"
            "navigate_to" -> "Navigatsiya"
            "get_weather" -> "Ob-havo"
            "convert_currency" -> "Valyuta kursi"
            "calculate" -> "Hisoblash"
            "web_search" -> "Internetdan qidiruv"
            "get_current_datetime" -> "Sana va vaqt"
            "save_memory" -> "Xotiraga saqlash"
            "list_memories" -> "Xotiralar"
            "read_notifications" -> "Bildirishnomalar"
            else -> name
        }
    }
}
