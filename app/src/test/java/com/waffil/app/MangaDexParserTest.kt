package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.remote.MangaDexParser
import com.waffil.app.data.remote.RemoteChapter
import com.waffil.app.data.remote.RemoteKeys
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test

class MangaDexParserTest {

    @Test
    fun `parses manga with cover, author and type`() {
        val json = JSONObject(
            """
            {"id":"abc","attributes":{"title":{"ko":"원제","en":"Solo Story"},"altTitles":[],
              "description":{"en":"  A hunter.  "},"status":"ongoing","originalLanguage":"ko"},
             "relationships":[
               {"type":"author","attributes":{"name":"Chugong"}},
               {"type":"cover_art","attributes":{"fileName":"c.jpg"}}]}
            """
        )
        val manga = MangaDexParser.manga(json)
        assertThat(manga.url).isEqualTo("abc")
        assertThat(manga.title).isEqualTo("Solo Story")
        assertThat(manga.coverUrl).isEqualTo("https://uploads.mangadex.org/covers/abc/c.jpg.256.jpg")
        assertThat(manga.author).isEqualTo("Chugong")
        assertThat(manga.description).isEqualTo("A hunter.")
        assertThat(manga.status).isEqualTo("Ongoing")
        assertThat(manga.type).isEqualTo(ComicType.MANHWA)
    }

    @Test
    fun `falls back to english alt title`() {
        val json = JSONObject(
            """{"id":"x","attributes":{"title":{"ja":"題"},"altTitles":[{"fr":"Titre"},{"en":"Title"}],"originalLanguage":"zh-hk"}}"""
        )
        val manga = MangaDexParser.manga(json)
        assertThat(manga.title).isEqualTo("Title")
        assertThat(manga.type).isEqualTo(ComicType.MANHUA)
    }

    @Test
    fun `chapters skip external and empty ones and build names`() {
        val data = JSONArray(
            """
            [
             {"id":"c1","attributes":{"volume":"1","chapter":"1","title":"Start","pages":20,"externalUrl":null,"publishAt":"2021-01-02T03:04:05+00:00"},
              "relationships":[{"type":"scanlation_group","attributes":{"name":"Team"}}]},
             {"id":"c2","attributes":{"volume":null,"chapter":"2.5","title":null,"pages":10,"externalUrl":null}},
             {"id":"c3","attributes":{"chapter":"3","pages":0,"externalUrl":null}},
             {"id":"c4","attributes":{"chapter":"4","pages":5,"externalUrl":"https://example.com"}},
             {"id":"c5","attributes":{"chapter":null,"title":null,"pages":30,"externalUrl":null}}
            ]
            """
        )
        val chapters = MangaDexParser.chapters(data)
        assertThat(chapters.map { it.url }).containsExactly("c1", "c2", "c5").inOrder()
        assertThat(chapters[0].name).isEqualTo("Vol. 1 Ch. 1 - Start")
        assertThat(chapters[0].scanlator).isEqualTo("Team")
        assertThat(chapters[0].uploadedAt).isGreaterThan(0L)
        assertThat(chapters[1].name).isEqualTo("Ch. 2.5")
        assertThat(chapters[1].number).isEqualTo(2.5f)
        assertThat(chapters[2].name).isEqualTo("Oneshot")
        assertThat(chapters[2].number).isEqualTo(-1f)
    }

    @Test
    fun `dedupe keeps first of each number and all unnumbered`() {
        val list = listOf(
            RemoteChapter("a", "1", 1f), RemoteChapter("b", "1", 1f),
            RemoteChapter("c", "x"), RemoteChapter("d", "y"), RemoteChapter("e", "2", 2f),
        )
        assertThat(MangaDexParser.dedupe(list).map { it.url }).containsExactly("a", "c", "d", "e").inOrder()
    }

    @Test
    fun `builds data saver page urls`() {
        val json = JSONObject(
            """{"baseUrl":"https://node.example","chapter":{"hash":"h1","data":["p1.png"],"dataSaver":["p1.jpg","p2.jpg"]}}"""
        )
        assertThat(MangaDexParser.pages(json)).containsExactly(
            "https://node.example/data-saver/h1/p1.jpg",
            "https://node.example/data-saver/h1/p2.jpg",
        ).inOrder()
    }

    @Test
    fun `remote keys round trip`() {
        val key = RemoteKeys.of("mangadex-en", "abc-123")
        assertThat(key).isEqualTo("mangadex-en|abc-123")
        assertThat(RemoteKeys.remoteUrl(key)).isEqualTo("abc-123")
        assertThat(MangaDexParser.formatNumber(12f)).isEqualTo("12")
        assertThat(MangaDexParser.formatNumber(12.5f)).isEqualTo("12.5")
    }
}
