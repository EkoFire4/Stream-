package com.streamplus.tv.sports

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

enum class League(val sport: String, val slug: String, val label: String) {
    PREMIER_LEAGUE("soccer", "eng.1", "Premier League"),
    CHAMPIONSHIP("soccer", "eng.2", "Championship"),
    CHAMPIONS_LEAGUE("soccer", "uefa.champions", "Champions League"),
    LA_LIGA("soccer", "esp.1", "La Liga"),
    SERIE_A("soccer", "ita.1", "Serie A"),
    BUNDESLIGA("soccer", "ger.1", "Bundesliga"),
    LIGUE_1("soccer", "fra.1", "Ligue 1"),
    MLS("soccer", "usa.1", "MLS"),
    NFL("football", "nfl", "NFL"),
    NBA("basketball", "nba", "NBA"),
    NHL("hockey", "nhl", "NHL"),
    MLB("baseball", "mlb", "MLB"),
}

data class Game(
    val id: String,
    val league: League,
    val home: String,
    val away: String,
    val homeScore: String?,
    val awayScore: String?,
    val state: String,
    val detail: String,
    val homeLogo: String? = null,
    val awayLogo: String? = null,
    val kickoff: String = "",
    val startMillis: Long? = null,
    val networks: List<String> = emptyList(),
    val homeColor: Long? = null,
    val awayColor: Long? = null,
) {
    val isLive: Boolean get() = state == "in"
    val key: String get() = "${league.name}-$id"
}

data class StandingsRow(
    val rank: Int,
    val team: String,
    val logo: String?,
    val values: List<String>,
)

data class StandingsGroup(
    val name: String,
    val columns: List<String>,
    val rows: List<StandingsRow>,
)

private fun parseIso(iso: String): Long? {
    for (pattern in listOf("yyyy-MM-dd'T'HH:mm'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(iso)
        }.getOrNull()
        if (parsed != null) return parsed.time
    }
    return null
}

private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
private fun JsonElement?.dbl(): Double? = (this as? JsonPrimitive)?.doubleOrNull

/**
 * Reads ESPN's unofficial JSON. These endpoints are undocumented and can change
 * without notice, so every field is optional and parsing is lenient.
 */
