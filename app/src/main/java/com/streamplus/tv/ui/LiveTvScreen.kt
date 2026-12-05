package com.streamplus.tv.ui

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
import com.streamplus.tv.epg.GuideLayout
import com.streamplus.tv.epg.GuideSegment
import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Groups
import com.streamplus.tv.iptv.Playlists
import com.streamplus.tv.iptv.Xtream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val MINUTE_MS = 60_000L
private const val HALF_HOUR_MS = 30 * MINUTE_MS
private const val WINDOW_MS = 3 * 60 * MINUTE_MS
private val LabelWidth = 210.dp
private const val ALL = "All channels"
private const val FAVOURITES = "Favourites"
private const val SPORT_NOW = "Sports on now"

/**
 * Live TV as a TV guide: one row per channel with its programmes laid out along a
 * time line. Press OK on a programme that is on now to watch; hold OK on a channel
 * name to favourite it, or on a programme to record it.
 */
@Composable
fun LiveTvScreen(
    state: UiState,
    onPlay: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFavorite: (Channel) -> Unit = {},
    onSettingsChange: (AppSettings) -> Unit = {},
    requirePin: (() -> Unit) -> Unit = { it() },
    onRecord: (Channel, Programme) -> Unit = { _, _ -> },
    onPlayCatchup: (Channel, List<Channel>) -> Unit = { first, _ -> onPlay(first) },
) {
    val epg = state.epg
    val settings = state.settings
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMs = System.currentTimeMillis()
        }
    }
    var windowStart by remember { mutableLongStateOf(System.currentTimeMillis().let { it - it % HALF_HOUR_MS }) }
    val windowEnd = windowStart + WINDOW_MS
    var category by remember { mutableStateOf(ALL) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Pair<Channel, Programme?>?>(null) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    if (state.channels.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Live TV", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            state.message?.let { Text(it, color = Palette.Live, fontSize = 15.sp) }
            PairCard(url = state.pairUrl, message = state.pairMessage)
            Pill("Open settings", onClick = onOpenSettings)
        }
        return
    }

    val favouriteKeys = settings.favoriteChannels
    // With themes on, every channel's category is swapped for a theme so the guide has a dozen groups, not hundreds.
    val source = remember(state.channels, settings.smartGroups) {
        if (settings.smartGroups) com.streamplus.tv.iptv.SmartGroups.regroup(state.channels) else state.channels
    }
    val groupOrder = if (settings.smartGroups && settings.groupOrder.none { it in com.streamplus.tv.iptv.SmartGroups.ORDER }) {
        com.streamplus.tv.iptv.SmartGroups.ORDER
    } else {
        settings.groupOrder
    }
    val groups = remember(source, settings.hiddenGroups, groupOrder) {
        Groups.visible(source, settings.hiddenGroups, groupOrder)
    }
    val allGroups = remember(source, groupOrder) { Groups.arranged(source, groupOrder) }
    val sportsEntries = remember(state.matches) { com.streamplus.tv.sports.SportsGrouping.entries(state.matches) }
    val sportsNow = remember(sportsEntries) { sportsEntries.map { it.channel } }
    val sportsCaptions = remember(sportsEntries) { sportsEntries.associate { it.channel.url to it.caption } }
    val favourites = remember(state.channels, favouriteKeys) { Playlists.favourites(state.channels, favouriteKeys) }

    val rows: List<Channel> = remember(category, query, searching, groups, favourites, sportsNow, state.channels, settings.mergeDuplicates) {
        val base = when {
            searching && query.isNotBlank() -> Groups.search(state.channels, query, limit = 200)
            category == FAVOURITES -> favourites
            category == SPORT_NOW -> sportsNow
            category == ALL -> groups.flatMap { it.channels }
            else -> groups.firstOrNull { it.name == category }?.channels.orEmpty()
        }
        if (settings.mergeDuplicates && !searching) com.streamplus.tv.iptv.ChannelIntel.collapse(base) else base
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Live TV", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Pill("Earlier", onClick = { windowStart -= 2 * 60 * MINUTE_MS })
            Pill("Now", onClick = { windowStart = nowMs - nowMs % HALF_HOUR_MS })
            Pill("Later", onClick = { windowStart += 2 * 60 * MINUTE_MS })
            Pill("Search", onClick = { searching = !searching; if (!searching) query = "" }, primary = searching)
            Pill("Categories", onClick = { managing = !managing }, primary = managing)
        }
        if (searching) SettingsField("Search channels", "Channel or category name", query) { query = it }

        if (managing) {
            Text("Hide categories you never watch, and move the rest into the order you want.", color = Palette.TextSecondary, fontSize = 15.sp)
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(allGroups.size, key = { "manage-${allGroups[it].name}" }) { index ->
                    val group = allGroups[index]
                    val hidden = group.name in settings.hiddenGroups
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${group.name} (${group.channels.size})",
                            color = if (hidden) Palette.TextSecondary else Palette.TextPrimary,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (settings.parentalPinHash.isNotEmpty()) {
                            val locked = group.name in settings.lockedGroups
                            Pill(if (locked) "Unlock" else "Lock", onClick = {
                                requirePin { onSettingsChange(settings.copy(lockedGroups = com.streamplus.tv.parental.Parental.toggle(settings.lockedGroups, group.name))) }
                            })
                        }
                        Pill(if (hidden) "Show" else "Hide", onClick = {
                            onSettingsChange(settings.copy(hiddenGroups = Groups.setHidden(settings.hiddenGroups, group.name, !hidden)))
                        })
                        Pill("Up", onClick = {
                            onSettingsChange(settings.copy(groupOrder = Groups.move(source, groupOrder, group.name, -1)))
                        })
                        Pill("Down", onClick = {
                            onSettingsChange(settings.copy(groupOrder = Groups.move(source, groupOrder, group.name, 1)))
                        })
                    }
                }
            }
            return@Column
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
            val chips = buildList {
                add(ALL)
                if (favourites.isNotEmpty()) add(FAVOURITES)
                if (sportsNow.isNotEmpty()) add(SPORT_NOW)
                addAll(groups.map { it.name })
            }
            items(chips, key = { it }) { name ->
                Pill(name, onClick = { category = name; searching = false; query = "" }, primary = name == category && !searching)
            }
        }

        val detail = selected
        Column(Modifier.fillMaxWidth().height(76.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (detail != null) {
                val (channel, programme) = detail
                Text(
                    programme?.title?.ifBlank { null } ?: channel.name,
                    color = Palette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (programme != null) "${channel.name}  ·  ${timeFormat.format(Date(programme.start))} to ${timeFormat.format(Date(programme.stop))}" else "No guide information. Press OK to watch.",
                    color = Palette.Gold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (programme != null && programme.desc.isNotBlank()) {
                    Text(programme.desc, color = Palette.TextSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Text(
                    "${rows.size} channels" + if (epg == null) ". Add a guide (XMLTV) link in Settings to see what is on." else ". Press OK on a programme to watch. Hold OK on a name to favourite, or on a programme to record.",
                    color = Palette.TextSecondary, fontSize = 13.sp,
                )
            }
        }

        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(LabelWidth + 12.dp))
            for (i in 0 until (WINDOW_MS / HALF_HOUR_MS).toInt()) {
                Text(timeFormat.format(Date(windowStart + i * HALF_HOUR_MS)), color = Palette.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
        }

        if (rows.isEmpty()) {
            Text(if (searching) "No channels match." else "Nothing in this category yet.", color = Palette.TextSecondary, fontSize = 15.sp)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows, key = { it.url }) { channel ->
                val segments = remember(channel.url, epg, windowStart) {
                    GuideLayout.rowSegments(epg?.idFor(channel)?.let { epg.byChannel[it] }, windowStart, windowEnd)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FocusCard(
                        onClick = { onPlay(channel) },
                        onLongClick = { onToggleFavorite(channel) },
                        onFocus = { selected = channel to null },
                        modifier = Modifier.width(LabelWidth).height(58.dp).padding(end = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        focusScale = 1.02f,
                    ) {
                        Text(
                            (if (channel.url in favouriteKeys) "★ " else "") +
                                (if (category == SPORT_NOW && !searching) sportsCaptions[channel.url] ?: channel.name else channel.name),
                            color = Palette.TextPrimary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                    Row(Modifier.weight(1f)) {
                        if (segments == null) {
                            FocusCard(
                                onClick = { onPlay(channel) },
                                onLongClick = { onToggleFavorite(channel) },
                                onFocus = { selected = channel to null },
                                modifier = Modifier.weight(1f).height(58.dp).padding(end = 2.dp),
                                shape = RoundedCornerShape(8.dp),
                                focusScale = 1.01f,
                            ) {
                                Text("Live  ·  no guide listings", color = Palette.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                            }
                        } else {
                            segments.forEach { segment ->
                                when (segment) {
                                    is GuideSegment.Gap -> Spacer(Modifier.weight(segment.minutes.coerceAtLeast(0.5f)))
                                    is GuideSegment.Cell -> {
                                        val programme = segment.programme
                                        val airing = programme.start <= nowMs && nowMs < programme.stop
                                        val replayLinks = state.catchup[channel.url]?.let { Xtream.catchupUrls(it, programme, nowMs) }.orEmpty()
                                        val replay = replayLinks.firstOrNull()
                                        FocusCard(
                                            onClick = {
                                                if (airing) {
                                                    onPlay(channel)
                                                } else if (replayLinks.isNotEmpty()) {
                                                    val channels = replayLinks.mapIndexed { i, link ->
                                                        Channel(
                                                            id = "catchup-$i-${programme.start}-${channel.id}",
                                                            name = "${channel.name}: ${programme.title}",
                                                            url = link, group = null, logo = channel.logo, live = false,
                                                        )
                                                    }
                                                    onPlayCatchup(channels.first(), channels.drop(1))
                                                }
                                            },
                                            onLongClick = { onRecord(channel, programme) },
                                            onFocus = { selected = channel to programme },
                                            modifier = Modifier.weight(segment.minutes.coerceAtLeast(1f)).height(58.dp).padding(end = 2.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            container = if (airing) Palette.SurfaceHigh else Palette.Surface,
                                            focusScale = 1.02f,
                                        ) {
                                            Text(
                                                if (replay != null) "↺ ${programme.title}" else programme.title,
                                                color = Palette.TextPrimary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
