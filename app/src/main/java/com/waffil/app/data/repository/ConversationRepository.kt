package com.waffil.app.data.repository

import com.waffil.app.data.local.dao.ConversationDao
import com.waffil.app.data.local.dao.MessageDao
import com.waffil.app.data.local.entity.ConversationEntity
import com.waffil.app.data.local.entity.MessageEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

interface ConversationRepository {
    fun observeConversations(): Flow<List<ConversationEntity>>
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>
    suspend fun createConversation(title: String = "New conversation"): String
    suspend fun deleteConversation(conversationId: String)
}

class RoomConversationRepository(
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao
) : ConversationRepository {
    override fun observeConversations(): Flow<List<ConversationEntity>> = conversationDao.observeAll()
    override fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        messageDao.observeForConversation(conversationId)

    override suspend fun createConversation(title: String): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        conversationDao.insert(
            ConversationEntity(
                id = id,
                title = title.ifBlank { "New conversation" }.take(80),
                createdAt = now,
                updatedAt = now
            )
        )
        return id
    }

    override suspend fun deleteConversation(conversationId: String) {
        val conversation = conversationDao.findById(conversationId) ?: return
        conversationDao.delete(conversation)
    }
}
