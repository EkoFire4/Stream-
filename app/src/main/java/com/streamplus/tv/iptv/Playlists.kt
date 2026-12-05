package com.streamplus.tv.iptv

/** Pure helpers for working with several playlists and a favourites list. */
object Playlists {
    /**
     * The primary playlist, then any extras, then a playlist link for each saved Xtream login,
     * trimmed, without blanks or repeats. A login that can't be read is skipped.
     */
    fun urls(primary: String, extras: List<String>, xtreamLogins: List<String> = emptyList()): List<String> {
        val fromLogins = xtreamLogins.mapNotNull { XtreamLogin.parse(it)?.let(XtreamLogin::playlistUrl) }
        return (listOf(primary) + extras + fromLogins).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** Joins channel lists in order and drops repeats of the same stream link. */
    fun merge(lists: List<List<Channel>>): List<Channel> {
        val seen = HashSet<String>()
        return lists.flatten().filter { seen.add(it.url) }
    }

    /** Adds [key] to the end of [keys], or removes it when it is already there. */
    fun toggle(keys: List<String>, key: String): List<String> =
        if (key in keys) keys - key else keys + key

    /** The channels whose stream link is in [keys], in the order the person starred them. */
    fun favourites(channels: List<Channel>, keys: List<String>): List<Channel> {
        val byUrl = channels.associateBy { it.url }
        return keys.mapNotNull { byUrl[it] }
    }
}
