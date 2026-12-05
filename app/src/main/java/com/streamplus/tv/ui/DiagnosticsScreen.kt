package com.streamplus.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.net.Diagnostics

@Composable
fun DiagnosticsScreen(state: UiState, onProbe: () -> Unit, onRetryScores: () -> Unit, onRefresh: () -> Unit) {
    val lines = Diagnostics.lines(
        Diagnostics.Input(
            vpn = state.vpn,
            playlistsConfigured = state.settings.let { com.streamplus.tv.iptv.Playlists.urls(it.playlistUrl, it.extraPlaylists, it.xtreamLogins).size + it.stalkerPortals.size },
            channelCount = state.channels.size,
            playlistMessage = state.message,
            gameCount = state.games.size,
            scoresError = state.scoresError,
            tmdbOn = state.settings.useTmdb,
            tmdbKeySet = state.settings.tmdbActive.isNotBlank(),
            trailerNote = state.trailerNote,
        ),
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Text("Diagnostics", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        items(lines, key = { it.first }) { (label, value) ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, color = Palette.TextSecondary, fontSize = 14.sp)
                Text(value, color = Palette.TextPrimary, fontSize = 17.sp)
            }
        }
        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Refresh everything", onClick = onRefresh)
                Pill("Retry scores", onClick = onRetryScores)
                Pill(if (state.probing) "Testing links…" else "Test 6 random channel links", onClick = onProbe)
            }
        }
        items(state.probeResults, key = { it.url }) { r ->
            Text(
                (if (r.ok) "OK, ${r.millis} ms" else "Failed: ${r.reason}"),
                color = if (r.ok) Palette.TextPrimary else Palette.TextSecondary,
                fontSize = 15.sp,
            )
        }
    }
}
