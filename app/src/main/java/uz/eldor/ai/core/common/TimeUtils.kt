package uz.eldor.ai.core.common

import uz.eldor.ai.domain.models.RepeatRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object TimeUtils {
    private val MONTHS = listOf(
        "yanvar", "fevral", "mart", "aprel", "may", "iyun",
        "iyul", "avgust", "sentabr", "oktabr", "noyabr", "dekabr",
    )
    private val WEEKDAYS = listOf("Dushanba", "Seshanba", "Chorshanba", "Payshanba", "Juma", "Shanba", "Yakshanba")
    private val HM = DateTimeFormatter.ofPattern("HH:mm")

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun toZoned(millis: Long, zone: ZoneId = zone()): ZonedDateTime = Instant.ofEpochMilli(millis).atZone(zone)

    /**
     * Berilgan soat va daqiqaning keyingi sodir bo'lish vaqti.
     * dayOffset berilsa (0 = bugun, 1 = ertaga), aynan o'sha kun; aks holda vaqt o'tgan bo'lsa ertangi kun.
     */
    fun nextOccurrence(hour: Int, minute: Int, nowMillis: Long, dayOffset: Int? = null, zone: ZoneId = zone()): Long {
        val now = toZoned(nowMillis, zone)
        var target = now.toLocalDate().atTime(LocalTime.of(hour, minute)).atZone(zone)
        if (dayOffset != null) {
            target = target.plusDays(dayOffset.toLong())
            if (!target.isAfter(now)) target = target.plusDays(1)
        } else if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        return target.toInstant().toEpochMilli()
    }

    /** Takrorlanuvchi vazifa uchun keyingi muddat (o'tmishda qolmaguncha suriladi). */
    fun nextRepeat(dueMillis: Long, rule: RepeatRule, nowMillis: Long, zone: ZoneId = zone()): Long? {
        if (rule == RepeatRule.NONE) return null
        var next = toZoned(dueMillis, zone)
        var guard = 0
        do {
            next = when (rule) {
                RepeatRule.DAILY -> next.plusDays(1)
                RepeatRule.WEEKLY -> next.plusWeeks(1)
                RepeatRule.MONTHLY -> next.plusMonths(1)
                RepeatRule.YEARLY -> next.plusYears(1)
                RepeatRule.NONE -> return null
            }
            guard++
        } while (next.toInstant().toEpochMilli() <= nowMillis && guard < 5000)
        return next.toInstant().toEpochMilli()
    }

    /** "2026-12-14T09:00" yoki "2026-12-14 09:00" yoki "2026-12-14" ko'rinishidagi sanani o'qiydi. */
    fun parseLocalDateTime(value: String, zone: ZoneId = zone()): Long? {
        val v = value.trim().replace(' ', 'T')
        return runCatching { LocalDateTime.parse(v).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse("${v}:00").atZone(zone).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(v).atTime(9, 0).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
    }

    fun startOfDay(millis: Long, zone: ZoneId = zone()): Long =
        toZoned(millis, zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfDay(millis: Long, zone: ZoneId = zone()): Long = startOfDay(millis, zone) + 86_400_000L - 1

    fun formatTime(millis: Long): String = toZoned(millis).format(HM)

    fun formatDate(millis: Long): String {
        val d = toZoned(millis)
        return "${d.dayOfMonth}-${MONTHS[d.monthValue - 1]}"
    }

    /** Foydalanuvchiga qulay ko'rinish: "Bugun, 09:00", "Ertaga, 06:30", "Juma, 15-dekabr 18:00". */
    fun formatFriendly(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val d = toZoned(millis)
        val today = toZoned(nowMillis).toLocalDate()
        val dayPart = when (d.toLocalDate()) {
            today -> Uz.Common.TODAY
            today.plusDays(1) -> Uz.Common.TOMORROW
            else -> "${WEEKDAYS[d.dayOfWeek.value - 1]}, ${d.dayOfMonth}-${MONTHS[d.monthValue - 1]}" +
                if (d.year != today.year) " ${d.year}" else ""
        }
        return "$dayPart, ${d.format(HM)}"
    }

    /** Gemini uchun hozirgi vaqt tavsifi. */
    fun nowDescription(nowMillis: Long = System.currentTimeMillis()): String {
        val d = toZoned(nowMillis)
        return "${d.toLocalDate()} ${d.format(HM)} (${WEEKDAYS[d.dayOfWeek.value - 1]}), vaqt mintaqasi: ${d.zone.id}"
    }

    fun isoLocal(millis: Long): String =
        toZoned(millis).toLocalDateTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).substring(0, 16)
}
