package com.waffil.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [BookEntity::class], version = 1, exportSchema = false)
abstract class WaffilDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
}
