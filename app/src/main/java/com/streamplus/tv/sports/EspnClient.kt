package com.streamplus.tv.sports

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

enum class League(val sport: String, val slug: String, val label: String) {
    PREMIER_LEAGUE("soccer", "eng.1", "Premier League"),
    CHAMPIONS_LEAGUE("soccer", "uefa.champions", "Champions League"),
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
) {
    val isLive: Boolean get() = state == "in"
}

private fun kickoffLabel(iso: String): String {
    val patterns = listOf("yyyy-MM-dd'T'HH:mm'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(iso)
        }.getOrNull() ?: continue
        return SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(parsed)
    }
    return ""
}

/**
 * Reads ESPN's unofficial scoreboard JSON. These endpoints are undocumented and
 * can change without notice, so every field is optional and parsing is lenient.
 */
class EspnClient(private val http: OkHttpClient) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun scoreboard(league: League): List<Game> = withContext(Dispatchers.IO) {
        val url = "https://site.api.espn.com/apis/site/v2/sports/${league.sport}/${league.slug}/scoreboard"
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("ESPN returned ${response.code}")
            val body = response.body?.string() ?: error("ESPN returned an empty response")
            json.decodeFromString<ScoreboardDto>(body).events.mapNotNull { it.toGame(league) }
        }
    }

    private fun EventDto.toGame(league: League): Game? {
        val competitors = competitions.firstOrNull()?.competitors ?: return null
        val home = competitors.firstOrNull { it.homeAway == "home" } ?: return null
        val away = competitors.firstOrNull { it.homeAway == "away" } ?: return null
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
            kickoff = kickoffLabel(date),
        )
    }
}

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
private data class CompetitionDto(val competitors: List<CompetitorDto> = emptyList())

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
)
