package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.extensions.ExtensionIndexParser
import com.waffil.app.data.extensions.filterExtensions
import org.junit.Test

class ExtensionReposTest {
    private val json = """[{"name":"Tachiyomi: Zeta","pkg":"p.zeta","apk":"z.apk","lang":"ar","code":1,"version":"1.0","nsfw":0,"sources":[]}]"""

    @Test
    fun labelsRepositories() {
        assertThat(ExtensionIndexParser.repoLabel("https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.min.json"))
            .isEqualTo("keiyoushi/extensions")
        assertThat(ExtensionIndexParser.repoLabel("https://example.com/x/index.min.json")).isEqualTo("example.com")
    }

    @Test
    fun extensionsKeepTheirRepositoryAndFilterByIt() {
        val a = ExtensionIndexParser.parse(json, "https://a.example/r/index.min.json")
        val b = ExtensionIndexParser.parse(json, "https://b.example/r/index.min.json")
        assertThat(a.single().repoUrl).isEqualTo("https://a.example/r/index.min.json")
        assertThat(a.single().repoName).isEqualTo("a.example")
        val all = a + b
        assertThat(filterExtensions(all, "", false, "https://b.example/r/index.min.json")).hasSize(1)
        assertThat(filterExtensions(all, "", false)).hasSize(2)
    }
}
