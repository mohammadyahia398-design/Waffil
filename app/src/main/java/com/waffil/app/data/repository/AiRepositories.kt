package com.waffil.app.data.repository

import com.waffil.app.data.local.dao.ConversationDao
import com.waffil.app.data.local.dao.MessageDao
import com.waffil.app.data.local.entity.ConversationEntity
import com.waffil.app.data.local.entity.MessageEntity
import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiRemoteDataSource
import java.util.UUID

interface ChatRepository {
    suspend fun sendMessage(conversationId: String, prompt: String): String
}

interface ImageGenerationRepository {
    suspend fun generate(prompt: String): GeneratedImage
}

class GeminiChatRepository(
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val remoteDataSource: GeminiRemoteDataSource
) : ChatRepository {
    override suspend fun sendMessage(conversationId: String, prompt: String): String {
        require(prompt.isNotBlank()) { "Message must not be blank." }
        val now = System.currentTimeMillis()
        if (conversationDao.findById(conversationId) == null) {
            conversationDao.insert(
                ConversationEntity(
                    id = conversationId,
                    title = prompt.trim().take(48),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        messageDao.insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversationId,
                role = "user",
                content = prompt,
                createdAt = now
            )
        )
        conversationDao.updateTimestamp(conversationId, now)

        val answer = remoteDataSource.generateText(prompt)
        val responseTime = System.currentTimeMillis()
        messageDao.insert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversationId,
                role = "assistant",
                content = answer,
                createdAt = responseTime
            )
        )
        conversationDao.updateTimestamp(conversationId, responseTime)
        return answer
    }
}

class GeminiImageGenerationRepository(
    private val remoteDataSource: GeminiRemoteDataSource
) : ImageGenerationRepository {
    override suspend fun generate(prompt: String): GeneratedImage =
        remoteDataSource.generateImage(prompt)
}
