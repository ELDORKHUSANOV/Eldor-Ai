package uz.eldor.ai.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import uz.eldor.ai.core.database.AlarmDao
import uz.eldor.ai.core.database.CommandUsageDao
import uz.eldor.ai.core.database.ConversationDao
import uz.eldor.ai.core.database.EldorDatabase
import uz.eldor.ai.core.database.MemoryDao
import uz.eldor.ai.core.database.MessageDao
import uz.eldor.ai.core.database.TaskDao
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        // Xavfsizlik: HTTP log interceptor ataylab qo'shilmagan — API kaliti log'ga tushmasligi kerak.
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EldorDatabase =
        Room.databaseBuilder(context, EldorDatabase::class.java, "eldor.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides fun conversationDao(db: EldorDatabase): ConversationDao = db.conversationDao()
    @Provides fun messageDao(db: EldorDatabase): MessageDao = db.messageDao()
    @Provides fun taskDao(db: EldorDatabase): TaskDao = db.taskDao()
    @Provides fun alarmDao(db: EldorDatabase): AlarmDao = db.alarmDao()
    @Provides fun memoryDao(db: EldorDatabase): MemoryDao = db.memoryDao()
    @Provides fun commandUsageDao(db: EldorDatabase): CommandUsageDao = db.commandUsageDao()
}
