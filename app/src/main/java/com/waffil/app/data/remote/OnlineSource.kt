package com.waffil.app.data.remote

import com.waffil.app.data.db.ComicType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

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

    /** Downloads one entry of [pageUrls]. The caller closes the response. Sources may add headers. */
    suspend fun image(url: String, client: OkHttpClient): Response = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute()
    }
}

/** Library keys are prefixed with the source id so the same title from two sources never clashes. */
object RemoteKeys {
    private const val SEPARATOR = "|"

    fun of(sourceId: String, remoteUrl: String): String = sourceId + SEPARATOR + remoteUrl

    fun remoteUrl(key: String): String = key.substringAfter(SEPARATOR)
}
