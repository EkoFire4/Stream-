package com.streamplus.tv.iptv

import com.streamplus.tv.epg.EpgIndex

/** Finds other links to the same channel, for example from a second playlist. */
object ChannelLinks {
    /**
     * Channels in [all] that are the same channel as [channel] but a different
     * stream link. Names match after quality tags (HD, 4K, HEVC...) are ignored,
     * but the country prefix is kept, so "DE SPORT" is never offered for "SE SPORT".
     * Links with exactly the same name come first.
     */
    fun alternatives(channel: Channel, all: List<Channel>, limit: Int = 5): List<Channel> {
        val key = EpgIndex.normalize(channel.name, keepPrefix = true)
        if (key.isEmpty()) return emptyList()
        return all
            .asSequence()
            .filter { it.url != channel.url && EpgIndex.normalize(it.name, keepPrefix = true) == key }
            .distinctBy { it.url }
            .sortedBy { if (it.name.equals(channel.name, ignoreCase = true)) 0 else 1 }
            .take(limit)
            .toList()
    }
}
