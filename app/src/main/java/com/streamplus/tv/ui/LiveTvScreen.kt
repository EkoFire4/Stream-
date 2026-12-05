package com.streamplus.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Playlists
import kotlinx.coroutines.delay

@Composable
fun LiveTvScreen(
    state: UiState,
    onPlay: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFavorite: (Channel) -> Unit = {},
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMs = System.currentTimeMillis()
        }
    }

    val onNow = remember(state.matches) {
        state.matches.values.flatten().sortedByDescending { it.game.isLive }.take(16)
    }
    val favouriteKeys = state.settings.favoriteChannels
    val favourites = remember(state.channels, favouriteKeys) {
        Playlists.favourites(state.channels, favouriteKeys)
    }
    val groups = remember(state.channels) {
        state.channels
            .groupBy { it.group ?: "Channels" }
            .toList()
            .sortedByDescending { (name, _) -> name.contains("sport", ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Column {
                Text("Live TV", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                val subtitle = when {
                    state.channels.isEmpty() -> "No channels yet"
                    state.epg != null -> "${state.channels.size} channels, with guide"
                    else -> "${state.channels.size} channels"
                } + if (state.channels.isNotEmpty()) ". Hold OK on a channel to add or remove a favourite." else ""
                Text(subtitle, color = Palette.TextSecondary, fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
            }
        }

        state.message?.let { message ->
            item(key = "message") { Text(message, color = Palette.Live, fontSize = 15.sp) }
        }

        if (onNow.isNotEmpty()) {
            item(key = "onnow") {
                Column {
                    SectionTitle("Sports on now")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(onNow) { match -> MatchTile(match, onClick = { onPlay(match.channel) }) }
                    }
                }
            }
        }

        if (favourites.isNotEmpty()) {
            item(key = "favourites") {
                Column {
                    SectionTitle("Favourites")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                    ) {
                        items(favourites) { channel ->
                            ChannelTile(
                                channel = channel,
                                now = state.epg?.nowNext(channel, nowMs)?.first,
                                nowMs = nowMs,
                                onClick = { onPlay(channel) },
                                favorite = true,
                                onLongClick = { onToggleFavorite(channel) },
                            )
                        }
                    }
                }
            }
        }

        if (state.channels.isEmpty()) {
            item(key = "pair") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                                favorite = channel.url in favouriteKeys,
                                onLongClick = { onToggleFavorite(channel) },
                            )
                        }
                    }
                }
            }
        }
    }
}
