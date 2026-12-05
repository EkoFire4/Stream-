package com.streamplus.tv.sports

import com.streamplus.tv.iptv.Channel

/** One channel in the "Sports on now" list, with the line that says which game it is showing. */
data class SportsEntry(val channel: Channel, val caption: String)

/**
 * Puts the channels that show the same game next to each other, games that are live first and then by
 * kickoff, best channel first within a game. A channel that fits two games stays with the first. Pure logic.
 */
object SportsGrouping {
    fun entries(matches: Map<String, List<Match>>): List<SportsEntry> {
        val games = matches.values
            .filter { it.isNotEmpty() }
            .sortedWith(
                compareByDescending<List<Match>> { it.first().game.isLive }
                    .thenBy { it.first().game.startMillis ?: Long.MAX_VALUE }
                    .thenBy { it.first().game.title },
            )
        val seen = HashSet<String>()
        val out = ArrayList<SportsEntry>()
        for (group in games) {
            for (m in group.sortedByDescending { it.confidence }) {
                if (!seen.add(m.channel.url)) continue
                val live = if (m.game.isLive) "LIVE  " else ""
                val maybe = if (m.confidence < 70) " (maybe)" else ""
                out += SportsEntry(m.channel, "$live${m.game.title}  ·  ${m.channel.name}$maybe")
            }
        }
        return out
    }
}
