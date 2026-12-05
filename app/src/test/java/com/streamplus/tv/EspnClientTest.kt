package com.streamplus.tv

import com.streamplus.tv.sports.EspnClient
import com.streamplus.tv.sports.League
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EspnClientTest {
    private val scoreboardJson = """
        {"events":[
          {"id":"401","name":"Chelsea at Arsenal","date":"2026-12-05T15:00Z",
           "status":{"type":{"state":"in","shortDetail":"67'"}},
           "competitions":[{
             "competitors":[
               {"homeAway":"home","score":"2","team":{"displayName":"Arsenal","logo":"http://l/a.png","color":"ef0107"}},
               {"homeAway":"away","score":"1","team":{"displayName":"Chelsea","color":"#034694"}}
             ],
             "broadcasts":[{"names":["Sky Sports","TNT"]}],
             "geoBroadcasts":[{"media":{"shortName":"Sky Sports"}},{"media":{"shortName":""}},{"media":{"shortName":"Peacock"}}]
           }]},
          {"id":"402","date":"2026-12-05T17:30:00Z",
           "competitions":[{"competitors":[{"homeAway":"home","team":{"displayName":"Home only"}}]}]},
          {"id":"403","date":"2026-12-05T18:00Z","competitions":[]}
        ]}
    """.trimIndent()

    @Test
    fun scoreboardParsesGameFields() {
        val http = FakeHttp.ok(scoreboardJson)

        val games = runBlocking { EspnClient(http.client).scoreboard(League.PREMIER_LEAGUE) }

        assertEquals(1, games.size)
        val game = games[0]
        assertEquals("401", game.id)
        assertEquals("Arsenal", game.home)
        assertEquals("Chelsea", game.away)
        assertEquals("2", game.homeScore)
        assertEquals("1", game.awayScore)
        assertEquals("in", game.state)
        assertEquals("67'", game.detail)
        assertTrue(game.isLive)
        assertEquals("PREMIER_LEAGUE-401", game.key)
        assertEquals("http://l/a.png", game.homeLogo)
        assertNull(game.awayLogo)
        assertEquals(0xFFEF0107L, game.homeColor)
        assertEquals(0xFF034694L, game.awayColor)
        assertEquals(Instant.parse("2026-12-05T15:00:00Z").toEpochMilli(), game.startMillis)
    }

    @Test
    fun scoreboardMergesAndDeduplicatesNetworks() {
        val http = FakeHttp.ok(scoreboardJson)

        val game = runBlocking { EspnClient(http.client).scoreboard(League.PREMIER_LEAGUE) }.single()

        assertEquals(listOf("Sky Sports", "TNT", "Peacock"), game.networks)
    }

    @Test
    fun scoreboardRequestsTheLeagueEndpoint() {
        val http = FakeHttp.ok("""{"events":[]}""")

        runBlocking { EspnClient(http.client).scoreboard(League.NBA) }

        assertEquals(1, http.requests.size)
        assertEquals("/apis/site/v2/sports/basketball/nba/scoreboard", http.requests[0].url.encodedPath)
    }

    @Test
    fun scoreboardWithNoEventsIsEmpty() {
        val http = FakeHttp.ok("""{"events":[]}""")

        assertEquals(0, runBlocking { EspnClient(http.client).scoreboard(League.MLB) }.size)
    }

    @Test
    fun scoreboardDefaultsToUpcomingWhenStatusIsMissing() {
        val json = """
            {"events":[{"id":"9","date":"2026-12-05T17:30:00Z","competitions":[{"competitors":[
              {"homeAway":"home","team":{"displayName":"A"}},
              {"homeAway":"away","team":{"displayName":"B"}}]}]}]}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val game = runBlocking { EspnClient(http.client).scoreboard(League.NFL) }.single()

        assertEquals("pre", game.state)
        assertFalse(game.isLive)
        assertNull(game.homeScore)
        assertEquals(Instant.parse("2026-12-05T17:30:00Z").toEpochMilli(), game.startMillis)
    }

    @Test
    fun scoreboardKeepsGameWhenDateCannotBeParsed() {
        val json = """
            {"events":[{"id":"9","date":"not a date","competitions":[{"competitors":[
              {"homeAway":"home","team":{"displayName":"A"}},
              {"homeAway":"away","team":{"displayName":"B"}}]}]}]}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val game = runBlocking { EspnClient(http.client).scoreboard(League.NFL) }.single()

        assertNull(game.startMillis)
        assertEquals("", game.kickoff)
    }

    @Test
    fun scoreboardReportsHttpErrors() {
        val http = FakeHttp.status(500)

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { EspnClient(http.client).scoreboard(League.NHL) }
        }

        assertEquals("ESPN returned 500", error.message)
    }

    @Test
    fun standingsSortByRankAndUseSoccerColumns() {
        val json = """
            {"name":"Premier League","standings":{"entries":[
              {"team":{"displayName":"Chelsea"},"stats":[
                {"name":"rank","abbreviation":"R","value":2.0},
                {"abbreviation":"GP","displayValue":"10"},{"abbreviation":"W","displayValue":"6"},
                {"abbreviation":"D","displayValue":"2"},{"abbreviation":"L","displayValue":"2"},
                {"abbreviation":"PTS","displayValue":"20"}]},
              {"team":{"displayName":"Arsenal","logos":[{"href":"http://l/a.png"}]},"stats":[
                {"name":"rank","abbreviation":"R","value":1.0},
                {"abbreviation":"GP","displayValue":"10"},{"abbreviation":"W","displayValue":"7"},
                {"abbreviation":"D","displayValue":"2"},{"abbreviation":"L","displayValue":"1"}]}
            ]}}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val groups = runBlocking { EspnClient(http.client).standings(League.PREMIER_LEAGUE) }

        assertEquals(1, groups.size)
        val group = groups[0]
        assertEquals("Premier League", group.name)
        assertEquals(listOf("GP", "W", "D", "L", "PTS"), group.columns)
        assertEquals(listOf("Arsenal", "Chelsea"), group.rows.map { it.team })
        assertEquals(listOf(1, 2), group.rows.map { it.rank })
        assertEquals("http://l/a.png", group.rows[0].logo)
        assertEquals(listOf("10", "7", "2", "1", "-"), group.rows[0].values)
        assertEquals(listOf("10", "6", "2", "2", "20"), group.rows[1].values)
        assertEquals("/apis/v2/sports/soccer/eng.1/standings", http.requests[0].url.encodedPath)
    }

    @Test
    fun standingsCollectGroupsFromNestedChildren() {
        val json = """
            {"children":[
              {"name":"East","standings":{"entries":[
                {"team":{"displayName":"Celtics"},"stats":[
                  {"abbreviation":"W","displayValue":"20"},{"abbreviation":"L","displayValue":"4"},
                  {"abbreviation":"PCT","displayValue":".833"}]}]}},
              {"name":"West","standings":{"entries":[
                {"team":{"displayName":"Nuggets"},"stats":[
                  {"abbreviation":"W","displayValue":"18"},{"abbreviation":"L","displayValue":"6"},
                  {"abbreviation":"PCT","displayValue":".750"}]}]}}
            ]}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val groups = runBlocking { EspnClient(http.client).standings(League.NBA) }

        assertEquals(listOf("East", "West"), groups.map { it.name })
        assertEquals(listOf("W", "L", "PCT"), groups[0].columns)
        assertEquals("Celtics", groups[0].rows[0].team)
        assertEquals("Nuggets", groups[1].rows[0].team)
    }

    @Test
    fun standingsFallBackToFirstFiveColumnsWhenNoPreferredOnesExist() {
        val stats = listOf("A", "B", "C", "D", "E", "F", "G")
            .joinToString(",") { """{"abbreviation":"$it","displayValue":"1"}""" }
        val json = """{"standings":{"entries":[{"team":{"displayName":"Team"},"stats":[$stats]}]}}"""
        val http = FakeHttp.ok(json)

        val group = runBlocking { EspnClient(http.client).standings(League.NFL) }.single()

        assertEquals(listOf("A", "B", "C", "D", "E"), group.columns)
        assertEquals(League.NFL.label, group.name)
    }

    @Test
    fun standingsReturnEmptyWhenResponseIsNotAnObject() {
        val http = FakeHttp.ok("[]")

        assertEquals(0, runBlocking { EspnClient(http.client).standings(League.MLS) }.size)
    }

    @Test
    fun scoreboardCanAskForADateRange() {
        val http = FakeHttp.ok("""{"events":[]}""")
        runBlocking { EspnClient(http.client).scoreboard(League.NBA, days = 7) }
        val dates = http.requests[0].url.queryParameter("dates")
        org.junit.Assert.assertTrue(Regex("\\d{8}-\\d{8}").matches(dates.orEmpty()))
    }
}
