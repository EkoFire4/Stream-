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
import com.streamplus.tv.epg.GuideLayout
import com.streamplus.tv.epg.GuideSegment
import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Xtream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val MINUTE_MS = 60_000L
private const val HALF_HOUR_MS = 30 * MINUTE_MS
private const val WINDOW_MS = 3 * 60 * MINUTE_MS
private val LabelWidth = 190.dp

private class GuideRow(val channel: Channel, val programmes: List<Programme>)

@Composable
fun GuideScreen(
    state: UiState,
    onPlay: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onRecord: (Channel, Programme) -> Unit = { _, _ -> },
) {
    val epg = state.epg
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMs = System.currentTimeMillis()
        }
    }
    var windowStart by remember { mutableLongStateOf(System.currentTimeMillis().let { it - it % HALF_HOUR_MS }) }
    var selected by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }
    val windowEnd = windowStart + WINDOW_MS
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    if (epg == null || state.channels.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Guide", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                "Add a playlist and a guide (XMLTV) link in Settings to see what is on.",
                color = Palette.TextSecondary,
                fontSize = 15.sp,
            )
            Pill("Open settings", onClick = onOpenSettings)
        }
        return
    }

    val rows = remember(state.channels, epg) {
        state.channels.mapNotNull { channel ->
            val id = epg.idFor(channel) ?: return@mapNotNull null
            val list = epg.byChannel[id] ?: return@mapNotNull null
            GuideRow(channel, list)
        }
    }
    val visible = remember(rows, windowStart) {
        rows.filter { GuideLayout.hasListings(it.programmes, windowStart, windowEnd) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Guide", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Pill("Earlier", onClick = { windowStart -= 2 * 60 * MINUTE_MS })
            Pill("Now", onClick = { windowStart = nowMs - nowMs % HALF_HOUR_MS })
            Pill("Later", onClick = { windowStart += 2 * 60 * MINUTE_MS })
        }

        val detail = selected
        Column(Modifier.fillMaxWidth().height(84.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (detail != null) {
                val (channel, programme) = detail
                Text(
                    programme.title.ifBlank { "No title" },
                    color = Palette.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${channel.name}  ·  ${timeFormat.format(Date(programme.start))} to ${timeFormat.format(Date(programme.stop))}",
                    color = Palette.Gold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (programme.desc.isNotBlank()) {
                    Text(
                        programme.desc,
                        color = Palette.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    "${visible.size} channels with listings. Move over a programme for details; press OK on one that is on now to watch.",
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }

        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(LabelWidth + 12.dp))
            for (i in 0 until (WINDOW_MS / HALF_HOUR_MS).toInt()) {
                Text(
                    timeFormat.format(Date(windowStart + i * HALF_HOUR_MS)),
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(visible, key = { it.channel.url }) { row ->
                val segments = remember(row, windowStart) {
                    GuideLayout.segments(row.programmes, windowStart, windowEnd)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        row.channel.name,
                        color = Palette.TextPrimary,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(LabelWidth).padding(end = 12.dp),
                    )
                    Row(Modifier.weight(1f)) {
                        segments.forEach { segment ->
                            when (segment) {
                                is GuideSegment.Gap -> Spacer(Modifier.weight(segment.minutes.coerceAtLeast(0.5f)))
                                is GuideSegment.Cell -> {
                                    val programme = segment.programme
                                    val airing = programme.start <= nowMs && nowMs < programme.stop
                                    val replay = state.catchup[row.channel.url]?.let { Xtream.catchupUrl(it, programme, nowMs) }
                                    FocusCard(
                                        onClick = {
                                            if (airing) {
                                                onPlay(row.channel)
                                            } else if (replay != null) {
                                                onPlay(
                                                    Channel(
                                                        id = "catchup-${programme.start}-${row.channel.id}",
                                                        name = "${row.channel.name}: ${programme.title}",
                                                        url = replay,
                                                        group = null,
                                                        logo = row.channel.logo,
                                                        live = false,
                                                    ),
                                                )
                                            }
                                        },
                                        onLongClick = { onRecord(row.channel, programme) },
                                        onFocus = { selected = row.channel to programme },
                                        modifier = Modifier
                                            .weight(segment.minutes.coerceAtLeast(1f))
                                            .height(58.dp)
                                            .padding(end = 2.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        container = if (airing) Palette.SurfaceHigh else Palette.Surface,
                                        focusScale = 1.02f,
                                    ) {
                                        Text(
                                            if (replay != null) "↺ ${programme.title}" else programme.title,
                                            color = Palette.TextPrimary,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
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
