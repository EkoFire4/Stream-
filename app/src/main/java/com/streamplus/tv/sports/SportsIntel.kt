package com.streamplus.tv.sports

import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel

data class Match(
    val game: Game,
    val channel: Channel,
    val programme: Programme?,
)

/**
 * Connects ESPN fixtures to the channels in your playlist. It first looks for
 * guide listings that mention both teams around kickoff, then falls back to
 * channel names that match the broadcaster ESPN lists for the game.
 */
object SportsIntel {
    private const val MINUTE = 60_000L
    private val generic = setOf("united", "city", "real", "club", "team", "town", "athletic")

    fun isFavorite(game: Game, teams: List<String>): Boolean =
        teams.any { t ->
            game.home.contains(t, ignoreCase = true) || game.away.contains(t, ignoreCase = true)
        }

    private fun keys(name: String): List<String> {
        val lower = name.lowercase()
        val words = lower.split(' ', '.', '-').filter { it.length >= 4 && it !in generic }
        return (listOf(lower) + words).distinct()
    }

    fun matchGame(
        game: Game,
        channels: List<Channel>,
        epg: EpgIndex?,
        byEpg: Map<String, List<Channel>>,
        now: Long,
    ): List<Match> {
        if (game.state == "post") return emptyList()
        val result = LinkedHashMap<String, Match>()

        if (epg != null) {
            val start = game.startMillis ?: now
            val from = if (game.isLive) now - 30 * MINUTE else start - 30 * MINUTE
            val to = if (game.isLive) now + 30 * MINUTE else start + 180 * MINUTE
            val homeKeys = keys(game.home)
            val awayKeys = keys(game.away)
            for ((id, list) in epg.byChannel) {
                val matched = byEpg[id] ?: continue
                for (p in list) {
                    if (p.stop < from || p.start > to) continue
                    if (homeKeys.any { p.text.contains(it) } && awayKeys.any { p.text.contains(it) }) {
                        matched.forEach { c -> if (!result.containsKey(c.url)) result[c.url] = Match(game, c, p) }
                        break
                    }
                }
            }
        }

        if (result.isEmpty()) {
            for (network in game.networks) {
                val needle = EpgIndex.normalize(network)
                if (needle.length < 3) continue
                channels
                    .filter { EpgIndex.normalize(it.name).contains(needle) }
                    .take(3)
                    .forEach { c -> if (!result.containsKey(c.url)) result[c.url] = Match(game, c, null) }
            }
        }
        return result.values.take(6)
    }
}
