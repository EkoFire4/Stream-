package com.streamplus.tv.epg

/** One piece of a guide row: either empty time or a programme, sized in minutes. */
sealed class GuideSegment {
    abstract val minutes: Float

    data class Gap(override val minutes: Float) : GuideSegment()

    data class Cell(val programme: Programme, override val minutes: Float) : GuideSegment()
}

object GuideLayout {
    private const val MINUTE = 60_000f

    /**
     * Lays one channel's programmes out across the time window. Programmes are
     * clipped to the window, overlaps are cut so nothing is drawn twice, and
     * gaps in the listings become Gap segments, so the minutes always add up to
     * the whole window.
     */
    fun segments(programmes: List<Programme>, windowStart: Long, windowEnd: Long): List<GuideSegment> {
        val out = ArrayList<GuideSegment>()
        var cursor = windowStart
        for (programme in programmes.sortedBy { it.start }) {
            if (programme.stop <= cursor || programme.start >= windowEnd) continue
            val start = maxOf(programme.start, cursor)
            val end = minOf(programme.stop, windowEnd)
            if (end <= start) continue
            if (start > cursor) out += GuideSegment.Gap((start - cursor) / MINUTE)
            out += GuideSegment.Cell(programme, (end - start) / MINUTE)
            cursor = end
        }
        if (cursor < windowEnd) out += GuideSegment.Gap((windowEnd - cursor) / MINUTE)
        return out
    }

    /** True when the channel has at least one programme inside the window. */
    fun hasListings(programmes: List<Programme>, windowStart: Long, windowEnd: Long): Boolean =
        programmes.any { it.stop > windowStart && it.start < windowEnd }

    /** Segments for a channel row, or null when it has no listings in the window. */
    fun rowSegments(programmes: List<Programme>?, windowStart: Long, windowEnd: Long): List<GuideSegment>? =
        if (programmes != null && hasListings(programmes, windowStart, windowEnd)) segments(programmes, windowStart, windowEnd) else null
}
