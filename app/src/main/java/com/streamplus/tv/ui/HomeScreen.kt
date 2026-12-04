package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.Game

@Composable
fun HomeScreen(
    state: UiState,
    onSavePlaylist: (String) -> Unit,
    onRefresh: () -> Unit,
    onPlay: (Channel) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F14))
            .padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Stream+", style = MaterialTheme.typography.headlineLarge)
            Button(onClick = onRefresh) { Text("Refresh") }
        }

        Text("Sports", style = MaterialTheme.typography.titleMedium)
        if (state.games.isEmpty()) {
            Text("No games to show right now")
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(state.games, key = { "${it.league}-${it.id}" }) { GameCard(it) }
            }
        }

        Text("Channels", style = MaterialTheme.typography.titleMedium)
        PlaylistField(current = state.playlistUrl, onSave = onSavePlaylist)
        state.message?.let { Text(it) }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.channels, key = { it.url }) { channel ->
                Card(onClick = { onPlay(channel) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(channel.name, style = MaterialTheme.typography.titleSmall)
                        channel.group?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameCard(game: Game) {
    Card(onClick = {}, modifier = Modifier.width(280.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(game.league.label, style = MaterialTheme.typography.labelSmall)
            Text("${game.away}  ${game.awayScore ?: ""}")
            Text("${game.home}  ${game.homeScore ?: ""}")
            Text(
                if (game.isLive) "LIVE  ${game.detail}" else game.detail,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PlaylistField(current: String, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFF3A4452))
                .padding(12.dp),
        ) {
            if (text.isEmpty()) {
                Text("Paste your M3U playlist URL", style = MaterialTheme.typography.bodyMedium)
            }
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(onClick = { onSave(text) }) { Text("Load") }
    }
}
