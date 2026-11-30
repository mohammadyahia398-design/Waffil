package com.waffil.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MangaDao {
    @Query(
        """
        SELECT manga.*,
            (SELECT COUNT(*) FROM chapters WHERE chapters.mangaId = manga.id) AS chapterCount,
            (SELECT COUNT(*) FROM chapters WHERE chapters.mangaId = manga.id AND chapters.read = 0) AS unreadCount
        FROM manga
        """
    )
    fun observeLibrary(): Flow<List<MangaWithStats>>

    @Query("SELECT * FROM manga WHERE id = :id")
    fun observe(id: Long): Flow<MangaEntity?>

    @Query("SELECT * FROM manga WHERE id = :id")
    suspend fun get(id: Long): MangaEntity?

    @Query("SELECT * FROM manga WHERE url = :url")
    suspend fun getByUrl(url: String): MangaEntity?

    @Query("SELECT * FROM manga")
    suspend fun getAll(): List<MangaEntity>

    @Query("SELECT * FROM manga WHERE isFolder = 1")
    suspend fun getFolders(): List<MangaEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(manga: MangaEntity): Long

    @Query("DELETE FROM manga WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE manga SET coverPath = :path WHERE id = :id")
    suspend fun updateCover(id: Long, path: String?)

    @Query("UPDATE manga SET readerMode = :mode WHERE id = :id")
    suspend fun updateReaderMode(id: Long, mode: String)

    @Query("UPDATE manga SET favorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE manga SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String?)

    @Query("UPDATE manga SET type = :type, readerMode = :mode WHERE id = :id")
    suspend fun updateType(id: Long, type: String, mode: String)

    @Query("UPDATE manga SET chapterSortDesc = :desc WHERE id = :id")
    suspend fun updateChapterSort(id: Long, desc: Boolean)

    @Query("UPDATE manga SET lastReadAt = :at WHERE id = :id")
    suspend fun updateLastRead(id: Long, at: Long?)

    @Query("UPDATE manga SET favorite = :favorite, category = :category, readerMode = :mode, type = :type WHERE id = :id")
    suspend fun updateFromBackup(id: Long, favorite: Boolean, category: String?, mode: String, type: String)
}

@Dao
interface ChapterDao {
    @Query("SELECT * FROM chapters WHERE mangaId = :mangaId ORDER BY sortIndex")
    fun observeForManga(mangaId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE mangaId = :mangaId ORDER BY sortIndex")
    suspend fun getForManga(mangaId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters")
    suspend fun getAll(): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun get(id: Long): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(chapter: ChapterEntity): Long

    @Query("DELETE FROM chapters WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM chapters WHERE mangaId = :mangaId")
    suspend fun deleteForManga(mangaId: Long)

    @Query("UPDATE chapters SET sortIndex = :sortIndex, number = :number WHERE id = :id")
    suspend fun updateOrder(id: Long, sortIndex: Int, number: Float)

    @Query("UPDATE chapters SET pageCount = :count WHERE id = :id")
    suspend fun updatePageCount(id: Long, count: Int)

    @Query("UPDATE chapters SET lastPage = :page, pageCount = :count, lastReadAt = :at, read = (read OR :finished) WHERE id = :id")
    suspend fun updateProgress(id: Long, page: Int, count: Int, at: Long, finished: Boolean)

    @Query("UPDATE chapters SET read = :read WHERE id IN (:ids)")
    suspend fun setRead(ids: List<Long>, read: Boolean)

    @Query("UPDATE chapters SET read = 1 WHERE mangaId = :mangaId AND sortIndex < :sortIndex")
    suspend fun markPreviousRead(mangaId: Long, sortIndex: Int)

    @Query("UPDATE chapters SET bookmark = :bookmark WHERE id = :id")
    suspend fun setBookmark(id: Long, bookmark: Boolean)

    @Query("UPDATE chapters SET lastReadAt = NULL WHERE mangaId = :mangaId")
    suspend fun clearHistory(mangaId: Long)

    @Query("UPDATE chapters SET lastPage = :page, lastReadAt = :at, read = :read, bookmark = :bookmark WHERE id = :id")
    suspend fun updateFromBackup(id: Long, page: Int, at: Long?, read: Boolean, bookmark: Boolean)

    @Query(
        """
        SELECT c.id AS chapterId, c.mangaId AS mangaId, m.title AS mangaTitle, m.coverPath AS coverPath,
            c.name AS chapterName, c.lastPage AS lastPage, c.pageCount AS pageCount, c.lastReadAt AS lastReadAt
        FROM chapters c INNER JOIN manga m ON m.id = c.mangaId
        WHERE c.lastReadAt IS NOT NULL
            AND c.lastReadAt = (SELECT MAX(c2.lastReadAt) FROM chapters c2 WHERE c2.mangaId = c.mangaId)
        ORDER BY c.lastReadAt DESC
        LIMIT 300
        """
    )
    fun observeHistory(): Flow<List<HistoryRow>>

    /** Chapters found after the title was added (a minute of slack skips the first chapter sync). */
    @Query(
        """
        SELECT c.id AS chapterId, c.mangaId AS mangaId, m.title AS mangaTitle, m.coverPath AS coverPath,
            c.name AS chapterName, c.read AS read, c.addedAt AS addedAt
        FROM chapters c INNER JOIN manga m ON m.id = c.mangaId
        WHERE c.addedAt > m.addedAt + 60000
        ORDER BY c.addedAt DESC, c.sortIndex DESC
        LIMIT 500
        """
    )
    fun observeUpdates(): Flow<List<UpdateRow>>

    @Query(
        """
        SELECT c.id AS chapterId, c.mangaId AS mangaId, m.title AS mangaTitle, m.coverPath AS coverPath,
            c.name AS chapterName, c.read AS read, c.addedAt AS addedAt
        FROM chapters c INNER JOIN manga m ON m.id = c.mangaId
        WHERE c.addedAt >= :since AND c.addedAt > m.addedAt + 60000
        ORDER BY c.addedAt DESC, c.sortIndex DESC
        """
    )
    suspend fun updatesSince(since: Long): List<UpdateRow>

    @Query("UPDATE chapters SET read = 1 WHERE id IN (SELECT c.id FROM chapters c INNER JOIN manga m ON m.id = c.mangaId WHERE c.addedAt > m.addedAt + 60000)")
    suspend fun markAllUpdatesRead()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads WHERE mangaId = :mangaId")
    fun observeForManga(mangaId: Long): Flow<List<DownloadEntity>>

    @Query(
        """
        SELECT d.*, m.title AS mangaTitle, c.name AS chapterName
        FROM downloads d
        INNER JOIN chapters c ON c.id = d.chapterId
        INNER JOIN manga m ON m.id = d.mangaId
        WHERE d.status != 'DONE'
        ORDER BY d.queuedAt, d.chapterId
        """
    )
    fun observeQueue(): Flow<List<DownloadRow>>

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'DONE'")
    fun observeDoneCount(): Flow<Int>

    @Query("SELECT * FROM downloads WHERE chapterId = :chapterId")
    suspend fun get(chapterId: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE chapterId IN (:ids)")
    suspend fun getMany(ids: List<Long>): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY queuedAt, chapterId LIMIT 1")
    suspend fun nextQueued(): DownloadEntity?

    @Query(
        """
        SELECT d.chapterId FROM downloads d INNER JOIN chapters c ON c.id = d.chapterId
        WHERE d.status = 'DONE' AND c.read = 1 AND d.chapterId != :except
        """
    )
    suspend fun readDoneIds(except: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(download: DownloadEntity)

    @Query("UPDATE downloads SET status = 'DOWNLOADING', totalPages = :total, donePages = :done, error = NULL WHERE chapterId = :id AND status = 'QUEUED'")
    suspend fun markDownloading(id: Long, total: Int, done: Int): Int

    @Query("UPDATE downloads SET totalPages = :total, donePages = :done WHERE chapterId = :id AND status = 'DOWNLOADING'")
    suspend fun updateProgress(id: Long, total: Int, done: Int): Int

    @Query("UPDATE downloads SET status = 'DONE', totalPages = :total, donePages = :total, error = NULL WHERE chapterId = :id AND status = 'DOWNLOADING'")
    suspend fun markDone(id: Long, total: Int): Int

    @Query("UPDATE downloads SET status = 'FAILED', error = :error WHERE chapterId = :id AND status = 'DOWNLOADING'")
    suspend fun markFailed(id: Long, error: String?): Int

    @Query("UPDATE downloads SET status = 'QUEUED' WHERE chapterId = :id AND status = 'DOWNLOADING'")
    suspend fun requeue(id: Long): Int

    @Query("UPDATE downloads SET status = 'QUEUED' WHERE status = 'DOWNLOADING'")
    suspend fun requeueInterrupted(): Int

    @Query("UPDATE downloads SET status = 'PAUSED' WHERE status IN ('QUEUED', 'DOWNLOADING')")
    suspend fun pauseAll(): Int

    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE status = 'PAUSED'")
    suspend fun resumeAll(): Int

    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE status = 'FAILED'")
    suspend fun retryAllFailed(): Int

    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE chapterId = :id AND status IN ('FAILED', 'PAUSED')")
    suspend fun retry(id: Long): Int

    @Query("DELETE FROM downloads WHERE chapterId IN (:ids)")
    suspend fun deleteMany(ids: List<Long>)

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()
}
