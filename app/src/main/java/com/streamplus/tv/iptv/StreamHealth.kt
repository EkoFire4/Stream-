package com.streamplus.tv.iptv

/**
 * Remembers which stream links worked and which failed, so the next attempt
 * starts with the best one. Kept in memory only, so it resets when the app closes.
 */
class StreamHealth(private val cooldownMs: Long = 10 * 60_000L) {
    private val worked = HashMap<String, Long>()
    private val failed = HashMap<String, Long>()

    @Synchronized
    fun recordSuccess(url: String, now: Long) {
        worked[url] = now
        failed.remove(url)
    }

    @Synchronized
    fun recordFailure(url: String, now: Long) {
        failed[url] = now
        worked.remove(url)
    }

    /**
     * Links that worked most recently come first, links nobody has tried next,
     * and links that failed within the cooldown last. Ties keep their order.
     */
    @Synchronized
    fun order(candidates: List<Channel>, now: Long): List<Channel> {
        fun rank(url: String): Int = when {
            worked.containsKey(url) -> 0
            failed[url]?.let { now - it < cooldownMs } == true -> 2
            else -> 1
        }
        return candidates.sortedWith(
            compareBy<Channel> { rank(it.url) }.thenByDescending { worked[it.url] ?: 0L },
        )
    }
}
