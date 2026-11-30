package com.waffil.app.data.extensions

import org.json.JSONArray

data class ExtensionSource(val name: String, val lang: String, val baseUrl: String)

data class ExtensionInfo(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val versionName: String,
    val versionCode: Int,
    val nsfw: Boolean,
    val sources: List<ExtensionSource>,
    /** Index address of the repository this extension comes from; its APK is downloaded from there. */
    val repoUrl: String = "",
    val repoName: String = "",
) {
    val displayName: String get() = name.removePrefix("Tachiyomi: ")
}

/** Reads a Mihon-style extension repository index (index.min.json). */
object ExtensionIndexParser {

    /** Accepts a repository folder or a direct .json link and returns the index address. */
    fun indexUrl(input: String): String {
        var url = input.trim().trimEnd('/')
        if (url.isEmpty()) return ""
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        return if (url.endsWith(".json")) url else "$url/index.min.json"
    }

    /** Where the APK of an extension lives, relative to its index. */
    fun apkUrl(indexUrl: String, apk: String): String =
        indexUrl.substringBeforeLast('/') + "/apk/" + apk

    /** Short readable name of a repository, e.g. "keiyoushi/extensions" or the host. */
    fun repoLabel(indexUrl: String): String {
        val uri = try {
            java.net.URI(indexUrl)
        } catch (e: java.net.URISyntaxException) {
            return indexUrl
        }
        val host = uri.host ?: return indexUrl
        val parts = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val isGithub = host == "raw.githubusercontent.com" || host == "github.com"
        return if (isGithub && parts.size >= 2) "${parts[0]}/${parts[1]}" else host
    }

    fun parse(json: String, indexUrl: String = ""): List<ExtensionInfo> {
        val repoName = if (indexUrl.isEmpty()) "" else repoLabel(indexUrl)
        val array = JSONArray(json)
        val result = ArrayList<ExtensionInfo>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val pkg = item.optString("pkg")
            val apk = item.optString("apk")
            if (pkg.isEmpty() || apk.isEmpty()) continue
            val sourcesArray = item.optJSONArray("sources")
            val sources = ArrayList<ExtensionSource>()
            if (sourcesArray != null) {
                for (j in 0 until sourcesArray.length()) {
                    val s = sourcesArray.optJSONObject(j) ?: continue
                    sources.add(ExtensionSource(s.optString("name"), s.optString("lang"), s.optString("baseUrl")))
                }
            }
            result.add(
                ExtensionInfo(
                    name = item.optString("name", pkg),
                    pkg = pkg,
                    apk = apk,
                    lang = item.optString("lang"),
                    versionName = item.optString("version"),
                    versionCode = item.optInt("code"),
                    nsfw = item.optInt("nsfw") == 1,
                    sources = sources,
                    repoUrl = indexUrl,
                    repoName = repoName,
                )
            )
        }
        return result.sortedBy { it.displayName.lowercase() }
    }
}

/** Search by extension name or by one of its source names; 18+ entries only when asked. */
fun filterExtensions(
    all: List<ExtensionInfo>,
    query: String,
    showNsfw: Boolean,
    repoUrl: String? = null,
): List<ExtensionInfo> {
    val q = query.trim().lowercase()
    return all.filter { ext ->
        (repoUrl == null || ext.repoUrl == repoUrl) &&
            (showNsfw || !ext.nsfw) &&
            (q.isEmpty() || ext.displayName.lowercase().contains(q) || ext.sources.any { it.name.lowercase().contains(q) })
    }
}
