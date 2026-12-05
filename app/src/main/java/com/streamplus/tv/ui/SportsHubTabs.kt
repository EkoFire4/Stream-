package com.streamplus.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.NetworkCatalog
import com.streamplus.tv.sports.SportsHub

private val hubPadding = PaddingValues(horizontal = 48.dp, vertical = 24.dp)

/** Everything from the hub load, plus the followed leagues' games, without duplicates. */
private fun UiState.allGames(): List<Game> = (hubGames + games).distinctBy { it.key }

@Composable
private fun HubNote(text: String) {
    Text(text, color = Palette.TextSecondary, fontSize = 16.sp)
}

@Composable
internal fun SportsLiveTab(state: UiState, onPlayGame: (Game) -> Unit) {
    val live = remember(state.hubGames, state.games) { SportsHub.live(state.allGames()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = hubPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "title") { SectionTitle("Live now") }
        when {
            live.isNotEmpty() -> {
                val byLeague = live.groupBy { it.league }
                byLeague.forEach { (league, games) ->
                    item(key = "live-${league.name}") {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            Text(league.label, color = Palette.Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            GamesRow(games, state, onPlayGame)
                        }
                    }
                }
            }
            state.hubLoading -> item { HubNote("Looking for live games…") }
            else -> item { HubNote(state.scoresError ?: "Nothing is live right now. Check All events for what's coming up.") }
        }
    }
}

@Composable
internal fun SportsEventsTab(state: UiState, onPlayGame: (Game) -> Unit) {
    val days = remember(state.hubGames, state.games) {
        SportsHub.byDay(state.allGames(), System.currentTimeMillis())
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = hubPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "title") { SectionTitle("All events") }
        if (days.isEmpty()) {
            item { HubNote(if (state.hubLoading) "Loading fixtures…" else state.scoresError ?: "No fixtures found. Pull to refresh from Overview.") }
        }
        items(days.size, key = { "day-${days[it].label}-$it" }) { index ->
            val day = days[index]
            Column {
                Spacer(Modifier.height(8.dp))
                Text(day.label, color = Palette.Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                GamesRow(day.games, state, onPlayGame)
            }
        }
    }
}

@Composable
internal fun SportsCompetitionsTab(
    state: UiState,
    onPlayGame: (Game) -> Unit,
    onLoadStandings: (League) -> Unit,
) {
    val all = remember(state.hubGames, state.games) { state.allGames() }
    val summaries = remember(all) { SportsHub.competitions(all) }
    var selected by remember { mutableStateOf<League?>(null) }
    var sport by remember { mutableStateOf<String?>(null) }
    val sports = remember { League.values().map { it.group }.distinct() }
    val shown = remember(summaries, sport) { summaries.filter { sport == null || it.league.group == sport } }
    LaunchedEffect(selected) { selected?.let(onLoadStandings) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = hubPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "title") { SectionTitle("Competitions") }
        item(key = "sports") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
            ) {
                item { Pill("All sports", onClick = { sport = null }, primary = sport == null) }
                items(sports, key = { it }) { g -> Pill(g, onClick = { sport = g }, primary = sport == g) }
            }
        }
        item(key = "picker") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
            ) {
                items(shown, key = { it.league.name }) { s ->
                    FocusCard(onClick = { selected = s.league }, modifier = Modifier.width(220.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                s.league.label,
                                color = if (s.league == selected) Palette.Gold else Palette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                when {
                                    s.live > 0 -> "${s.live} live"
                                    s.upcoming > 0 -> "${s.upcoming} coming up"
                                    else -> "No games listed"
                                },
                                color = Palette.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }

        val league = selected
        if (league == null) {
            item { HubNote("Pick a competition to see its fixtures and table.") }
        } else {
            val games = all.filter { it.league == league }
            val days = SportsHub.byDay(games, System.currentTimeMillis())
            if (games.isEmpty()) {
                item { HubNote(if (state.hubLoading) "Loading fixtures…" else "No games listed for ${league.label} this week.") }
            }
            items(days.size, key = { "comp-day-${days[it].label}-$it" }) { index ->
                Column {
                    Text(days[index].label, color = Palette.Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    GamesRow(days[index].games, state, onPlayGame)
                }
            }
            val groups = state.standings[league].orEmpty()
            item(key = "table-title") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    SectionTitle("Table")
                    if (groups.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HubNote(if (state.standingsLoading) "Loading table…" else "No table available for this competition.")
                    }
                }
            }
            items(groups.size, key = { "comp-table-${league.name}-$it" }) { index ->
                StandingsTable(groups[index], state.settings.favoriteTeams)
            }
        }
    }
}

@Composable
internal fun SportsNetworksTab(state: UiState, onPlayGame: (Game) -> Unit, onPlay: (Channel) -> Unit) {
    val all = remember(state.hubGames, state.games) { state.allGames() }
    val networks = remember(all, state.channels) { SportsHub.networkGuide(all, state.channels) }
    var selected by remember { mutableStateOf<String?>(null) }
    val chosen = networks.firstOrNull { it.name == selected }
    val channels = remember(chosen, state.channels) {
        chosen?.let { c ->
            NetworkCatalog.known.firstOrNull { it.name == c.name }
                ?.let { SportsHub.channelsFor(it, state.channels, 24) }
                ?: SportsHub.channelsFor(c.name, state.channels)
        }.orEmpty()
    }
    val nowMs = System.currentTimeMillis()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = hubPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "title") { SectionTitle("League networks") }
        if (networks.isEmpty()) {
            item { HubNote(if (state.hubLoading) "Loading broadcasters…" else "No broadcaster information for upcoming games yet.") }
        } else {
            item(key = "picker") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                ) {
                    items(networks, key = { it.name }) { n ->
                        FocusCard(onClick = { selected = n.name }, modifier = Modifier.width(230.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    n.name,
                                    color = if (n.name == selected) Palette.TextPrimary else Palette.Gold,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    buildString {
                                        if (n.region.isNotEmpty()) append(n.region).append(" · ")
                                        append(
                                            when {
                                                n.live > 0 -> "${n.live} live, ${n.games.size} in all"
                                                n.games.isNotEmpty() -> "${n.games.size} games"
                                                else -> "${n.channelCount} channels"
                                            },
                                        )
                                    },
                                    color = Palette.TextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (chosen != null) {
            item(key = "channels") {
                Column {
                    SectionTitle("${chosen.name} on your channels")
                    if (channels.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HubNote("No channel in your playlists is named ${chosen.name}.")
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                        ) {
                            items(channels, key = { it.url }) { channel ->
                                ChannelTile(
                                    channel = channel,
                                    now = state.epg?.nowNext(channel, nowMs)?.first,
                                    nowMs = nowMs,
                                    onClick = { onPlay(channel) },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "games") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    SectionTitle("Games on ${chosen.name}")
                    GamesRow(chosen.games, state, onPlayGame)
                }
            }
        }
    }
}
