package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelLinks
import com.streamplus.tv.iptv.StreamHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLinksTest {
    private fun ch(name: String, url: String) = Channel(id = url, name = name, url = url, group = "", logo = null)

    @Test
    fun findsSameChannelFromAnotherPlaylistIgnoringQuality() {
        val main = ch("UK: Sky Sports Main Event HD", "http://a/1")
        val all = listOf(
            main,
            ch("UK: Sky Sports Main Event", "http://b/1"),
            ch("UK: Sky Sports Main Event 4K", "http://c/1"),
            ch("UK: Sky Sports Football", "http://a/2"),
        )
        val urls = ChannelLinks.alternatives(main, all).map { it.url }.toSet()
        assertEquals(setOf("http://b/1", "http://c/1"), urls)
    }

    @Test
    fun doesNotMixCountries() {
        val se = ch("SE: Sport", "http://a/1")
        val de = ch("DE: Sport", "http://b/1")
        assertTrue(ChannelLinks.alternatives(se, listOf(se, de)).isEmpty())
    }

    @Test
    fun excludesSameUrlAndRespectsLimit() {
        val main = ch("BBC One", "http://a/0")
        val all = listOf(main) + (1..10).map { ch("BBC One", "http://a/$it") }
        val alt = ChannelLinks.alternatives(main, all, limit = 3)
        assertEquals(3, alt.size)
        assertTrue(alt.none { it.url == main.url })
    }

    @Test
    fun healthOrdersWorkedThenUnknownThenRecentlyFailed() {
        val h = StreamHealth(cooldownMs = 1000)
        val a = ch("X", "a"); val b = ch("X", "b"); val c = ch("X", "c")
        h.recordFailure("a", 0)
        h.recordSuccess("c", 10)
        assertEquals(listOf("c", "b", "a"), h.order(listOf(a, b, c), 500).map { it.url })
    }

    @Test
    fun failureExpiresAfterCooldown() {
        val h = StreamHealth(cooldownMs = 1000)
        val a = ch("X", "a"); val b = ch("X", "b")
        h.recordFailure("a", 0)
        assertEquals(listOf("a", "b"), h.order(listOf(a, b), 2000).map { it.url })
    }
}
