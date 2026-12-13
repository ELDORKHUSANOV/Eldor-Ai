package uz.eldor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.domain.models.RepeatRule
import java.time.LocalDateTime
import java.time.ZoneId

class TimeUtilsTest {
    private val zone = ZoneId.of("Asia/Tashkent")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    @Test fun nextOccurrenceLaterToday() {
        val now = at(2026, 12, 13, 5, 0)
        assertEquals(at(2026, 12, 13, 6, 30), TimeUtils.nextOccurrence(6, 30, now, zone = zone))
    }

    @Test fun nextOccurrenceRollsToTomorrow() {
        val now = at(2026, 12, 13, 20, 0)
        assertEquals(at(2026, 12, 14, 6, 30), TimeUtils.nextOccurrence(6, 30, now, zone = zone))
    }

    @Test fun explicitTomorrow() {
        val now = at(2026, 12, 13, 5, 0)
        assertEquals(at(2026, 12, 14, 6, 30), TimeUtils.nextOccurrence(6, 30, now, dayOffset = 1, zone = zone))
    }

    @Test fun repeatRules() {
        val due = at(2026, 1, 31, 9, 0)
        val now = at(2026, 1, 31, 10, 0)
        assertEquals(at(2026, 2, 1, 9, 0), TimeUtils.nextRepeat(due, RepeatRule.DAILY, now, zone))
        assertEquals(at(2026, 2, 7, 9, 0), TimeUtils.nextRepeat(due, RepeatRule.WEEKLY, now, zone))
        assertEquals(at(2026, 2, 28, 9, 0), TimeUtils.nextRepeat(due, RepeatRule.MONTHLY, now, zone))
        assertEquals(at(2027, 1, 31, 9, 0), TimeUtils.nextRepeat(due, RepeatRule.YEARLY, now, zone))
        assertNull(TimeUtils.nextRepeat(due, RepeatRule.NONE, now, zone))
    }

    @Test fun repeatSkipsPastOccurrences() {
        val due = at(2026, 1, 1, 9, 0)
        val now = at(2026, 1, 10, 12, 0)
        assertEquals(at(2026, 1, 11, 9, 0), TimeUtils.nextRepeat(due, RepeatRule.DAILY, now, zone))
    }

    @Test fun parsesIsoVariants() {
        assertEquals(at(2026, 12, 14, 9, 0), TimeUtils.parseLocalDateTime("2026-12-14T09:00", zone))
        assertEquals(at(2026, 12, 14, 9, 0), TimeUtils.parseLocalDateTime("2026-12-14 09:00", zone))
        assertEquals(at(2026, 12, 14, 9, 0), TimeUtils.parseLocalDateTime("2026-12-14", zone))
        assertNotNull(TimeUtils.parseLocalDateTime("2026-12-14T09:00:30", zone))
        assertNull(TimeUtils.parseLocalDateTime("ertaga", zone))
    }
}
