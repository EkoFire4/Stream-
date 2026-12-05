package com.streamplus.tv.sports

import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.iptv.Channel
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class GameDay(val label: String, val games: List<Game>)

data class CompetitionSummary(val league: League, val total: Int, val live: Int, val upcoming: Int)

data class NetworkSummary(val name: String, val games: List<Game>, val region: String = "", val channelCount: Int = 0) {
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

    /**
     * Networks for the Networks tab: ESPN's broadcasters, folded into the UK and European
     * catalogue where they match, plus any catalogue broadcaster the user's playlists carry.
     */
    fun networkGuide(games: List<Game>, channels: List<Channel>): List<NetworkSummary> {
        val fromGames = LinkedHashMap<String, NetworkSummary>()
        for (n in networks(games)) {
            val known = NetworkCatalog.identify(n.name)
            val name = known?.name ?: n.name
            val prior = fromGames[name]
            fromGames[name] = if (prior == null) {
                NetworkSummary(name, n.games, known?.region.orEmpty())
            } else {
                prior.copy(games = (prior.games + n.games).distinctBy { it.key })
            }
        }
        val out = ArrayList<NetworkSummary>()
        val seen = HashSet<String>()
        for (known in NetworkCatalog.known) {
            val count = channelsFor(known, channels, limit = Int.MAX_VALUE).size
            val withGames = fromGames[known.name]
            if (withGames != null) {
                out += withGames.copy(region = known.region, channelCount = count); seen += known.name
            } else if (count > 0) {
                out += NetworkSummary(known.name, emptyList(), known.region, count)
            }
        }
        for ((name, summary) in fromGames) if (name !in seen) out += summary
        return out.sortedWith(
            compareByDescending<NetworkSummary> { it.live }
                .thenByDescending { it.games.size }
                .thenByDescending { it.channelCount },
        )
    }

    /** Playlist channels matching a catalogue broadcaster or any of its aliases. */
    fun channelsFor(network: KnownNetwork, channels: List<Channel>, limit: Int = 12): List<Channel> =
        network.searchNames
            .flatMap { channelsFor(it, channels, Int.MAX_VALUE) }
            .distinctBy { it.url }
            .take(limit)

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
