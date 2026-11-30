package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.extensions.ExtensionIndexParser
import com.waffil.app.data.extensions.filterExtensions
import org.junit.Test

class ExtensionIndexTest {
    private val json = """
        [
          {"name":"Tachiyomi: Zeta","pkg":"eu.kanade.tachiyomi.extension.en.zeta","apk":"zeta-v1.4.1.apk","lang":"en","code":1,"version":"1.4.1","nsfw":0,
           "sources":[{"name":"Zeta Site","lang":"en","id":1,"baseUrl":"https://zeta.example"}]},
          {"name":"Tachiyomi: Alpha","pkg":"eu.kanade.tachiyomi.extension.all.alpha","apk":"alpha-v1.4.2.apk","lang":"all","code":2,"version":"1.4.2","nsfw":1,
           "sources":[]},
          {"name":"Broken","lang":"en"}
        ]
    """.trimIndent()

    @Test
    fun parsesSortsAndSkipsBrokenEntries() {
        val list = ExtensionIndexParser.parse(json)
        assertThat(list.map { it.displayName }).containsExactly("Alpha", "Zeta").inOrder()
        assertThat(list[0].nsfw).isTrue()
        assertThat(list[1].sources.single().baseUrl).isEqualTo("https://zeta.example")
        assertThat(list[1].versionCode).isEqualTo(1)
    }

    @Test
    fun indexUrlAcceptsFolderOrFile() {
        assertThat(ExtensionIndexParser.indexUrl("example.com/repo/"))
            .isEqualTo("https://example.com/repo/index.min.json")
        assertThat(ExtensionIndexParser.indexUrl("https://example.com/x/index.min.json"))
            .isEqualTo("https://example.com/x/index.min.json")
        assertThat(ExtensionIndexParser.indexUrl("  ")).isEmpty()
    }

    @Test
    fun apkUrlSitsNextToTheIndex() {
        assertThat(ExtensionIndexParser.apkUrl("https://example.com/repo/index.min.json", "a.apk"))
            .isEqualTo("https://example.com/repo/apk/a.apk")
    }

    @Test
    fun filterHidesNsfwAndMatchesSourceNames() {
        val list = ExtensionIndexParser.parse(json)
        assertThat(filterExtensions(list, "", false).map { it.displayName }).containsExactly("Zeta")
        assertThat(filterExtensions(list, "", true)).hasSize(2)
        assertThat(filterExtensions(list, "zeta site", false)).hasSize(1)
    }
}
