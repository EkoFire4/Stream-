package com.streamplus.tv.iptv

/** A named category of channels, as shown on the Live TV screen. */
data class ChannelGroup(val name: String, val channels: List<Channel>)

/** Hide, reorder and search channel categories. Pure logic, no Android classes. */
object Groups {
    private const val FALLBACK = "Channels"

    /** Every category in the default order: sports first, then as the playlist lists them. */
    fun defaultOrder(channels: List<Channel>): List<ChannelGroup> =
        channels
            .groupBy { it.group?.takeIf { g -> g.isNotBlank() } ?: FALLBACK }
            .map { (name, list) -> ChannelGroup(name, list) }
            .sortedByDescending { it.name.contains("sport", ignoreCase = true) }

    /** All categories, with [order] applied. Names in [order] come first, new ones follow in default order. */
    fun arranged(channels: List<Channel>, order: List<String>): List<ChannelGroup> {
        val all = defaultOrder(channels)
        val byName = all.associateBy { it.name }
        val ordered = order.mapNotNull { byName[it] }.distinctBy { it.name }
        val rest = all.filter { g -> ordered.none { it.name == g.name } }
        return ordered + rest
    }

    /** The categories to show: arranged, without the hidden ones. */
    fun visible(channels: List<Channel>, hidden: List<String>, order: List<String>): List<ChannelGroup> =
        arranged(channels, order).filter { it.name !in hidden }

    fun setHidden(hidden: List<String>, name: String, hide: Boolean): List<String> =
        if (hide) (hidden + name).distinct() else hidden.filter { it != name }

    /**
     * Moves [name] up (negative [delta]) or down by one place and returns the full new order,
     * ready to store. Does nothing at either end of the list.
     */
    fun move(channels: List<Channel>, order: List<String>, name: String, delta: Int): List<String> {
        val names = arranged(channels, order).map { it.name }.toMutableList()
        val from = names.indexOf(name)
        val to = from + delta
        if (from < 0 || to !in names.indices) return names
        names.removeAt(from)
        names.add(to, name)
        return names
    }

    /** Channels whose name or category contains every word of [query], ignoring case. */
    fun search(channels: List<Channel>, query: String, limit: Int = 60): List<Channel> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return channels
            .filter { c ->
                val hay = (c.name + " " + (c.group ?: "")).lowercase()
                words.all { hay.contains(it) }
            }
            .take(limit)
    }
}
