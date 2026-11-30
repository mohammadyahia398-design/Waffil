package com.waffil.app.data.remote

import com.waffil.app.data.db.ComicType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.OffsetDateTime

private const val API = "https://api.mangadex.org"
private const val COVERS = "https://uploads.mangadex.org/covers"
private const val PAGE_SIZE = 20
private const val FEED_SIZE = 500
private const val MAX_FEED_PAGES = 10

/** Built-in MangaDex catalogue (official public API), one instance per chapter language. */
class MangaDexSource(
    override val lang: String,
    private val client: OkHttpClient,
    private val dispatcher: CoroutineDispatcher,
) : OnlineSource {
    override val id: String = "mangadex-$lang"
    override val name: String = "MangaDex (${lang.uppercase()})"

    override suspend fun popular(page: Int): RemotePage = list(page) {
        addQueryParameter("order[followedCount]", "desc")
    }

    override suspend fun search(query: String, page: Int): RemotePage = list(page) {
        addQueryParameter("title", query.trim())
        addQueryParameter("order[relevance]", "desc")
    }

    override val supportsFilters: Boolean = true

    override suspend fun browse(query: String, page: Int, filters: BrowseFilters): RemotePage =
        list(page, filters.safeOnly) {
            MangaDexQuery.params(query, filters).forEach { (key, value) -> addQueryParameter(key, value) }
        }

    @Volatile
    private var cachedTags: List<SourceTag>? = null

    override suspend fun tags(): List<SourceTag> = cachedTags
        ?: MangaDexParser.tags(get("$API/manga/tag".toHttpUrl()).getJSONArray("data")).also { cachedTags = it }

    override suspend fun details(mangaUrl: String): RemoteManga {
        val url = "$API/manga/$mangaUrl".toHttpUrl().newBuilder()
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("includes[]", "author")
            .build()
        return MangaDexParser.manga(get(url).getJSONObject("data"))
    }

    override suspend fun chapters(mangaUrl: String): List<RemoteChapter> {
        val all = mutableListOf<RemoteChapter>()
        var offset = 0
        repeat(MAX_FEED_PAGES) {
            val url = "$API/manga/$mangaUrl/feed".toHttpUrl().newBuilder()
                .addQueryParameter("translatedLanguage[]", lang)
                .addQueryParameter("order[volume]", "asc")
                .addQueryParameter("order[chapter]", "asc")
                .addQueryParameter("includes[]", "scanlation_group")
                .addQueryParameter("includeExternalUrl", "0")
                .addContentRatings()
                .addQueryParameter("limit", FEED_SIZE.toString())
                .addQueryParameter("offset", offset.toString())
                .build()
            val json = get(url)
            all += MangaDexParser.chapters(json.getJSONArray("data"))
            offset += FEED_SIZE
            if (offset >= json.optInt("total")) return MangaDexParser.dedupe(all)
        }
        return MangaDexParser.dedupe(all)
    }

    override suspend fun pageUrls(chapterUrl: String): List<String> =
        MangaDexParser.pages(get("$API/at-home/server/$chapterUrl".toHttpUrl()))

    private suspend fun list(page: Int, safeOnly: Boolean = false, query: HttpUrl.Builder.() -> Unit): RemotePage {
        val offset = (page - 1).coerceAtLeast(0) * PAGE_SIZE
        val url = "$API/manga".toHttpUrl().newBuilder()
            .addQueryParameter("limit", PAGE_SIZE.toString())
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("availableTranslatedLanguage[]", lang)
            .addQueryParameter("hasAvailableChapters", "true")
            .addContentRatings(safeOnly)
            .apply(query)
            .build()
        val json = get(url)
        val items = MangaDexParser.mangaList(json.getJSONArray("data"))
        return RemotePage(items, hasNextPage = offset + PAGE_SIZE < json.optInt("total"))
    }

    private fun HttpUrl.Builder.addContentRatings(safeOnly: Boolean = false) = apply {
        addQueryParameter("contentRating[]", "safe")
        if (!safeOnly) addQueryParameter("contentRating[]", "suggestive")
    }

    private suspend fun get(url: HttpUrl): JSONObject = withContext(dispatcher) {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("MangaDex error ${response.code}")
            JSONObject(body)
        }
    }
}

/** Turns the filter sheet into MangaDex query parameters. Pure, so it can be unit tested. */
object MangaDexQuery {

    fun params(query: String, filters: BrowseFilters): List<Pair<String, String>> = buildList {
        val text = query.trim()
        if (text.isNotEmpty()) add("title" to text)
        add(
            when (filters.sort) {
                SortOrder.POPULAR -> if (text.isEmpty()) "order[followedCount]" to "desc" else "order[relevance]" to "desc"
                SortOrder.LATEST -> "order[latestUploadedChapter]" to "desc"
                SortOrder.NEWEST -> "order[createdAt]" to "desc"
                SortOrder.RATING -> "order[rating]" to "desc"
                SortOrder.TITLE -> "order[title]" to "asc"
            }
        )
        filters.statuses.sorted().forEach { add("status[]" to it) }
        filters.types.sortedBy { it.ordinal }.forEach { type ->
            languages(type).forEach { add("originalLanguage[]" to it) }
        }
        filters.demographics.sorted().forEach { add("publicationDemographic[]" to it) }
        if (filters.tagIds.isNotEmpty()) {
            filters.tagIds.sorted().forEach { add("includedTags[]" to it) }
            add("includedTagsMode" to "AND")
        }
    }

    fun languages(type: ComicType): List<String> = when (type) {
        ComicType.MANGA -> listOf("ja")
        ComicType.MANHWA -> listOf("ko")
        ComicType.MANHUA -> listOf("zh", "zh-hk")
    }
}

