package com.streamplus.tv.sports

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** One moment in a game: a goal, card, substitution, touchdown and so on. */
data class MatchEvent(
    val clock: String,
    val kind: Kind,
    val text: String,
    /** True for the home side, false for the away side, null when ESPN doesn't say. */
    val home: Boolean?,
) {
    enum class Kind { Goal, Card, Substitution, Score, Other }
}

/** One comparison row, such as possession or shots. */
data class MatchStat(val label: String, val home: String, val away: String) {
    /** Home share from 0 to 1 for drawing a bar, or null when either side isn't a number. */
    val homeShare: Float?
        get() {
            val h = home.trimEnd('%').toFloatOrNull() ?: return null
            val a = away.trimEnd('%').toFloatOrNull() ?: return null
            val total = h + a
            return if (total <= 0f) null else h / total
        }
}

data class MatchDetail(
    val events: List<MatchEvent>,
    val stats: List<MatchStat>,
    val venue: String?,
) {
    val isEmpty: Boolean get() = events.isEmpty() && stats.isEmpty()
}

/**
 * Turns ESPN's game summary into [MatchDetail]. The summary format is
 * undocumented and differs between sports, so every field is optional and
 * anything unreadable is skipped rather than failing the whole screen.
 */
object MatchCentreParser {
    private val statLabels = mapOf(
        "possessionPct" to "Possession",
        "totalShots" to "Shots",
        "shotsOnTarget" to "On target",
        "wonCorners" to "Corners",
        "foulsCommitted" to "Fouls",
        "offsides" to "Offsides",
        "saves" to "Saves",
        "yellowCards" to "Yellow cards",
        "redCards" to "Red cards",
    )

    fun parse(root: JsonObject, game: Game): MatchDetail {
        val homeId = teamId(root, "home")
        val events = ArrayList<MatchEvent>()
        (root["keyEvents"] as? JsonArray)?.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            event(obj, homeId)?.let { events += it }
        }
        if (events.isEmpty()) {
            (root["scoringPlays"] as? JsonArray)?.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                scoringPlay(obj, homeId)?.let { events += it }
            }
        }
        val venue = ((root["gameInfo"] as? JsonObject)?.get("venue") as? JsonObject)
            ?.get("fullName").str()
        return MatchDetail(events, stats(root, game), venue)
    }

    private fun teamId(root: JsonObject, side: String): String? {
        val comp = ((root["header"] as? JsonObject)?.get("competitions") as? JsonArray)
            ?.firstOrNull() as? JsonObject ?: return null
        val competitor = (comp["competitors"] as? JsonArray)
            ?.firstOrNull { ((it as? JsonObject)?.get("homeAway")).str() == side } as? JsonObject
        return (competitor?.get("team") as? JsonObject)?.get("id").str()
            ?: competitor?.get("id").str()
    }

    private fun event(obj: JsonObject, homeId: String?): MatchEvent? {
        val type = ((obj["type"] as? JsonObject)?.get("text")).str().orEmpty()
        val text = obj["text"].str() ?: obj["shortText"].str() ?: return null
        val clock = ((obj["clock"] as? JsonObject)?.get("displayValue")).str().orEmpty()
        val id = (obj["team"] as? JsonObject)?.get("id").str()
        return MatchEvent(clock, kindOf(type, obj), text, sideOf(id, homeId))
    }

    private fun scoringPlay(obj: JsonObject, homeId: String?): MatchEvent? {
        val text = obj["text"].str() ?: return null
        val clock = ((obj["clock"] as? JsonObject)?.get("displayValue")).str().orEmpty()
        val period = ((obj["period"] as? JsonObject)?.get("number")).str()
        val label = listOfNotNull(period?.let { "P$it" }, clock.ifBlank { null }).joinToString(" ")
        val id = (obj["team"] as? JsonObject)?.get("id").str()
        return MatchEvent(label, MatchEvent.Kind.Score, text, sideOf(id, homeId))
    }

    private fun sideOf(id: String?, homeId: String?): Boolean? =
        if (id == null || homeId == null) null else id == homeId

    private fun kindOf(type: String, obj: JsonObject): MatchEvent.Kind {
        val t = type.lowercase()
        return when {
            obj["scoringPlay"].bool() == true || "goal" in t -> MatchEvent.Kind.Goal
            "card" in t -> MatchEvent.Kind.Card
            "substitution" in t -> MatchEvent.Kind.Substitution
            else -> MatchEvent.Kind.Other
        }
    }

    private fun stats(root: JsonObject, game: Game): List<MatchStat> {
        val teams = ((root["boxscore"] as? JsonObject)?.get("teams") as? JsonArray)
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        if (teams.size < 2) return emptyList()
        val home = teams.firstOrNull { sideName(it) == "home" }
            ?: teams.firstOrNull { teamName(it).equals(game.home, ignoreCase = true) }
            ?: return emptyList()
        val away = teams.firstOrNull { it !== home } ?: return emptyList()
        val homeStats = statMap(home)
        val awayStats = statMap(away)
        val order = statLabels.keys.filter { homeStats.containsKey(it) && awayStats.containsKey(it) }
        val chosen = if (order.isNotEmpty()) order else homeStats.keys.filter { awayStats.containsKey(it) }.take(8)
        return chosen.map { key ->
            MatchStat(statLabels[key] ?: key.prettify(), homeStats.getValue(key), awayStats.getValue(key))
        }
    }

    private fun sideName(team: JsonObject): String? = team["homeAway"].str()

    private fun teamName(team: JsonObject): String? =
        ((team["team"] as? JsonObject)?.get("displayName")).str()

    private fun statMap(team: JsonObject): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        (team["statistics"] as? JsonArray)?.forEach { element ->
            val stat = element as? JsonObject ?: return@forEach
            val name = stat["name"].str() ?: return@forEach
            val value = stat["displayValue"].str() ?: return@forEach
            if (!out.containsKey(name)) out[name] = value
        }
        return out
    }

    private fun String.prettify(): String =
        replace(Regex("([a-z])([A-Z])"), "$1 $2").replaceFirstChar { it.uppercase() }

    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()
}
