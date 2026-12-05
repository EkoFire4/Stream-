package com.streamplus.tv

import com.streamplus.tv.addons.AddonStream
import com.streamplus.tv.addons.StreamGroups
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamGroupsTest {
    private fun s(source: String, detail: String, health: Int = 1) =
        AddonStream(label = "$source  ·  $detail", url = "http://x/$source/$detail", source = source, detail = detail, health = health)

    @Test
    fun oneGroupPerSourceInTheOrderAddonsWereAdded() {
        val groups = StreamGroups.build(listOf(s("Torrentio", "a"), s("AIOStreams", "b"), s("Torrentio", "c")))
        assertEquals(listOf("Torrentio", "AIOStreams"), groups.map { it.source })
        assertEquals(2, groups[0].streams.size)
    }

    @Test
    fun withinAGroupWorkingLinksLeadAndFailedOnesTrail() {
        val groups = StreamGroups.build(
            listOf(s("T", "1080p bad", health = 2), s("T", "720p ok"), s("T", "720p good", health = 0)),
        )
        assertEquals(listOf("720p good", "720p ok", "1080p bad"), groups[0].streams.map { it.detail })
    }

    @Test
    fun higherQualityWinsTiesAndCamsGoLast() {
        val groups = StreamGroups.build(listOf(s("T", "CAM 1080p"), s("T", "720p"), s("T", "4K HDR"), s("T", "1080p")))
        assertEquals(listOf("4K HDR", "1080p", "720p", "CAM 1080p"), groups[0].streams.map { it.detail })
    }

    @Test
    fun streamsWithoutASourceLandInOther() {
        val groups = StreamGroups.build(listOf(AddonStream("x", "http://x")))
        assertEquals("Other", groups[0].source)
    }
}
