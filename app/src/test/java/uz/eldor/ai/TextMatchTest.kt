package uz.eldor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.eldor.ai.core.common.TextMatch

class TextMatchTest {
    @Test fun stripsUzbekSuffixes() {
        assertEquals("telegram", TextMatch.stripSuffix("Telegramni"))
        assertEquals("youtube", TextMatch.stripSuffix("YouTube'ni"))
        assertEquals("kamera", TextMatch.stripSuffix("kamerani"))
    }

    @Test fun findsBestApp() {
        val apps = listOf("Telegram", "YouTube", "YouTube Music", "Kamera", "Sozlamalar")
        assertEquals("Telegram", TextMatch.best("telegramni", apps) { it })
        assertEquals("YouTube", TextMatch.best("youtube", apps) { it })
        assertEquals("Telegram", TextMatch.best("telegrm", apps) { it })
        assertNull(TextMatch.best("whatsapp", apps) { it })
    }

    @Test fun apostropheVariantsNormalize() {
        assertEquals(TextMatch.normalize("o'chir"), TextMatch.normalize("o‘chir"))
        assertEquals(TextMatch.normalize("o'chir"), TextMatch.normalize("oʻchir"))
    }
}
