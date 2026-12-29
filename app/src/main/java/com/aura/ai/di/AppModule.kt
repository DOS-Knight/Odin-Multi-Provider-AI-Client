package com.aura.ai.di

import android.content.Context
import androidx.room.Room
import com.aura.ai.data.local.AuraDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun db(@ApplicationContext c: Context): AuraDatabase =
        Room.databaseBuilder(c, AuraDatabase::class.java, "aura.db").addMigrations(com.aura.ai.data.local.MIGRATION_1_2, com.aura.ai.data.local.MIGRATION_2_3, com.aura.ai.data.local.MIGRATION_3_4).build()

    @Provides fun conversationDao(db: AuraDatabase) = db.conversations()
    @Provides fun messageDao(db: AuraDatabase) = db.messages()
    @Provides fun providerDao(db: AuraDatabase) = db.providers()
    @Provides fun attachmentDao(db: AuraDatabase) = db.attachments()
    @Provides fun assistantDao(db: AuraDatabase) = db.assistants()
    @Provides fun memoryDao(db: AuraDatabase) = db.memories()
    @Provides fun promptDao(db: AuraDatabase) = db.prompts()
    @Provides fun modelPrefDao(db: AuraDatabase) = db.modelPrefs()
    @Provides fun bookmarkDao(db: AuraDatabase) = db.bookmarks()
    @Provides fun folderDao(db: AuraDatabase) = db.folders()

    // No logging interceptor on purpose: request headers contain API keys.
    @Provides @Singleton fun http(): OkHttpClient = OkHttpClient.Builder().build()
}
