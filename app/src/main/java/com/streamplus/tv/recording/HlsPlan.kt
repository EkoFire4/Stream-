package com.streamplus.tv.recording

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Reads HLS (.m3u8) playlists, so a live stream can be saved piece by piece. */
object HlsPlan {
    fun looksHls(url: String): Boolean = url.substringBefore('?').lowercase().endsWith(".m3u8")

    fun isMaster(text: String): Boolean = text.contains("#EXT-X-STREAM-INF")

    fun isEncrypted(text: String): Boolean =
        text.lines().any { it.startsWith("#EXT-X-KEY") && !it.contains("METHOD=NONE") }

    fun hasEnded(text: String): Boolean = text.contains("#EXT-X-ENDLIST")

    fun targetDurationMs(text: String): Long {
        val seconds = text.lines().firstOrNull { it.startsWith("#EXT-X-TARGETDURATION") }
            ?.substringAfter(':')?.trim()?.toLongOrNull() ?: 6L
        return seconds.coerceIn(2L, 12L) * 1000L
    }

    private fun resolve(base: String, ref: String): String? =
        base.toHttpUrlOrNull()?.resolve(ref.trim())?.toString()

    /** The address of the highest bitrate stream in a master playlist, or null if there are none. */
    fun bestVariant(base: String, text: String): String? {
        val lines = text.lines()
        var best: Pair<Long, String>? = null
        for (i in lines.indices) {
            if (!lines[i].startsWith("#EXT-X-STREAM-INF")) continue
            val bandwidth = Regex("BANDWIDTH=(\\d+)").find(lines[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") } ?: continue
            val abs = resolve(base, uri) ?: continue
            if (best == null || bandwidth > best.first) best = bandwidth to abs
        }
        return best?.second
    }

    /** The segment addresses in a media playlist, in order. */
    fun segments(base: String, text: String): List<String> =
        text.lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { resolve(base, it) }
}
