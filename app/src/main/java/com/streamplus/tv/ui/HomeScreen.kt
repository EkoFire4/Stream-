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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
    onOpenGuide: () -> Unit = {},
    onOpenTitle: (com.streamplus.tv.media.Title) -> Unit = {},
    trailerFor: suspend (com.streamplus.tv.media.Title, Set<String>) -> String? = { _, _ -> null },
    trailerForItem: suspend (com.streamplus.tv.addons.AddonItem, Set<String>) -> String? = { _, _ -> null },
    onOpenItem: (com.streamplus.tv.addons.AddonItem) -> Unit = {},
    logoFor: suspend (com.streamplus.tv.media.Title) -> String? = { null },
    onRetryScores: () -> Unit = {},
    onTrailerNote: (String) -> Unit = {},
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
    // One title with a picture from each of the first few imported catalogue rows.
    val catalogue = remember(state.addonRows) {
        state.addonRows.mapNotNull { row -> row.items.firstOrNull { !it.background.isNullOrBlank() } }.take(3)
    }
    val spotlights = remember(homeGames, state.trendingMovies, state.trendingSeries, favorites, catalogue) {
        HomeSpotlights.build(homeGames, favorites, state.trendingMovies + state.trendingSeries, catalogue = catalogue)
    }
    var slideIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(spotlights) { slideIndex = 0 }
    val slide = spotlights.getOrNull(slideIndex)

    val reduceMotion = settings.reduceMotion
    val film = (slide as? Spotlight.Film)?.title
    // The trailer for the film on screen, if trailers are on and one exists and hasn't failed.
    var badVideos by remember(slide) { mutableStateOf(emptySet<String>()) }
    val trailerKey by produceState<String?>(null, slide, settings.spotlightTrailers, reduceMotion, badVideos) {
        value = null
        if (SpotlightMotion.trailersEnabled(settings.spotlightTrailers, reduceMotion)) {
            value = when (val s = slide) {
                is Spotlight.Film -> trailerFor(s.title, badVideos)
                is Spotlight.Catalogue -> trailerForItem(s.item, badVideos)
                else -> null
            }
        }
    }
    val activeTrailer = trailerKey

    // Move to the next slide after its time; a slide with a trailer stays longer.
    LaunchedEffect(spotlights, slideIndex, activeTrailer != null) {
        if (spotlights.size > 1) {
            delay(SpotlightMotion.dwellMs(activeTrailer != null))
            slideIndex = (slideIndex + 1) % spotlights.size
        }
    }

    // Title logos are fetched ahead for every film slide.
    val logos = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(spotlights) {
        spotlights.filterIsInstance<Spotlight.Film>().forEach { f ->
            val key = "${f.title.isTv}-${f.title.id}"
            if (key !in logos) logos[key] = logoFor(f.title).orEmpty()
        }
    }
    val onNow = remember(state.matches) {
        state.matches.values.flatten().sortedByDescending { it.game.isLive }.take(12)
    }
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }

    Box(Modifier.fillMaxSize()) {
    SpotlightBackdrop(
        slide = slide,
        trailerKey = activeTrailer,
        reduceMotion = reduceMotion,
        trailerSound = settings.trailerSound,
        onTrailerFailed = { trailerKey?.let { bad -> badVideos = badVideos + bad; onTrailerNote("YouTube would not play $bad in the app, trying the next one") } },
        onTrailerNote = onTrailerNote,
    )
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
                Crossfade(targetState = slide, animationSpec = tween(if (reduceMotion) 200 else 600), label = "spotlightInfo") { s ->
                    val game = (s as? Spotlight.Match)?.game
                    SpotlightInfo(
                        slide = s,
                        onTv = game != null && state.matches[game.key].orEmpty().isNotEmpty(),
                        onWatch = { game?.let(onPlayGame) },
                        onOpenFilm = onOpenTitle,
                        onOpenItem = onOpenItem,
                        logoUrl = (s as? Spotlight.Film)?.title?.let { logos["${it.isTv}-${it.id}"] }?.takeIf { it.isNotEmpty() },
                        reduceMotion = reduceMotion,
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

        if (settings.showLiveRow && homeGames.isEmpty() && state.scoresError != null) {
            item(key = "scoresError") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Spacer(Modifier.height(20.dp))
                    SectionTitle("Live and upcoming")
                    Text(state.scoresError, color = Palette.TextSecondary, fontSize = 16.sp)
                    Pill("Retry", onClick = onRetryScores)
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
            item(key = "guide-hint") {
                Column {
                    Spacer(Modifier.height(12.dp))
                    Pill("Open the TV guide", onClick = onOpenGuide)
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
