package uz.eldor.ai.services.commands

import android.content.Context
import android.content.Intent
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.Calculator
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.network.gemini.Content
import uz.eldor.ai.core.network.gemini.GeminiClient
import uz.eldor.ai.core.network.gemini.GenerateContentRequest
import uz.eldor.ai.core.network.gemini.Part
import uz.eldor.ai.core.network.gemini.Tool
import uz.eldor.ai.data.local.SettingsRepository
import uz.eldor.ai.data.remote.CurrencyService
import uz.eldor.ai.data.remote.InfoServiceException
import uz.eldor.ai.data.remote.WeatherService
import uz.eldor.ai.data.repositories.MemoryRepository
import uz.eldor.ai.domain.models.MemoryCategory
import uz.eldor.ai.services.notifications.NotificationStore
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/* ======================= Jonli ma'lumotlar: ob-havo, valyuta, hisob, qidiruv ======================= */

@Singleton
class InfoCommand @Inject constructor(
    private val weather: WeatherService,
    private val currency: CurrencyService,
    private val location: LocationProvider,
    private val gemini: GeminiClient,
    private val settings: SettingsRepository,
) : CommandModule {

    private fun fmt(v: Double?): String = v?.let { "%.0f".format(Locale.US, it) } ?: "?"

    override val functions = listOf(
        CommandFunction(
            name = "get_weather",
            description = "Haqiqiy ob-havo ma'lumoti (Open-Meteo): hozirgi holat va 3 kunlik prognoz. " +
                "Shahar berilmasa, foydalanuvchi joylashuvi ishlatiladi (ruxsat bo'lsa). Ob-havoni hech qachon taxmin qilmang.",
            parameters = schema { string("city", "Shahar nomi (ixtiyoriy)") },
            execute = { args ->
                try {
                    val city = args.str("city")
                    val report = if (city != null) weather.byCity(city) else {
                        val loc = location.current()
                            ?: throw InfoServiceException("Shahar ko'rsatilmagan va joylashuvni aniqlab bo'lmadi. Shahar nomini ayting.")
                        val name = location.address(loc) ?: "Joriy joylashuv"
                        uz.eldor.ai.data.remote.WeatherReport(name, weather.forecast(loc.latitude, loc.longitude))
                    }
                    val c = report.forecast.current
                    val d = report.forecast.daily
                    val days: List<JsonObject> = if (d == null) emptyList() else d.time.indices.map { i ->
                        buildJsonObject {
                            put("date", d.time[i])
                            put("min", fmt(d.min.getOrNull(i)))
                            put("max", fmt(d.max.getOrNull(i)))
                            put("condition", WeatherService.describe(d.code.getOrNull(i)))
                            d.rainChance.getOrNull(i)?.let { put("precipitation_chance_percent", it) }
                        }
                    }
                    CommandResult.ok(
                        "${report.place}: hozir ${fmt(c?.temperature)}°C (his qilinishi ${fmt(c?.apparent)}°C), " +
                            "${WeatherService.describe(c?.code)}, shamol ${fmt(c?.wind)} m/s, namlik ${fmt(c?.humidity)}%.",
                        buildJsonObject {
                            put("place", report.place)
                            put("source", "Open-Meteo")
                            put("forecast", JsonArray(days))
                        },
                    )
                } catch (e: InfoServiceException) {
                    CommandResult.fail(e.message ?: Uz.Errors.GENERIC)
                }
            },
        ),
        CommandFunction(
            name = "convert_currency",
            description = "O'zbekiston Markaziy bankining rasmiy kursi bo'yicha valyuta konvertatsiyasi. Kodlar: UZS, USD, EUR, RUB, KZT va h.k.",
            parameters = schema {
                number("amount", "Miqdor", required = true)
                string("from", "Qaysi valyutadan (masalan USD)", required = true)
                string("to", "Qaysi valyutaga (masalan UZS)", required = true)
            },
            validate = { args ->
                when {
                    args.num("amount") == null -> "amount noto'g'ri"
                    args.str("from") == null || args.str("to") == null -> "valyuta ko'rsatilmagan"
                    else -> null
                }
            },
            execute = { args ->
                try {
                    val r = currency.convert(args.num("amount")!!, args.str("from")!!, args.str("to")!!)
                    val formatted = String.format(Locale.US, "%,.2f", r.result).replace(',', ' ')
                    CommandResult.ok(
                        "${Calculator.format(r.amount)} ${r.from} = $formatted ${r.to} (Markaziy bank kursi, ${r.date ?: "bugun"}).",
                        buildJsonObject { put("result", r.result); put("rate_date", r.date ?: "") },
                    )
                } catch (e: InfoServiceException) {
                    CommandResult.fail(e.message ?: Uz.Errors.GENERIC)
                }
            },
        ),
        CommandFunction(
            name = "calculate",
            description = "Matematik ifodani aniq hisoblaydi: + - * / ^ %, sqrt, sin, cos, tan (gradus), ln, log, pi. Hisob-kitoblarni o'zingiz qilmang, shu funksiyadan foydalaning.",
            parameters = schema { string("expression", "Ifoda, masalan (12.5*4)^2/3", required = true) },
            validate = { if (it.str("expression") == null) "expression bo'sh" else null },
            execute = { args ->
                try {
                    val v = Calculator.evaluate(args.str("expression")!!)
                    CommandResult.ok("${args.str("expression")} = ${Calculator.format(v)}", buildJsonObject { put("result", v) })
                } catch (e: Calculator.CalcException) {
                    CommandResult.fail("Hisoblab bo'lmadi: ${e.message}")
                }
            },
        ),
        CommandFunction(
            name = "web_search",
            description = "Internetdan dolzarb ma'lumot qidiradi (Google Search orqali). Yangiliklar, narxlar, voqealar, yangi faktlar uchun. " +
                "Javobni manbalari bilan qaytaradi.",
            parameters = schema { string("query", "Qidiruv so'rovi", required = true) },
            validate = { if (it.str("query") == null) "query bo'sh" else null },
            execute = { args ->
                try {
                    val response = gemini.generate(
                        settings.current().model,
                        GenerateContentRequest(
                            contents = listOf(Content("user", listOf(Part(text = args.str("query")!!)))),
                            systemInstruction = Content(parts = listOf(Part(text = "Google qidiruvidan foydalanib, savolga qisqa va aniq javob ber. Bugungi sana: ${TimeUtils.nowDescription()}."))),
                            tools = listOf(Tool(googleSearch = JsonObject(emptyMap()))),
                        ),
                    )
                    val candidate = response.candidates?.firstOrNull()
                    val text = candidate?.content?.parts?.mapNotNull { it.text }?.joinToString("").orEmpty()
                    val sources = extractSources(candidate?.groundingMetadata)
                    if (text.isBlank()) CommandResult.fail("Qidiruv natija bermadi.")
                    else CommandResult.ok(text, buildJsonObject { put("sources", JsonArray(sources)) })
                } catch (e: Exception) {
                    CommandResult.fail("Internetdan qidirib bo'lmadi: ${GeminiClient.userMessage(e)}")
                }
            },
        ),
        CommandFunction(
            name = "get_current_datetime",
            description = "Hozirgi sana, vaqt va hafta kunini qaytaradi.",
            parameters = schema(),
            execute = { CommandResult.ok(TimeUtils.nowDescription()) },
        ),
    )

    private fun extractSources(meta: JsonObject?): List<JsonObject> = runCatching {
        meta?.get("groundingChunks")?.jsonArray?.mapNotNull { chunk ->
            val web = chunk.jsonObject["web"]?.jsonObject ?: return@mapNotNull null
            buildJsonObject {
                put("title", web["title"]?.jsonPrimitive?.contentOrNull ?: "")
                put("url", web["uri"]?.jsonPrimitive?.contentOrNull ?: "")
            }
        }?.take(5)
    }.getOrNull().orEmpty()
}

