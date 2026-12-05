package com.streamplus.tv.sports

import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelLanguage
import com.streamplus.tv.iptv.StreamHealth

data class Match(
    val game: Game,
    val channel: Channel,
    val programme: Programme?,
    /** 0 to 100: how sure we are that this channel is showing the game. */
    val confidence: Int = 0,
) {
    val label: String
        get() = when {
            confidence >= 70 -> "Best match"
            confidence >= 40 -> "Likely"
            else -> "Possible"
        }
}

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
        health: StreamHealth? = null,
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
                        matched.forEach { c ->
                            if (!result.containsKey(c.url)) {
                                result[c.url] = Match(game, c, p, confidence(game, c, p, health, now))
                            }
                        }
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
                    .forEach { c ->
                        if (!result.containsKey(c.url)) {
                            result[c.url] = Match(game, c, null, confidence(game, c, null, health, now))
                        }
                    }
            }
        }
        // Real matches first; within those, English channels ahead of the rest, then by score.
        return result.values
            .sortedWith(
                compareBy<Match>(
                    { if (it.confidence >= 40) 0 else 1 },
                    { ChannelLanguage.rank(it.channel) },
                    { -it.confidence },
                ),
            )
            .take(10)
    }

    /**
     * Scores a channel for a game from 0 to 100. A guide listing naming both
     * teams around now is the strongest sign, a channel named after the
     * broadcaster is weaker. A link that has worked lately gets a boost, one
     * that just failed is marked down, and HD or 4K breaks ties.
     */
    fun confidence(
        game: Game,
        channel: Channel,
        programme: Programme?,
        health: StreamHealth?,
        now: Long,
    ): Int {
        var score = 0
        if (programme != null) {
            val home = keys(game.home).any { programme.text.contains(it) }
            val away = keys(game.away).any { programme.text.contains(it) }
            score += when {
                home && away -> 60
                home || away -> 25
                else -> 0
            }
            if (now in programme.start..programme.stop) score += 10
        } else {
            score += game.networks.maxOfOrNull { networkScore(it, channel.name) } ?: 0
        }
        score += qualityBonus(channel.name)
        score += when (health?.status(channel.url, now)) {
            StreamHealth.Status.Good -> 20
            StreamHealth.Status.Bad -> -30
            else -> 0
        }
        return score.coerceIn(0, 100)
    }

    private fun networkScore(network: String, channelName: String): Int {
        val needle = EpgIndex.normalize(network)
        if (needle.length < 3) return 0
        val name = EpgIndex.normalize(channelName)
        // A short leftover in front, such as a country tag, still counts as the same channel.
        val prefixOnly = name.endsWith(needle) && name.length - needle.length <= 3
        return when {
            prefixOnly -> 40
            name.contains(needle) -> 25
            else -> 0
        }
    }

    private fun qualityBonus(name: String): Int {
        val words = name.lowercase().split(Regex("[^a-z0-9]+")).toSet()
        return when {
            "4k" in words || "uhd" in words -> 8
            "fhd" in words || "1080" in words || "1080p" in words -> 6
            "hd" in words -> 5
            "sd" in words -> -5
            else -> 0
        }
    }
}
