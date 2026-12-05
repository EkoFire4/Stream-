package com.streamplus.tv.iptv

/** What the person changed about one channel: a name of their own, and whether it is hidden. */
data class ChannelOverride(val name: String?, val hidden: Boolean)

/**
 * Per-channel changes, stored one per line as "key, name, hidden" separated by tabs. Pure logic.
 * Renaming keeps the channel's id, so the guide still matches it when the id is listed there.
 */
object ChannelOverrides {
    private fun clean(name: String) = name.replace('\t', ' ').replace('\n', ' ').trim()

    fun parse(lines: List<String>): Map<String, ChannelOverride> =
        lines.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 3 || parts[0].isEmpty()) return@mapNotNull null
            parts[0] to ChannelOverride(parts[1].ifBlank { null }, parts[2] == "1")
        }.toMap()

    fun encode(map: Map<String, ChannelOverride>): List<String> =
        map.filterValues { it.name != null || it.hidden }
            .map { (key, o) -> "$key\t${o.name.orEmpty()}\t${if (o.hidden) "1" else "0"}" }

    fun rename(lines: List<String>, url: String, name: String?): List<String> {
        val key = ChannelKey.of(url)
        val map = parse(lines).toMutableMap()
        val current = map[key] ?: ChannelOverride(null, false)
        map[key] = current.copy(name = name?.let(::clean)?.ifBlank { null })
        return encode(map)
    }

    fun setHidden(lines: List<String>, url: String, hidden: Boolean): List<String> {
        val key = ChannelKey.of(url)
        val map = parse(lines).toMutableMap()
        val current = map[key] ?: ChannelOverride(null, false)
        map[key] = current.copy(hidden = hidden)
        return encode(map)
    }

    /** Renamed channels, hidden channels removed. */
    fun apply(channels: List<Channel>, lines: List<String>): List<Channel> {
        if (lines.isEmpty()) return channels
        val map = parse(lines)
        if (map.isEmpty()) return channels
        return channels.mapNotNull { c ->
            val o = map[ChannelKey.of(c.url)] ?: return@mapNotNull c
            if (o.hidden) null else if (o.name != null) c.copy(name = o.name) else c
        }
    }

    fun hiddenCount(lines: List<String>) = parse(lines).values.count { it.hidden }

    fun renamedCount(lines: List<String>) = parse(lines).values.count { it.name != null }

    fun clearHidden(lines: List<String>): List<String> = encode(parse(lines).mapValues { it.value.copy(hidden = false) })

    fun clearNames(lines: List<String>): List<String> = encode(parse(lines).mapValues { it.value.copy(name = null) })
}
