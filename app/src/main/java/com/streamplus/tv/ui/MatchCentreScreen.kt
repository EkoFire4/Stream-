package com.streamplus.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelLanguage
import com.streamplus.tv.sports.Match
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.MatchDetail
import com.streamplus.tv.sports.MatchEvent
import com.streamplus.tv.sports.MatchStat
import kotlinx.coroutines.delay

/** Lets any game card open the Match centre on long-press without threading a callback through every screen. */
val LocalOpenMatch = compositionLocalOf<(Game) -> Unit> { {} }

private const val REFRESH_MS = 30_000L

@Composable
fun MatchCentreScreen(
    game: Game,
    state: UiState,
    load: suspend (Game) -> MatchDetail?,
    onPlay: (Channel) -> Unit,
    onClose: () -> Unit,
    onToggleTeam: (String) -> Unit = {},
    multiViewCount: Int = 0,
    inMultiView: (Channel) -> Boolean = { false },
    onAddToMultiView: (Channel) -> Unit = {},
    onStartMultiView: () -> Unit = {},
    onClearMultiView: () -> Unit = {},
) {
    BackHandler(onBack = onClose)
    var detail by remember(game.key) { mutableStateOf<MatchDetail?>(null) }
    var loaded by remember(game.key) { mutableStateOf(false) }
    // A live game refreshes itself so the events and numbers keep moving.
    LaunchedEffect(game.key) {
        while (true) {
            load(game)?.let { detail = it }
            loaded = true
            if (!game.isLive) break
            delay(REFRESH_MS)
        }
    }
    // Scores and the clock come from the shared state so they stay current while this is open.
    val current = (state.games + state.hubGames).firstOrNull { it.key == game.key } ?: game
    val channels = state.matches[game.key].orEmpty()

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 64.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") { MatchHeader(current) }

            if (!current.isEvent) {
                item(key = "follow") {
                    val followed = state.settings.favoriteTeams
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                        listOf(current.home, current.away).forEach { team ->
                            val on = followed.any { it.equals(team, ignoreCase = true) }
                            Pill(
                                if (on) "Following $team" else "Follow $team",
                                onClick = { onToggleTeam(team) },
                                primary = !on,
                            )
                        }
                    }
                }
            }

            item(key = "watch") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    if (channels.isEmpty()) {
                        Text(
                            if (current.state == "post") "This game has finished."
                            else "None of your channels is showing this game yet.",
                            color = Palette.TextSecondary,
                            fontSize = 15.sp,
                        )
                    } else {
                        SectionTitle("Watch on your channels")
                        Text(
                            "English channels are listed first.",
                            color = Palette.TextSecondary,
                            fontSize = 13.sp,
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 14.dp, horizontal = 4.dp),
                        ) {
                            items(channels, key = { it.channel.url }) { match ->
                                ChannelOption(match, onClick = { onPlay(match.channel) })
                            }
                        }
                        if (current.isLive) {
                            // Watch several games at once: add this one's best channel, then start.
                            val best = channels.first().channel
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (inMultiView(best)) {
                                    Pill("In multi-view", onClick = {})
                                } else if (multiViewCount < MULTI_VIEW_MAX) {
                                    Pill("Add to multi-view", onClick = { onAddToMultiView(best) })
                                }
                                if (multiViewCount >= 2) Pill("Start multi-view ($multiViewCount)", onClick = onStartMultiView, primary = true)
                                if (multiViewCount > 0) Pill("Clear", onClick = onClearMultiView)
                            }
                        }
                    }
                }
            }

            val data = detail
            when {
                data == null && !loaded -> item(key = "loading") {
                    Text("Loading match details…", color = Palette.TextSecondary, fontSize = 16.sp)
                }
                data == null || data.isEmpty -> item(key = "none") {
                    Text(
                        if (current.state == "pre") "Events and stats appear once the game starts."
                        else "ESPN has no detail for this game right now.",
                        color = Palette.TextSecondary,
                        fontSize = 16.sp,
                    )
                }
                else -> {
                    if (data.events.isNotEmpty()) {
                        item(key = "events-title") {
                            Column {
                                Spacer(Modifier.height(16.dp))
                                SectionTitle("Key events")
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        items(data.events.size, key = { "event-$it" }) { index ->
                            EventRow(data.events[index])
                        }
                    }
                    if (data.stats.isNotEmpty()) {
                        item(key = "stats-title") {
                            Column {
                                Spacer(Modifier.height(20.dp))
                                SectionTitle("Team stats")
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        items(data.stats.size, key = { "stat-$it" }) { index ->
                            StatRow(data.stats[index])
                        }
                    }
                    data.venue?.let { venue ->
                        item(key = "venue") {
                            Text(venue, color = Palette.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
                        }
                    }
                }
            }
            item(key = "source") {
                Text(
                    "Match data from ESPN, which can change or go missing without notice.",
                    color = Palette.TextSecondary.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun MatchHeader(game: Game) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.Border, shape)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(game.league.label, color = Palette.TextSecondary, fontSize = 14.sp)
            if (game.isLive) LiveBadge()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            TeamSide(game.home, game.homeLogo, Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(220.dp)) {
                val scoreLine = if (game.state == "pre") "v" else "${game.homeScore ?: "-"}  ${game.awayScore ?: "-"}"
                Text(scoreLine, color = Palette.TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (game.state == "pre") game.kickoff.ifBlank { game.detail } else game.detail,
                    color = if (game.isLive) Palette.Live else Palette.TextSecondary,
                    fontSize = 15.sp,
                )
            }
            TeamSide(game.away, game.awayLogo, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TeamSide(name: String, logo: String?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TeamLogo(url = logo, name = name, size = 72.dp)
        Text(
            name,
            color = Palette.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EventRow(event: MatchEvent) {
    FocusRow(highlight = event.kind == MatchEvent.Kind.Goal || event.kind == MatchEvent.Kind.Score) {
        Text(event.clock, color = Palette.Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(72.dp))
        Text(kindLabel(event.kind), color = Palette.TextSecondary, fontSize = 13.sp, modifier = Modifier.width(110.dp))
        Text(
            event.text,
            color = Palette.TextPrimary,
            fontSize = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            when (event.home) {
                true -> "Home"
                false -> "Away"
                null -> ""
            },
            color = Palette.TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(60.dp),
        )
    }
}

private fun kindLabel(kind: MatchEvent.Kind): String = when (kind) {
    MatchEvent.Kind.Goal -> "Goal"
    MatchEvent.Kind.Card -> "Card"
    MatchEvent.Kind.Substitution -> "Substitution"
    MatchEvent.Kind.Score -> "Score"
    MatchEvent.Kind.Other -> ""
}

@Composable
private fun StatRow(stat: MatchStat) {
    FocusRow {
        Text(stat.home, color = Palette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(72.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stat.label, color = Palette.TextSecondary, fontSize = 13.sp)
            val share = stat.homeShare
            if (share != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Palette.Border),
                ) {
                    if (share > 0f) Box(Modifier.weight(share).fillMaxSize().background(Palette.Gold))
                    if (share < 1f) Box(Modifier.weight(1f - share).fillMaxSize())
                }
            }
        }
        Text(stat.away, color = Palette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
    }
}

/** One channel that may be showing the game: its name, language, how sure we are, and what the guide says it is airing. */
@Composable
private fun ChannelOption(match: Match, onClick: () -> Unit) {
    val language = ChannelLanguage.label(ChannelLanguage.rank(match.channel))
    val clock = remember(match.programme) {
        match.programme?.let { p ->
            val f = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            "${f.format(java.util.Date(p.start))} - ${f.format(java.util.Date(p.stop))}"
        }
    }
    FocusCard(
        onClick = onClick,
        modifier = Modifier.width(300.dp).height(124.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(match.channel.name, color = Palette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(match.label, language).joinToString("  ·  "),
                color = Palette.Gold,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            val showing = match.programme?.title
            Text(
                if (showing != null) "Showing: $showing" else "Carries ${match.game.title} (by broadcaster)",
                color = Palette.TextSecondary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (clock != null) Text(clock, color = Palette.TextSecondary, fontSize = 12.sp)
        }
    }
}
