package com.waffil.app.data.remote

import com.waffil.app.data.db.ComicType

/** A title as a source lists it. [url] is the source's own key for it. */
data class RemoteManga(
    val url: String,
    val title: String,
    val coverUrl: String? = null,
    val author: String? = null,
    val description: String? = null,
    val status: String? = null,
    val type: ComicType = ComicType.MANGA,
)

data class RemoteChapter(
    val url: String,
    val name: String,
    val number: Float = -1f,
    val uploadedAt: Long = 0L,
    val scanlator: String? = null,
)

data class RemotePage(val items: List<RemoteManga>, val hasNextPage: Boolean)

/** A catalogue on the web. Pages are numbered from 1. All calls run on a background thread. */
interface OnlineSource {
    /** Stable id, saved in the library as `manga.source`. */
    val id: String
    val name: String
    val lang: String

    suspend fun popular(page: Int): RemotePage
    suspend fun search(query: String, page: Int): RemotePage
    suspend fun details(mangaUrl: String): RemoteManga
    /** Oldest chapter first. */
    suspend fun chapters(mangaUrl: String): List<RemoteChapter>
    suspend fun pageUrls(chapterUrl: String): List<String>
}

/** Library keys are prefixed with the source id so the same title from two sources never clashes. */
object RemoteKeys {
    private const val SEPARATOR = "|"

    fun of(sourceId: String, remoteUrl: String): String = sourceId + SEPARATOR + remoteUrl

    fun remoteUrl(key: String): String = key.substringAfter(SEPARATOR)
}
