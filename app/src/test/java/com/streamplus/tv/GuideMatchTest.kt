package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelKey
import com.streamplus.tv.iptv.GuideMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideMatchTest {
    private fun ch(name: String, live: Boolean = true) = Channel(name, name, "http://x/$name", null, null, live)

    private val guide = mapOf(
        "bbcone" to "BBCOne.uk",
        "bbconehd" to "BBCOne.uk",
        "bbctwo" to "BBCTwo.uk",
        "itv1" to "ITV1.uk",
        "skysportsmainevent" to "SkySportsMainEvent.uk",
    )

    @Test
    fun exactAndContainedNamesRankFirst() {
        val out = GuideMatch.suggest(ch("UK| BBC One HD"), guide)
        assertEquals("BBCOne.uk", out.first().guideId)
        assertEquals(1, out.count { it.guideId == "BBCOne.uk" })
    }

    @Test
    fun closeSpellingsAreSuggestedButUnrelatedNamesAreNot() {
        val out = GuideMatch.suggest(ch("Sky Sport Main Event"), guide)
        assertEquals("SkySportsMainEvent.uk", out.first().guideId)
        assertTrue(GuideMatch.suggest(ch("Zzzz Qqqq"), guide).isEmpty())
    }

    @Test
    fun similarityIsSymmetricAndBounded() {
        val pairs = listOf("bbcone" to "bbctwo", "itv1" to "itv", "abc" to "xyz")
        pairs.forEach { (a, b) ->
            assertEquals(GuideMatch.similarity(a, b), GuideMatch.similarity(b, a))
            assertTrue(GuideMatch.similarity(a, b) in 0..100)
        }
        assertEquals(100, GuideMatch.similarity("same", "same"))
        assertEquals(0, GuideMatch.similarity("", "x"))
    }

    @Test
    fun mappingsRoundTripAndCanBeCleared() {
        val c = ch("Odd Name")
        var lines = GuideMatch.set(emptyList(), c.url, "Real.uk")
        assertEquals(mapOf(ChannelKey.of(c.url) to "Real.uk"), GuideMatch.parse(lines))
        assertTrue(!lines.joinToString().contains("http"))
        lines = GuideMatch.set(lines, c.url, "Other.uk")
        assertEquals(1, GuideMatch.parse(lines).size)
        lines = GuideMatch.set(lines, c.url, null)
        assertTrue(GuideMatch.parse(lines).isEmpty())
    }

    @Test
    fun onlyLiveChannelsWithoutGuideAreListed() {
        val a = ch("A"); val b = ch("B"); val movie = ch("M", live = false)
        assertEquals(listOf(b), GuideMatch.unmatched(listOf(a, b, movie)) { it == a })
    }
}
