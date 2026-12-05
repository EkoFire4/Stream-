package com.streamplus.tv

import com.streamplus.tv.epg.GuideLayout
import com.streamplus.tv.epg.GuideSegment
import com.streamplus.tv.epg.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideLayoutTest {
    private val minute = 60_000L
    private val windowStart = 1_000 * minute
    private val windowEnd = windowStart + 180 * minute

    private fun programme(title: String, startMin: Long, stopMin: Long) =
        Programme("ch", title, "", windowStart + startMin * minute, windowStart + stopMin * minute)

    private fun total(segments: List<GuideSegment>) = segments.sumOf { it.minutes.toDouble() }.toFloat()

    @Test
    fun noListingsGivesOneGapTheSizeOfTheWindow() {
        val segments = GuideLayout.segments(emptyList(), windowStart, windowEnd)

        assertEquals(1, segments.size)
        assertTrue(segments[0] is GuideSegment.Gap)
        assertEquals(180f, segments[0].minutes, 0.001f)
    }

    @Test
    fun programmesAndGapsAlwaysAddUpToTheWholeWindow() {
        val list = listOf(programme("A", 10, 60), programme("B", 60, 100), programme("C", 130, 170))

        val segments = GuideLayout.segments(list, windowStart, windowEnd)

        assertEquals(180f, total(segments), 0.001f)
        assertEquals(
            listOf("Gap", "A", "B", "Gap", "C", "Gap"),
            segments.map { (it as? GuideSegment.Cell)?.programme?.title ?: "Gap" },
        )
    }

    @Test
    fun programmesAreClippedToTheWindow() {
        val list = listOf(programme("Before", -60, 30), programme("After", 150, 300))

        val segments = GuideLayout.segments(list, windowStart, windowEnd)

        assertEquals(180f, total(segments), 0.001f)
        val cells = segments.filterIsInstance<GuideSegment.Cell>()
        assertEquals(30f, cells[0].minutes, 0.001f)
        assertEquals(30f, cells[1].minutes, 0.001f)
    }

    @Test
    fun overlappingProgrammesAreNotDrawnTwice() {
        val list = listOf(programme("Long", 0, 100), programme("Overlap", 50, 120))

        val segments = GuideLayout.segments(list, windowStart, windowEnd)

        assertEquals(180f, total(segments), 0.001f)
        val cells = segments.filterIsInstance<GuideSegment.Cell>()
        assertEquals(listOf("Long", "Overlap"), cells.map { it.programme.title })
        assertEquals(100f, cells[0].minutes, 0.001f)
        assertEquals(20f, cells[1].minutes, 0.001f)
    }

    @Test
    fun unsortedProgrammesAreHandled() {
        val list = listOf(programme("Second", 60, 120), programme("First", 0, 60))

        val cells = GuideLayout.segments(list, windowStart, windowEnd).filterIsInstance<GuideSegment.Cell>()

        assertEquals(listOf("First", "Second"), cells.map { it.programme.title })
    }

    @Test
    fun programmesOutsideTheWindowAreIgnored() {
        val list = listOf(programme("Old", -120, -10), programme("Later", 200, 260))

        val segments = GuideLayout.segments(list, windowStart, windowEnd)

        assertEquals(1, segments.size)
        assertFalse(GuideLayout.hasListings(list, windowStart, windowEnd))
    }

    @Test
    fun hasListingsIsTrueWhenAnythingTouchesTheWindow() {
        assertTrue(GuideLayout.hasListings(listOf(programme("A", 170, 230)), windowStart, windowEnd))
        assertFalse(GuideLayout.hasListings(listOf(programme("A", 180, 230)), windowStart, windowEnd))
    }
}
