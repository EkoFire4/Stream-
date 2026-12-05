package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelKey
import com.streamplus.tv.iptv.ChannelOverrides
import com.streamplus.tv.parental.Parental
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalChannelsTest {
    private fun ch(name: String, url: String = "http://x/$name", group: String? = null) = Channel(name, name, url, group, null)

    @Test
    fun pinIsCheckedAgainstASaltedHash() {
        val salt = Parental.newSalt()
        val hash = Parental.hash("1234", salt)
        assertTrue(Parental.verify("1234", salt, hash))
        assertFalse(Parental.verify("1235", salt, hash))
        assertFalse(Parental.verify("1234", salt, ""))
        assertNotEquals(hash, Parental.hash("1234", Parental.newSalt()))
        assertFalse(hash.contains("1234"))
    }

    @Test
    fun onlyFourToSixDigitsAreValid() {
        assertTrue(Parental.validPin("1234"))
        assertTrue(Parental.validPin("123456"))
        assertFalse(Parental.validPin("123"))
        assertFalse(Parental.validPin("1234567"))
        assertFalse(Parental.validPin("12a4"))
    }

    @Test
    fun locksFollowTheCategoryOrTheChannel() {
        val news = ch("BBC News")
        val kids = ch("Cartoon Network")
        assertTrue(Parental.isLocked(news, true, listOf("News"), emptyList()))
        assertFalse(Parental.isLocked(kids, true, listOf("News"), emptyList()))
        assertTrue(Parental.isLocked(kids, true, emptyList(), listOf(ChannelKey.of(kids.url))))
        val raw = ch("Zoo", group = "UK| ADULT")
        assertTrue(Parental.isLocked(raw, false, listOf("UK| ADULT"), emptyList()))
        assertEquals("Channels", Parental.groupOf(ch("Zoo"), false))
    }

    @Test
    fun sessionLastsHalfAnHour() {
        assertTrue(Parental.sessionActive(1_000L, 1_000L + Parental.SESSION_MS - 1))
        assertFalse(Parental.sessionActive(1_000L, 1_000L + Parental.SESSION_MS))
        assertFalse(Parental.sessionActive(0L, 5L))
    }

    @Test
    fun renameAndHideKeepEachOther() {
        val a = ch("Sky 1")
        var lines = ChannelOverrides.rename(emptyList(), a.url, "  My Sky  ")
        lines = ChannelOverrides.setHidden(lines, a.url, true)
        val parsed = ChannelOverrides.parse(lines).values.single()
        assertEquals("My Sky", parsed.name)
        assertTrue(parsed.hidden)
        assertEquals(1, ChannelOverrides.hiddenCount(lines))
        assertEquals(1, ChannelOverrides.renamedCount(lines))
        assertFalse(lines.joinToString().contains("http"))
    }

    @Test
    fun applyRenamesAndDropsHiddenChannels() {
        val a = ch("A")
        val b = ch("B")
        val c = ch("C")
        var lines = ChannelOverrides.rename(emptyList(), a.url, "Alpha")
        lines = ChannelOverrides.setHidden(lines, b.url, true)
        val out = ChannelOverrides.apply(listOf(a, b, c), lines)
        assertEquals(listOf("Alpha", "C"), out.map { it.name })
        assertEquals(a.url, out[0].url)
    }

    @Test
    fun resettingClearsOnlyWhatWasAsked() {
        val a = ch("A")
        var lines = ChannelOverrides.rename(emptyList(), a.url, "Alpha")
        lines = ChannelOverrides.setHidden(lines, a.url, true)
        assertEquals(0, ChannelOverrides.hiddenCount(ChannelOverrides.clearHidden(lines)))
        assertEquals(1, ChannelOverrides.renamedCount(ChannelOverrides.clearHidden(lines)))
        assertEquals(0, ChannelOverrides.renamedCount(ChannelOverrides.clearNames(lines)))
        assertTrue(ChannelOverrides.encode(ChannelOverrides.parse(ChannelOverrides.clearNames(ChannelOverrides.clearHidden(lines)))).isEmpty())
    }

    @Test
    fun renamingToBlankRemovesTheName() {
        val a = ch("A")
        val lines = ChannelOverrides.rename(ChannelOverrides.rename(emptyList(), a.url, "Alpha"), a.url, "   ")
        assertTrue(lines.isEmpty())
    }
}
