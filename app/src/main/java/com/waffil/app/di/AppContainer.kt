package com.waffil.app.di

import android.content.Context
import androidx.room.Room
import com.waffil.app.core.security.SecureApiKeyStore
import com.waffil.app.data.local.WaffilDatabase
import com.waffil.app.data.remote.GeminiRemoteDataSource
import com.waffil.app.data.repository.ChatRepository
import com.waffil.app.data.repository.ConversationRepository
import com.waffil.app.data.repository.GeminiChatRepository
import com.waffil.app.data.repository.GeminiImageGenerationRepository
import com.waffil.app.data.repository.ImageGenerationRepository
import com.waffil.app.data.repository.RoomConversationRepository
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.settings.SettingsRepositoryImpl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: WaffilDatabase = Room.databaseBuilder(
        appContext,
        WaffilDatabase::class.java,
        WaffilDatabase.DATABASE_NAME
    ).build()

    private val secureApiKeyStore = SecureApiKeyStore(appContext)
    val settingsRepository: SettingsRepository =
        SettingsRepositoryImpl(appContext, secureApiKeyStore)

    private val geminiRemoteDataSource = GeminiRemoteDataSource(settingsRepository)

    val conversationRepository: ConversationRepository = RoomConversationRepository(
        database.conversationDao(),
        database.messageDao()
    )
    val chatRepository: ChatRepository = GeminiChatRepository(
        database.conversationDao(),
        database.messageDao(),
        geminiRemoteDataSource
    )
    val imageGenerationRepository: ImageGenerationRepository =
        GeminiImageGenerationRepository(geminiRemoteDataSource)
}
