package com.streamplus.tv.iptv

import com.streamplus.tv.epg.EpgIndex

/** A guide channel that might belong to a playlist channel. */
data class GuideSuggestion(val guideId: String, val score: Int)

/**
 * Helps fix channels that have no guide data: finds guide channels with similar names and keeps the
 * person's own matches, stored one per line as "channel key, guide id" separated by a tab. Pure logic.
 */
object GuideMatch {
    fun parse(lines: List<String>): Map<String, String> =
        lines.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) null else parts[0] to parts[1]
        }.toMap()

    fun encode(map: Map<String, String>): List<String> = map.map { (k, v) -> "$k\t${v.replace('\t', ' ').replace('\n', ' ')}" }

    fun set(lines: List<String>, url: String, guideId: String?): List<String> {
        val map = parse(lines).toMutableMap()
        val key = ChannelKey.of(url)
        if (guideId.isNullOrBlank()) map.remove(key) else map[key] = guideId
        return encode(map)
    }

    private fun trigrams(text: String): Set<String> =
        if (text.length < 3) setOf(text) else (0..text.length - 3).map { text.substring(it, it + 3) }.toSet()

    /** 0 to 100: how alike two normalised names are. */
    fun similarity(a: String, b: String): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        if (a == b) return 100
        if (a.contains(b) || b.contains(a)) {
            val ratio = minOf(a.length, b.length) * 100 / maxOf(a.length, b.length)
            return 60 + ratio * 35 / 100
        }
        val x = trigrams(a)
        val y = trigrams(b)
        val common = x.intersect(y).size
        val union = x.union(y).size
        return if (union == 0) 0 else common * 70 / union
    }

    /**
     * The best guide channels for [channel], from a map of normalised guide names to guide ids.
     * Each guide id appears once, with its best score. Scores under 35 are not worth showing.
     */
    fun suggest(channel: Channel, guideNames: Map<String, String>, limit: Int = 8): List<GuideSuggestion> {
        val wanted = EpgIndex.normalize(channel.name)
        val best = HashMap<String, Int>()
        for ((name, id) in guideNames) {
            val s = similarity(wanted, name)
            if (s >= 35 && s > (best[id] ?: 0)) best[id] = s
        }
        return best.map { GuideSuggestion(it.key, it.value) }
            .sortedWith(compareByDescending<GuideSuggestion> { it.score }.thenBy { it.guideId })
            .take(limit)
    }

    /** Live channels the guide has nothing for. */
    fun unmatched(channels: List<Channel>, hasGuide: (Channel) -> Boolean): List<Channel> =
        channels.filter { it.live && !hasGuide(it) }
}
