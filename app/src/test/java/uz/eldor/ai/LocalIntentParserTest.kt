package uz.eldor.ai

import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.eldor.ai.core.ai.LocalIntentParser

class LocalIntentParserTest {
    @Test fun alarmTomorrowWithMinutes() {
        val i = LocalIntentParser.parse("Eldor, ertaga soat 6:30 ga budilnik qo'y.")!!
        assertEquals("set_alarm", i.function)
        assertEquals(6, i.args["hour"]!!.jsonPrimitive.int)
        assertEquals(30, i.args["minute"]!!.jsonPrimitive.int)
        assertEquals(1, i.args["day_offset"]!!.jsonPrimitive.int)
    }

    @Test fun alarmHourOnly() {
        val i = LocalIntentParser.parse("Soat 8 ga budilnik o'rnat")!!
        assertEquals("set_alarm", i.function)
        assertEquals(8, i.args["hour"]!!.jsonPrimitive.int)
        assertEquals(0, i.args["minute"]!!.jsonPrimitive.int)
    }

    @Test fun eveningAddsTwelve() {
        val i = LocalIntentParser.parse("kechqurun soat 9 ga budilnik qo'y")!!
        assertEquals(21, i.args["hour"]!!.jsonPrimitive.int)
    }

    @Test fun cancelAlarm() {
        assertEquals("cancel_alarm", LocalIntentParser.parse("Budilnikni o'chir")!!.function)
        assertEquals("cancel_alarm", LocalIntentParser.parse("Budilnikni oʻchir")!!.function)
    }

    @Test fun openApps() {
        val t = LocalIntentParser.parse("Telegramni och")!!
        assertEquals("open_app", t.function)
        assertEquals("telegram", t.args["app_name"]!!.jsonPrimitive.content)
        assertEquals("youtube", LocalIntentParser.parse("YouTube'ni och")!!.args["app_name"]!!.jsonPrimitive.content)
        assertEquals("kamera", LocalIntentParser.parse("Kamerani och")!!.args["app_name"]!!.jsonPrimitive.content)
        assertEquals("telegram", LocalIntentParser.parse("открой telegram")!!.args["app_name"]!!.jsonPrimitive.content)
    }

    @Test fun flashlight() {
        assertTrue(LocalIntentParser.parse("Chiroqni yoq")!!.args["on"]!!.jsonPrimitive.boolean)
        assertFalse(LocalIntentParser.parse("chiroqni o'chir")!!.args["on"]!!.jsonPrimitive.boolean)
    }

    @Test fun ordinaryQuestionsAreNotCommands() {
        assertNull(LocalIntentParser.parse("Kvant fizikasi nima?"))
        assertNull(LocalIntentParser.parse("Menga she'r yozib ber"))
    }
}
