package uz.eldor.ai.services.commands

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import uz.eldor.ai.core.common.TextMatch
import javax.inject.Inject
import javax.inject.Singleton

data class InstalledApp(val label: String, val packageName: String)

@Singleton
class AppLaunchCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: IntentLauncher,
) : CommandModule {

    /** Ishga tushiriladigan ilovalar (Android 11+ da <queries> orqali ko'rinadi). */
    fun installedApps(): List<InstalledApp> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /** Umumiy so'zlar uchun tizim intentlari (o'zbek, rus, ingliz). */
    private fun systemIntentFor(name: String): Pair<String, Intent>? {
        val n = TextMatch.normalize(name)
        fun matches(vararg keys: String) = keys.any { n == it || n.startsWith(it) }
        return when {
            matches("kamera", "camera", "камера") -> "Kamera" to Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            matches("galereya", "gallery", "rasmlar", "suratlar", "photos", "галерея", "фото") ->
                "Galereya" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
            matches("sozlamalar", "settings", "настройки") -> "Sozlamalar" to Intent(Settings.ACTION_SETTINGS)
            matches("telefon", "dialer", "phone", "звонилка") -> "Telefon" to Intent(Intent.ACTION_DIAL)
            matches("xabarlar", "sms", "messages", "сообщения") ->
                "Xabarlar" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
            matches("brauzer", "browser", "браузер", "internet") ->
                "Brauzer" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
            matches("kalkulyator", "calculator", "калькулятор") ->
                "Kalkulyator" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            matches("kalendar", "calendar", "календарь", "taqvim") ->
                "Kalendar" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            matches("xarita", "maps", "карты", "xaritalar") ->
                "Xarita" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
            matches("musiqa", "music", "музыка") ->
                "Musiqa" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            matches("pochta", "email", "gmail", "почта") ->
                "Pochta" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
            matches("kontaktlar", "contacts", "контакты") ->
                "Kontaktlar" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)
            else -> null
        }
    }

    fun findApp(name: String): InstalledApp? {
        val apps = installedApps()
        val aliases = PACKAGE_HINTS[TextMatch.normalize(name)]
        if (aliases != null) apps.firstOrNull { it.packageName in aliases }?.let { return it }
        return TextMatch.best(name, apps) { it.label }
    }

    fun open(name: String): CommandResult {
        val app = findApp(name)
        if (app != null) {
            val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                ?: return CommandResult.fail("\"${app.label}\" ilovasini ochib bo'lmaydi.")
            return launcher.launch(intent, "${app.label} ilovasini ochish").toResult("${app.label} ochildi.")
        }
        systemIntentFor(name)?.let { (label, intent) ->
            return launcher.launch(intent, "$label ochish").toResult("$label ochildi.")
        }
        return CommandResult.fail("\"$name\" nomli ilova qurilmada topilmadi.")
    }

    override val functions = listOf(
        CommandFunction(
            name = "open_app",
            description = "Qurilmadagi ilovani nomi bo'yicha ochadi: Telegram, YouTube, kamera, galereya, sozlamalar, kalkulyator va h.k. " +
                "Nomni qo'shimchasiz bering (\"Telegramni\" emas, \"Telegram\").",
            parameters = schema { string("app_name", "Ilova nomi", required = true) },
            validate = { if (it.str("app_name") == null) "app_name bo'sh" else null },
            execute = { args -> open(args.str("app_name")!!) },
        ),
    )

    private companion object {
        val PACKAGE_HINTS = mapOf(
            "telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
            "youtube" to listOf("com.google.android.youtube"),
            "ютуб" to listOf("com.google.android.youtube"),
            "телеграм" to listOf("org.telegram.messenger"),
            "whatsapp" to listOf("com.whatsapp"),
            "instagram" to listOf("com.instagram.android"),
            "chrome" to listOf("com.android.chrome"),
            "google maps" to listOf("com.google.android.apps.maps"),
            "yandex" to listOf("ru.yandex.searchplugin", "com.yandex.browser"),
            "yandex go" to listOf("ru.yandex.taxi", "com.yandex.go"),
            "click" to listOf("air.com.ssdsoftwaresolutions.clickuz"),
            "payme" to listOf("uz.dida.payme"),
        )
    }
}
