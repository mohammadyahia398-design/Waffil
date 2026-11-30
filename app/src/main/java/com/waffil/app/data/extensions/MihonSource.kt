package com.waffil.app.data.extensions

import com.waffil.app.data.db.ComicType
import com.waffil.app.data.remote.OnlineSource
import com.waffil.app.data.remote.RemoteChapter
import com.waffil.app.data.remote.RemoteManga
import com.waffil.app.data.remote.RemotePage
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Shows a source of a Mihon extension as one of Waffil's catalogues. */
class MihonSource(private val source: CatalogueSource) : OnlineSource {

    override val id: String = "mihon-${source.id}"
    override val lang: String = source.lang
    override val name: String =
        if (source.lang.isBlank() || source.lang == "all") source.name else "${source.name} (${source.lang.uppercase()})"

    // Some sources leave the title out of the details; the list shows it, so remember it.
    private val titles = ConcurrentHashMap<String, String>()

    // Pages of opened chapters, so an entry of pageUrls can be turned into an image later.
    private val pages = ConcurrentHashMap<String, Page>()

    override suspend fun popular(page: Int): RemotePage = source.getPopularManga(page).toRemote()

    override suspend fun search(query: String, page: Int): RemotePage =
        if (query.isBlank()) popular(page) else source.getSearchManga(page, query, source.getFilterList()).toRemote()

    override suspend fun details(mangaUrl: String): RemoteManga {
        val update = source.getMangaUpdate(stub(mangaUrl), emptyList(), fetchDetails = true, fetchChapters = false)
        return update.manga.toRemote(mangaUrl)
    }

    override suspend fun chapters(mangaUrl: String): List<RemoteChapter> {
        val update = source.getMangaUpdate(stub(mangaUrl), emptyList(), fetchDetails = false, fetchChapters = true)
        return oldestFirst(update.chapters, { it.chapter_number }, { it.date_upload }).map {
            RemoteChapter(
                url = it.url,
                name = it.name,
                number = it.chapter_number,
                uploadedAt = it.date_upload,
                scanlator = it.scanlator,
            )
        }
    }

    override suspend fun pageUrls(chapterUrl: String): List<String> {
        val chapter = SChapter.create().apply {
            url = chapterUrl
            name = ""
        }
        val list = source.getPageList(chapter)
        if (pages.size > MAX_REMEMBERED_PAGES) pages.clear()
        return list.mapIndexed { index, page ->
            "$chapterUrl#$index".also { pages[it] = page }
        }
    }

    override suspend fun image(url: String, client: OkHttpClient): Response {
        val page = pages[url] ?: throw IOException("This chapter expired. Open it again.")
        val http = source as? HttpSource ?: throw IOException("This source cannot download images.")
        if (page.imageUrl.isNullOrEmpty()) page.imageUrl = http.getImageUrl(page)
        return http.getImage(page)
    }

    private fun stub(mangaUrl: String): SManga = SManga.create().apply {
        url = mangaUrl
        title = titles[mangaUrl].orEmpty()
    }

    private fun MangasPage.toRemote(): RemotePage = RemotePage(mangas.map { it.toRemote(null) }, hasNextPage)

    private fun SManga.toRemote(knownUrl: String?): RemoteManga {
        val mangaUrl = knownUrl ?: url
        val ownTitle = try {
            title
        } catch (_: UninitializedPropertyAccessException) {
            ""
        }
        val shownTitle = ownTitle.ifBlank { titles[mangaUrl].orEmpty() }
        if (shownTitle.isNotBlank()) titles[mangaUrl] = shownTitle
        return RemoteManga(
            url = mangaUrl,
            title = shownTitle,
            coverUrl = thumbnail_url?.takeIf { it.isNotBlank() },
            author = author?.takeIf { it.isNotBlank() },
            description = description?.takeIf { it.isNotBlank() },
            status = statusText(status),
            type = typeOf(genre),
        )
    }

    private companion object {
        const val MAX_REMEMBERED_PAGES = 4000
    }
}

internal fun statusText(status: Int): String? = when (status) {
    SManga.ONGOING -> "Ongoing"
    SManga.COMPLETED -> "Completed"
    SManga.LICENSED -> "Licensed"
    SManga.PUBLISHING_FINISHED -> "Publishing finished"
    SManga.CANCELLED -> "Cancelled"
    SManga.ON_HIATUS -> "On hiatus"
    else -> null
}

internal fun typeOf(genre: String?): ComicType {
    val g = genre.orEmpty().lowercase()
    return when {
        "manhwa" in g -> ComicType.MANHWA
        "manhua" in g -> ComicType.MANHUA
        else -> ComicType.MANGA
    }
}

/**
 * Waffil keeps chapters oldest first; sources usually list the newest first, but some do not.
 * Chapter numbers decide the direction, then upload dates; without either the list is reversed.
 */
fun <T> oldestFirst(list: List<T>, number: (T) -> Float, date: (T) -> Long): List<T> {
    if (list.size < 2) return list
    val first = list.first()
    val last = list.last()
    val ascending = when {
        number(first) >= 0f && number(last) >= 0f && number(first) != number(last) -> number(first) < number(last)
        date(first) > 0L && date(last) > 0L && date(first) != date(last) -> date(first) < date(last)
        else -> false
    }
    return if (ascending) list else list.reversed()
}
