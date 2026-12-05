package com.streamplus.tv

import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.iptv.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpgMatchingTest {
    private fun channel(id: String, name: String) =
        Channel(id = id, name = name, url = "http://host/$id", group = null, logo = null)

    @Test
    fun providerPrefixesAreRemoved() {
        assertEquals("skysportsmainevent", EpgIndex.normalize("UK┃ SKY SPORTS MAIN EVENT HD"))
        assertEquals("tf1", EpgIndex.normalize("FR | TF1 FHD"))
        assertEquals("tntsports1", EpgIndex.normalize("UCL┃ TNT SPORTS 1 HD [UK]"))
    }

    @Test
    fun countryTagsAreRemovedButLongerBracketsAreKept() {
        assertEquals("bbcone", EpgIndex.normalize("BBC One (UK)"))
        assertEquals("skysportsmainevent", EpgIndex.normalize("Sky Sports (Main Event)"))
    }

    @Test
    fun plusIsKeptSoPlusChannelsStayDistinct() {
        assertEquals("skysportsplus", EpgIndex.normalize("Sky Sports+"))
        assertNotEquals(EpgIndex.normalize("Sky Sports"), EpgIndex.normalize("Sky Sports+"))
        assertEquals("skysportsplusevent12", EpgIndex.normalize("UK┃ SKY SPORTS+ EVENT 12"))
    }

    @Test
    fun qualityWordsAreIgnored() {
        assertEquals("itv", EpgIndex.normalize("ITV 1080p HEVC"))
        assertEquals("skysports", EpgIndex.normalize("Sky Sports HD"))
        assertEquals("bbcone", EpgIndex.normalize("BBC One 4K"))
    }

    @Test
    fun playlistNameFindsTheGuideChannelWhenIdsDoNotMatch() {
        val index = EpgIndex(
            byChannel = mapOf("SkySportsMainEvent.uk" to emptyList()),
            nameToId = mapOf(EpgIndex.normalize("Sky Sports Main Event") to "SkySportsMainEvent.uk"),
        )

        val matched = index.idFor(channel("894977", "UK┃ SKY SPORTS MAIN EVENT HD [UK]"))

        assertEquals("SkySportsMainEvent.uk", matched)
    }

    @Test
    fun unrelatedChannelsStayUnmatched() {
        val index = EpgIndex(
            byChannel = mapOf("x" to emptyList()),
            nameToId = mapOf(EpgIndex.normalize("Sky Sports Main Event") to "x"),
        )

        assertNull(index.idFor(channel("1", "UK┃ SKY SPORTS+ EVENT 1")))
    }
}
