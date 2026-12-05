package com.streamplus.tv.playback

/**
 * Decides what to do when a stream drops: try the same link again after a short wait,
 * move to another link, or give up. Pure logic, so it can be tested without a player.
 */
object Reconnect {
    enum class Step { RetrySame, NextLink, GiveUp }

    const val SAME_LINK_RETRIES = 3
    const val LIVE_TOTAL_CAP = 12
    const val FILM_TOTAL_CAP = 4
    private const val MAX_DELAY_MS = 8_000L

    /** Waits 1, 2, 4, then 8 seconds between tries, so a flaky link isn't hammered. */
    fun delayMs(attempt: Int): Long = (1_000L shl attempt.coerceIn(0, 3)).coerceAtMost(MAX_DELAY_MS)

    /**
     * @param sameLinkFailures failures in a row on the link being played
     * @param totalFailures failures since the stream last played properly
     */
    fun next(
        live: Boolean,
        restartEnabled: Boolean,
        failoverEnabled: Boolean,
        sameLinkFailures: Int,
        totalFailures: Int,
        linkIndex: Int,
        linkCount: Int,
    ): Step {
        val cap = if (live) LIVE_TOTAL_CAP else FILM_TOTAL_CAP
        val hasOther = failoverEnabled && linkCount > 1
        if (!restartEnabled) {
            return if (hasOther && linkIndex + 1 < linkCount) Step.NextLink else Step.GiveUp
        }
        if (totalFailures >= cap) return Step.GiveUp
        val sameLimit = if (live) SAME_LINK_RETRIES else 2
        if (sameLinkFailures < sameLimit) return Step.RetrySame
        return if (hasOther) Step.NextLink else if (sameLinkFailures < cap) Step.RetrySame else Step.GiveUp
    }

    /** The link to try after [index]; wraps round so every link gets another go. */
    fun nextIndex(index: Int, count: Int): Int = if (count <= 0) 0 else (index + 1) % count
}
