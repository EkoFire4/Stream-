package com.streamplus.tv

import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.StreamHealth
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.Match
import com.streamplus.tv.sports.SportsIntel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private fun ch(name: String, url: String) = Channel(id = url, name = name, url = url, group = "", logo = null)

    private val now = 1_000_000L
    private val game = Game(
        id = "1", league = League.PREMIER_LEAGUE, home = "Arsenal", away = "Chelsea",
        homeScore = "0", awayScore = "0", state = "in", detail = "10'",
        startMillis = now - 600_000L, networks = listOf("Sky Sports Main Event"),
    )

    private fun programme(text: String, start: Long = now - 60_000L, stop: Long = now + 3_600_000L) =
        Programme("c", text, "", start, stop)

    // StreamHealth

    @Test
    fun healthSurvivesExportAndRestore() {
        val a = StreamHealth(cooldownMs = 1000)
        a.recordSuccess("http://x/good", 10)
        a.recordFailure("http://x/bad", 20)

        val b = StreamHealth(cooldownMs = 1000)
        b.restore(a.export())

        assertEquals(StreamHealth.Status.Good, b.status("http://x/good", 500))
        assertEquals(StreamHealth.Status.Bad, b.status("http://x/bad", 500))
        assertEquals(StreamHealth.Status.Unknown, b.status("http://x/other", 500))
    }

    @Test
    fun exportNeverContainsTheLink() {
        val h = StreamHealth()
        h.recordSuccess("http://host/live/user/secretpass/123.ts", 1)

        val text = h.export()

        assertFalse(text.contains("secretpass"))
        assertFalse(text.contains("host"))
    }

    @Test
    fun restoreSkipsBadLinesAndSurvivesGarbage() {
        val h = StreamHealth()
        h.restore("nonsense\n\nabc\t1\t2\n\tx\ty\tz\tq")
        assertEquals(StreamHealth.Status.Unknown, h.status("anything", 0))
        assertEquals("", h.export())
    }

    @Test
    fun moreReliableLinkComesFirstAmongWorkingOnes() {
        val h = StreamHealth(cooldownMs = 1000)
        val steady = ch("X", "steady")
        val flaky = ch("X", "flaky")
        repeat(5) { h.recordSuccess("steady", it.toLong()) }
        repeat(3) { h.recordFailure("flaky", 100L + it) }
        h.recordSuccess("flaky", 200)
        // flaky worked most recently but has a poor record
        assertEquals(listOf("steady", "flaky"), h.order(listOf(flaky, steady), 300).map { it.url })
    }

    @Test
    fun exportIsTrimmedToTheNewestEntries() {
        val h = StreamHealth(maxEntries = 2)
        h.recordSuccess("a", 1)
        h.recordSuccess("b", 2)
        h.recordSuccess("c", 3)

        val restored = StreamHealth(maxEntries = 2).also { it.restore(h.export()) }

        assertEquals(StreamHealth.Status.Unknown, restored.status("a", 10))
        assertEquals(StreamHealth.Status.Good, restored.status("b", 10))
        assertEquals(StreamHealth.Status.Good, restored.status("c", 10))
    }

    // Confidence

    @Test
    fun guideListingNamingBothTeamsBeatsABroadcasterGuess() {
        val channel = ch("Sky Sports Main Event", "u1")
        val byGuide = SportsIntel.confidence(game, channel, programme("Arsenal v Chelsea"), null, now)
        val byName = SportsIntel.confidence(game, channel, null, null, now)

        assertTrue("$byGuide vs $byName", byGuide > byName)
        assertTrue(byGuide >= 70)
    }

    @Test
    fun exactBroadcasterNameScoresHigherThanAPartialOne() {
        val exact = SportsIntel.confidence(game, ch("UK: Sky Sports Main Event", "a"), null, null, now)
        val partial = SportsIntel.confidence(game, ch("UK: Sky Sports Main Event Extra", "b"), null, null, now)
        val unrelated = SportsIntel.confidence(game, ch("BBC One", "c"), null, null, now)

        assertTrue(exact > partial)
        assertTrue(partial > unrelated)
        assertEquals(0, unrelated)
    }

    @Test
    fun aLinkThatWorkedBoostsAndOneThatFailedIsMarkedDown() {
        val health = StreamHealth(cooldownMs = 600_000L)
        val good = ch("Sky Sports Main Event", "good")
        val bad = ch("Sky Sports Main Event", "bad")
        val fresh = ch("Sky Sports Main Event", "fresh")
        health.recordSuccess("good", now - 1000)
        health.recordFailure("bad", now - 1000)

        val g = SportsIntel.confidence(game, good, null, health, now)
        val b = SportsIntel.confidence(game, bad, null, health, now)
        val f = SportsIntel.confidence(game, fresh, null, health, now)

        assertEquals(f + 20, g)
        assertTrue(b < f)
    }

    @Test
    fun scoreIsCappedAtTheTopAndFlooredAtZero() {
        val health = StreamHealth()
        health.recordSuccess("x", now)
        val top = SportsIntel.confidence(game, ch("Sky Sports Main Event 4K", "x"), programme("Arsenal Chelsea"), health, now)
        assertEquals(98, top) // 60 both teams + 10 on now + 8 for 4K + 20 for a link that worked
        health.recordFailure("y", now)
        assertEquals(0, SportsIntel.confidence(game, ch("Unrelated", "y"), null, health, now))
    }

    @Test
    fun hdBeatsSdWhenEverythingElseIsEqual() {
        val hd = SportsIntel.confidence(game, ch("Sky Sports Main Event HD", "a"), null, null, now)
        val sd = SportsIntel.confidence(game, ch("Sky Sports Main Event SD", "b"), null, null, now)
        assertTrue(hd > sd)
    }

    @Test
    fun matchGameReturnsTheStrongestChannelFirst() {
        val weak = ch("Sky Sports Main Event Extra", "weak")
        val strong = ch("Sky Sports Main Event HD", "strong")

        val matches = SportsIntel.matchGame(game, listOf(weak, strong), null, emptyMap(), now)

        assertEquals(listOf("strong", "weak"), matches.map { it.channel.url })
        assertTrue(matches[0].confidence > matches[1].confidence)
    }

    @Test
    fun labelsFollowTheScore() {
        val g = game
        val c = ch("x", "x")
        assertEquals("Best match", Match(g, c, null, 85).label)
        assertEquals("Likely", Match(g, c, null, 50).label)
        assertEquals("Possible", Match(g, c, null, 10).label)
    }
}