class EspnClient(private val http: OkHttpClient) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun get(url: String): String =
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("ESPN returned ${response.code}")
            response.body?.string() ?: error("ESPN returned an empty response")
        }

    /** [days] above 1 asks for that many days starting today (ESPN's `dates` range). */
    suspend fun scoreboard(league: League, days: Int = 1): List<Game> = withContext(Dispatchers.IO) {
        val range = if (days > 1) "?dates=${dateRange(days)}" else ""
        val body = get("https://site.api.espn.com/apis/site/v2/sports/${league.sport}/${league.slug}/scoreboard$range")
        json.decodeFromString<ScoreboardDto>(body).events.mapNotNull { it.toGame(league) }
    }

    /** Key events and team stats for one game, from ESPN's game summary. */
    suspend fun matchDetail(game: Game): MatchDetail = withContext(Dispatchers.IO) {
        val league = game.league
        val body = get("https://site.api.espn.com/apis/site/v2/sports/${league.sport}/${league.slug}/summary?event=${game.id}")
        val root = json.parseToJsonElement(body) as? JsonObject
            ?: return@withContext MatchDetail(emptyList(), emptyList(), null)
        MatchCentreParser.parse(root, game)
    }

    suspend fun standings(league: League): List<StandingsGroup> = withContext(Dispatchers.IO) {
        val body = get("https://site.api.espn.com/apis/v2/sports/${league.sport}/${league.slug}/standings")
        val root = json.parseToJsonElement(body) as? JsonObject ?: return@withContext emptyList()
        val out = ArrayList<StandingsGroup>()
        collectGroups(root, league, out)
        out
    }

    private fun collectGroups(node: JsonObject, league: League, out: MutableList<StandingsGroup>) {
        val entries = (node["standings"] as? JsonObject)?.get("entries") as? JsonArray
        if (entries != null && entries.isNotEmpty()) {
            buildGroup(node["name"].str() ?: league.label, entries, league)?.let { out += it }
        }
        (node["children"] as? JsonArray)?.forEach { child ->
            (child as? JsonObject)?.let { collectGroups(it, league, out) }
        }
    }

    private class RawRow(
        val rank: Double?,
        val team: String,
        val logo: String?,
        val stats: Map<String, String>,
    )

    private fun buildGroup(name: String, entries: JsonArray, league: League): StandingsGroup? {
        val raws = entries.mapNotNull { element ->
            val entry = element as? JsonObject ?: return@mapNotNull null
            val team = entry["team"] as? JsonObject ?: return@mapNotNull null
            val teamName = team["displayName"].str() ?: return@mapNotNull null
            val logo = ((team["logos"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("href").str()
            val stats = LinkedHashMap<String, String>()
            var rank: Double? = null
            (entry["stats"] as? JsonArray)?.forEach { s ->
                val stat = s as? JsonObject ?: return@forEach
                val abbreviation = stat["abbreviation"].str() ?: return@forEach
                val display = stat["displayValue"].str() ?: stat["value"].str() ?: ""
                if (!stats.containsKey(abbreviation)) stats[abbreviation] = display
                if (stat["name"].str() == "rank") rank = stat["value"].dbl()
            }
            RawRow(rank, teamName, logo, stats)
        }
        if (raws.isEmpty()) return null

        val preferred = when (league.sport) {
            "soccer" -> listOf("GP", "W", "D", "L", "GD", "P", "PTS")
            "basketball", "baseball" -> listOf("W", "L", "PCT", "GB")
            "football" -> listOf("W", "L", "T", "PCT")
            "hockey" -> listOf("GP", "W", "L", "OTL", "PTS")
            else -> emptyList()
        }
        val first = raws.first().stats
        var columns = preferred.filter { first.containsKey(it) }
        if (columns.size < 3) columns = first.keys.take(5).toList()

        val ordered = if (raws.all { it.rank != null }) raws.sortedBy { it.rank } else raws
        val rows = ordered.mapIndexed { index, raw ->
            StandingsRow(index + 1, raw.team, raw.logo, columns.map { raw.stats[it] ?: "-" })
        }
        return StandingsGroup(name, columns, rows)
    }

    private fun EventDto.toGame(league: League): Game? {
        val competition = competitions.firstOrNull() ?: return null
        val home = competition.competitors.firstOrNull { it.homeAway == "home" } ?: return null
        val away = competition.competitors.firstOrNull { it.homeAway == "away" } ?: return null
        val millis = parseIso(date)
        val networks = (competition.broadcasts.flatMap { it.names } +
            competition.geoBroadcasts.map { it.media.shortName })
            .filter { it.isNotBlank() }
            .distinct()
        return Game(
            id = id,
            league = league,
            home = home.team.displayName,
            away = away.team.displayName,
            homeScore = home.score,
            awayScore = away.score,
            state = status.type.state,
            detail = status.type.shortDetail,
            homeLogo = home.team.logo,
            awayLogo = away.team.logo,
            kickoff = millis?.let { SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(it) }.orEmpty(),
            startMillis = millis,
            networks = networks,
            homeColor = parseHexColor(home.team.color),
            awayColor = parseHexColor(away.team.color),
        )
    }
}

private fun dateRange(days: Int): String {
    val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val start = System.currentTimeMillis()
    return "${fmt.format(start)}-${fmt.format(start + (days - 1) * 86_400_000L)}"
}

private fun parseHexColor(hex: String?): Long? =
    hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }
        ?.toLongOrNull(16)?.let { 0xFF000000L or it }

@Serializable
private data class ScoreboardDto(val events: List<EventDto> = emptyList())

@Serializable
private data class EventDto(
    val id: String = "",
    val name: String = "",
    val date: String = "",
    val status: StatusDto = StatusDto(),
    val competitions: List<CompetitionDto> = emptyList(),
)

@Serializable
private data class StatusDto(val type: StatusTypeDto = StatusTypeDto())

@Serializable
private data class StatusTypeDto(
    val state: String = "pre",
    val shortDetail: String = "",
)

@Serializable
private data class CompetitionDto(
    val competitors: List<CompetitorDto> = emptyList(),
    val broadcasts: List<BroadcastDto> = emptyList(),
    val geoBroadcasts: List<GeoBroadcastDto> = emptyList(),
)

@Serializable
private data class BroadcastDto(val names: List<String> = emptyList())

@Serializable
private data class GeoBroadcastDto(val media: MediaDto = MediaDto())

@Serializable
private data class MediaDto(val shortName: String = "")

@Serializable
private data class CompetitorDto(
    val homeAway: String = "",
    val score: String? = null,
    val team: TeamDto = TeamDto(),
)

@Serializable
private data class TeamDto(
    val displayName: String = "",
    val logo: String? = null,
    val color: String? = null,
)
