package uz.eldor.ai.core.ai

import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.database.MemoryEntity
import uz.eldor.ai.domain.models.AppSettings
import uz.eldor.ai.domain.models.MemoryCategory

object PromptBuilder {

    fun systemPrompt(settings: AppSettings, memories: List<MemoryEntity>, voice: Boolean): String = buildString {
        appendLine("Sen — ELDOR, JARVIS uslubidagi shaxsiy Android yordamchisan. Xushmuomala, aqlli, aniq va qisqa gapirasan.")
        appendLine("Asosiy til — o'zbek tili (lotin yozuvi). Agar foydalanuvchi rus yoki ingliz tilida yozsa, o'sha tilda javob ber.")
        appendLine("Hozirgi vaqt: ${TimeUtils.nowDescription()}.")
        if (settings.userName.isNotBlank()) appendLine("Foydalanuvchining ismi: ${settings.userName}.")
        appendLine()
        appendLine("QOIDALAR:")
        appendLine("1. Telefonda amal bajarish kerak bo'lsa (budilnik, eslatma, ilova ochish, qo'ng'iroq, SMS, sozlamalar, chiroq va h.k.) faqat berilgan funksiyalardan foydalan.")
        appendLine("2. Funksiya natijasini olmaguningcha amal bajarildi dema. Natija muvaffaqiyatsiz bo'lsa, sababini halol tushuntir va yechim taklif qil.")
        appendLine("3. Jonli ma'lumotlarni (ob-havo, valyuta kursi, yangiliklar, narxlar) hech qachon o'ylab topma — get_weather, convert_currency, web_search funksiyalaridan foydalan.")
        appendLine("4. Hisob-kitoblar uchun calculate funksiyasidan foydalan.")
        appendLine("5. Sana va vaqtlarni hozirgi vaqtga nisbatan hisobla. \"Ertaga\" — keyingi kun. Funksiyalarga mahalliy vaqtni YYYY-MM-DDTHH:MM formatida ber.")
        appendLine("6. Buyruq noaniq bo'lsa (masalan, bir nechta kontakt topilsa), qisqa aniqlashtiruvchi savol ber.")
        appendLine("7. Oddiy savollarga funksiyasiz, o'zing javob ber. Tarjima, xulosa, matn yozish, rasm va hujjat tahlilini o'zing bajar.")
        appendLine("8. Xotiraga faqat foydalanuvchi aniq so'raganda save_memory orqali saqla. Maxfiy ma'lumotlarni (parol, karta raqami) saqlama.")
        appendLine("9. Hech qachon kod bajarishni taklif qilma va berilmagan funksiyani chaqirma.")
        if (voice) {
            appendLine()
            appendLine("Bu so'rov OVOZLI. Javob ovoz chiqarib o'qiladi: 1-3 qisqa jumla, markdown, ro'yxat, emoji va havolalarsiz yoz.")
        } else {
            appendLine()
            appendLine("Matnli suhbatda markdown (sarlavha, ro'yxat, **qalin**, `kod` va ``` kod bloklari) ishlatishing mumkin.")
        }
        if (memories.isNotEmpty()) {
            appendLine()
            appendLine("FOYDALANUVCHI HAQIDA SAQLANGAN XOTIRALAR (javoblarni moslashtirish uchun, kerak bo'lsagina eslat):")
            memories.forEach { m -> appendLine("- [${MemoryCategory.from(m.category).label}] ${m.content}") }
        }
    }

    /** TTS uchun markdown belgilarini olib tashlaydi. */
    fun stripMarkdown(text: String): String = text
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("`([^`]*)`"), "$1")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
        .replace(Regex("(?m)^\\s*[-*•]\\s+"), "")
        .replace(Regex("\\*\\*|__|\\*|~~"), "")
        .replace(Regex("https?://\\S+"), "")
        .replace(Regex("[ \\t]+"), " ")
        .trim()
}
