package uz.eldor.ai.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        TaskEntity::class,
        AlarmEntity::class,
        MemoryEntity::class,
        CommandUsageEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class EldorDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun taskDao(): TaskDao
    abstract fun alarmDao(): AlarmDao
    abstract fun memoryDao(): MemoryDao
    abstract fun commandUsageDao(): CommandUsageDao
}
