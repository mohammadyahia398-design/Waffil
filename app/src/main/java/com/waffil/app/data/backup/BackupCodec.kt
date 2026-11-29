package com.waffil.app.data.backup

import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.settings.Settings
import org.json.JSONArray
import org.json.JSONObject

const val BACKUP_VERSION = 3

data class BackupChapter(
    val uri: String,
    val name: String,
    val format: String,
    val lastPage: Int,
    val lastReadAt: Long?,
    val read: Boolean,
    val bookmark: Boolean,
)

data class BackupManga(
    val url: String,
    val title: String,
    val favorite: Boolean,
    val category: String?,
    val readerMode: String,
    val chapters: List<BackupChapter>,
    /** Null in backups made before library tabs; the title then keeps its current tab. */
    val type: String? = null,
)

data class BackupData(val version: Int, val settings: Settings, val manga: List<BackupManga>)

data class MangaRestore(val id: Long, val favorite: Boolean, val category: String?, val readerMode: String, val type: String)

data class ChapterRestore(val id: Long, val lastPage: Int, val lastReadAt: Long?, val read: Boolean, val bookmark: Boolean)

data class RestorePlan(val manga: List<MangaRestore>, val chapters: List<ChapterRestore>, val skipped: Int)

object BackupCodec {

    fun encode(manga: List<MangaEntity>, chapters: List<ChapterEntity>, settings: Settings): String {
        val byManga = chapters.groupBy { it.mangaId }
        return JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("settings", JSONObject().put("defaultReaderMode", settings.defaultReaderMode.name).put("keepScreenOn", settings.keepScreenOn))
            put("manga", JSONArray().also { array ->
                manga.forEach { m ->
                    array.put(
                        JSONObject()
                            .put("url", m.url).put("title", m.title).put("favorite", m.favorite)
                            .put("category", m.category ?: JSONObject.NULL).put("readerMode", m.readerMode).put("type", m.type)
                            .put("chapters", JSONArray().also { list ->
                                byManga[m.id].orEmpty().sortedBy { it.sortIndex }.forEach { c ->
                                    list.put(
                                        JSONObject()
                                            .put("uri", c.uri).put("name", c.name).put("format", c.format)
                                            .put("lastPage", c.lastPage).put("lastReadAt", c.lastReadAt ?: JSONObject.NULL)
                                            .put("read", c.read).put("bookmark", c.bookmark)
                                    )
                                }
                            })
                    )
                }
            })
        }.toString(2)
    }

    fun decode(text: String): BackupData {
        val root = JSONObject(text)
        val version = root.getInt("version")
        require(version <= BACKUP_VERSION) { "This backup was made by a newer version of Waffil" }
        val settingsJson = root.optJSONObject("settings")
        val settings = Settings(
            defaultReaderMode = ReaderMode.entries.firstOrNull { it.name == settingsJson?.optString("defaultReaderMode") } ?: ReaderMode.PAGED_RTL,
            keepScreenOn = settingsJson?.optBoolean("keepScreenOn", true) ?: true,
        )
        val manga = if (version >= 2) decodeManga(root.getJSONArray("manga")) else decodeV1Books(root.getJSONArray("books"))
        return BackupData(version, settings, manga)
    }

    private fun decodeManga(array: JSONArray): List<BackupManga> = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        val chapters = o.optJSONArray("chapters") ?: JSONArray()
        BackupManga(
            url = o.getString("url"),
            title = o.getString("title"),
            favorite = o.optBoolean("favorite", false),
            category = o.nullableString("category"),
            readerMode = o.optString("readerMode", ReaderMode.PAGED_RTL.name),
            type = if (o.has("type")) ComicType.of(o.optString("type")).name else null,
            chapters = (0 until chapters.length()).map { j ->
                val c = chapters.getJSONObject(j)
                BackupChapter(
                    uri = c.getString("uri"),
                    name = c.getString("name"),
                    format = c.optString("format"),
                    lastPage = c.optInt("lastPage", 0),
                    lastReadAt = if (c.isNull("lastReadAt")) null else c.getLong("lastReadAt"),
                    read = c.optBoolean("read", false),
                    bookmark = c.optBoolean("bookmark", false),
                )
            },
        )
    }

    /** Version 1 had one entry per file; each becomes a title with a single chapter. */
    private fun decodeV1Books(array: JSONArray): List<BackupManga> = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        val uri = o.getString("uri")
        val title = o.getString("title")
        BackupManga(
            url = uri,
            title = title,
            favorite = o.optBoolean("favorite", false),
            category = o.nullableString("category"),
            readerMode = o.optString("readerMode", ReaderMode.PAGED_RTL.name),
            chapters = listOf(
                BackupChapter(
                    uri = uri,
                    name = title,
                    format = o.optString("format"),
                    lastPage = o.optInt("lastPage", 0),
                    lastReadAt = if (o.isNull("lastReadAt")) null else o.getLong("lastReadAt"),
                    read = false,
                    bookmark = false,
                )
            ),
        )
    }

    private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else optString(key)

    /**
     * Backups hold metadata, not files. Titles are matched by url, then by title; chapters by uri,
     * then by name and format inside the matched title. The more recently read progress wins.
     */
    fun planRestore(existingManga: List<MangaEntity>, existingChapters: List<ChapterEntity>, backup: List<BackupManga>): RestorePlan {
        val mangaByUrl = existingManga.associateBy { it.url }
        val mangaByTitle = existingManga.associateBy { it.title.lowercase() }
        val chaptersByUri = existingChapters.associateBy { it.uri }
        val chaptersByManga = existingChapters.groupBy { it.mangaId }
        val mangaUpdates = mutableListOf<MangaRestore>()
        val chapterUpdates = mutableListOf<ChapterRestore>()
        var skipped = 0
        for (b in backup) {
            val m = mangaByUrl[b.url] ?: mangaByTitle[b.title.lowercase()]
            if (m == null) {
                skipped++
                continue
            }
            mangaUpdates += MangaRestore(m.id, b.favorite || m.favorite, b.category ?: m.category, b.readerMode, b.type ?: m.type)
            val own = chaptersByManga[m.id].orEmpty()
            for (bc in b.chapters) {
                val c = chaptersByUri[bc.uri]?.takeIf { it.mangaId == m.id }
                    ?: own.firstOrNull { it.name.equals(bc.name, ignoreCase = true) && it.format == bc.format }
                    ?: continue
                val useBackup = (bc.lastReadAt ?: 0L) > (c.lastReadAt ?: 0L)
                chapterUpdates += ChapterRestore(
                    id = c.id,
                    lastPage = if (useBackup) bc.lastPage else c.lastPage,
                    lastReadAt = if (useBackup) bc.lastReadAt else c.lastReadAt,
                    read = bc.read || c.read,
                    bookmark = bc.bookmark || c.bookmark,
                )
            }
        }
        return RestorePlan(mangaUpdates, chapterUpdates, skipped)
    }
}
