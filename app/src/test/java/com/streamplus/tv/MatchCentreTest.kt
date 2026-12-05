package com.streamplus.tv

import com.streamplus.tv.sports.EspnClient
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.MatchEvent
import com.streamplus.tv.sports.MatchStat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchCentreTest {
    private val game = Game(
        id = "401", league = League.PREMIER_LEAGUE, home = "Arsenal", away = "Chelsea",
        homeScore = "2", awayScore = "1", state = "in", detail = "67'",
    )

    private val summary = """
        {
          "header":{"competitions":[{"competitors":[
            {"homeAway":"home","team":{"id":"359","displayName":"Arsenal"}},
            {"homeAway":"away","team":{"id":"363","displayName":"Chelsea"}}]}]},
          "keyEvents":[
            {"type":{"text":"Goal"},"text":"Goal! Arsenal 1, Chelsea 0.","clock":{"displayValue":"12'"},"team":{"id":"359"},"scoringPlay":true},
            {"type":{"text":"Yellow Card"},"text":"Chelsea player booked.","clock":{"displayValue":"30'"},"team":{"id":"363"}},
            {"type":{"text":"Substitution"},"text":"Substitution, Chelsea.","clock":{"displayValue":"60'"},"team":{"id":"363"}},
            {"type":{"text":"Kickoff"},"text":"First half begins.","clock":{"displayValue":"1'"}},
            {"type":{"text":"Goal"}}
          ],
          "boxscore":{"teams":[
            {"homeAway":"away","team":{"displayName":"Chelsea"},"statistics":[
              {"name":"possessionPct","displayValue":"40"},{"name":"totalShots","displayValue":"6"},{"name":"saves","displayValue":"3"}]},
            {"homeAway":"home","team":{"displayName":"Arsenal"},"statistics":[
              {"name":"possessionPct","displayValue":"60"},{"name":"totalShots","displayValue":"10"},{"name":"saves","displayValue":"2"}]}
          ]},
          "gameInfo":{"venue":{"fullName":"Emirates Stadium"}}
        }
    """.trimIndent()

    private fun detail(body: String) =
        runBlocking { EspnClient(FakeHttp.ok(body).client).matchDetail(game) }

    @Test
    fun parsesEventsWithKindAndSide() {
        val events = detail(summary).events

        assertEquals(4, events.size) // the event with no text is skipped
        assertEquals(MatchEvent.Kind.Goal, events[0].kind)
        assertEquals("12'", events[0].clock)
        assertEquals(true, events[0].home)
        assertEquals(MatchEvent.Kind.Card, events[1].kind)
        assertEquals(false, events[1].home)
        assertEquals(MatchEvent.Kind.Substitution, events[2].kind)
        assertEquals(MatchEvent.Kind.Other, events[3].kind)
        assertNull(events[3].home)
    }

    @Test
    fun parsesStatsHomeAndAwayRegardlessOfOrder() {
        val stats = detail(summary).stats

        assertEquals(listOf("Possession", "Shots", "Saves"), stats.map { it.label })
        assertEquals("60", stats[0].home)
        assertEquals("40", stats[0].away)
        assertEquals(0.6f, stats[0].homeShare!!, 0.001f)
    }

    @Test
    fun readsVenue() {
        assertEquals("Emirates Stadium", detail(summary).venue)
    }

    @Test
    fun requestsTheSummaryForTheRightEvent() {
        val http = FakeHttp.ok(summary)
        runBlocking { EspnClient(http.client).matchDetail(game) }

        val url = http.requests.single().url.toString()
        assertTrue(url, url.contains("/soccer/eng.1/summary"))
        assertTrue(url, url.contains("event=401"))
    }

    @Test
    fun fallsBackToScoringPlays() {
        val body = """
            {"header":{"competitions":[{"competitors":[
               {"homeAway":"home","team":{"id":"1"}},{"homeAway":"away","team":{"id":"2"}}]}]},
             "scoringPlays":[{"text":"Touchdown","period":{"number":2},"clock":{"displayValue":"4:10"},"team":{"id":"2"}}]}
        """.trimIndent()

        val events = detail(body).events

        assertEquals(1, events.size)
        assertEquals(MatchEvent.Kind.Score, events[0].kind)
        assertEquals("P2 4:10", events[0].clock)
        assertEquals(false, events[0].home)
    }

    @Test
    fun emptyOrUnexpectedJsonGivesAnEmptyDetailNotACrash() {
        assertTrue(detail("{}").isEmpty)
        assertTrue(detail("""{"keyEvents":"nope","boxscore":[]}""").isEmpty)
    }

    @Test
    fun shareIsNullWhenNotNumeric() {
        assertNull(MatchStat("x", "a", "b").homeShare)
        assertNull(MatchStat("x", "0", "0").homeShare)
        assertEquals(0.5f, MatchStat("x", "50%", "50%").homeShare!!, 0.001f)
    }
}
