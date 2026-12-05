package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.EspnClient
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.NetworkCatalog
import com.streamplus.tv.sports.SportsHub
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllSportsTest {
    private fun games(league: League, json: String): List<Game> =
        runBlocking { EspnClient(FakeHttp.ok(json).client).scoreboard(league) }

    @Test
    fun fightCardBecomesOneGamePerFight() {
        val json = """{"events":[{"id":"9","name":"UFC Night","date":"2026-12-05T15:00Z",
          "status":{"type":{"state":"pre","shortDetail":"Sat"}},
          "competitions":[
            {"id":"91","competitors":[{"order":2,"athlete":{"displayName":"Blue Corner"}},{"order":1,"athlete":{"displayName":"Red Corner","flag":{"href":"http://f/r.png"}}}]},
            {"id":"92","competitors":[{"order":1,"athlete":{"displayName":"A"}},{"order":2,"athlete":{"displayName":"B"}}]}
          ]}]}"""
        val g = games(League.UFC, json)
        assertEquals(2, g.size)
        assertEquals("91", g[0].id)
        assertEquals("Red Corner", g[0].home)
        assertEquals("Blue Corner", g[0].away)
        assertEquals("http://f/r.png", g[0].homeLogo)
        assertFalse(g[0].isEvent)
        assertEquals("Blue Corner v Red Corner", g[0].title)
    }

    @Test
    fun tennisMatchesInsideGroupingsAreRead() {
        val json = """{"events":[{"id":"7","name":"Open","date":"2026-12-05T10:00Z",
          "groupings":[{"competitions":[
            {"id":"71","competitors":[{"order":1,"athlete":{"displayName":"Player One"}},{"order":2,"athlete":{"displayName":"Player Two"}}]}
          ]}]}]}"""
        val g = games(League.ATP, json).single()
        assertEquals("71", g.id)
        assertEquals("Player One", g.home)
    }

    @Test
    fun raceWithManyDriversIsOneEvent() {
        val json = """{"events":[{"id":"5","name":"Abu Dhabi Grand Prix","date":"2026-12-06T13:00Z",
          "status":{"type":{"state":"pre","shortDetail":"Sun"}},
          "competitions":[{"id":"51","competitors":[{"order":1,"athlete":{"displayName":"D1"}},{"order":2,"athlete":{"displayName":"D2"}},{"order":3,"athlete":{"displayName":"D3"}}]}]}]}"""
        val g = games(League.FORMULA_1, json).single()
        assertTrue(g.isEvent)
        assertEquals("5", g.id)
        assertEquals("Abu Dhabi Grand Prix", g.title)
        assertEquals("Formula 1", g.away)
        assertNull(g.homeScore)
    }

    @Test
    fun rugbyUsesItsNumericIdInTheUrl() {
        val http = FakeHttp.ok("""{"events":[]}""")
        runBlocking { EspnClient(http.client).scoreboard(League.SIX_NATIONS) }
        assertTrue(http.requests.single().url.toString().contains("/sports/rugby/180659/scoreboard"))
    }

    @Test
    fun everyLeagueHasAUniqueSlugPerSportAndAGroup() {
        val keys = League.values().map { it.sport to it.slug }
        assertEquals(keys.size, keys.distinct().size)
        assertTrue(League.values().all { it.group.isNotBlank() && it.label.isNotBlank() })
        assertTrue(League.values().map { it.group }.distinct().size >= 9)
    }

    @Test
    fun catalogueRecognisesUkAndEuropeanBroadcasters() {
        assertEquals("Sky Sports", NetworkCatalog.identify("Sky Sports Main Event")?.name)
        assertEquals("TNT Sports", NetworkCatalog.identify("BT Sport 1")?.name)
        assertEquals("Canal+ Sport", NetworkCatalog.identify("Canal+ Foot")?.name)
        assertEquals("DAZN", NetworkCatalog.identify("DAZN 1")?.name)
        assertNull(NetworkCatalog.identify("TV"))
        assertTrue(NetworkCatalog.regions.containsAll(listOf("UK", "France", "Germany", "Spain", "Italy")))
    }

    @Test
    fun networkGuideShowsBroadcastersYourPlaylistCarries() {
        val channels = listOf(
            Channel("1", "UK: Sky Sports Main Event HD", "u1", null, null),
            Channel("2", "UK: TNT Sports 1", "u2", null, null),
            Channel("3", "FR: Canal+ Foot", "u3", null, null),
        )
        val guide = SportsHub.networkGuide(emptyList(), channels)
        val names = guide.map { it.name }
        assertTrue("Sky Sports" in names)
        assertTrue("TNT Sports" in names)
        assertTrue("Canal+ Sport" in names)
        assertFalse("DAZN" in names)
        assertEquals(1, guide.first { it.name == "Sky Sports" }.channelCount)
        assertEquals("UK", guide.first { it.name == "Sky Sports" }.region)
    }

    @Test
    fun espnBroadcastersFoldIntoCatalogueNames() {
        val g = Game("1", League.PREMIER_LEAGUE, "A", "B", null, null, "pre", "", networks = listOf("Sky Sports Main Event"))
        val guide = SportsHub.networkGuide(listOf(g), emptyList())
        assertEquals("Sky Sports", guide.single().name)
        assertEquals(1, guide.single().games.size)
        assertNotNull(guide.single().region)
    }
}
