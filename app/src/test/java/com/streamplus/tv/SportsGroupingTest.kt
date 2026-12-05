package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.Match
import com.streamplus.tv.sports.SportsGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsGroupingTest {
    private fun game(id: String, home: String, away: String, state: String, start: Long?) =
        Game(id, League.values().first(), home, away, null, null, state, "", startMillis = start)

    private fun ch(name: String) = Channel(name, name, "http://x/$name", null, null)

    private fun m(g: Game, c: Channel, conf: Int) = Match(g, c, null, conf)

    @Test
    fun liveGamesFirstThenByKickoffAndBestChannelFirst() {
        val later = game("1", "Chelsea", "Arsenal", "pre", 2_000L)
        val live = game("2", "Spurs", "Villa", "in", 3_000L)
        val soon = game("3", "Leeds", "Hull", "pre", 1_000L)
        val a = ch("A"); val b = ch("B"); val c = ch("C"); val d = ch("D")
        val out = SportsGrouping.entries(
            mapOf(
                later.key to listOf(m(later, a, 40)),
                live.key to listOf(m(live, b, 30), m(live, c, 90)),
                soon.key to listOf(m(soon, d, 80)),
            ),
        )
        assertEquals(listOf("C", "B", "D", "A"), out.map { it.channel.name })
        assertTrue(out[0].caption.startsWith("LIVE"))
        assertTrue(out[1].caption.endsWith("(maybe)"))
        assertTrue(!out[2].caption.contains("maybe"))
    }

    @Test
    fun aChannelStaysWithItsFirstGame() {
        val g1 = game("1", "A", "B", "in", 1L)
        val g2 = game("2", "C", "D", "pre", 2L)
        val shared = ch("Shared")
        val out = SportsGrouping.entries(mapOf(g1.key to listOf(m(g1, shared, 90)), g2.key to listOf(m(g2, shared, 90))))
        assertEquals(1, out.size)
        assertTrue(out[0].caption.contains(g1.title))
    }

    @Test
    fun nothingInNothingOut() {
        assertTrue(SportsGrouping.entries(emptyMap()).isEmpty())
        assertTrue(SportsGrouping.entries(mapOf("x" to emptyList())).isEmpty())
    }
}
