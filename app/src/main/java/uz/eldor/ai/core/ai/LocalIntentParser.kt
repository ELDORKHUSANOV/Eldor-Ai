package uz.eldor.ai.core.ai

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.TextMatch

data class LocalIntent(val function: String, val args: JsonObject)

/**
 * Gemini mavjud bo'lmaganda (kalit yo'q yoki internet yo'q) eng muhim buyruqlarni oflayn aniqlaydi.
 * Faqat aniq va xavfsiz naqshlar; noaniq holatlarda null qaytaradi.
 */
object LocalIntentParser {
    private val TIME_HM = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})")
    private val TIME_H = Regex("soat\\s+(\\d{1,2})(?:\\s*(?:dan|da|ga))?(?:\\s+(\\d{1,2})\\s*(?:daqiqa|minut))?")
    private val OPEN_APP = Regex("^(?:iltimos\\s+)?(.+?)\\s+(?:och|ochib ber|ochgin|ochin|oching)$")
    private val OPEN_APP_RU = Regex("^(?:открой|открыть|запусти)\\s+(.+)$")
    private val OPEN_APP_EN = Regex("^(?:open|launch|start)\\s+(.+)$")

    /** Kichik harf, apostroflarsiz, tinish belgilarisiz (lekin "6:30" dagi ikki nuqta saqlanadi). */
    fun clean(input: String): String =
        input.lowercase()
            .replace(Regex("[\\u2018\\u2019\\u02BB\\u02BC`'´]"), "")
            .replace(Regex("[!?,;\"«»]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .trim()

    fun parse(input: String): LocalIntent? {
        val text = clean(input).removePrefix("eldor ").removePrefix("hey jarvis ").removePrefix("jarvis ").trim()
        if (text.isEmpty()) return null

        val isAlarm = text.contains("budilnik") || text.contains("будильник") || text.contains("alarm")
        val isOff = Regex("(ochir|bekor|отключи|выключи|удали|cancel|turn off)").containsMatchIn(text)

        if (isAlarm && isOff) {
            val (h, m) = extractTime(text) ?: (null to null)
            return LocalIntent("cancel_alarm", buildJsonObject {
                h?.let { put("hour", it) }
                m?.let { put("minute", it) }
            })
        }
        if (isAlarm) {
            val (h, m) = extractTime(text) ?: return null
            if (h == null || h !in 0..23 || (m ?: 0) !in 0..59) return null
            return LocalIntent("set_alarm", buildJsonObject {
                put("hour", h)
                put("minute", m ?: 0)
                when {
                    text.contains("ertaga") || text.contains("завтра") || text.contains("tomorrow") -> put("day_offset", 1)
                    text.contains("indinga") -> put("day_offset", 2)
                    text.contains("bugun") || text.contains("сегодня") || text.contains("today") -> put("day_offset", 0)
                }
            })
        }

        if (text.contains("chiroq") || text.contains("fonar") || text.contains("фонарик") || text.contains("flashlight")) {
            val on = !isOff
            return LocalIntent("toggle_flashlight", buildJsonObject { put("on", on) })
        }

        if (text.contains("batareya") || text.contains("zaryad") || text.contains("батарея")) {
            return LocalIntent("get_battery_status", JsonObject(emptyMap()))
        }

        val appName = OPEN_APP.find(text)?.groupValues?.get(1)
            ?: OPEN_APP_RU.find(text)?.groupValues?.get(1)
            ?: OPEN_APP_EN.find(text)?.groupValues?.get(1)
        if (appName != null) {
            val name = TextMatch.stripSuffix(appName).trim()
            if (name.isNotEmpty() && name.split(' ').size <= 3) {
                return LocalIntent("open_app", buildJsonObject { put("app_name", name) })
            }
        }
        return null
    }

    /** Soat va daqiqani ajratadi; "kechqurun/kechki" bo'lsa 12 soat qo'shadi. */
    fun extractTime(text: String): Pair<Int?, Int?>? {
        var hour: Int? = null
        var minute: Int? = null
        TIME_HM.find(text)?.let {
            hour = it.groupValues[1].toInt()
            minute = it.groupValues[2].toInt()
        } ?: TIME_H.find(text)?.let {
            hour = it.groupValues[1].toInt()
            minute = it.groupValues[2].toIntOrNull() ?: 0
        }
        val h = hour ?: return null
        val evening = text.contains("kechqurun") || text.contains("kechki") || text.contains("kechasi") ||
            text.contains("tushdan keyin") || text.contains("вечера") || text.contains("pm")
        val adjusted = if (evening && h in 1..11) h + 12 else h
        return adjusted to minute
    }
}
