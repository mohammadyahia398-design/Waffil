package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.remote.BrowseFilters
import com.waffil.app.data.remote.MangaDexParser
import com.waffil.app.data.remote.MangaDexQuery
import com.waffil.app.data.remote.SortOrder
import org.json.JSONArray
import org.junit.Test

class BrowseFiltersTest {

    @Test
    fun `default filters sort a blank query by followers`() {
        assertThat(MangaDexQuery.params("", BrowseFilters()))
            .containsExactly("order[followedCount]" to "desc")
    }

    @Test
    fun `default sort ranks a text query by relevance`() {
        assertThat(MangaDexQuery.params("  solo ", BrowseFilters()))
            .containsExactly("title" to "solo", "order[relevance]" to "desc").inOrder()
    }

    @Test
    fun `chosen sort wins over relevance`() {
        val params = MangaDexQuery.params("solo", BrowseFilters(sort = SortOrder.TITLE))
        assertThat(params).contains("order[title]" to "asc")
        assertThat(params).doesNotContain("order[relevance]" to "desc")
    }

    @Test
    fun `status, type and demographic become repeated parameters`() {
        val filters = BrowseFilters(
            statuses = setOf("ongoing", "completed"),
            types = setOf(ComicType.MANHUA),
            demographics = setOf("seinen"),
        )
        val params = MangaDexQuery.params("", filters)
        assertThat(params).containsAtLeast(
            "status[]" to "completed", "status[]" to "ongoing",
            "originalLanguage[]" to "zh", "originalLanguage[]" to "zh-hk",
            "publicationDemographic[]" to "seinen",
        )
    }

    @Test
    fun `tags must all match`() {
        val params = MangaDexQuery.params("", BrowseFilters(tagIds = setOf("b", "a")))
        assertThat(params).containsAtLeast("includedTags[]" to "a", "includedTags[]" to "b", "includedTagsMode" to "AND")
    }

    @Test
    fun `active count adds up every choice`() {
        assertThat(BrowseFilters().activeCount).isEqualTo(0)
        val filters = BrowseFilters(
            sort = SortOrder.NEWEST,
            statuses = setOf("ongoing"),
            tagIds = setOf("a", "b"),
            safeOnly = true,
        )
        assertThat(filters.activeCount).isEqualTo(5)
    }

    @Test
    fun `tag list keeps genres and themes only, sorted`() {
        val data = JSONArray(
            """
            [{"id":"1","attributes":{"group":"theme","name":{"en":"Zombies"}}},
             {"id":"2","attributes":{"group":"content","name":{"en":"Gore"}}},
             {"id":"3","attributes":{"group":"genre","name":{"en":"Romance"}}},
             {"id":"4","attributes":{"group":"genre","name":{"en":"Action"}}},
             {"id":"5","attributes":{"group":"genre","name":{}}}]
            """
        )
        val tags = MangaDexParser.tags(data)
        assertThat(tags.map { it.name }).containsExactly("Action", "Romance", "Zombies").inOrder()
        assertThat(tags.map { it.group }).containsExactly("genre", "genre", "theme").inOrder()
    }
}