/* ======================= Shaxsiy xotira ======================= */

@Singleton
class MemoryCommand @Inject constructor(
    private val memory: MemoryRepository,
) : CommandModule {
    override val functions = listOf(
        CommandFunction(
            name = "save_memory",
            description = "Foydalanuvchi aniq so'raganda (\"eslab qol\", \"yodda tut\") uning afzalligi, odati yoki muhim ma'lumotini xotiraga saqlaydi. " +
                "Parollar, karta raqamlari kabi maxfiy ma'lumotlarni hech qachon saqlamang. Foydalanuvchi tasdiqlashi so'raladi.",
            parameters = schema {
                string("content", "Saqlanadigan ma'lumot, qisqa jumla", required = true)
                string("category", "Toifa", enum = MemoryCategory.entries.map { it.name })
            },
            validate = { args ->
                val c = args.str("content")
                when {
                    c == null -> "content bo'sh"
                    c.length > 500 -> "juda uzun"
                    Regex("\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{4}\\b").containsMatchIn(c) -> "karta raqamiga o'xshash maxfiy ma'lumot saqlanmaydi"
                    c.contains("parol", true) || c.contains("password", true) -> "parollar saqlanmaydi"
                    else -> null
                }
            },
            confirmation = { args -> Uz.Memory.SAVE_CONFIRM.format(args.str("content")) },
            execute = { args ->
                memory.add(args.str("content")!!, MemoryCategory.from(args.str("category")))
                CommandResult.ok("Xotiraga saqlandi.")
            },
        ),
        CommandFunction(
            name = "list_memories",
            description = "Saqlangan shaxsiy xotiralar ro'yxati.",
            parameters = schema(),
            execute = {
                val list = memory.latest(30)
                CommandResult.ok(
                    if (list.isEmpty()) "Xotira bo'sh." else "${list.size} ta xotira.",
                    JsonArray(list.map { m -> buildJsonObject { put("content", m.content); put("category", MemoryCategory.from(m.category).label) } }),
                )
            },
        ),
    )
}

