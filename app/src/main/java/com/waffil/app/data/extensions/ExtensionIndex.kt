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

    fun parse(json: String): List<ExtensionInfo> {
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
                )
            )
        }
        return result.sortedBy { it.displayName.lowercase() }
    }
}

/** Search by extension name or by one of its source names; 18+ entries only when asked. */
fun filterExtensions(all: List<ExtensionInfo>, query: String, showNsfw: Boolean): List<ExtensionInfo> {
    val q = query.trim().lowercase()
    return all.filter { ext ->
        (showNsfw || !ext.nsfw) &&
            (q.isEmpty() || ext.displayName.lowercase().contains(q) || ext.sources.any { it.name.lowercase().contains(q) })
    }
}
