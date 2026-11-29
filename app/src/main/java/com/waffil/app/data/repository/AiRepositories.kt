package com.waffil.app.data.repository

import com.waffil.app.data.local.dao.ConversationDao
import com.waffil.app.data.local.dao.MessageDao
import com.waffil.app.data.local.entity.ConversationEntity
import com.waffil.app.data.local.entity.MessageEntity
import com.waffil.app.data.provider.ChatProvider
import com.waffil.app.data.provider.ImageGenerationProvider
import com.waffil.app.data.remote.GeneratedImage
import com.waffil.app.data.remote.GeminiMessage
import com.waffil.app.data.settings.SettingsRepository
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
    private val remoteDataSource: ChatProvider,
    private val settingsRepository: SettingsRepository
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

        val cfg = settingsRepository.getSettings()
        val history = buildList {
            if (cfg.characterName.isNotBlank()) {
                add(
                    GeminiMessage(
                        role = "system",
                        text = buildString {
                            append("You are roleplaying as ${cfg.characterName}, a fictional adult character aged ${cfg.characterAge}. ")
                            append("Character description: ${cfg.characterDescription}. ")
                            if (cfg.characterInstructions.isNotBlank()) append("Personality and roleplay instructions: ${cfg.characterInstructions}. ")
                            if (cfg.characterMemory.isNotBlank()) append("Continuity notes to remember: ${cfg.characterMemory}. ")
                            append("Stay consistent with this fictional character and the conversation. ")
                            append("All characters and participants in any intimate scenario must be fictional adults aged 18 or older. ")
                            append("Never sexualize minors or create sexual imagery of real people without consent. ")
                            append("Follow the selected provider's content rules and applicable law.")
                        }
                    )
                )
            }
            addAll(
                messageDao.observeForConversation(conversationId).first()
                    .takeLast(MAX_CONTEXT_MESSAGES)
                    .map { message ->
                        GeminiMessage(
                            role = if (message.role == "assistant") "model" else "user",
                            text = message.content
                        )
                    }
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
