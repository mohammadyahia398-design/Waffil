package com.waffil.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books")
    suspend fun getAll(): List<BookEntity>

    @Query("UPDATE books SET lastPage = :page, lastReadAt = :at, readerMode = :mode, category = :category, favorite = :favorite WHERE id = :id")
    suspend fun updateFromBackup(id: Long, page: Int, at: Long?, mode: String, category: String?, favorite: Boolean)

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: Long): BookEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(book: BookEntity): Long

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE books SET lastPage = :page, lastReadAt = :at WHERE id = :id")
    suspend fun updateProgress(id: Long, page: Int, at: Long)

    @Query("UPDATE books SET coverPath = :path, pageCount = :count WHERE id = :id")
    suspend fun updateCover(id: Long, path: String?, count: Int)

    @Query("UPDATE books SET readerMode = :mode WHERE id = :id")
    suspend fun updateReaderMode(id: Long, mode: String)

    @Query("UPDATE books SET favorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE books SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String?)
}
