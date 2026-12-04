package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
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
    var editing by rememberSaveable { mutableStateOf(false) }
    val showSetup = editing || state.playlistUrl.isBlank()
    val firstCard = remember { FocusRequester() }

    val groups = remember(state.channels) {
        state.channels
            .groupBy { it.group ?: "Channels" }
            .toList()
            .sortedByDescending { (name, _) -> name.contains("sport", ignoreCase = true) }
    }

    LaunchedEffect(state.games.isNotEmpty()) {
        if (state.games.isNotEmpty()) runCatching { firstCard.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .background(
                Brush.radialGradient(
                    colors = listOf(Palette.Gold.copy(alpha = 0.07f), Color.Transparent),
                    radius = 1400f,
                )
            ),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "top") {
                TopBar(
                    onPlaylist = { editing = !editing },
                    onRefresh = onRefresh,
                )
            }

            item(key = "hero") {
                Hero(game = state.games.firstOrNull())
            }

            if (state.games.isNotEmpty()) {
                item(key = "games") {
                    Column {
                        Spacer(Modifier.height(20.dp))
                        SectionTitle("Live and upcoming")
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                        ) {
                            items(state.games.size, key = { "${state.games[it].league}-${state.games[it].id}" }) { index ->
                                GameCard(
                                    game = state.games[index],
                                    modifier = if (index == 0) Modifier.focusRequester(firstCard) else Modifier,
                                )
                            }
                        }
                    }
                }
            }

            if (showSetup) {
                item(key = "setup") {
                    SetupCard(
                        current = state.playlistUrl,
                        message = state.message,
                        onSave = {
                            onSavePlaylist(it)
                            editing = false
                        },
                    )
                }
            } else {
                state.message?.let { message ->
                    item(key = "message") {
                        Text(message, color = Palette.TextSecondary, fontSize = 15.sp)
                    }
                }
                items(groups, key = { it.first }) { (name, channels) ->
                    Column {
                        Spacer(Modifier.height(12.dp))
                        SectionTitle(name)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
                        ) {
                            items(channels, key = { it.url }) { channel ->
                                ChannelTile(channel = channel, onClick = { onPlay(channel) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(onPlaylist: () -> Unit, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Stream", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text("+", color = Palette.Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Pill("Playlist", onClick = onPlaylist)
            Pill("Refresh", onClick = onRefresh)
        }
    }
}

@Composable
private fun Hero(game: Game?) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF1C2433), Color(0xFF0E121A))))
            .border(1.dp, Palette.Border, shape),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Palette.Gold.copy(alpha = 0.14f), Color.Transparent),
                        radius = 900f,
                    )
                )
        )
        if (game == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 48.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Welcome to Stream+", color = Palette.TextPrimary, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("Live scores and your channels, together.", color = Palette.TextSecondary, fontSize = 18.sp)
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    game.league.label.uppercase(),
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
                if (game.isLive) LiveBadge()
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroTeam(game.away, game.awayLogo)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (game.state == "pre") {
                        Text(game.kickoff.ifBlank { "Soon" }, color = Palette.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text(
                            "${game.awayScore ?: "0"}  -  ${game.homeScore ?: "0"}",
                            color = Palette.TextPrimary,
                            fontSize = 56.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(game.detail, color = Palette.TextSecondary, fontSize = 16.sp)
                }
                HeroTeam(game.home, game.homeLogo)
            }
        }
    }
}

@Composable
private fun HeroTeam(name: String, logo: String?) {
    Column(
        modifier = Modifier.width(240.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TeamLogo(url = logo, name = name, size = 88.dp)
        Text(
            name,
            color = Palette.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun GameCard(game: Game, modifier: Modifier = Modifier) {
    FocusCard(onClick = {}, modifier = modifier.width(272.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(game.league.label, color = Palette.TextSecondary, fontSize = 12.sp)
                if (game.isLive) {
                    LiveBadge()
                } else {
                    Text(
                        if (game.state == "pre") game.kickoff.ifBlank { game.detail } else game.detail,
                        color = Palette.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            TeamRow(game.away, game.awayLogo, game.awayScore.takeIf { game.state != "pre" })
            TeamRow(game.home, game.homeLogo, game.homeScore.takeIf { game.state != "pre" })
        }
    }
}

@Composable
private fun TeamRow(name: String, logo: String?, score: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(url = logo, name = name, size = 28.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            name,
            color = Palette.TextPrimary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(score.orEmpty(), color = Palette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChannelTile(channel: Channel, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.width(196.dp)) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(Palette.SurfaceHigh)
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (channel.logo != null) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        channel.name.split(' ').take(2).joinToString("") { it.take(1) }.uppercase(),
                        color = Palette.Gold,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                channel.name,
                color = Palette.TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun SetupCard(current: String, message: String?, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.Border, shape)
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Add your playlist", color = Palette.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            "Paste an M3U or M3U8 link from your IPTV provider. Stream+ doesn't include any channels.",
            color = Palette.TextSecondary,
            fontSize = 16.sp,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Palette.SurfaceHigh)
                .border(1.dp, Palette.Border, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            if (text.isEmpty()) {
                Text("https://example.com/playlist.m3u", color = Palette.TextSecondary, fontSize = 16.sp)
            }
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(color = Palette.TextPrimary, fontSize = 16.sp),
                cursorBrush = SolidColor(Palette.Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        message?.let { Text(it, color = Palette.Live, fontSize = 14.sp) }
        Pill("Load playlist", onClick = { onSave(text) }, primary = true)
    }
}
