package com.streamplus.tv

import com.streamplus.tv.library.LibraryItem
import com.streamplus.tv.media.Title
import com.streamplus.tv.recommend.Recommend
import com.streamplus.tv.recommend.Seed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendTest {
    private fun lib(id: String, name: String, type: String = "movie", at: Long = 0) = LibraryItem(id, type, name, addedAt = at)

    private fun title(id: Int, name: String, rating: Double = 7.0, tv: Boolean = false) =
        Title(id, name, "", null, null, rating, "2020", tv)

    @Test
    fun seedsAreNewestLibraryFirstThenWatchedOnly() {
        val seeds = Recommend.seeds(
            library = listOf(lib("tt1", "Old", at = 1), lib("tt2", "New", "series", at = 5), lib("custom", "Not imdb", at = 9)),
            watched = setOf("tt3", "tt4:1:2", "tt1"),
        )
        assertEquals(listOf("tt2", "tt1", "tt4", "tt3"), seeds.map { it.imdb })
        assertTrue(seeds.first { it.imdb == "tt2" }.isTv)
        assertTrue(seeds.first { it.imdb == "tt4" }.isTv)
        assertEquals("", seeds.first { it.imdb == "tt3" }.name)
        assertTrue(seeds.none { it.imdb == "custom" })
    }

    @Test
    fun seedsAreCapped() {
        val library = (1..9).map { lib("tt$it", "M$it", at = it.toLong()) }
        assertEquals(Recommend.MAX_SEEDS, Recommend.seeds(library, emptySet()).size)
    }

    @Test
    fun titlesSeveralSeedsAgreeOnComeFirstAndOwnedOnesAreDropped() {
        val a = Seed("tt1", false, "Alpha")
        val b = Seed("tt2", false, "Beta")
        val shared = title(10, "Shared", rating = 5.0)
        val top = title(11, "Top", rating = 9.0)
        val owned = title(12, "Alpha")
        val rows = Recommend.rows(
            listOf(a to listOf(shared, top, owned, title(13, "X")), b to listOf(shared, title(14, "Y"), title(15, "Z"))),
            ownedNames = listOf("alpha"),
        )
        assertEquals("Recommended for you", rows[0].label)
        assertEquals("Shared", rows[0].titles[0].name)
        assertTrue(rows[0].titles.none { it.name == "Alpha" })
        assertEquals(listOf("Recommended for you", "Because you watched Alpha", "Because you watched Beta"), rows.map { it.label })
    }

    @Test
    fun thinTabsAndNamelessSeedsDoNotShow() {
        val rows = Recommend.rows(listOf(Seed("tt1", false, "") to listOf(title(1, "A"), title(2, "B"), title(3, "C"))), emptyList())
        assertEquals(listOf("Recommended for you"), rows.map { it.label })
        assertTrue(Recommend.rows(listOf(Seed("tt1", false, "Alpha") to listOf(title(1, "A"))), emptyList()).isEmpty())
    }
}
