package uz.eldor.ai.services.commands

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.Uz
import javax.inject.Inject
import javax.inject.Singleton

/* ======================= Tizim sozlamalari ======================= */

@Singleton
class SettingsCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: IntentLauncher,
) : CommandModule {

    private val sections = mapOf(
        "wifi" to (Settings.ACTION_WIFI_SETTINGS to "Wi-Fi sozlamalari"),
        "bluetooth" to (Settings.ACTION_BLUETOOTH_SETTINGS to "Bluetooth sozlamalari"),
        "mobile_data" to (Settings.ACTION_DATA_ROAMING_SETTINGS to "Mobil internet sozlamalari"),
        "airplane" to (Settings.ACTION_AIRPLANE_MODE_SETTINGS to "Parvoz rejimi sozlamalari"),
        "display" to (Settings.ACTION_DISPLAY_SETTINGS to "Ekran sozlamalari"),
        "sound" to (Settings.ACTION_SOUND_SETTINGS to "Ovoz sozlamalari"),
        "battery" to (Intent.ACTION_POWER_USAGE_SUMMARY to "Batareya sozlamalari"),
        "location" to (Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Joylashuv sozlamalari"),
        "apps" to (Settings.ACTION_APPLICATION_SETTINGS to "Ilovalar sozlamalari"),
        "notifications" to ("android.settings.ALL_APPS_NOTIFICATION_SETTINGS" to "Bildirishnoma sozlamalari"),
        "date_time" to (Settings.ACTION_DATE_SETTINGS to "Sana va vaqt sozlamalari"),
        "language" to (Settings.ACTION_LOCALE_SETTINGS to "Til sozlamalari"),
        "security" to (Settings.ACTION_SECURITY_SETTINGS to "Xavfsizlik sozlamalari"),
        "nfc" to (Settings.ACTION_NFC_SETTINGS to "NFC sozlamalari"),
        "hotspot" to ("android.settings.TETHER_SETTINGS" to "Modem rejimi sozlamalari"),
        "general" to (Settings.ACTION_SETTINGS to "Sozlamalar"),
    )

    private fun streamOf(name: String?): Int = when (name) {
        "ring" -> AudioManager.STREAM_RING
        "alarm" -> AudioManager.STREAM_ALARM
        "notification" -> AudioManager.STREAM_NOTIFICATION
        else -> AudioManager.STREAM_MUSIC
    }

    fun batteryInfo(): Pair<Int, Boolean> {
        val bm = context.getSystemService(BatteryManager::class.java)
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return level to charging
    }

    override val functions = listOf(
        CommandFunction(
            name = "open_settings",
            description = "Android tizim sozlamalarining kerakli bo'limini ochadi. Oddiy ilovalar Wi-Fi/Bluetooth/parvoz rejimini " +
                "to'g'ridan-to'g'ri yoqib-o'chira olmaydi, shuning uchun tegishli oyna ochiladi.",
            parameters = schema { string("section", "Bo'lim", required = true, enum = listOf(
                "wifi", "bluetooth", "mobile_data", "airplane", "display", "sound", "battery", "location",
                "apps", "notifications", "date_time", "language", "security", "nfc", "hotspot", "general",
            )) },
            validate = { if (it.str("section") !in sections.keys) "noma'lum bo'lim" else null },
            execute = { args ->
                val (action, label) = sections.getValue(args.str("section")!!)
                var intent = Intent(action)
                if (!launcher.canHandle(intent)) intent = Intent(Settings.ACTION_SETTINGS)
                launcher.launch(intent, label).toResult("$label ochildi.")
            },
        ),
        CommandFunction(
            name = "set_volume",
            description = "Ovoz balandligini foizda o'rnatadi (0-100).",
            parameters = schema {
                integer("level", "Foiz, 0-100", required = true)
                string("stream", "Qaysi ovoz", enum = listOf("media", "ring", "alarm", "notification"))
            },
            validate = { val l = it.int("level"); if (l == null || l !in 0..100) "level 0-100 oralig'ida bo'lishi kerak" else null },
            execute = { args ->
                val am = context.getSystemService(AudioManager::class.java)
                val stream = streamOf(args.str("stream"))
                val max = am.getStreamMaxVolume(stream)
                val target = (max * args.int("level")!! / 100.0).toInt().coerceIn(0, max)
                try {
                    am.setStreamVolume(stream, target, AudioManager.FLAG_SHOW_UI)
                    val actual = am.getStreamVolume(stream)
                    CommandResult.ok("Ovoz balandligi ${actual * 100 / maxOf(max, 1)}% ga o'rnatildi.")
                } catch (e: SecurityException) {
                    CommandResult.fail("\"Bezovta qilmang\" rejimi tufayli ovozni o'zgartirib bo'lmadi.")
                }
            },
        ),
        CommandFunction(
            name = "get_battery_status",
            description = "Batareya quvvati foizi va zaryadlanayotganini qaytaradi.",
            parameters = schema(),
            execute = {
                val (level, charging) = batteryInfo()
                CommandResult.ok(
                    "Batareya: $level%" + if (charging) ", zaryadlanmoqda." else ".",
                    buildJsonObject { put("level", level); put("charging", charging) },
                )
            },
        ),
    )
}

/* ======================= Bluetooth ======================= */

@Singleton
class BluetoothCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: IntentLauncher,
) : CommandModule {

    private val connectPermission =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyList()

    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    override val functions = listOf(
        CommandFunction(
            name = "bluetooth_status",
            description = "Bluetooth yoqilganmi va audio qurilma (quloqchin) ulanganmi — shuni qaytaradi.",
            parameters = schema(),
            permissions = connectPermission,
            execute = {
                @SuppressLint("MissingPermission")
                val result = run {
                    val a = adapter ?: return@run CommandResult.fail("Qurilmada Bluetooth mavjud emas.")
                    val enabled = a.isEnabled
                    val audio = enabled && (
                        a.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED ||
                            a.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED
                        )
                    CommandResult.ok(
                        (if (enabled) "Bluetooth yoqilgan." else "Bluetooth o'chirilgan.") +
                            if (audio) " Audio qurilma ulangan." else "",
                        buildJsonObject { put("enabled", enabled); put("audio_connected", audio) },
                    )
                }
                result
            },
        ),
        CommandFunction(
            name = "list_paired_devices",
            description = "Telefon bilan juftlashtirilgan Bluetooth qurilmalar ro'yxati.",
            parameters = schema(),
            permissions = connectPermission,
            execute = {
                @SuppressLint("MissingPermission")
                val result = run {
                    val a = adapter ?: return@run CommandResult.fail("Qurilmada Bluetooth mavjud emas.")
                    if (!a.isEnabled) return@run CommandResult.fail("Bluetooth o'chirilgan. Avval uni yoqing.")
                    val devices = a.bondedDevices.orEmpty().map { d ->
                        buildJsonObject {
                            put("name", d.name ?: "Noma'lum")
                            put("address_suffix", d.address.takeLast(5))
                        }
                    }
                    if (devices.isEmpty()) CommandResult.ok("Juftlashtirilgan qurilma yo'q.")
                    else CommandResult.ok("${devices.size} ta juftlashtirilgan qurilma.", JsonArray(devices))
                }
                result
            },
        ),
        CommandFunction(
            name = "open_bluetooth_settings",
            description = "Bluetooth sozlamalarini ochadi (yoqish, o'chirish va qurilmaga ulanish uchun).",
            parameters = schema(),
            execute = {
                launcher.launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth sozlamalari")
                    .toResult("Bluetooth sozlamalari ochildi.")
            },
        ),
    )
}

