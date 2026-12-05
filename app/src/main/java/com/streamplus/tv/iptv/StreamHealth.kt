package com.streamplus.tv.iptv

import java.security.MessageDigest

/**
 * Remembers which stream links worked and which failed, so the next attempt
 * starts with the best one. Links are stored under a hash, never the address,
 * because playlist addresses often contain a login. [export] and [restore] let
 * the app keep this between launches.
 */
class StreamHealth(
    private val cooldownMs: Long = 10 * 60_000L,
    private val maxEntries: Int = 2000,
) {
    enum class Status { Good, Unknown, Bad }

    private class Stat(
        var worked: Long = NONE,
        var failed: Long = NONE,
        var wins: Int = 0,
        var losses: Int = 0,
    ) {
        val lastTouched: Long get() = maxOf(worked, failed)

        /** Smoothed success rate, so one lucky play doesn't outrank a long record. */
        val reliability: Double get() = (wins + 1.0) / (wins + losses + 2.0)
    }

    private val stats = HashMap<String, Stat>()

    @Synchronized
    fun recordSuccess(url: String, now: Long) {
        val stat = stats.getOrPut(key(url)) { Stat() }
        stat.worked = now
        stat.failed = NONE
        stat.wins++
    }

    @Synchronized
    fun recordFailure(url: String, now: Long) {
        val stat = stats.getOrPut(key(url)) { Stat() }
        stat.failed = now
        stat.worked = NONE
        stat.losses++
    }

    @Synchronized
    fun status(url: String, now: Long): Status {
        val stat = stats[key(url)] ?: return Status.Unknown
        return when {
            stat.worked != NONE -> Status.Good
            stat.failed != NONE && now - stat.failed < cooldownMs -> Status.Bad
            else -> Status.Unknown
        }
    }

    /**
     * Links that worked come first, the most reliable of those on top. Links
     * nobody has tried come next, and links that failed within the cooldown
     * last. Ties keep their order.
     */
    @Synchronized
    fun order(candidates: List<Channel>, now: Long): List<Channel> {
        fun rank(url: String): Int = when (status(url, now)) {
            Status.Good -> 0
            Status.Unknown -> 1
            Status.Bad -> 2
        }
        return candidates.sortedWith(
            compareBy<Channel> { rank(it.url) }
                .thenByDescending { stats[key(it.url)]?.takeIf { s -> s.worked != NONE }?.reliability ?: 0.0 }
                .thenByDescending { stats[key(it.url)]?.worked ?: NONE },
        )
    }

    /** One line per link, newest first, trimmed to the size limit. */
    @Synchronized
    fun export(): String =
        stats.entries
            .sortedByDescending { it.value.lastTouched }
            .take(maxEntries)
            .joinToString("\n") { (k, s) -> "$k\t${s.worked}\t${s.failed}\t${s.wins}\t${s.losses}" }

    /** Loads text from [export], skipping any line that doesn't parse. */
    @Synchronized
    fun restore(text: String) {
        stats.clear()
        for (line in text.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size != 5 || parts[0].isEmpty()) continue
            val worked = parts[1].toLongOrNull() ?: continue
            val failed = parts[2].toLongOrNull() ?: continue
            val wins = parts[3].toIntOrNull() ?: continue
            val losses = parts[4].toIntOrNull() ?: continue
            stats[parts[0]] = Stat(worked, failed, wins, losses)
        }
    }

    private fun key(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
    }
}
