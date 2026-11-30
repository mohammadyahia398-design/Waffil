package com.waffil.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY addedAt DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<BookEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(books: List<BookEntity>)

    @Query("DELETE FROM books WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("UPDATE books SET lastOpenedAt = :time WHERE uri = :uri")
    suspend fun markOpened(uri: String, time: Long)
}
