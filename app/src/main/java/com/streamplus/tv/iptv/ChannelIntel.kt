package com.streamplus.tv.iptv

import com.streamplus.tv.epg.EpgIndex

/** Reads what a playlist entry's name says about picture quality, and merges duplicate links. Pure logic. */
object ChannelIntel {
    const val SD = 0
    const val HD = 1
    const val FHD = 2
    const val UHD = 3

    private val uhd = Regex("""\b(4k|uhd|2160p?)\b""", RegexOption.IGNORE_CASE)
    private val fhd = Regex("""\b(fhd|1080p?|full ?hd)\b""", RegexOption.IGNORE_CASE)
    private val hd = Regex("""\b(hd|720p?|hevc|h265)\b""", RegexOption.IGNORE_CASE)
    private val sd = Regex("""\b(sd|480p?|576p?|low)\b""", RegexOption.IGNORE_CASE)

    /** 0 to 3, guessed from tags in the name. Untagged channels count as SD. */
    fun quality(name: String): Int = when {
        uhd.containsMatchIn(name) -> UHD
        fhd.containsMatchIn(name) -> FHD
        hd.containsMatchIn(name) && !sd.containsMatchIn(name) -> HD
        else -> SD
    }

    fun qualityLabel(q: Int): String? = when (q) {
        UHD -> "4K"
        FHD -> "FHD"
        HD -> "HD"
        else -> null
    }

    /** Same channel, different link: names match once quality tags are ignored but country prefixes are kept. */
    fun key(channel: Channel): String = EpgIndex.normalize(channel.name, keepPrefix = true)

    /** Best link first: English before other languages, then higher quality, then the original order. */
    fun bestFirst(options: List<Channel>): List<Channel> =
        options.sortedWith(
            compareBy<Channel> { ChannelLanguage.rank(it) }.thenByDescending { quality(it.name) },
        )

    /**
     * One entry per channel for display. The best link of each duplicate group stands in for the
     * group, and the order of first appearance is kept. Channels with an empty key stay as they are.
     */
    fun collapse(channels: List<Channel>): List<Channel> {
        val groups = LinkedHashMap<String, MutableList<Channel>>()
        var loose = 0
        for (c in channels) {
            val k = key(c).ifEmpty { "\u0000${loose++}" }
            groups.getOrPut(k) { ArrayList() }.add(c)
        }
        return groups.values.map { if (it.size == 1) it[0] else bestFirst(it).first() }
    }
}
