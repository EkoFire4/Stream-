package com.streamplus.tv

import com.streamplus.tv.epg.GuideLayout
import com.streamplus.tv.epg.GuideSegment
import com.streamplus.tv.epg.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveGuideTest {
    private val min = 60_000L
    private fun p(start: Long, stop: Long) = Programme("c", "T", "", start * min, stop * min)

    @Test
    fun channelWithoutListingsGetsNoSegments() {
        assertNull(GuideLayout.rowSegments(null, 0, 180 * min))
        assertNull(GuideLayout.rowSegments(emptyList(), 0, 180 * min))
        assertNull(GuideLayout.rowSegments(listOf(p(200, 260)), 0, 180 * min))
    }

    @Test
    fun channelWithListingsFillsTheWholeWindow() {
        val seg = GuideLayout.rowSegments(listOf(p(0, 60), p(90, 150)), 0, 180 * min)
        assertNotNull(seg)
        assertEquals(180f, seg!!.sumOf { it.minutes.toDouble() }.toFloat(), 0.01f)
        assertTrue(seg.any { it is GuideSegment.Gap })
    }
}
