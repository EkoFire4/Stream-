package com.streamplus.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.StalkerLink
import kotlinx.coroutines.launch

/** How many streams can share the screen at once. */
const val MULTI_VIEW_MAX = 4

/**
 * Two to four live streams at once. The tile with focus has the sound, the rest are muted.
 * OK opens the focused one full screen.
 */
@Composable
fun MultiViewScreen(
    channels: List<Channel>,
    resolve: suspend (String) -> String,
    onOpen: (Channel) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val shown = channels.take(MULTI_VIEW_MAX)
    val players = remember(shown) {
        shown.map {
            val source = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8_000)
                .setReadTimeoutMs(10_000)
            ExoPlayer.Builder(context)
                // Small buffers and no more than 720p: several decoders share one weak chip.
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(8_000, 20_000, 1_500, 3_000).build())
                .setMediaSourceFactory(DefaultMediaSourceFactory(source))
                .build()
                .also { p -> p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(1280, 720).build() }
        }
    }
    val failed = remember(shown) { mutableStateListOf<Boolean>().apply { repeat(shown.size) { add(false) } } }
    var active by remember(shown) { mutableIntStateOf(0) }
    val firstTile = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstTile.requestFocus() } }

    DisposableEffect(players) {
        val listeners = players.mapIndexed { i, p ->
            object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    failed[i] = true
                }
            }.also { p.addListener(it) }
        }
        onDispose {
            players.forEachIndexed { i, p ->
                p.removeListener(listeners[i])
                p.release()
            }
        }
    }
    LaunchedEffect(players) {
        shown.forEachIndexed { i, channel ->
            launch {
                val url = if (StalkerLink.isStalker(channel.url)) runCatching { resolve(channel.url) }.getOrNull() else channel.url
                if (url == null) {
                    failed[i] = true
                } else {
                    players[i].setMediaItem(MediaItem.fromUri(url))
                    players[i].prepare()
                    players[i].playWhenReady = true
                }
            }
        }
    }
    LaunchedEffect(active, players) {
        players.forEachIndexed { i, p -> p.volume = if (i == active) 1f else 0f }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        shown.chunked(2).forEachIndexed { row, rowChannels ->
            Row(Modifier.weight(1f).fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                rowChannels.forEachIndexed { col, channel ->
                    val index = row * 2 + col
                    FocusCard(
                        onClick = { onOpen(channel) },
                        onFocus = { active = index },
                        modifier = Modifier.weight(1f).fillMaxSize().then(if (index == 0) Modifier.focusRequester(firstTile) else Modifier),
                        shape = RoundedCornerShape(12.dp),
                        focusScale = 1.0f,
                        borderColor = Palette.Border,
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = players[index]
                                    useController = false
                                    isFocusable = false
                                    isFocusableInTouchMode = false
                                }
                            },
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .background(Color(0xCC000000), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            val label = when {
                                failed[index] -> "${channel.name}  ·  not playing"
                                index == active -> "${channel.name}  ·  sound on"
                                else -> channel.name
                            }
                            Text(label, color = Palette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
