package com.waffil.app.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ReaderMode { PAGED_RTL, PAGED_LTR, WEBTOON }

/** Library tab of a title. New titles of a type open in [defaultMode]. */
enum class ComicType(val label: String, val defaultMode: ReaderMode) {
    MANGA("Manga", ReaderMode.PAGED_RTL),
    MANHWA("Manhwa", ReaderMode.WEBTOON),
    MANHUA("Manhua", ReaderMode.WEBTOON);

    companion object {
        fun of(name: String?): ComicType = entries.firstOrNull { it.name == name } ?: MANGA
    }
}

const val LOCAL_SOURCE = "local"
const val FOLDER_FORMAT = "folder"

/**
 * A title in the library. For the local source, [url] is either a folder document
 * ([isFolder] = true, its files and image folders are the chapters) or a single file
 * that is also its only chapter.
 */
@Entity(tableName = "manga", indices = [Index(value = ["url"], unique = true)])
data class MangaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String = LOCAL_SOURCE,
    val url: String,
    val title: String,
    val isFolder: Boolean = false,
    val coverPath: String? = null,
    val favorite: Boolean = false,
    val category: String? = null,
    val readerMode: String = ReaderMode.PAGED_RTL.name,
    val chapterSortDesc: Boolean = false,
    val addedAt: Long,
    val lastReadAt: Long? = null,
    val type: String = ComicType.MANGA.name,
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(entity = MangaEntity::class, parentColumns = ["id"], childColumns = ["mangaId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["mangaId"]), Index(value = ["uri"], unique = true)],
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mangaId: Long,
    val uri: String,
    val name: String,
    val format: String,
    val number: Float = -1f,
    val sortIndex: Int = 0,
    val pageCount: Int = 0,
    val lastPage: Int = 0,
    val read: Boolean = false,
    val bookmark: Boolean = false,
    val addedAt: Long,
    val lastReadAt: Long? = null,
) {
    val progress: Float
        get() = if (pageCount <= 1) 0f else (lastPage.toFloat() / (pageCount - 1)).coerceIn(0f, 1f)
}

data class MangaWithStats(
    @Embedded val manga: MangaEntity,
    val chapterCount: Int,
    val unreadCount: Int,
)

/** The most recently read chapter of one title. */
data class HistoryRow(
    val chapterId: Long,
    val mangaId: Long,
    val mangaTitle: String,
    val coverPath: String?,
    val chapterName: String,
    val lastPage: Int,
    val pageCount: Int,
    val lastReadAt: Long,
)

/** A chapter that arrived after its title was added to the library, for the Updates tab. */
data class UpdateRow(
    val chapterId: Long,
    val mangaId: Long,
    val mangaTitle: String,
    val coverPath: String?,
    val chapterName: String,
    val read: Boolean,
    val addedAt: Long,
)

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, FAILED, DONE }

/** One chapter saved (or waiting to be saved) on the device for offline reading. */
@Entity(
    tableName = "downloads",
    foreignKeys = [
        ForeignKey(entity = ChapterEntity::class, parentColumns = ["id"], childColumns = ["chapterId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["mangaId"])],
)
data class DownloadEntity(
    @PrimaryKey val chapterId: Long,
    val mangaId: Long,
    val status: String,
    val totalPages: Int = 0,
    val donePages: Int = 0,
    val error: String? = null,
    val queuedAt: Long,
) {
    val state: DownloadStatus
        get() = DownloadStatus.entries.firstOrNull { it.name == status } ?: DownloadStatus.FAILED
    val progress: Float
        get() = if (totalPages <= 0) 0f else (donePages.toFloat() / totalPages).coerceIn(0f, 1f)
}

/** A queued download with the names the Downloads screen shows. */
data class DownloadRow(
    @Embedded val download: DownloadEntity,
    val mangaTitle: String,
    val chapterName: String,
)
