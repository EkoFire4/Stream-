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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.streamplus.tv.media.Title
import com.streamplus.tv.search.OneSearch
import com.streamplus.tv.sports.Game

@Composable
fun SearchScreen(
    state: UiState,
    onPlay: (Channel) -> Unit,
    onPlayGame: (Game) -> Unit,
    onOpen: (Screen) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val nowMs = remember(query) { System.currentTimeMillis() }
    val results = remember(query, state.channels, state.games, state.hubGames, state.trendingMovies, state.popularMovies, state.trendingSeries, state.popularSeries) {
        OneSearch.search(
            query = query,
            channels = state.channels,
            games = state.games + state.hubGames,
            movies = state.trendingMovies + state.popularMovies,
            series = state.trendingSeries + state.popularSeries,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Search", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                SettingsField("Search everything", "Channel, team, movie or series", query) { query = it }
            }
        }
        if (query.isBlank()) {
            item(key = "hint") {
                Text(
                    "Searches your channels, games, and the movies and series already loaded.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
            }
        } else if (results.isEmpty) {
            item(key = "none") { Text("Nothing matches \"${query.trim()}\".", color = Palette.TextSecondary, fontSize = 16.sp) }
        }

        if (results.channels.isNotEmpty()) {
            item(key = "channels") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    SectionTitle("Channels (${results.channels.size})")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(results.channels, key = { it.url }) { channel ->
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
        if (results.games.isNotEmpty()) {
            item(key = "games") {
                Column {
                    Spacer(Modifier.height(8.dp))
                    SectionTitle("Games (${results.games.size})")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(results.games, key = { it.key }) { game ->
                            GameCard(
                                game = game,
                                favorite = false,
                                onTv = state.matches[game.key].orEmpty().isNotEmpty(),
                                onClick = { onPlayGame(game) },
                            )
                        }
                    }
                }
            }
        }
        titleRow("movies", "Movies", results.movies, Screen.Movies, onOpen)
        titleRow("series", "Series", results.series, Screen.Series, onOpen)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.titleRow(
    key: String,
    label: String,
    titles: List<Title>,
    target: Screen,
    onOpen: (Screen) -> Unit,
) {
    if (titles.isEmpty()) return
    item(key = key) {
        Column {
            Spacer(Modifier.height(8.dp))
            SectionTitle("$label (${titles.size})")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
            ) {
                items(titles, key = { "$key-${it.id}" }) { title ->
                    FocusCard(onClick = { onOpen(target) }, modifier = Modifier.width(240.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(title.name, color = Palette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(title.year.takeIf { it.isNotBlank() }, if (title.rating > 0) "★ %.1f".format(title.rating) else null).joinToString("   "),
                                color = Palette.TextSecondary,
                                fontSize = 13.sp,
                            )
                            Text("Open in $label", color = Palette.Gold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
