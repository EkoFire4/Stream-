package com.streamplus.tv

import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.CatchupInfo
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Xtream
import com.streamplus.tv.iptv.XtreamAccount
import com.streamplus.tv.playback.ChannelFlip
import com.streamplus.tv.playback.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerToolsTest {
    private fun ch(n: String) = Channel(n, n, "http://x/$n", null, null)

    @Test
    fun sleepTimerCyclesAndWraps() {
        assertEquals(15, SleepTimer.next(0))
        assertEquals(0, SleepTimer.next(120))
        assertEquals(15, SleepTimer.next(7))
        assertEquals("Off", SleepTimer.label(0))
        assertEquals("45 min", SleepTimer.label(45))
    }

    @Test
    fun sleepTimerWarnsAndExpires() {
        val d = SleepTimer.deadline(1_000, 15)
        assertEquals(1_000 + 15 * 60_000L, d)
        assertFalse(SleepTimer.shouldWarn(d, 1_000))
        assertTrue(SleepTimer.shouldWarn(d, d - 20_000))
        assertFalse(SleepTimer.expired(d, d - 1))
        assertTrue(SleepTimer.expired(d, d))
        assertFalse(SleepTimer.expired(0L, 99_999_999L))
        assertEquals("12 min left", SleepTimer.remainingLabel(d, d - 11 * 60_000L - 30_000L))
        assertEquals("20 s left", SleepTimer.remainingLabel(d, d - 20_000L))
    }

    @Test
    fun flipRemembersThePreviousChannel() {
        val flip = ChannelFlip()
        assertNull(flip.previous)
        flip.visit(ch("a"))
        assertNull(flip.previous)
        flip.visit(ch("b"))
        assertEquals("a", flip.previous?.name)
        flip.visit(ch("b"))
        assertEquals("a", flip.previous?.name)
        // Flipping back swaps the two.
        flip.visit(flip.previous!!)
        assertEquals("b", flip.previous?.name)
        assertEquals("a", flip.current?.name)
    }

    @Test
    fun catchupLinksCoverPastAndStartOver() {
        val info = CatchupInfo(XtreamAccount("http://h:80", "u", "p"), 42, 3)
        val now = 10 * 3_600_000L
        val past = Programme("c", "Past", "", now - 3_600_000L, now - 1_800_000L)
        val airing = Programme("c", "Now", "", now - 1_800_000L, now + 1_800_000L)
        val future = Programme("c", "Later", "", now + 1_000L, now + 2_000L)
        val links = Xtream.catchupUrls(info, past, now)
        assertEquals(2, links.size)
        assertTrue(links[0].contains("/timeshift/u/p/30/"))
        assertTrue(links[1].contains("streaming/timeshift.php") && links[1].contains("stream=42"))
        assertTrue(Xtream.catchupUrls(info, airing, now).isEmpty())
        assertEquals(2, Xtream.catchupUrls(info, airing, now, allowAiring = true).size)
        assertTrue(Xtream.catchupUrls(info, future, now, allowAiring = true).isEmpty())
    }
}
