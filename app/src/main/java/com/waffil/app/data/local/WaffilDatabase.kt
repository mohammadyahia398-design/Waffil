package com.waffil.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.waffil.app.data.local.dao.ConversationDao
import com.waffil.app.data.local.dao.MessageDao
import com.waffil.app.data.local.entity.ConversationEntity
import com.waffil.app.data.local.entity.MessageEntity

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class WaffilDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao

    companion object {
        const val DATABASE_NAME = "waffil.db"
    }
}