/* ======================= Bildirishnomalar ======================= */

@Singleton
class NotificationCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launcher: IntentLauncher,
) : CommandModule {
    override val functions = listOf(
        CommandFunction(
            name = "read_notifications",
            description = "Foydalanuvchi ruxsat bergan bo'lsa, so'nggi bildirishnomalarni qaytaradi (\"bildirishnomalarimni o'qib ber\").",
            parameters = schema {
                integer("limit", "Nechta (standart 5, maksimal 15)")
                string("app", "Faqat shu ilova bildirishnomalari (ixtiyoriy), masalan Telegram")
            },
            execute = { args ->
                if (!NotificationStore.isAccessGranted(context)) {
                    launcher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Bildirishnomalarga ruxsat")
                    CommandResult.fail("Bildirishnomalarni o'qishga ruxsat berilmagan. Sozlamalar oynasida ELDOR AI'ga ruxsat bering.")
                } else {
                    val limit = (args.int("limit") ?: 5).coerceIn(1, 15)
                    val app = args.str("app")
                    val items = NotificationStore.items.value
                        .filter { app == null || it.appName.contains(app, ignoreCase = true) }
                        .take(limit)
                    if (items.isEmpty()) CommandResult.ok("Yangi bildirishnoma yo'q.")
                    else CommandResult.ok(
                        "${items.size} ta bildirishnoma.",
                        JsonArray(items.map { n ->
                            buildJsonObject {
                                put("app", n.appName)
                                put("title", n.title)
                                put("text", n.text)
                                put("time", TimeUtils.formatFriendly(n.postedAt))
                            }
                        }),
                    )
                }
            },
        ),
    )
}
