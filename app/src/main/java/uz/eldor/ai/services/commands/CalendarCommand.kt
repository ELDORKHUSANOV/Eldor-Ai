package uz.eldor.ai.services.commands

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.data.repositories.TaskRepository
import uz.eldor.ai.domain.models.TaskType
import javax.inject.Inject
import javax.inject.Singleton

data class CalendarEventInfo(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

@Singleton
class CalendarCommand @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tasks: TaskRepository,
    private val launcher: IntentLauncher,
) : CommandModule {

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Tizim kalendaridagi tadbirlarni o'qiydi (faqat ruxsat berilgan bo'lsa). */
    fun readSystemEvents(from: Long, to: Long): List<CalendarEventInfo> {
        if (!hasCalendarPermission()) return emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val result = mutableListOf<CalendarEventInfo>()
        runCatching {
            context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    result += CalendarEventInfo(
                        title = c.getString(0).orEmpty(),
                        begin = c.getLong(1),
                        end = c.getLong(2),
                        allDay = c.getInt(3) == 1,
                    )
                }
            }
        }
        return result
    }

    override val functions = listOf(
        CommandFunction(
            name = "add_calendar_event",
            description = "Uchrashuv yoki tadbirni ELDOR eslatmalariga qo'shadi va tizim kalendarida qo'shish oynasini ochadi (foydalanuvchi u yerda saqlaydi).",
            parameters = schema {
                string("title", "Tadbir nomi", required = true)
                string("start", "Boshlanish vaqti, YYYY-MM-DDTHH:MM", required = true)
                string("end", "Tugash vaqti (ixtiyoriy), YYYY-MM-DDTHH:MM")
                string("location", "Manzil (ixtiyoriy)")
                string("description", "Izoh (ixtiyoriy)")
                boolean("open_system_calendar", "Tizim kalendarini ochish kerakmi (standart: true)")
            },
            validate = { args ->
                when {
                    args.str("title") == null -> "title bo'sh"
                    args.str("start")?.let { TimeUtils.parseLocalDateTime(it) } == null -> "start formati noto'g'ri"
                    else -> null
                }
            },
            execute = { args ->
                val start = TimeUtils.parseLocalDateTime(args.str("start")!!)!!
                val end = args.str("end")?.let { TimeUtils.parseLocalDateTime(it) } ?: (start + 3_600_000L)
                val title = args.str("title")!!
                tasks.add(
                    title = title, description = listOfNotNull(args.str("location"), args.str("description")).joinToString(" • "),
                    type = TaskType.EVENT, dueAt = start, notify = start > System.currentTimeMillis(),
                )
                val local = "\"$title\" ${TimeUtils.formatFriendly(start)} ga ELDOR eslatmalariga qo'shildi."
                if (args.bool("open_system_calendar") == false) {
                    CommandResult.ok(local)
                } else {
                    val intent = Intent(Intent.ACTION_INSERT)
                        .setData(CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.Events.TITLE, title)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
                        .apply {
                            args.str("location")?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
                            args.str("description")?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
                        }
                    when (launcher.launch(intent, "Kalendarga qo'shish: $title")) {
                        LaunchOutcome.OPENED -> CommandResult.ok("$local Tizim kalendari ochildi — saqlash tugmasini bosing.")
                        LaunchOutcome.NOT_FOUND -> CommandResult.ok("$local Qurilmada kalendar ilovasi topilmadi.")
                        LaunchOutcome.NOTIFIED_BACKGROUND -> CommandResult.ok("$local Tizim kalendariga qo'shish uchun bildirishnomani bosing.")
                    }
                }
            },
        ),
        CommandFunction(
            name = "get_schedule",
            description = "Bugungi yoki ertangi rejalar: ELDOR vazifalari va (ruxsat bo'lsa) tizim kalendaridagi tadbirlar.",
            parameters = schema { string("day", "Qaysi kun", required = true, enum = listOf("today", "tomorrow")) },
            execute = { args ->
                val day = System.currentTimeMillis() + if (args.str("day") == "tomorrow") 86_400_000L else 0L
                val local = tasks.forDay(day)
                val system = readSystemEvents(TimeUtils.startOfDay(day), TimeUtils.endOfDay(day))
                val items = JsonArray(
                    local.map { it.toJson() } + system.map { e ->
                        buildJsonObject {
                            put("title", e.title)
                            put("source", "Tizim kalendari")
                            put("time", if (e.allDay) "Kun bo'yi" else "${TimeUtils.formatTime(e.begin)}–${TimeUtils.formatTime(e.end)}")
                        }
                    }
                )
                val note = if (!hasCalendarPermission()) " (Tizim kalendari o'qilmadi: kalendar ruxsati berilmagan.)" else ""
                CommandResult.ok(
                    if (items.isEmpty()) "Bu kun uchun reja topilmadi.$note" else "${items.size} ta reja topildi.$note",
                    items,
                )
            },
        ),
    )
}
