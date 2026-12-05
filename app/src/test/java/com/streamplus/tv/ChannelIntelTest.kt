package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelIntel
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelIntelTest {
    private fun ch(name: String, url: String = name) = Channel(url, name, "http://x/$url", null, null)

    @Test
    fun readsQualityTags() {
        assertEquals(ChannelIntel.UHD, ChannelIntel.quality("UK: Sky Sports 4K"))
        assertEquals(ChannelIntel.FHD, ChannelIntel.quality("Sky Sports FHD"))
        assertEquals(ChannelIntel.HD, ChannelIntel.quality("BBC One HD"))
        assertEquals(ChannelIntel.SD, ChannelIntel.quality("BBC One"))
        assertEquals(ChannelIntel.SD, ChannelIntel.quality("BBC One SD HD"))
    }

    @Test
    fun collapseKeepsBestLinkAndOrder() {
        val list = listOf(ch("UK: Sky Sports 1", "a"), ch("UK: Sky Sports 1 FHD", "b"), ch("UK: BBC One", "c"))
        val out = ChannelIntel.collapse(list)
        assertEquals(listOf("b", "c"), out.map { it.id })
    }

    @Test
    fun differentCountriesAreNotMerged() {
        val list = listOf(ch("DE: Sport 1", "a"), ch("SE: Sport 1", "b"))
        assertEquals(2, ChannelIntel.collapse(list).size)
    }

    @Test
    fun englishBeatsHigherQualityOtherLanguage() {
        val out = ChannelIntel.bestFirst(listOf(ch("FR: Sport 4K", "fr"), ch("UK: Sport", "uk")))
        assertEquals("uk", out.first().id)
    }
}
