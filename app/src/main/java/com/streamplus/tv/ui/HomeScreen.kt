package com.streamplus.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.SportsIntel
import java.util.Calendar
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    state: UiState,
    onPlay: (Channel) -> Unit,
    onPlayGame: (Game) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissHistory: (String) -> Unit = {},
) {
    val favorites = state.settings.favoriteTeams
    val firstCard = remember { FocusRequester() }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMs = System.currentTimeMillis()
        }
    }
    LaunchedEffect(state.games.isNotEmpty() && state.settings.showLiveRow) {
        if (state.games.isNotEmpty() && state.settings.showLiveRow) runCatching { firstCard.requestFocus() }
    }

    val settings = state.settings
    val homeGames = remember(state.games, favorites, settings.homeMyTeamsOnly) {
        if (settings.homeMyTeamsOnly && favorites.isNotEmpty()) {
            state.games.filter { SportsIntel.isFavorite(it, favorites) }
        } else {
            state.games
        }
    }
    val spotlights = remember(homeGames, state.trendingMovies, state.trendingSeries, favorites) {
        HomeSpotlights.build(homeGames, favorites, state.trendingMovies + state.trendingSeries)
    }
    var slideIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(spotlights) {
        slideIndex = 0
        while (spotlights.size > 1) {
            delay(9_000)
            slideIndex = (slideIndex + 1) % spotlights.size
        }
    }
    val slide = spotlights.getOrNull(slideIndex)
    val onNow = remember(state.matches) {
        state.matches.values.flatten().sortedByDescending { it.game.isLive }.take(12)
    }
    val groups = remember(state.channels, settings.homeChannelRows) {
        state.channels
            .groupBy { it.group ?: "Channels" }
            .toList()
            .sortedByDescending { (name, _) -> name.contains("sport", ignoreCase = true) }
            .take(settings.homeChannelRows)
    }
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }

    Box(Modifier.fillMaxSize()) {
    SpotlightBackdrop(slide)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "top") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(greeting, color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Pill("Refresh", onClick = onRefresh)
            }
        }
        item(key = "hero") {
            Column {
                Crossfade(targetState = slide, animationSpec = tween(600), label = "spotlightInfo") { s ->
                    val game = (s as? Spotlight.Match)?.game
                    SpotlightInfo(
                        slide = s,
                        onTv = game != null && state.matches[game.key].orEmpty().isNotEmpty(),
                        onWatch = { game?.let(onPlayGame) },
                        modifier = Modifier.height(230.dp).padding(top = 24.dp),
                    )
                }
                if (spotlights.size > 1) SlideDots(spotlights.size, slideIndex, Modifier.padding(top = 4.dp))
            }
        }

        if (state.history.isNotEmpty()) {
            item(key = "continue") {
                Column {
                    Spacer(Modifier.height(12.dp))
                    SectionTitle("Continue watching")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(state.history, key = { it.url }) { entry ->
                            ContinueTile(
                                entry = entry,
                                onClick = {
                                    onPlay(Channel(id = entry.url, name = entry.name, url = entry.url, group = "Addon", logo = entry.logo, live = false))
                                },
                                onLongClick = { onDismissHistory(entry.url) },
                            )
                        }
                    }
                    Text("Hold OK on an item to remove it.", color = Palette.TextSecondary, fontSize = 12.sp)
                }
            }
        }

        if (settings.showLiveRow && homeGames.isNotEmpty()) {
            item(key = "games") {
                Column {
                    Spacer(Modifier.height(20.dp))
                    SectionTitle("Live and upcoming")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(homeGames.size, key = { homeGames[it].key }) { index ->
                            val game = homeGames[index]
                            GameCard(
                                game = game,
                                favorite = SportsIntel.isFavorite(game, favorites),
                                onTv = state.matches[game.key].orEmpty().isNotEmpty(),
                                onClick = { onPlayGame(game) },
                                modifier = if (index == 0) Modifier.focusRequester(firstCard) else Modifier,
                            )
                        }
                    }
                }
            }
        }

        if (settings.showOnYourChannels && onNow.isNotEmpty()) {
            item(key = "onnow") {
                Column {
                    SectionTitle("Sports on your channels")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(onNow) { match -> MatchTile(match, onClick = { onPlay(match.channel) }) }
                    }
                }
            }
        }

        if (state.channels.isEmpty()) {
            item(key = "prompt") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Spacer(Modifier.height(16.dp))
                    PairCard(url = state.pairUrl, message = state.pairMessage)
                    Pill("Open settings", onClick = onOpenSettings)
                }
            }
        } else {
            items(groups, key = { it.first }) { (name, channels) ->
                Column {
                    Spacer(Modifier.height(12.dp))
                    SectionTitle(name)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(channels) { channel ->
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
    }
    }
}

@Composable
private fun ContinueTile(entry: com.streamplus.tv.history.HistoryEntry, onClick: () -> Unit, onLongClick: () -> Unit) {
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = Modifier.width(240.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(entry.name, color = Palette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Box(Modifier.fillMaxWidth().height(4.dp).background(Palette.Border)) {
                Box(Modifier.fillMaxWidth(entry.fraction).height(4.dp).background(Palette.Gold))
            }
            Text("${(entry.fraction * 100).toInt()}% watched", color = Palette.TextSecondary, fontSize = 13.sp)
        }
    }
}
