package uz.eldor.ai.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Insert
    suspend fun insert(conversation: ConversationEntity): Long

    @Query("UPDATE conversations SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query(
        """SELECT c.id, c.title, c.updatedAt, COUNT(m.id) AS messageCount
           FROM conversations c LEFT JOIN messages m ON m.conversationId = c.id
           GROUP BY c.id ORDER BY c.updatedAt DESC"""
    )
    fun observeSummaries(): Flow<List<ConversationSummary>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun get(id: Long): ConversationEntity?

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM conversations")
    suspend fun deleteAll()
}

@Dao
interface MessageDao {
    @Insert
    suspend fun insert(message: MessageEntity): Long

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    fun observe(conversationId: Long): Flow<List<MessageEntity>>

    @Query(
        """SELECT * FROM (SELECT * FROM messages WHERE conversationId = :conversationId
           ORDER BY createdAt DESC, id DESC LIMIT :limit) ORDER BY createdAt ASC, id ASC"""
    )
    suspend fun recent(conversationId: Long, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE role = 'ASSISTANT' ORDER BY createdAt DESC LIMIT 1")
    fun observeLastAssistant(): Flow<MessageEntity?>
}

@Dao
interface TaskDao {
    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Delete
    suspend fun delete(task: TaskEntity)

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks ORDER BY completed ASC, CASE WHEN dueAt IS NULL THEN 1 ELSE 0 END, dueAt ASC, createdAt DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE dueAt BETWEEN :from AND :to ORDER BY dueAt ASC")
    suspend fun between(from: Long, to: Long): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE completed = 0 AND notify = 1 AND dueAt IS NOT NULL")
    suspend fun pendingWithNotification(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE completed = 0 ORDER BY CASE WHEN dueAt IS NULL THEN 1 ELSE 0 END, dueAt ASC")
    suspend fun open(): List<TaskEntity>

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface AlarmDao {
    @Insert
    suspend fun insert(alarm: AlarmEntity): Long

    @Update
    suspend fun update(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun get(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms ORDER BY enabled DESC, triggerAt ASC")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms WHERE enabled = 1 ORDER BY triggerAt ASC")
    suspend fun enabled(): List<AlarmEntity>

    @Query("DELETE FROM alarms")
    suspend fun deleteAll()
}

@Dao
interface MemoryDao {
    @Insert
    suspend fun insert(memory: MemoryEntity): Long

    @Update
    suspend fun update(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<MemoryEntity>

    @Query("DELETE FROM memories")
    suspend fun deleteAll()
}

@Dao
interface CommandUsageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CommandUsageEntity)

    @Query("SELECT * FROM command_usage WHERE name = :name")
    suspend fun get(name: String): CommandUsageEntity?

    @Query("SELECT * FROM command_usage ORDER BY count DESC LIMIT :limit")
    fun observeTop(limit: Int): Flow<List<CommandUsageEntity>>

    @Query("DELETE FROM command_usage")
    suspend fun deleteAll()
}
