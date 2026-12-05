package com.streamplus.tv

import com.streamplus.tv.addons.AddonUrls
import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.iptv.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParsersTest {
    @Test
    fun m3uReadsAttributesAndNames() {
        val text = """
            #EXTM3U
            #EXTINF:-1 tvg-id="sky.sports" tvg-logo="http://x/y.png" group-title="Sports",Sky Sports Main Event HD
            http://host/stream1.m3u8
            #EXTINF:-1,Plain Channel
            http://host/stream2.ts
        """.trimIndent()

        val channels = M3uParser.parse(text)

        assertEquals(2, channels.size)
        assertEquals("sky.sports", channels[0].id)
        assertEquals("Sky Sports Main Event HD", channels[0].name)
        assertEquals("Sports", channels[0].group)
        assertEquals("http://x/y.png", channels[0].logo)
        assertEquals("http://host/stream1.m3u8", channels[0].url)
        assertEquals("Plain Channel", channels[1].id)
        assertNull(channels[1].group)
    }

    @Test
    fun m3uSkipsUrlsWithoutInfoLine() {
        val channels = M3uParser.parse("#EXTM3U\nhttp://host/orphan.m3u8\n")
        assertEquals(0, channels.size)
    }

    @Test
    fun addonUrlsAreNormalised() {
        assertEquals("https://addon.example.com", AddonUrls.base("stremio://addon.example.com/manifest.json"))
        assertEquals("https://a.com/x", AddonUrls.base("https://a.com/x/manifest.json?foo=1"))
        assertEquals("https://a.com", AddonUrls.base("  https://a.com/  "))
    }

    @Test
    fun channelNamesNormaliseForGuideMatching() {
        assertEquals("skysports", EpgIndex.normalize("Sky Sports HD"))
        assertEquals("bbcone", EpgIndex.normalize("BBC One 4K"))
    }
}
