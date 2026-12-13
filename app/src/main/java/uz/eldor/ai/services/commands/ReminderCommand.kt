package uz.eldor.ai.services.commands

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.database.TaskEntity
import uz.eldor.ai.data.repositories.TaskRepository
import uz.eldor.ai.domain.models.RepeatRule
import uz.eldor.ai.domain.models.TaskType
import javax.inject.Inject
import javax.inject.Singleton

internal fun TaskEntity.toJson(): JsonObject = buildJsonObject {
    put("id", id)
    put("title", title)
    put("type", TaskType.from(type).label)
    dueAt?.let { put("due", TimeUtils.formatFriendly(it)) }
    put("repeat", RepeatRule.from(repeat).label)
    put("completed", completed)
}

@Singleton
class ReminderCommand @Inject constructor(
    private val tasks: TaskRepository,
) : CommandModule {

    private fun validateDate(args: JsonObject, field: String, required: Boolean): String? {
        val raw = args.str(field) ?: return if (required) "$field ko'rsatilmagan" else null
        return if (TimeUtils.parseLocalDateTime(raw) == null) "$field formati noto'g'ri, kerakli format: YYYY-MM-DDTHH:MM" else null
    }

    override val functions = listOf(
        CommandFunction(
            name = "create_reminder",
            description = "Belgilangan vaqtda bildirishnoma beradigan eslatma yaratadi (\"ertaga soat 9 da uchrashuv borligini eslat\"). " +
                "Vaqtni joriy sanaga nisbatan hisoblab, mahalliy vaqtda ISO formatda bering.",
            parameters = schema {
                string("text", "Eslatma matni", required = true)
                string("datetime", "Mahalliy vaqt, format YYYY-MM-DDTHH:MM", required = true)
                string("repeat", "Takrorlanish", enum = RepeatRule.entries.map { it.name })
                string("type", "Turi", enum = listOf("REMINDER", "EVENT", "BIRTHDAY", "IMPORTANT_DATE"))
            },
            validate = { args ->
                if (args.str("text") == null) "text bo'sh" else validateDate(args, "datetime", required = true)
            },
            execute = { args ->
                val due = TimeUtils.parseLocalDateTime(args.str("datetime")!!)!!
                val repeat = RepeatRule.from(args.str("repeat"))
                if (due < System.currentTimeMillis() && repeat == RepeatRule.NONE) {
                    CommandResult.fail("Ko'rsatilgan vaqt allaqachon o'tib ketgan: ${TimeUtils.formatFriendly(due)}.")
                } else {
                    val type = TaskType.from(args.str("type") ?: "REMINDER")
                    val (task, result) = tasks.add(
                        title = args.str("text")!!, type = type, dueAt = due, repeat = repeat, notify = true,
                    )
                    val warn = if (result != null && !result.exact) " Aniq budilnik ruxsati yo'qligi sababli bir necha daqiqa kechikishi mumkin." else ""
                    if (result?.verified == true) {
                        CommandResult.ok("Eslatma ${TimeUtils.formatFriendly(due)} ga o'rnatildi.$warn", task.toJson())
                    } else {
                        CommandResult.ok("Eslatma saqlandi, lekin bildirishnoma rejalashtirilmadi (vaqt o'tgan bo'lishi mumkin).", task.toJson())
                    }
                }
            },
        ),
        CommandFunction(
            name = "add_task",
            description = "Vazifalar ro'yxatiga yangi vazifa qo'shadi. Muddat ixtiyoriy.",
            parameters = schema {
                string("title", "Vazifa nomi", required = true)
                string("due_datetime", "Muddat (ixtiyoriy), format YYYY-MM-DDTHH:MM")
                string("description", "Qo'shimcha izoh (ixtiyoriy)")
            },
            validate = { args -> if (args.str("title") == null) "title bo'sh" else validateDate(args, "due_datetime", required = false) },
            execute = { args ->
                val due = args.str("due_datetime")?.let { TimeUtils.parseLocalDateTime(it) }
                val (task, _) = tasks.add(
                    title = args.str("title")!!, description = args.str("description").orEmpty(),
                    type = TaskType.TASK, dueAt = due, notify = due != null,
                )
                CommandResult.ok("Vazifa qo'shildi: \"${task.title}\"" + (due?.let { ", muddati ${TimeUtils.formatFriendly(it)}" } ?: "") + ".", task.toJson())
            },
        ),
        CommandFunction(
            name = "list_tasks",
            description = "Vazifa va eslatmalarni qaytaradi: today = bugungi, tomorrow = ertangi, open = bajarilmagan barchasi.",
            parameters = schema { string("scope", "Qamrov", required = true, enum = listOf("today", "tomorrow", "open")) },
            execute = { args ->
                val now = System.currentTimeMillis()
                val list = when (args.str("scope")) {
                    "tomorrow" -> tasks.forDay(now + 86_400_000L)
                    "open" -> tasks.open()
                    else -> tasks.forDay(now) + tasks.open().filter { it.dueAt == null }
                }
                CommandResult.ok(
                    if (list.isEmpty()) "Ro'yxat bo'sh." else "${list.size} ta yozuv topildi.",
                    JsonArray(list.distinctBy { it.id }.map { it.toJson() }),
                )
            },
        ),
        CommandFunction(
            name = "complete_task",
            description = "Nomi bo'yicha vazifani bajarilgan deb belgilaydi.",
            parameters = schema { string("title", "Vazifa nomi yoki uning bir qismi", required = true) },
            validate = { if (it.str("title") == null) "title bo'sh" else null },
            execute = { args ->
                val q = args.str("title")!!.lowercase()
                val matches = tasks.open().filter { it.title.lowercase().contains(q) || q.contains(it.title.lowercase()) }
                when {
                    matches.isEmpty() -> CommandResult.fail("\"${args.str("title")}\" nomli bajarilmagan vazifa topilmadi.")
                    matches.size > 1 -> CommandResult.fail(
                        "Bir nechta mos vazifa topildi, aniqlashtiring.",
                    ).copy(data = JsonArray(matches.map { it.toJson() }))
                    else -> {
                        tasks.setCompleted(matches.first(), true)
                        CommandResult.ok("\"${matches.first().title}\" bajarildi deb belgilandi.")
                    }
                }
            },
        ),
    )
}
