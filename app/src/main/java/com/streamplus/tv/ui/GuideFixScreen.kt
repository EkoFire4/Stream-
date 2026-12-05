package com.streamplus.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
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
import com.streamplus.tv.iptv.ChannelKey
import com.streamplus.tv.iptv.GuideMatch

private const val MAX_ROWS = 300

/** Lists live channels the guide has nothing for and lets the person pick the right guide channel. */
@Composable
fun GuideFixScreen(state: UiState, onMap: (Channel, String?) -> Unit, onBack: () -> Unit) {
    val epg = state.epg
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Channel?>(null) }
    var showMapped by remember { mutableStateOf(false) }
    val mapped = remember(state.settings.guideMap) { GuideMatch.parse(state.settings.guideMap) }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Guide matches", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Pill("Back", onClick = { if (picked != null) picked = null else onBack() })
            if (picked == null) Pill(if (showMapped) "Show unmatched" else "Show my matches", onClick = { showMapped = !showMapped })
        }
        if (epg == null) {
            Text("Add a guide (XMLTV) link in Settings first.", color = Palette.TextSecondary, fontSize = 16.sp)
            return@Column
        }

        val target = picked
        if (target != null) {
            val suggestions = remember(target.url, epg) { GuideMatch.suggest(target, epg.guideNames, limit = 10) }
            val typed = remember(query, epg) {
                if (query.isBlank()) emptyList()
                else epg.byChannel.keys.filter { it.contains(query.trim(), ignoreCase = true) }.sorted().take(10)
            }
            Text(target.name, color = Palette.Gold, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("Pick the guide channel that shows the same programmes.", color = Palette.TextSecondary, fontSize = 14.sp)
            SettingsField("Or search guide channels by id", "For example BBCOne.uk", query) { query = it }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(suggestions.map { it.guideId }.ifEmpty { emptyList() } + typed.filter { id -> suggestions.none { it.guideId == id } }, key = { it }) { id ->
                    val now = epg.byChannel[id]?.firstOrNull()?.title.orEmpty()
                    Pill(if (now.isBlank()) id else "$id  ·  $now", onClick = { onMap(target, id); picked = null; query = "" }, modifier = Modifier.fillMaxWidth())
                }
                if (suggestions.isEmpty() && typed.isEmpty()) {
                    item(key = "none") { Text("No similar guide channels. Try searching by id.", color = Palette.TextSecondary, fontSize = 15.sp) }
                }
            }
            return@Column
        }

        val live = remember(state.channels) { state.channels.filter { it.live } }
        val rows = remember(live, epg, mapped, showMapped, query) {
            val base = if (showMapped) live.filter { ChannelKey.of(it.url) in mapped } else GuideMatch.unmatched(live) { epg.idFor(it) != null }
            if (query.isBlank()) base else base.filter { it.name.contains(query.trim(), ignoreCase = true) }
        }
        val missingTotal = remember(live, epg, mapped) { GuideMatch.unmatched(live) { epg.idFor(it) != null }.size }
        Text(
            "$missingTotal of ${live.size} live channels have no guide data." + if (rows.size > MAX_ROWS) " Showing the first $MAX_ROWS, use search to narrow." else "",
            color = Palette.TextSecondary, fontSize = 15.sp,
        )
        SettingsField("Search channels", "Channel name", query) { query = it }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(rows.take(MAX_ROWS), key = { it.url }) { channel ->
                val current = mapped[ChannelKey.of(channel.url)]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(
                        if (current != null) "${channel.name}  →  $current" else channel.name,
                        onClick = { picked = channel; query = "" },
                        modifier = Modifier.weight(1f),
                    )
                    if (current != null) Pill("Clear", onClick = { onMap(channel, null) })
                }
            }
            if (rows.isEmpty()) {
                item(key = "empty") { Text(if (showMapped) "You haven't matched any channels by hand." else "Every live channel has guide data.", color = Palette.TextSecondary, fontSize = 15.sp, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
