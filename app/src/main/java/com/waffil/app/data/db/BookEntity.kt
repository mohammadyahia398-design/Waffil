package com.waffil.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ReaderMode { PAGED_RTL, PAGED_LTR, WEBTOON }

@Entity(tableName = "books", indices = [Index(value = ["uri"], unique = true)])
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val title: String,
    val format: String,
    val pageCount: Int = 0,
    val lastPage: Int = 0,
    val readerMode: String = ReaderMode.PAGED_RTL.name,
    val category: String? = null,
    val favorite: Boolean = false,
    val addedAt: Long,
    val lastReadAt: Long? = null,
    val coverPath: String? = null,
) {
    val progress: Float
        get() = if (pageCount <= 1) 0f else (lastPage.toFloat() / (pageCount - 1)).coerceIn(0f, 1f)
}
