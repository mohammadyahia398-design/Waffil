package com.waffil.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val uri: String,
    val name: String,
    val addedAt: Long,
    val lastOpenedAt: Long? = null
)
