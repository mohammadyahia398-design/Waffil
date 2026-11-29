package com.waffil.app.data.backup

import com.waffil.app.data.db.BookEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.settings.Settings
import org.json.JSONArray
import org.json.JSONObject

const val BACKUP_VERSION = 1

data class BackupBook(
    val uri: String,
    val title: String,
    val format: String,
    val lastPage: Int,
    val lastReadAt: Long?,
    val readerMode: String,
    val category: String?,
    val favorite: Boolean,
)

data class BackupData(val version: Int, val settings: Settings, val books: List<BackupBook>)

data class RestoreUpdate(
    val id: Long,
    val lastPage: Int,
    val lastReadAt: Long?,
    val readerMode: String,
    val category: String?,
    val favorite: Boolean,
)

data class RestorePlan(val updates: List<RestoreUpdate>, val skipped: Int)

object BackupCodec {

    fun encode(books: List<BookEntity>, settings: Settings): String = JSONObject().apply {
        put("version", BACKUP_VERSION)
        put("settings", JSONObject().put("defaultReaderMode", settings.defaultReaderMode.name).put("keepScreenOn", settings.keepScreenOn))
        put("books", JSONArray().also { array ->
            books.forEach { b ->
                array.put(
                    JSONObject()
                        .put("uri", b.uri).put("title", b.title).put("format", b.format)
                        .put("lastPage", b.lastPage).put("lastReadAt", b.lastReadAt ?: JSONObject.NULL)
                        .put("readerMode", b.readerMode).put("category", b.category ?: JSONObject.NULL)
                        .put("favorite", b.favorite)
                )
            }
        })
    }.toString(2)

    fun decode(text: String): BackupData {
        val root = JSONObject(text)
        val version = root.getInt("version")
        require(version <= BACKUP_VERSION) { "This backup was made by a newer version of Waffil" }
        val settingsJson = root.optJSONObject("settings")
        val settings = Settings(
            defaultReaderMode = ReaderMode.entries.firstOrNull { it.name == settingsJson?.optString("defaultReaderMode") } ?: ReaderMode.PAGED_RTL,
            keepScreenOn = settingsJson?.optBoolean("keepScreenOn", true) ?: true,
        )
        val array = root.getJSONArray("books")
        val books = (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            BackupBook(
                uri = o.getString("uri"),
                title = o.getString("title"),
                format = o.optString("format"),
                lastPage = o.optInt("lastPage", 0),
                lastReadAt = if (o.isNull("lastReadAt")) null else o.getLong("lastReadAt"),
                readerMode = o.optString("readerMode", ReaderMode.PAGED_RTL.name),
                category = if (o.isNull("category")) null else o.getString("category"),
                favorite = o.optBoolean("favorite", false),
            )
        }
        return BackupData(version, settings, books)
    }

    /**
     * Backups hold metadata, not files: entries are matched to books already in the library
     * (same uri, or same title and format) and the more recently read progress wins.
     */
    fun planRestore(existing: List<BookEntity>, backup: List<BackupBook>): RestorePlan {
        val byUri = existing.associateBy { it.uri }
        val byTitle = existing.associateBy { it.title.lowercase() to it.format }
        val updates = mutableListOf<RestoreUpdate>()
        var skipped = 0
        for (b in backup) {
            val e = byUri[b.uri] ?: byTitle[b.title.lowercase() to b.format]
            if (e == null) {
                skipped++
                continue
            }
            val useBackupProgress = (b.lastReadAt ?: 0L) > (e.lastReadAt ?: 0L)
            updates += RestoreUpdate(
                id = e.id,
                lastPage = if (useBackupProgress) b.lastPage else e.lastPage,
                lastReadAt = if (useBackupProgress) b.lastReadAt else e.lastReadAt,
                readerMode = b.readerMode,
                category = b.category ?: e.category,
                favorite = b.favorite || e.favorite,
            )
        }
        return RestorePlan(updates, skipped)
    }
}
