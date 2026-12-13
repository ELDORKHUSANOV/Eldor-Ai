package uz.eldor.ai.data.repositories

import kotlinx.coroutines.flow.Flow
import uz.eldor.ai.core.common.TimeUtils
import uz.eldor.ai.core.common.Uz
import uz.eldor.ai.core.database.AlarmDao
import uz.eldor.ai.core.database.AlarmEntity
import uz.eldor.ai.core.database.CommandUsageDao
import uz.eldor.ai.core.database.CommandUsageEntity
import uz.eldor.ai.core.database.ConversationDao
import uz.eldor.ai.core.database.ConversationEntity
import uz.eldor.ai.core.database.ConversationSummary
import uz.eldor.ai.core.database.MemoryDao
import uz.eldor.ai.core.database.MemoryEntity
import uz.eldor.ai.core.database.MessageDao
import uz.eldor.ai.core.database.MessageEntity
import uz.eldor.ai.core.database.TaskDao
import uz.eldor.ai.core.database.TaskEntity
import uz.eldor.ai.domain.models.MemoryCategory
import uz.eldor.ai.domain.models.MessageRole
import uz.eldor.ai.domain.models.RepeatRule
import uz.eldor.ai.domain.models.TaskType
import uz.eldor.ai.services.alarms.AlarmScheduler
import uz.eldor.ai.services.notifications.NotificationHelper
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConversationRepository @Inject constructor(
    private val conversations: ConversationDao,
    private val messages: MessageDao,
) {
    fun observeSummaries(): Flow<List<ConversationSummary>> = conversations.observeSummaries()
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> = messages.observe(conversationId)
    fun observeLastAssistantMessage(): Flow<MessageEntity?> = messages.observeLastAssistant()

    suspend fun create(title: String): Long {
        val now = System.currentTimeMillis()
        return conversations.insert(ConversationEntity(title = title.take(60), createdAt = now, updatedAt = now))
    }

    suspend fun exists(id: Long): Boolean = conversations.get(id) != null

    suspend fun addMessage(conversationId: Long, role: MessageRole, text: String, attachmentLabel: String? = null): Long {
        val now = System.currentTimeMillis()
        val id = messages.insert(
            MessageEntity(conversationId = conversationId, role = role.name, text = text, attachmentLabel = attachmentLabel, createdAt = now)
        )
        conversations.touch(conversationId, now)
        return id
    }

    suspend fun recentMessages(conversationId: Long, limit: Int): List<MessageEntity> = messages.recent(conversationId, limit)
    suspend fun delete(id: Long) = conversations.delete(id)
    suspend fun deleteAll() = conversations.deleteAll()
}

@Singleton
class TaskRepository @Inject constructor(
    private val dao: TaskDao,
    private val scheduler: AlarmScheduler,
    private val notifications: NotificationHelper,
) {
    fun observeAll(): Flow<List<TaskEntity>> = dao.observeAll()

    suspend fun get(id: Long): TaskEntity? = dao.get(id)

    suspend fun add(
        title: String,
        description: String = "",
        type: TaskType = TaskType.TASK,
        dueAt: Long? = null,
        repeat: RepeatRule = RepeatRule.NONE,
        notify: Boolean = dueAt != null,
    ): Pair<TaskEntity, AlarmScheduler.ScheduleResult?> {
        val entity = TaskEntity(
            title = title.trim(), description = description.trim(), type = type.name, dueAt = dueAt,
            repeat = repeat.name, notify = notify, createdAt = System.currentTimeMillis(),
        )
        val id = dao.insert(entity)
        val saved = entity.copy(id = id)
        val result = if (dueAt != null && notify) scheduler.scheduleReminder(saved) else null
        return saved to result
    }

    suspend fun update(task: TaskEntity) {
        dao.update(task)
        scheduler.cancelReminder(task.id)
        if (!task.completed) scheduler.scheduleReminder(task)
    }

    suspend fun setCompleted(task: TaskEntity, completed: Boolean) {
        val now = System.currentTimeMillis()
        val rule = RepeatRule.from(task.repeat)
        if (completed && rule != RepeatRule.NONE && task.dueAt != null) {
            // Takrorlanuvchi vazifa: keyingi muddatga suriladi.
            val next = TimeUtils.nextRepeat(task.dueAt, rule, now)
            update(task.copy(dueAt = next, completed = false, completedAt = now))
        } else {
            update(task.copy(completed = completed, completedAt = if (completed) now else null))
        }
        notifications.cancel(NotificationHelper.REMINDER_BASE + task.id.toInt())
    }

    suspend fun delete(task: TaskEntity) {
        scheduler.cancelReminder(task.id)
        dao.delete(task)
    }

    suspend fun forDay(dayMillis: Long): List<TaskEntity> =
        dao.between(TimeUtils.startOfDay(dayMillis), TimeUtils.endOfDay(dayMillis))

    suspend fun open(): List<TaskEntity> = dao.open()

    /** Eslatma ishga tushganda: bildirishnoma ko'rsatish va takrorlanuvchi bo'lsa keyingisini rejalashtirish. */
    suspend fun onReminderFired(taskId: Long) {
        val task = dao.get(taskId) ?: return
        val text = task.description.ifBlank { task.dueAt?.let { TimeUtils.formatFriendly(it) } ?: "" }
        notifications.showReminder(task.id, "${TaskType.from(task.type).label}: ${task.title}", text)
        val rule = RepeatRule.from(task.repeat)
        if (rule != RepeatRule.NONE && task.dueAt != null) {
            val next = TimeUtils.nextRepeat(task.dueAt, rule, System.currentTimeMillis())
            val updated = task.copy(dueAt = next)
            dao.update(updated)
            scheduler.scheduleReminder(updated)
        }
    }

    suspend fun rescheduleAll() {
        dao.pendingWithNotification().forEach { scheduler.scheduleReminder(it) }
    }

    suspend fun deleteAll() {
        dao.pendingWithNotification().forEach { scheduler.cancelReminder(it.id) }
        dao.deleteAll()
    }
}

