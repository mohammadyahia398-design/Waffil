package com.waffil.app.data.repository

import com.waffil.app.data.local.dao.ConversationDao
import com.waffil.app.data.local.dao.MessageDao
import com.waffil.app.data.local.entity.ConversationEntity
import com.waffil.app.data.local.entity.MessageEntity
import com.waffil.app.data.provider.ChatProvider
import com.waffil.app.data.provider.ImageGenerationProvider
import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiMessage
import kotlinx.coroutines.flow.first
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
    private val remoteDataSource: ChatProvider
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

        val history = messageDao.observeForConversation(conversationId).first()
            .takeLast(MAX_CONTEXT_MESSAGES)
            .map { message ->
                GeminiMessage(
                    role = if (message.role == "assistant") "model" else "user",
                    text = message.content
                )
            }
        val answer = remoteDataSource.generateText(history)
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

    private companion object {
        const val MAX_CONTEXT_MESSAGES = 30
    }
}

class GeminiImageGenerationRepository(
    private val remoteDataSource: ImageGenerationProvider
) : ImageGenerationRepository {
    override suspend fun generate(prompt: String): GeneratedImage =
        remoteDataSource.generateImage(prompt)
}
