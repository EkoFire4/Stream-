package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.SportsIntel
import com.streamplus.tv.sports.StandingsGroup

private enum class SportsTab(val label: String) {
    Overview("Overview"),
    Live("Live now"),
    Events("All events"),
    Competitions("Competitions"),
    Networks("League networks"),
}

@Composable
fun SportsScreen(
    state: UiState,
    onPlayGame: (Game) -> Unit,
    onLoadStandings: (League) -> Unit,
    onLoadHub: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (com.streamplus.tv.iptv.Channel) -> Unit = {},
) {
    var tab by remember { mutableStateOf(SportsTab.Overview) }
    LaunchedEffect(Unit) { onLoadHub() }
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 4.dp),
        ) {
            items(SportsTab.values().toList()) { t ->
                Pill(t.label, onClick = { tab = t }, primary = t == tab)
            }
        }
        when (tab) {
            SportsTab.Overview -> SportsOverview(state, onPlayGame, onLoadStandings, onOpenSettings)
            SportsTab.Live -> SportsLiveTab(state, onPlayGame)
            SportsTab.Events -> SportsEventsTab(state, onPlayGame)
            SportsTab.Competitions -> SportsCompetitionsTab(state, onPlayGame, onLoadStandings)
            SportsTab.Networks -> SportsNetworksTab(state, onPlayGame, onPlay)
        }
    }
}

@Composable
private fun SportsOverview(
    state: UiState,
    onPlayGame: (Game) -> Unit,
    onLoadStandings: (League) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val favorites = state.settings.favoriteTeams
    val followed = remember(state.settings.leagues) {
        League.values().filter { it.name in state.settings.leagues }
    }
    var tableLeague by remember(followed) { mutableStateOf(followed.firstOrNull()) }
    LaunchedEffect(tableLeague) { tableLeague?.let(onLoadStandings) }

    val myGames = state.games.filter { SportsIntel.isFavorite(it, favorites) }
    val hero = state.games.firstOrNull { it.isLive && SportsIntel.isFavorite(it, favorites) }
        ?: state.games.firstOrNull { it.isLive }
        ?: state.games.firstOrNull { it.state == "pre" && SportsIntel.isFavorite(it, favorites) }
        ?: state.games.firstOrNull { it.state == "pre" }
        ?: state.games.firstOrNull()
    val networks = remember(state.games) {
        state.games
            .filter { it.state != "post" }
            .flatMap { game -> game.networks.map { it to game } }
            .groupBy({ it.first }, { it.second })
            .toList()
            .sortedByDescending { it.second.size }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "hero") {
            SportsHero(
                game = hero,
                matches = hero?.let { state.matches[it.key] }.orEmpty(),
                liveCount = state.games.count { it.isLive },
                upcomingCount = state.games.count { it.state == "pre" },
                onTvCount = state.matches.size,
                onWatch = { hero?.let(onPlayGame) },
            )
            Spacer(Modifier.height(12.dp))
        }

        item(key = "mine") {
            Column {
                SectionTitle("My teams")
                Spacer(Modifier.height(12.dp))
                when {
                    favorites.isEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                "Add your teams in Settings, or from your phone, and their games show up here first.",
                                color = Palette.TextSecondary,
                                fontSize = 16.sp,
                            )
                            Pill("Choose teams", onClick = onOpenSettings)
                        }
                    }
                    myGames.isEmpty() -> Text(
                        "No games for ${favorites.joinToString(", ")} right now.",
                        color = Palette.TextSecondary,
                        fontSize = 16.sp,
                    )
                    else -> GamesRow(myGames, state, onPlayGame)
                }
            }
        }

        if (networks.isNotEmpty()) {
            item(key = "networks") {
                Column {
                    Spacer(Modifier.height(12.dp))
                    SectionTitle("League networks")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(networks) { (network, games) ->
                            com.streamplus.tv.ui.FocusCard(onClick = {}, modifier = Modifier.width(250.dp)) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(network, color = Palette.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (games.size == 1) "1 game" else "${games.size} games",
                                        color = Palette.TextPrimary,
                                        fontSize = 14.sp,
                                    )
                                    Text(
                                        "${games.first().away} v ${games.first().home}",
                                        color = Palette.TextSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        followed.forEach { league ->
            val games = state.games.filter { it.league == league }
            if (games.isNotEmpty()) {
                item(key = "league-${league.name}") {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        SectionTitle(league.label)
                        GamesRow(games, state, onPlayGame)
                    }
                }
            }
        }

        item(key = "tables") {
            Column {
                Spacer(Modifier.height(16.dp))
                SectionTitle("Tables")
                Spacer(Modifier.height(14.dp))
                if (followed.isEmpty()) {
                    Text("Follow a league in Settings to see its table.", color = Palette.TextSecondary, fontSize = 16.sp)
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) {
                        items(followed) { league ->
                            Pill(
                                league.label,
                                onClick = { tableLeague = league },
                                primary = league == tableLeague,
                            )
                        }
                    }
                }
            }
        }

        val groups: List<StandingsGroup> = tableLeague?.let { state.standings[it] }.orEmpty()
        if (tableLeague != null && groups.isEmpty()) {
            item(key = "tables-empty") {
                Text(
                    if (state.standingsLoading) "Loading table…" else "No table available for this league right now.",
                    color = Palette.TextSecondary,
                    fontSize = 16.sp,
                )
            }
        }
        items(groups.size, key = { "table-${tableLeague?.name}-$it" }) { index ->
            StandingsTable(groups[index], favorites)
        }
    }
}

@Composable
internal fun GamesRow(games: List<Game>, state: UiState, onPlayGame: (Game) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
    ) {
        items(games, key = { it.key }) { game ->
            GameCard(
                game = game,
                favorite = SportsIntel.isFavorite(game, state.settings.favoriteTeams),
                onTv = state.matches[game.key].orEmpty().isNotEmpty(),
                onClick = { onPlayGame(game) },
            )
        }
    }
}

@Composable
internal fun StandingsTable(group: StandingsGroup, favorites: List<String>) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.Border, shape)
            .padding(vertical = 12.dp),
    ) {
        Text(
            group.name,
            color = Palette.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Text("#", color = Palette.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(40.dp))
            Text("Team", color = Palette.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            group.columns.forEach {
                Text(
                    it,
                    color = Palette.TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(64.dp),
                )
            }
        }
        group.rows.forEach { row ->
            FocusRow(highlight = favorites.any { row.team.contains(it, ignoreCase = true) }) {
                Text(row.rank.toString(), color = Palette.TextSecondary, fontSize = 15.sp, modifier = Modifier.width(40.dp))
                TeamLogo(url = row.logo, name = row.team, size = 24.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    row.team,
                    color = Palette.TextPrimary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                row.values.forEach {
                    Text(
                        it,
                        color = Palette.TextPrimary,
                        fontSize = 15.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(64.dp),
                    )
                }
            }
        }
    }
}
