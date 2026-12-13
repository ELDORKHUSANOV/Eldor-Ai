package uz.eldor.ai.services.commands

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.data.repositories.AlarmRepository
import javax.inject.Inject
import javax.inject.Singleton

internal fun LaunchOutcome.toResult(openedMessage: String): CommandResult = when (this) {
    LaunchOutcome.OPENED -> CommandResult.ok(openedMessage)
    LaunchOutcome.NOT_FOUND -> CommandResult.fail(uz.eldor.ai.core.common.Uz.Errors.NO_ACTIVITY)
    LaunchOutcome.NOTIFIED_BACKGROUND -> CommandResult.ok(uz.eldor.ai.core.common.Uz.Notif.BLOCKED_LAUNCH)
}

@Singleton
class AlarmCommand @Inject constructor(
    private val alarms: AlarmRepository,
) : CommandModule {

    private fun validateTime(args: kotlinx.serialization.json.JsonObject, requireHour: Boolean): String? {
        val hour = args.int("hour")
        val minute = args.int("minute")
        if (requireHour && hour == null) return "soat ko'rsatilmagan"
        if (hour != null && hour !in 0..23) return "soat 0 dan 23 gacha bo'lishi kerak"
        if (minute != null && minute !in 0..59) return "daqiqa 0 dan 59 gacha bo'lishi kerak"
        val offset = args.int("day_offset")
        if (offset != null && offset !in 0..6) return "kun siljishi 0 dan 6 gacha bo'lishi kerak"
        return null
    }

    override val functions = listOf(
        CommandFunction(
            name = "set_alarm",
            description = "Telefonda budilnik o'rnatadi. 24 soatlik formatda. Masalan \"ertaga 6:30\" -> hour=6, minute=30, day_offset=1. " +
                "\"Kechki 8\" -> hour=20. Kun ko'rsatilmasa day_offset berilmaydi (keyingi mos vaqt tanlanadi).",
            parameters = schema {
                integer("hour", "Soat, 0-23", required = true)
                integer("minute", "Daqiqa, 0-59 (standart 0)")
                integer("day_offset", "0 = bugun, 1 = ertaga, 2 = indinga va h.k. Ixtiyoriy.")
                string("label", "Budilnik nomi (ixtiyoriy)")
            },
            validate = { validateTime(it, requireHour = true) },
            execute = { args ->
                val hour = args.int("hour")!!
                val minute = args.int("minute") ?: 0
                val (alarm, result) = alarms.create(hour, minute, args.int("day_offset"), args.str("label"))
                if (!result.verified) {
                    CommandResult.fail("Budilnikni tizimda rejalashtirib bo'lmadi.")
                } else {
                    val warn = if (!result.exact) " Diqqat: aniq budilnik ruxsati yo'q, shuning uchun biroz kechikishi mumkin. \"Telefon ruxsatlari\" bo'limida \"Budilnik va eslatmalar\" ruxsatini yoqing." else ""
                    CommandResult.ok(
                        "Budilnik ${TimeUtils.formatFriendly(alarm.triggerAt)} ga o'rnatildi va tizimda tasdiqlandi.$warn",
                        buildJsonObject {
                            put("alarm_id", alarm.id)
                            put("time", TimeUtils.isoLocal(alarm.triggerAt))
                            put("exact", result.exact)
                        },
                    )
                }
            },
        ),
        CommandFunction(
            name = "cancel_alarm",
            description = "Budilnik(lar)ni o'chiradi. Vaqt berilsa faqat o'sha vaqtdagisini, berilmasa barcha faol budilniklarni.",
            parameters = schema {
                integer("hour", "O'chiriladigan budilnik soati (ixtiyoriy)")
                integer("minute", "Daqiqa (ixtiyoriy)")
            },
            validate = { validateTime(it, requireHour = false) },
            confirmation = { args ->
                if (args.int("hour") == null) {
                    val count = alarms.enabled().size
                    if (count > 1) "Barcha $count ta faol budilnik o'chirilsinmi?" else null
                } else null
            },
            execute = { args ->
                val count = alarms.cancelMatching(args.int("hour"), args.int("minute"))
                if (count == 0) CommandResult.fail("Mos keladigan faol budilnik topilmadi.")
                else CommandResult.ok("$count ta budilnik o'chirildi.")
            },
        ),
        CommandFunction(
            name = "list_alarms",
            description = "Faol budilniklar ro'yxatini qaytaradi.",
            parameters = schema(),
            execute = {
                val list = alarms.enabled()
                if (list.isEmpty()) CommandResult.ok("Faol budilnik yo'q.")
                else CommandResult.ok(
                    "${list.size} ta faol budilnik bor.",
                    JsonArray(list.map { a ->
                        buildJsonObject {
                            put("time", TimeUtils.formatFriendly(a.triggerAt))
                            put("label", a.label)
                        }
                    }),
                )
            },
        ),
    )
}
