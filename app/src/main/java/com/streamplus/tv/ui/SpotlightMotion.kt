package com.streamplus.tv.ui

/** Timings and choices for the home spotlight, kept pure so they can be tested. */
object SpotlightMotion {
    /** How long a slide stays up. */
    const val SLIDE_MS = 9_000L

    /** A slide with a trailer stays up longer, so the trailer has time to play. */
    const val TRAILER_SLIDE_MS = 26_000L

    /** How long the still picture shows before the trailer fades in. */
    const val TRAILER_DELAY_MS = 3_000L

    /** The still picture pushes in this far over [PUSH_IN_MS]. */
    const val ZOOM_END = 1.08f
    const val PUSH_IN_MS = 24_000

    fun trailersEnabled(setting: Boolean, reduceMotion: Boolean): Boolean = setting && !reduceMotion

    fun dwellMs(hasTrailer: Boolean): Long = if (hasTrailer) TRAILER_SLIDE_MS else SLIDE_MS

    /** Slides drift left or right in turn, so neighbours don't move the same way. */
    fun panDirection(id: Int): Float = if (id % 2 == 0) 1f else -1f

    /** How far the picture has pushed in, from 0 (start) to 1 (end of the push). */
    fun zoomAt(progress: Float): Float = 1f + (ZOOM_END - 1f) * progress.coerceIn(0f, 1f)
}