/* ======================= Kamera va chiroq ======================= */

@Singleton
class CameraCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: IntentLauncher,
    private val events: AssistantEvents,
) : CommandModule {

    private fun torchCameraId(cm: CameraManager): String? = cm.cameraIdList.firstOrNull { id ->
        cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }

    override val functions = listOf(
        CommandFunction(
            name = "open_camera",
            description = "Kamera ilovasini ochadi.",
            parameters = schema(),
            execute = {
                launcher.launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Kamerani ochish")
                    .toResult("Kamera ochildi.")
            },
        ),
        CommandFunction(
            name = "take_photo_for_analysis",
            description = "Ilova ichida kamerani ochib rasm oladi va uni savol bilan birga tahlilga yuboradi (\"buni rasmga olib nima ekanini ayt\").",
            parameters = schema { string("question", "Rasm haqida savol", required = false) },
            execute = { args ->
                if (!launcher.isAppInForeground() || events.uiSubscribers == 0) {
                    CommandResult.fail("Rasmga olish uchun ELDOR AI ilovasi ekranda ochiq bo'lishi kerak.")
                } else {
                    events.emit(AssistantUiEvent.CapturePhoto(args.str("question") ?: Uz.Chat.IMAGE_PROMPT_DEFAULT))
                    CommandResult.ok("Kamera ochildi. Foydalanuvchi rasmga olgach, rasm alohida xabar bilan tahlilga yuboriladi.")
                }
            },
        ),
        CommandFunction(
            name = "toggle_flashlight",
            description = "Telefon chirog'ini (fonar) yoqadi yoki o'chiradi.",
            parameters = schema { boolean("on", "true = yoqish, false = o'chirish", required = true) },
            validate = { if (it.bool("on") == null) "on ko'rsatilmagan" else null },
            execute = { args ->
                val cm = context.getSystemService(CameraManager::class.java)
                val id = torchCameraId(cm)
                if (id == null) {
                    CommandResult.fail("Bu qurilmada chiroq topilmadi.")
                } else {
                    val on = args.bool("on")!!
                    try {
                        cm.setTorchMode(id, on)
                        CommandResult.ok(if (on) "Chiroq yoqildi." else "Chiroq o'chirildi.")
                    } catch (e: Exception) {
                        CommandResult.fail("Chiroqni boshqarib bo'lmadi (kamera boshqa ilova tomonidan band bo'lishi mumkin).")
                    }
                }
            },
        ),
    )
}
