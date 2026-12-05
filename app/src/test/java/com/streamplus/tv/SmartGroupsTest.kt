package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.SmartGroups
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartGroupsTest {
    private fun ch(name: String, group: String? = null) = Channel(name, name, "http://x/$name", group, null)

    @Test
    fun sortsCommonChannelsIntoThemes() {
        assertEquals(SmartGroups.SPORTS, SmartGroups.themeOf(ch("Sky Sports Main Event HD")))
        assertEquals(SmartGroups.SPORTS, SmartGroups.themeOf(ch("Sky Sports News")))
        assertEquals(SmartGroups.NEWS, SmartGroups.themeOf(ch("BBC News")))
        assertEquals(SmartGroups.KIDS, SmartGroups.themeOf(ch("Disney Movies")))
        assertEquals(SmartGroups.MOVIES, SmartGroups.themeOf(ch("Sky Cinema Premiere")))
        assertEquals(SmartGroups.MUSIC, SmartGroups.themeOf(ch("MTV Hits")))
        assertEquals(SmartGroups.DOCUMENTARY, SmartGroups.themeOf(ch("Discovery Channel")))
    }

    @Test
    fun playlistCategoryIsReadFirst() {
        assertEquals(SmartGroups.SPORTS, SmartGroups.themeOf(ch("Channel 12", "UK| SPORTS HD")))
        assertEquals(SmartGroups.KIDS, SmartGroups.themeOf(ch("Zoo", "Kids & Family")))
    }

    @Test
    fun unknownChannelsLandInOther() {
        assertEquals(SmartGroups.OTHER, SmartGroups.themeOf(ch("Qwerty 7")))
    }

    @Test
    fun regroupKeepsLinksAndNames() {
        val out = SmartGroups.regroup(listOf(ch("BBC News", "UK| NEWS")))
        assertEquals("BBC News", out[0].name)
        assertEquals("http://x/BBC News", out[0].url)
        assertEquals(SmartGroups.NEWS, out[0].group)
    }
}
