package uz.eldor.ai.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("conversationId")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    /** USER, ASSISTANT, COMMAND, ERROR */
    val role: String,
    val text: String,
    val attachmentLabel: String? = null,
    val createdAt: Long,
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    /** TaskType nomi */
    val type: String = "TASK",
    /** Muddat (epoch millis) yoki null */
    val dueAt: Long? = null,
    /** RepeatRule nomi */
    val repeat: String = "NONE",
    val notify: Boolean = true,
    val completed: Boolean = false,
    val completedAt: Long? = null,
    val createdAt: Long,
)

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val triggerAt: Long,
    val label: String,
    val enabled: Boolean = true,
    val createdAt: Long,
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    /** MemoryCategory nomi */
    val category: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "command_usage")
data class CommandUsageEntity(
    @PrimaryKey val name: String,
    val count: Int,
    val lastUsedAt: Long,
)

/** Suhbatlar ro'yxati uchun qisqa ko'rinish. */
data class ConversationSummary(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val messageCount: Int,
)
