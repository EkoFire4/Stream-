package com.streamplus.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.data.AppSettings
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Groups
import com.streamplus.tv.iptv.Playlists
import kotlinx.coroutines.delay

@Composable
fun LiveTvScreen(
    state: UiState,
    onPlay: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFavorite: (Channel) -> Unit = {},
    onSettingsChange: (AppSettings) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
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
    val settings = state.settings
    val groups = remember(state.channels, settings.hiddenGroups, settings.groupOrder) {
        Groups.visible(state.channels, settings.hiddenGroups, settings.groupOrder)
    }
    val allGroups = remember(state.channels, settings.groupOrder) {
        Groups.arranged(state.channels, settings.groupOrder)
    }
    val results = remember(state.channels, query) { Groups.search(state.channels, query) }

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
                if (state.channels.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pill("Search", onClick = { searching = !searching; if (!searching) query = "" }, primary = searching)
                        Pill("Categories", onClick = { managing = !managing }, primary = managing)
                    }
                }
                if (searching) {
                    Spacer(Modifier.height(12.dp))
                    SettingsField("Search channels", "Channel or category name", query) { query = it }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        if (searching && query.isNotBlank()) {
            item(key = "results") {
                Column {
                    SectionTitle(if (results.isEmpty()) "No channels match" else "Results (${results.size})")
                    if (results.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                        ) {
                            items(results, key = { it.url }) { channel ->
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

        if (managing) {
            item(key = "manage-help") {
                Text(
                    "Hide categories you never watch, and move the rest into the order you want.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
            }
            items(allGroups.size, key = { "manage-${allGroups[it].name}" }) { index ->
                val group = allGroups[index]
                val hidden = group.name in settings.hiddenGroups
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${group.name} (${group.channels.size})",
                        color = if (hidden) Palette.TextSecondary else Palette.TextPrimary,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Pill(
                        if (hidden) "Show" else "Hide",
                        onClick = {
                            onSettingsChange(settings.copy(hiddenGroups = Groups.setHidden(settings.hiddenGroups, group.name, !hidden)))
                        },
                    )
                    Pill(
                        "Up",
                        onClick = {
                            onSettingsChange(settings.copy(groupOrder = Groups.move(state.channels, settings.groupOrder, group.name, -1)))
                        },
                    )
                    Pill(
                        "Down",
                        onClick = {
                            onSettingsChange(settings.copy(groupOrder = Groups.move(state.channels, settings.groupOrder, group.name, 1)))
                        },
                    )
                }
            }
        }

        state.message?.let { message ->
            item(key = "message") { Text(message, color = Palette.Live, fontSize = 15.sp) }
        }

        if (!managing && onNow.isNotEmpty()) {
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

        if (!managing && favourites.isNotEmpty()) {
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
        } else if (!managing) {
            items(groups, key = { it.name }) { group ->
                val name = group.name
                val channels = group.channels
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
