package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.media.Title
import com.streamplus.tv.search.OneSearch
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneSearchTest {
    private val channels = listOf(
        Channel("1", "UK: Sky Sports Arsenal TV", "u1", "Sports", null),
        Channel("2", "BBC One", "u2", "News", null),
    )
    private val games = listOf(
        Game("g1", League.PREMIER_LEAGUE, "Arsenal", "Chelsea", null, null, "pre", ""),
    )
    private fun title(id: Int, name: String) = Title(id, name, "", null, null, 7.0, "2026", false)

    @Test
    fun findsAcrossAllKindsAtOnce() {
        val r = OneSearch.search("arsenal", channels, games, listOf(title(1, "Arsenal Documentary")), emptyList())
        assertEquals(listOf("u1"), r.channels.map { it.url })
        assertEquals(1, r.games.size)
        assertEquals(1, r.movies.size)
        assertTrue(r.series.isEmpty())
    }

    @Test
    fun blankQueryReturnsNothingAndNoMatchIsEmpty() {
        assertTrue(OneSearch.search("  ", channels, games, emptyList(), emptyList()).isEmpty)
        assertTrue(OneSearch.search("zzzz", channels, games, emptyList(), emptyList()).isEmpty)
    }

    @Test
    fun everyWordMustMatchAndTitlesAreDeduplicated() {
        val movies = listOf(title(1, "Big Match"), title(1, "Big Match"), title(2, "Big Day"))
        val r = OneSearch.search("big match", emptyList(), emptyList(), movies, emptyList())
        assertEquals(listOf(1), r.movies.map { it.id })
    }
}