@Singleton
class AlarmRepository @Inject constructor(
    private val dao: AlarmDao,
    private val scheduler: AlarmScheduler,
    private val notifications: NotificationHelper,
) {
    fun observeAll(): Flow<List<AlarmEntity>> = dao.observeAll()

    suspend fun create(hour: Int, minute: Int, dayOffset: Int?, label: String?): Pair<AlarmEntity, AlarmScheduler.ScheduleResult> {
        val now = System.currentTimeMillis()
        val trigger = TimeUtils.nextOccurrence(hour, minute, now, dayOffset)
        val entity = AlarmEntity(
            hour = hour, minute = minute, triggerAt = trigger,
            label = label?.takeIf { it.isNotBlank() } ?: Uz.Reminders.ALARM_DEFAULT_LABEL,
            createdAt = now,
        )
        val saved = entity.copy(id = dao.insert(entity))
        return saved to scheduler.scheduleAlarm(saved)
    }

    suspend fun setEnabled(alarm: AlarmEntity, enabled: Boolean): AlarmScheduler.ScheduleResult? {
        return if (enabled) {
            val trigger = TimeUtils.nextOccurrence(alarm.hour, alarm.minute, System.currentTimeMillis())
            val updated = alarm.copy(enabled = true, triggerAt = trigger)
            dao.update(updated)
            scheduler.scheduleAlarm(updated)
        } else {
            scheduler.cancelAlarm(alarm.id)
            dao.update(alarm.copy(enabled = false))
            null
        }
    }

    suspend fun delete(id: Long) {
        scheduler.cancelAlarm(id)
        notifications.cancelAlarm(id)
        dao.delete(id)
    }

    suspend fun enabled(): List<AlarmEntity> = dao.enabled()

    /** Berilgan vaqtdagi (yoki barcha) faol budilniklarni o'chiradi; o'chirilganlar sonini qaytaradi. */
    suspend fun cancelMatching(hour: Int?, minute: Int?): Int {
        val targets = dao.enabled().filter { a ->
            (hour == null || a.hour == hour) && (minute == null || a.minute == minute)
        }
        targets.forEach { a ->
            scheduler.cancelAlarm(a.id)
            dao.update(a.copy(enabled = false))
        }
        return targets.size
    }

    suspend fun onRang(alarmId: Long) {
        dao.get(alarmId)?.let { dao.update(it.copy(enabled = false)) }
    }

    suspend fun snooze(alarmId: Long, minutes: Int = 5) {
        val alarm = dao.get(alarmId) ?: return
        val trigger = System.currentTimeMillis() + minutes * 60_000L
        val updated = alarm.copy(enabled = true, triggerAt = trigger)
        dao.update(updated)
        scheduler.scheduleAlarm(updated)
    }

    suspend fun get(id: Long): AlarmEntity? = dao.get(id)

    suspend fun rescheduleAll() {
        val now = System.currentTimeMillis()
        dao.enabled().forEach { a ->
            val alarm = if (a.triggerAt <= now) {
                a.copy(enabled = false).also { dao.update(it) }
            } else a
            if (alarm.enabled) scheduler.scheduleAlarm(alarm)
        }
    }

    suspend fun deleteAll() {
        dao.enabled().forEach { scheduler.cancelAlarm(it.id) }
        dao.deleteAll()
    }
}

@Singleton
class MemoryRepository @Inject constructor(
    private val dao: MemoryDao,
    private val usage: CommandUsageDao,
) {
    fun observeAll(): Flow<List<MemoryEntity>> = dao.observeAll()
    fun observeTopCommands(limit: Int = 8): Flow<List<CommandUsageEntity>> = usage.observeTop(limit)

    suspend fun add(content: String, category: MemoryCategory): Long {
        val now = System.currentTimeMillis()
        return dao.insert(MemoryEntity(content = content.trim(), category = category.name, createdAt = now, updatedAt = now))
    }

    suspend fun update(memory: MemoryEntity, content: String, category: MemoryCategory) =
        dao.update(memory.copy(content = content.trim(), category = category.name, updatedAt = System.currentTimeMillis()))

    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun deleteAll() = dao.deleteAll()
    suspend fun latest(limit: Int = 40): List<MemoryEntity> = dao.latest(limit)

    suspend fun recordCommand(name: String) {
        val existing = usage.get(name)
        usage.upsert(CommandUsageEntity(name, (existing?.count ?: 0) + 1, System.currentTimeMillis()))
    }

    suspend fun clearUsage() = usage.deleteAll()
}
