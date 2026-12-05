package com.streamplus.tv.alerts

import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.SportsIntel

/** A reminder to show at [atMillis]. */
data class Alert(val id: Int, val atMillis: Long, val title: String, val text: String)

/** Works out which kickoff reminders to set. Pure logic, so it can be tested. */
object KickoffAlerts {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    /**
     * One reminder per upcoming game involving a followed team, [leadMinutes] before kickoff
     * (or straight away when kickoff is closer than that). Games already started, or more than
     * [horizonHours] away, are left out, and so is anything past [max] reminders.
     */
    fun plan(
        games: List<Game>,
        followed: List<String>,
        now: Long,
        leadMinutes: Int,
        horizonHours: Int = 72,
        max: Int = 25,
    ): List<Alert> {
        if (followed.isEmpty()) return emptyList()
        return games
            .distinctBy { it.key }
            .mapNotNull { game ->
                val start = game.startMillis ?: return@mapNotNull null
                if (game.state != "pre" || start <= now || start > now + horizonHours * HOUR) return@mapNotNull null
                if (!SportsIntel.isFavorite(game, followed)) return@mapNotNull null
                val at = maxOf(now + 5_000, start - leadMinutes * MINUTE)
                val minutes = (start - at) / MINUTE
                val when_ = if (minutes >= 1) "in $minutes min" else "now"
                val channel = game.networks.firstOrNull()?.let { " on $it" }.orEmpty()
                Alert(
                    id = game.key.hashCode(),
                    atMillis = at,
                    title = "${game.title} kicks off $when_",
                    text = game.league.label + channel,
                )
            }
            .sortedBy { it.atMillis }
            .take(max)
    }
}
