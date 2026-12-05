package com.streamplus.tv

import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.AddonStream
import com.streamplus.tv.addons.Episode
import com.streamplus.tv.addons.StreamResult
import com.streamplus.tv.playback.UpNexts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpNextTest {
    private val eps = listOf(
        Episode("e1", 1, 1, "Pilot"),
        Episode("e2", 1, 2, "Two"),
        Episode("s2e1", 2, 1, "New season"),
        Episode("sp", 0, 1, "Special"),
    )

    @Test
    fun nextEpisodeFollowsOrderAndCrossesSeasons() {
        assertEquals("e2", UpNexts.nextEpisode(eps, eps[0])?.id)
        assertEquals("s2e1", UpNexts.nextEpisode(eps, eps[1])?.id)
    }

    @Test
    fun lastEpisodeAndSpecialsHaveNoNext() {
        assertNull(UpNexts.nextEpisode(eps, eps[2]))
        assertNull(UpNexts.nextEpisode(eps, eps[3]))
        assertNull(UpNexts.nextEpisode(eps, Episode("nope", 1, 9, "?")))
    }

    @Test
    fun orderKeepsTheCurrentSourceFirst() {
        val streams = listOf(
            AddonStream("a", "http://a", source = "Torrentio", detail = "1080p"),
            AddonStream("b", "http://b", source = "AIOStreams", detail = "1080p"),
            AddonStream("c", null, source = "AIOStreams", detail = "no link"),
        )
        val ordered = UpNexts.order(streams, "AIOStreams")
        assertEquals(listOf("http://b", "http://a"), ordered.map { it.url })
    }

    @Test
    fun skipIntroShowsOnlyEarlyInAnEpisodeUntilUsed() {
        assertTrue(UpNexts.showSkipIntro(true, 85, 30_000, false))
        assertFalse(UpNexts.showSkipIntro(true, 85, 5_000, false))
        assertFalse(UpNexts.showSkipIntro(true, 85, 300_000, false))
        assertFalse(UpNexts.showSkipIntro(true, 85, 30_000, true))
        assertFalse(UpNexts.showSkipIntro(false, 85, 30_000, false))
        assertFalse(UpNexts.showSkipIntro(true, 0, 30_000, false))
    }

    @Test
    fun endCardAppearsInTheLastSecondsOrWhenItEnds() {
        val hour = 3_600_000L
        assertTrue(UpNexts.showEndCard(true, hour - 15_000, hour, false))
        assertFalse(UpNexts.showEndCard(true, hour - 60_000, hour, false))
        assertTrue(UpNexts.showEndCard(true, hour, hour, true))
        assertFalse(UpNexts.showEndCard(false, hour - 5_000, hour, true))
        assertFalse(UpNexts.showEndCard(true, 30_000, 60_000, false))
    }

    @Test
    fun upNextLoadsTheNextEpisodeAndChainsOn() {
        val item = AddonItem("tt1", "series", "Show", null, null, "", "", "", "http://addon")
        val asked = mutableListOf<String>()
        val load: suspend (AddonItem, String) -> StreamResult = { _, id ->
            asked += id
            StreamResult(listOf(AddonStream("x", "http://s/$id", source = "Torrentio", detail = "1080p")), 0)
        }
        val step = UpNexts.upNextFor(item, eps, eps[0], "Torrentio", load)
        assertNotNull(step)
        val play = runBlocking { step!!.load() }
        assertEquals(listOf("e2"), asked)
        assertEquals("http://s/e2", play!!.channel.url)
        assertTrue(play.channel.name.endsWith("S1 E2"))
        assertTrue(play.extras.episode)
        // Episode two is followed by the first of season two.
        assertNotNull(play.extras.upNext)
        assertTrue(play.extras.upNext!!.label.contains("S2 E1"))
    }
}
