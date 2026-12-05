package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.SportsHub
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsHubTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val noon = 1_800_000_000_000L - (1_800_000_000_000L % 86_400_000L) + 12 * 3_600_000L
    private val hour = 3_600_000L

    private fun game(id: String, state: String, start: Long?, league: League = League.PREMIER_LEAGUE, nets: List<String> = emptyList()) =
        Game(id, league, "H$id", "A$id", null, null, state, "", startMillis = start, networks = nets)

    @Test
    fun groupsByDayWithLiveFirst() {
        val games = listOf(
            game("1", "pre", noon + hour),
            game("2", "in", noon + 2 * hour),
            game("3", "pre", noon + 24 * hour),
            game("4", "post", noon - 24 * hour),
        )
        val days = SportsHub.byDay(games, noon, utc)
        assertEquals(listOf("Yesterday", "Today", "Tomorrow"), days.map { it.label })
        assertEquals(listOf("2", "1"), days[1].games.map { it.id })
    }

    @Test
    fun competitionsListEveryLeagueWithCounts() {
        val c = SportsHub.competitions(listOf(game("1", "in", noon), game("2", "pre", noon, League.NBA)))
        assertEquals(League.values().size, c.size)
        assertEquals(1, c.first { it.league == League.PREMIER_LEAGUE }.live)
        assertEquals(1, c.first { it.league == League.NBA }.upcoming)
    }

    @Test
    fun networksGroupCaseInsensitivelyAndSkipFinishedGames() {
        val n = SportsHub.networks(
            listOf(
                game("1", "pre", noon, nets = listOf("Sky Sports")),
                game("2", "in", noon, nets = listOf("sky sports", "TNT")),
                game("3", "post", noon, nets = listOf("TNT")),
            ),
        )
        assertEquals("Sky Sports", n.first().name)
        assertEquals(2, n.first().games.size)
        assertEquals(1, n.size - 1)
    }

    @Test
    fun channelsForMatchesPlaylistNames() {
        val ch = listOf(
            Channel("1", "UK: Sky Sports Main Event HD", "u1", null, null),
            Channel("2", "UK: BBC One", "u2", null, null),
        )
        assertEquals(listOf("u1"), SportsHub.channelsFor("Sky Sports", ch).map { it.url })
        assertTrue(SportsHub.channelsFor("TV", ch).isEmpty())
    }
}
