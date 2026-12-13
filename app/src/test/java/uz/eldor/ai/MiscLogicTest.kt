package uz.eldor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.eldor.ai.core.ai.AssistantEngine
import uz.eldor.ai.core.ai.PromptBuilder
import uz.eldor.ai.core.voice.TtsManager
import uz.eldor.ai.data.remote.CurrencyService
import uz.eldor.ai.data.remote.WeatherService
import uz.eldor.ai.services.commands.ContactsHelper
import uz.eldor.ai.services.wakeword.WakeWordMatcher

class MiscLogicTest {
    @Test fun wakeWordDetection() {
        assertEquals("budilnik qo'y", WakeWordMatcher.find("Hey Jarvis, budilnik qo'y", "Hey Jarvis")!!.remainder)
        assertNotNull(WakeWordMatcher.find("хей джарвис", "Hey Jarvis"))
        assertNotNull(WakeWordMatcher.find("jarvis", "Hey Jarvis"))
        assertNull(WakeWordMatcher.find("bugun ob-havo qanday", "Hey Jarvis"))
        assertEquals("chiroqni yoq", WakeWordMatcher.find("Eldor chiroqni yoq", "Eldor")!!.remainder)
    }

    @Test fun yesNoParsing() {
        assertEquals(true, AssistantEngine.parseYesNo("Ha, albatta"))
        assertEquals(true, AssistantEngine.parseYesNo("да"))
        assertEquals(false, AssistantEngine.parseYesNo("yo'q kerak emas"))
        assertEquals(false, AssistantEngine.parseYesNo("нет"))
        assertNull(AssistantEngine.parseYesNo("bilmadim"))
    }

    @Test fun markdownStripping() {
        val s = PromptBuilder.stripMarkdown("## Sarlavha\n- **qalin** va `kod` [havola](https://x.uz)")
        assertFalse(s.contains("**"))
        assertFalse(s.contains("#"))
        assertFalse(s.contains("https"))
        assertTrue(s.contains("qalin"))
        assertTrue(s.contains("havola"))
    }

    @Test fun ttsChunking() {
        val text = "Birinchi gap. ".repeat(100)
        val chunks = TtsManager.splitForTts(text, 200)
        assertTrue(chunks.all { it.length <= 200 })
        assertEquals(text.trim().replace(" ", ""), chunks.joinToString("").replace(" ", ""))
    }

    @Test fun currencyCodes() {
        assertEquals("USD", CurrencyService.normalizeCode("dollar"))
        assertEquals("UZS", CurrencyService.normalizeCode("so'm"))
        assertEquals("EUR", CurrencyService.normalizeCode("yevro"))
        assertEquals("GBP", CurrencyService.normalizeCode("gbp"))
    }

    @Test fun weatherCodes() {
        assertEquals("ochiq osmon", WeatherService.describe(0))
        assertEquals("momaqaldiroq", WeatherService.describe(95))
    }

    @Test fun phoneNumberDetection() {
        assertTrue(ContactsHelper.looksLikeNumber("+998 90 123-45-67"))
        assertFalse(ContactsHelper.looksLikeNumber("Ali"))
        assertTrue(ContactsHelper.KINSHIP.getValue("onam").contains("mama"))
    }
}
