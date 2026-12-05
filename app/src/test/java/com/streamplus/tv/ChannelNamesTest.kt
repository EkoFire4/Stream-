package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelNamesTest {
    private fun ch(name: String, logo: String? = null, live: Boolean = true, url: String = "http://x/$name") =
        Channel(name, name, url, null, logo, live)

    @Test
    fun prefixesAndNoiseAreStripped() {
        assertEquals("BBC One FHD", ChannelNames.tidyName("UK| BBC One FHD HEVC"))
        assertEquals("Sky Sports Main Event HD", ChannelNames.tidyName("[UK] Sky Sports Main Event HD RAW"))
        assertEquals("CNN", ChannelNames.tidyName("US ┃ CNN"))
        assertEquals("ESPN 4K", ChannelNames.tidyName("★ ESPN 4K ★"))
        assertEquals("TF1", ChannelNames.tidyName("FR - TF1 SD"))
    }

    @Test
    fun bestQualityTagSurvivesOnce() {
        assertEquals("Eurosport 1 FHD", ChannelNames.tidyName("Eurosport 1 HD FHD"))
        assertEquals("Film4", ChannelNames.tidyName("Film4"))
    }

    @Test
    fun softPrefixesNeedARealCountryCode() {
        assertEquals("TV - Guide", ChannelNames.tidyName("TV - Guide"))
        assertEquals("Movie: Alien", ChannelNames.tidyName("Movie: Alien"))
        assertEquals("Sky Cinema", ChannelNames.tidyName("UK: Sky Cinema"))
    }

    @Test
    fun namesThatWouldBecomeEmptyAreKept() {
        assertEquals("HD", ChannelNames.tidyName("HD"))
        assertEquals("|||", ChannelNames.tidyName("|||"))
    }

    @Test
    fun countryStaysWhenTwoCountriesShareAName() {
        val out = ChannelNames.tidy(listOf(ch("UK| Eurosport"), ch("DE| Eurosport"), ch("UK| BBC One")))
        assertEquals(listOf("Eurosport (UK)", "Eurosport (DE)", "BBC One"), out.map { it.name })
    }

    @Test
    fun missingLogosComeFromAnotherLinkOfTheSameChannel() {
        val out = ChannelNames.tidy(listOf(ch("UK| BBC One HD", logo = "http://l/bbc.png", url = "http://a"), ch("UK| BBC One FHD", url = "http://b"), ch("ITV")))
        assertEquals("http://l/bbc.png", out[1].logo)
        assertNull(out[2].logo)
    }

    @Test
    fun moviesAreLeftAlone() {
        val movie = ch("UK| The Film HD", live = false)
        assertEquals(movie, ChannelNames.tidy(listOf(movie)).single())
    }
}
