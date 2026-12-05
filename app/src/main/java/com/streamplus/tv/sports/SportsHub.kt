package com.streamplus.tv.sports

import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.iptv.Channel
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class GameDay(val label: String, val games: List<Game>)

data class CompetitionSummary(val league: League, val total: Int, val live: Int, val upcoming: Int)

data class NetworkSummary(val name: String, val games: List<Game>) {
    val live: Int get() = games.count { it.isLive }
}

/** Pure grouping logic behind the Sports hub tabs, kept free of Android classes. */
object SportsHub {
    private const val DAY = 86_400_000L

    fun live(games: List<Game>): List<Game> = games.filter { it.isLive }

    /**
     * Groups games by local calendar day, soonest first. Games without a start
     * time are put under "Today". Live games sort first within a day.
     */
    fun byDay(games: List<Game>, now: Long, zone: TimeZone = TimeZone.getDefault()): List<GameDay> {
        fun dayIndex(millis: Long): Long = Math.floorDiv(millis + zone.getOffset(millis), DAY)
        val today = dayIndex(now)
        val fmt = SimpleDateFormat("EEE d MMM", Locale.US).apply { timeZone = zone }
        return games
            .groupBy { g -> g.startMillis?.let(::dayIndex) ?: today }
            .toSortedMap()
            .map { (day, list) ->
                val label = when (day) {
                    today -> "Today"
                    today + 1 -> "Tomorrow"
                    today - 1 -> "Yesterday"
                    else -> fmt.format(list.firstOrNull { it.startMillis != null }?.startMillis ?: now)
                }
                GameDay(label, list.sortedWith(compareBy<Game>({ stateRank(it) }, { it.startMillis ?: 0L })))
            }
    }

    private fun stateRank(g: Game): Int = when (g.state) {
        "in" -> 0
        "pre" -> 1
        else -> 2
    }

    /** Every known competition, with counts, in the order of [League]. */
    fun competitions(games: List<Game>): List<CompetitionSummary> =
        League.values().map { league ->
            val mine = games.filter { it.league == league }
            CompetitionSummary(league, mine.size, mine.count { it.isLive }, mine.count { it.state == "pre" })
        }

    /** Broadcasters of games that are live or still to come, busiest first. */
    fun networks(games: List<Game>): List<NetworkSummary> {
        val names = LinkedHashMap<String, String>()
        val grouped = LinkedHashMap<String, MutableList<Game>>()
        for (game in games) {
            if (game.state == "post") continue
            for (raw in game.networks) {
                val name = raw.trim()
                if (name.isEmpty()) continue
                val key = name.lowercase()
                names.getOrPut(key) { name }
                grouped.getOrPut(key) { ArrayList() }.add(game)
            }
        }
        return grouped
            .map { (key, list) -> NetworkSummary(names.getValue(key), list.distinctBy { it.key }) }
            .sortedWith(compareByDescending<NetworkSummary> { it.live }.thenByDescending { it.games.size })
    }

    /** Playlist channels whose name matches the broadcaster, for example "Sky Sports". */
    fun channelsFor(network: String, channels: List<Channel>, limit: Int = 12): List<Channel> {
        val needle = EpgIndex.normalize(network)
        if (needle.length < 3) return emptyList()
        return channels
            .filter { EpgIndex.normalize(it.name).contains(needle) }
            .distinctBy { it.url }
            .take(limit)
    }
}