/** Pure JSON mapping, kept apart so it can be unit tested. */
object MangaDexParser {

    /** Genres and themes only, grouped and sorted by name. */
    fun tags(data: JSONArray): List<SourceTag> = (0 until data.length()).mapNotNull { i ->
        val obj = data.getJSONObject(i)
        val attrs = obj.optJSONObject("attributes") ?: return@mapNotNull null
        val group = attrs.optString("group")
        if (group != "genre" && group != "theme") return@mapNotNull null
        val name = attrs.optJSONObject("name")?.optString("en")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        SourceTag(obj.getString("id"), name, group)
    }.sortedWith(compareBy<SourceTag>({ it.group }, { it.name }))

    fun mangaList(data: JSONArray): List<RemoteManga> = (0 until data.length()).map { manga(data.getJSONObject(it)) }

    fun manga(obj: JSONObject): RemoteManga {
        val id = obj.getString("id")
        val attrs = obj.getJSONObject("attributes")
        val relationships = obj.optJSONArray("relationships") ?: JSONArray()
        var cover: String? = null
        var author: String? = null
        for (i in 0 until relationships.length()) {
            val rel = relationships.getJSONObject(i)
            val relAttrs = rel.optJSONObject("attributes") ?: continue
            when (rel.optString("type")) {
                "cover_art" -> relAttrs.optString("fileName").takeIf { it.isNotEmpty() }?.let { cover = "$COVERS/$id/$it.256.jpg" }
                "author" -> if (author == null) author = relAttrs.optString("name").takeIf { it.isNotEmpty() }
            }
        }
        return RemoteManga(
            url = id,
            title = title(attrs),
            coverUrl = cover,
            author = author,
            description = localized(attrs.optJSONObject("description"))?.trim()?.ifEmpty { null },
            status = attrs.optString("status").takeIf { it.isNotEmpty() && it != "null" }?.replaceFirstChar { it.uppercase() },
            type = typeOf(attrs.optString("originalLanguage")),
        )
    }

    fun typeOf(originalLanguage: String): ComicType = when {
        originalLanguage == "ko" -> ComicType.MANHWA
        originalLanguage.startsWith("zh") -> ComicType.MANHUA
        else -> ComicType.MANGA
    }

    /** English title, then an English alt title, then the title in any language. */
    private fun title(attrs: JSONObject): String {
        val main = attrs.optJSONObject("title")
        localized(main, strict = true)?.let { return it }
        val alt = attrs.optJSONArray("altTitles") ?: JSONArray()
        for (i in 0 until alt.length()) localized(alt.optJSONObject(i), strict = true)?.let { return it }
        return localized(main) ?: "Untitled"
    }

    /** English first, then romanized Japanese, then whatever the map holds. */
    private fun localized(map: JSONObject?, strict: Boolean = false): String? {
        if (map == null || map.length() == 0) return null
        listOf("en", "ja-ro").forEach { key -> map.optString(key).takeIf { it.isNotBlank() }?.let { return it } }
        if (strict) return null
        val keys = map.keys()
        while (keys.hasNext()) map.optString(keys.next()).takeIf { it.isNotBlank() }?.let { return it }
        return null
    }

    fun chapters(data: JSONArray): List<RemoteChapter> = (0 until data.length()).mapNotNull { i ->
        val obj = data.getJSONObject(i)
        val attrs = obj.getJSONObject("attributes")
        if (attrs.optInt("pages") <= 0 || !attrs.isNull("externalUrl")) return@mapNotNull null
        val number = attrs.optString("chapter").takeIf { it != "null" }?.toFloatOrNull()
        val volume = attrs.optString("volume").takeIf { it.isNotEmpty() && it != "null" }
        val title = attrs.optString("title").takeIf { it.isNotBlank() && it != "null" }
        val name = buildString {
            if (volume != null) append("Vol. ").append(volume).append(' ')
            if (number != null) append("Ch. ").append(formatNumber(number)) else if (title == null) append("Oneshot")
            if (title != null) {
                if (isNotEmpty()) append(" - ")
                append(title)
            }
        }.trim()
        RemoteChapter(
            url = obj.getString("id"),
            name = name,
            number = number ?: -1f,
            uploadedAt = parseDate(attrs.optString("publishAt")),
            scanlator = group(obj.optJSONArray("relationships")),
        )
    }

    /** Several groups often release the same chapter: keep the first of each number. */
    fun dedupe(chapters: List<RemoteChapter>): List<RemoteChapter> {
        val seen = HashSet<Float>()
        return chapters.filter { it.number < 0f || seen.add(it.number) }
    }

    /** Data-saver images: much smaller downloads, still sharp on a phone screen. */
    fun pages(json: JSONObject): List<String> {
        val base = json.getString("baseUrl")
        val chapter = json.getJSONObject("chapter")
        val hash = chapter.getString("hash")
        val files = chapter.getJSONArray("dataSaver")
        return (0 until files.length()).map { "$base/data-saver/$hash/${files.getString(it)}" }
    }

    fun formatNumber(n: Float): String = if (n == n.toLong().toFloat()) n.toLong().toString() else n.toString()

    private fun group(relationships: JSONArray?): String? {
        if (relationships == null) return null
        for (i in 0 until relationships.length()) {
            val rel = relationships.getJSONObject(i)
            if (rel.optString("type") == "scanlation_group") {
                return rel.optJSONObject("attributes")?.optString("name")?.takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    private fun parseDate(value: String): Long =
        runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrDefault(0L)
}
