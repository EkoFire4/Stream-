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
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

enum class League(val sport: String, val slug: String, val label: String, val group: String) {
    // Football (soccer), UK first
    PREMIER_LEAGUE("soccer", "eng.1", "Premier League", "Football"),
    CHAMPIONSHIP("soccer", "eng.2", "Championship", "Football"),
    LEAGUE_ONE("soccer", "eng.3", "League One", "Football"),
    LEAGUE_TWO("soccer", "eng.4", "League Two", "Football"),
    FA_CUP("soccer", "eng.fa", "FA Cup", "Football"),
    LEAGUE_CUP("soccer", "eng.league_cup", "Carabao Cup", "Football"),
    WOMENS_SUPER_LEAGUE("soccer", "eng.w.1", "Women's Super League", "Football"),
    SCOTTISH_PREMIERSHIP("soccer", "sco.1", "Scottish Premiership", "Football"),
    CHAMPIONS_LEAGUE("soccer", "uefa.champions", "Champions League", "Football"),
    EUROPA_LEAGUE("soccer", "uefa.europa", "Europa League", "Football"),
    CONFERENCE_LEAGUE("soccer", "uefa.europa.conf", "Conference League", "Football"),
    LA_LIGA("soccer", "esp.1", "La Liga", "Football"),
    COPA_DEL_REY("soccer", "esp.copa_del_rey", "Copa del Rey", "Football"),
    SERIE_A("soccer", "ita.1", "Serie A", "Football"),
    BUNDESLIGA("soccer", "ger.1", "Bundesliga", "Football"),
    LIGUE_1("soccer", "fra.1", "Ligue 1", "Football"),
    EREDIVISIE("soccer", "ned.1", "Eredivisie", "Football"),
    PRIMEIRA_LIGA("soccer", "por.1", "Primeira Liga", "Football"),
    BELGIAN_PRO_LEAGUE("soccer", "bel.1", "Belgian Pro League", "Football"),
    SUPER_LIG("soccer", "tur.1", "Super Lig", "Football"),
    WORLD_CUP("soccer", "fifa.world", "World Cup", "Football"),
    EUROS("soccer", "uefa.euro", "European Championship", "Football"),
    NATIONS_LEAGUE("soccer", "uefa.nations", "Nations League", "Football"),
    MLS("soccer", "usa.1", "MLS", "Football"),
    LIGA_MX("soccer", "mex.1", "Liga MX", "Football"),
    BRASILEIRAO("soccer", "bra.1", "Brasileirao", "Football"),
    A_LEAGUE("soccer", "aus.1", "A-League", "Football"),
    // Rugby union (ESPN uses numeric ids)
    PREMIERSHIP_RUGBY("rugby", "267979", "Gallagher Premiership", "Rugby"),
    SIX_NATIONS("rugby", "180659", "Six Nations", "Rugby"),
    URC("rugby", "270557", "United Rugby Championship", "Rugby"),
    // American sports
    NFL("football", "nfl", "NFL", "American football"),
    COLLEGE_FOOTBALL("football", "college-football", "College football", "American football"),
    NBA("basketball", "nba", "NBA", "Basketball"),
    WNBA("basketball", "wnba", "WNBA", "Basketball"),
    COLLEGE_BASKETBALL("basketball", "mens-college-basketball", "College basketball", "Basketball"),
    NHL("hockey", "nhl", "NHL", "Ice hockey"),
    MLB("baseball", "mlb", "MLB", "Baseball"),
    // Individual sports
    ATP("tennis", "atp", "ATP Tour", "Tennis"),
    WTA("tennis", "wta", "WTA Tour", "Tennis"),
    PGA_TOUR("golf", "pga", "PGA Tour", "Golf"),
    LPGA("golf", "lpga", "LPGA Tour", "Golf"),
    DP_WORLD_TOUR("golf", "eur", "DP World Tour", "Golf"),
    FORMULA_1("racing", "f1", "Formula 1", "Motorsport"),
    INDYCAR("racing", "irl", "IndyCar", "Motorsport"),
    NASCAR("racing", "nascar-premier", "NASCAR Cup", "Motorsport"),
    UFC("mma", "ufc", "UFC", "Combat"),
    AFL("australian-football", "afl", "AFL", "Australian rules"),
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
    /** True for a race, tournament or other event with many competitors, shown by its name. */
    val isEvent: Boolean = false,
) {
    val isLive: Boolean get() = state == "in"
    val title: String get() = if (isEvent) home else "$away v $home"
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
class EspnClient(private val http: OkHttpClient, private val direct: () -> OkHttpClient? = { null }) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun fetch(client: OkHttpClient, url: String): String =
        client.newCall(
            Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android TV) Sportiva")
                .header("Accept", "application/json")
                .build(),
        ).execute().use { response ->
            if (response.code == 403) error("ESPN refused this connection (403). A VPN address is the usual cause")
            if (!response.isSuccessful) error("ESPN returned ${response.code}")
            response.body?.string() ?: error("ESPN returned an empty response")
        }

    /** Tries the connection underneath a VPN first, because ESPN blocks VPN addresses, then the normal one. */
    private fun get(url: String): String {
        val outside = runCatching { direct() }.getOrNull()
        if (outside != null) {
            val body = runCatching { fetch(outside, url) }.getOrNull()
            if (body != null) return body
        }
        return fetch(http, url)
    }

    /** [days] above 1 asks for that many days starting today (ESPN's `dates` range). */
    suspend fun scoreboard(league: League, days: Int = 1): List<Game> = withContext(Dispatchers.IO) {
        val range = if (days > 1) "?dates=${dateRange(days)}" else ""
        val body = get("https://site.api.espn.com/apis/site/v2/sports/${league.sport}/${league.slug}/scoreboard$range")
        parseScoreboard(body, league)
    }

    /**
     * Reads each event on its own, so one odd event can't hide the whole league.
     * Throws only when the response isn't a scoreboard at all.
     */
    internal fun parseScoreboard(body: String, league: League): List<Game> {
        val root = json.parseToJsonElement(body) as? JsonObject ?: error("ESPN sent something unexpected")
        val events = root["events"] as? JsonArray ?: return emptyList()
        return events.flatMap { element ->
            runCatching { json.decodeFromJsonElement<EventDto>(element).toGames(league) }.getOrDefault(emptyList())
        }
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

    private fun EventDto.toGames(league: League): List<Game> {
        val all = competitions + groupings.flatMap { it.competitions }
        val first = all.firstOrNull() ?: return emptyList()

        // Team sports: one home and one away competitor.
        if (first.competitors.any { it.homeAway == "home" }) {
            return listOfNotNull(versus(league, id, date, status, first, byHomeAway = true))
        }
        // Fights and tennis matches: every competition is a two-sided contest.
        val duels = all.filter { it.competitors.size == 2 }
        if (duels.isNotEmpty() && duels.size == all.size) {
            return duels.take(MAX_DUELS).mapNotNull { c ->
                versus(league, c.id.ifBlank { id }, c.date.ifBlank { date }, c.status ?: status, c, byHomeAway = false)
            }
        }
        // Races, golf and other fields: one entry named after the event.
        if (first.competitors.size > 2) {
            val live = all.any { (it.status ?: status).type.state == "in" }
            val st = if (live) status.type.copy(state = "in") else status.type
            val millis = parseIso(date)
            return listOf(
                Game(
                    id = id, league = league,
                    home = name.ifBlank { league.label }, away = league.label,
                    homeScore = null, awayScore = null,
                    state = st.state, detail = st.shortDetail,
                    kickoff = millis?.let { SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(it) }.orEmpty(),
                    startMillis = millis,
                    networks = networksOf(first),
                    isEvent = true,
                ),
            )
        }
        return emptyList()
    }

    private fun networksOf(c: CompetitionDto): List<String> =
        (c.broadcasts.flatMap { it.names } + c.geoBroadcasts.map { it.media.shortName })
            .filter { it.isNotBlank() }
            .distinct()

    private fun versus(
        league: League,
        gameId: String,
        iso: String,
        status: StatusDto,
        c: CompetitionDto,
        byHomeAway: Boolean,
    ): Game? {
        val home: CompetitorDto
        val away: CompetitorDto
        if (byHomeAway) {
            home = c.competitors.firstOrNull { it.homeAway == "home" } ?: return null
            away = c.competitors.firstOrNull { it.homeAway == "away" } ?: return null
        } else {
            val sorted = c.competitors.sortedBy { it.order ?: Int.MAX_VALUE }
            home = sorted[0]
            away = sorted[1]
        }
        val millis = parseIso(iso)
        return Game(
            id = gameId,
            league = league,
            home = home.displayName(),
            away = away.displayName(),
            homeScore = home.score,
            awayScore = away.score,
            state = status.type.state,
            detail = status.type.shortDetail,
            homeLogo = home.team.logo ?: home.athlete.flag?.href,
            awayLogo = away.team.logo ?: away.athlete.flag?.href,
            kickoff = millis?.let { SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(it) }.orEmpty(),
            startMillis = millis,
            networks = networksOf(c),
            homeColor = parseHexColor(home.team.color),
            awayColor = parseHexColor(away.team.color),
        )
    }

    private companion object {
        const val MAX_DUELS = 16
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
    val groupings: List<GroupingDto> = emptyList(),
)

@Serializable
private data class GroupingDto(val competitions: List<CompetitionDto> = emptyList())

@Serializable
private data class StatusDto(val type: StatusTypeDto = StatusTypeDto())

@Serializable
private data class StatusTypeDto(
    val state: String = "pre",
    val shortDetail: String = "",
)

@Serializable
private data class CompetitionDto(
    val id: String = "",
    val date: String = "",
    val status: StatusDto? = null,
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
    val order: Int? = null,
    val score: String? = null,
    val team: TeamDto = TeamDto(),
    val athlete: AthleteDto = AthleteDto(),
) {
    fun displayName(): String = team.displayName.ifBlank { athlete.displayName }
}

@Serializable
private data class AthleteDto(val displayName: String = "", val flag: FlagDto? = null)

@Serializable
private data class FlagDto(val href: String? = null)

@Serializable
private data class TeamDto(
    val displayName: String = "",
    val logo: String? = null,
    val color: String? = null,
)
