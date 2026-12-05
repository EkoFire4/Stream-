package com.streamplus.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.StalkerLink
import com.streamplus.tv.playback.PlayExtras
import com.streamplus.tv.playback.PlayerInfo
import com.streamplus.tv.playback.UpNextPlay
import com.streamplus.tv.playback.UpNexts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays [channel]. When it errors, or sits buffering for [stallSeconds], it moves
 * on to the next link in [candidates] (when [autoFailover] is on) (other links to the same channel) by itself.
 * [onLinkResult] reports which links worked, so the best one is tried first next time.
 */
@Composable
fun PlayerScreen(
    channel: Channel,
    onBack: () -> Unit,
    candidates: List<Channel> = listOf(channel),
    onLinkResult: (Channel, Boolean) -> Unit = { _, _ -> },
    resolve: suspend (String) -> String = { it },
    autoFailover: Boolean = true,
    stallSeconds: Int = 15,
    bufferSeconds: Int = 30,
    startPositionMs: Long = 0L,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    audioLanguage: String = "",
    subtitleLanguage: String = "",
    autoRestart: Boolean = true,
    extras: PlayExtras = PlayExtras(),
    onPlayNext: (UpNextPlay) -> Unit = {},
    autoplayNext: Boolean = true,
    skipIntroSeconds: Int = 0,
    onFlip: (() -> Unit)? = null,
    extraOptions: List<Pair<String, () -> Unit>> = emptyList(),
    audioOutput: String = "auto",
    frameMatch: String = "movies",
    subtitleSize: String = "normal",
    subtitleStyle: String = "classic",
    pip: Boolean = false,
    backgroundAudio: Boolean = false,
    /** What is on now and next for this channel at the given time, for the guide line. */
    guide: (Long) -> Pair<Programme?, Programme?> = { null to null },
) {
    val context = LocalContext.current
    val player = remember {
        // Short timeouts so a dead connection is noticed quickly instead of hanging.
        val dataSource = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setUserAgent("Sportiva/0.6")
        val bufferMs = bufferSeconds * 1000
        // "Always decode" gives the player the plain stereo-capable output profile, so a receiver that
        // advertises Dolby or DTS but plays silence can be worked around. Automatic is the player default.
        val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink? =
                if (audioOutput == "pcm") {
                    androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                        .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .build()
                } else {
                    super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                }
        }.setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers)
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(bufferMs, bufferMs * 2, 2_500, 5_000)
                    .build(),
            )
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSource)
                    // Retry failed segment and playlist loads a few times before reporting an error.
                    .setLoadErrorHandlingPolicy(androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(6)),
            )
            .build()
            .also { exo ->
                exo.setVideoChangeFrameRateStrategy(
                    if (com.streamplus.tv.playback.PlaybackQuality.matchFrameRate(frameMatch, channel.live)) {
                        androidx.media3.common.C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
                    } else {
                        androidx.media3.common.C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
                    },
                )
                exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().apply {
                    if (audioLanguage.isNotBlank()) setPreferredAudioLanguage(audioLanguage)
                    when (subtitleLanguage) {
                        "" -> Unit
                        "off" -> setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
                        else -> setPreferredTextLanguage(subtitleLanguage)
                    }
                }.build()
            }
    }
    val links = remember(channel.url) { candidates.ifEmpty { listOf(channel) } }
    var index by remember(channel.url) { mutableIntStateOf(0) }
    val current = links[index]
    var buffering by remember(channel.url) { mutableStateOf(false) }
    var error by remember(channel.url) { mutableStateOf<String?>(null) }
    var notice by remember(channel.url) { mutableStateOf<String?>(null) }
    var showTitle by remember(channel.url) { mutableStateOf(true) }
    var lastPosition by remember(channel.url) { mutableStateOf(0L) }
    var clockPosition by remember(channel.url) { mutableStateOf(0L) }
    var clockDuration by remember(channel.url) { mutableStateOf(0L) }
    var ended by remember(channel.url) { mutableStateOf(false) }
    var introDismissed by remember(channel.url) { mutableStateOf(false) }
    var endCardDismissed by remember(channel.url) { mutableStateOf(false) }
    var loadingNext by remember(channel.url) { mutableStateOf(false) }
    var countdown by remember(channel.url) { mutableIntStateOf(UpNexts.COUNTDOWN_SECONDS) }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    var showOptions by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepDeadline by remember { mutableStateOf(0L) }
    var sleepTick by remember { mutableStateOf(System.currentTimeMillis()) }
    val optionsFocus = remember { FocusRequester() }
    var titleRequest by remember { mutableIntStateOf(0) }
    var subsOn by remember(channel.url) { mutableStateOf(subtitleLanguage != "off") }
    var guideTick by remember(channel.url) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(channel.url) {
        while (true) {
            guideTick = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val onAir = remember(guideTick, channel.url) { if (channel.live) guide(guideTick) else (null to null) }

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var sameFailures by remember(channel.url) { mutableIntStateOf(0) }
    var totalFailures by remember(channel.url) { mutableIntStateOf(0) }
    var retryTick by remember(channel.url) { mutableIntStateOf(0) }

    val failOver: () -> Unit = {
        val step = com.streamplus.tv.playback.Reconnect.next(
            live = channel.live,
            restartEnabled = autoRestart,
            failoverEnabled = autoFailover,
            sameLinkFailures = sameFailures,
            totalFailures = totalFailures,
            linkIndex = index,
            linkCount = links.size,
        )
        when (step) {
            com.streamplus.tv.playback.Reconnect.Step.RetrySame -> {
                sameFailures += 1
                totalFailures += 1
                notice = "Stream dropped. Reconnecting…"
                val wait = com.streamplus.tv.playback.Reconnect.delayMs(sameFailures - 1)
                scope.launch {
                    delay(wait)
                    retryTick += 1
                }
            }
            com.streamplus.tv.playback.Reconnect.Step.NextLink -> {
                onLinkResult(current, false)
                sameFailures = 0
                totalFailures += 1
                notice = "Trying another link (${com.streamplus.tv.playback.Reconnect.nextIndex(index, links.size) + 1} of ${links.size})"
                index = com.streamplus.tv.playback.Reconnect.nextIndex(index, links.size)
            }
            com.streamplus.tv.playback.Reconnect.Step.GiveUp -> {
                onLinkResult(current, false)
                error = "This channel isn't playing right now. Press Back to pick another."
            }
        }
    }

    var resolved by remember(current.url) {
        mutableStateOf<String?>(if (StalkerLink.isStalker(current.url)) null else current.url)
    }
    LaunchedEffect(current.url) {
        if (resolved == null) {
            val link = runCatching { resolve(current.url) }.getOrNull()
            if (link == null) failOver() else resolved = link
        }
    }
    DisposableEffect(resolved, retryTick) {
        val playUrl = resolved ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                failOver()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    error = null
                    notice = null
                    sameFailures = 0
                    totalFailures = 0
                    onLinkResult(current, true)
                }
                // A live stream should never finish: the connection was cut.
                if (playbackState == Player.STATE_ENDED && channel.live) failOver()
                if (playbackState == Player.STATE_ENDED && !channel.live) ended = true
            }
        }
        player.addListener(listener)
        val resumeAt = when {
            channel.live -> 0L
            retryTick > 0 -> lastPosition
            index == 0 -> startPositionMs
            else -> 0L
        }
        player.setMediaItem(MediaItem.fromUri(playUrl), resumeAt)
        player.prepare()
        player.playWhenReady = true
        onDispose {
            player.removeListener(listener)
            player.stop()
        }
    }
    val report: () -> Unit = {
        val duration = player.duration
        if (!channel.live && duration > 0) onProgress(player.currentPosition, duration)
    }
    LaunchedEffect(channel.url) {
        while (true) {
            delay(10_000)
            report()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            report()
            player.release()
        }
    }
    // Leaving the app pauses the stream, unless the person wants the sound to carry on. The picture-in-picture
    // window keeps the activity started, so it keeps playing there. Coming back resumes what was playing.
    val owner = context as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner, backgroundAudio) {
        var wasPlaying = false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> if (!backgroundAudio) {
                    wasPlaying = player.playWhenReady
                    player.pause()
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> if (wasPlaying) {
                    player.play()
                    wasPlaying = false
                }
                else -> Unit
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(buffering, current.url) {
        if (buffering) {
            delay(stallSeconds * 1000L)
            failOver()
        }
    }
    // Picture frozen while the player claims to be playing: restart it.
    LaunchedEffect(current.url, retryTick) {
        var last = -1L
        var frozenFor = 0
        while (true) {
            delay(2_000)
            if (player.playbackState == Player.STATE_READY && player.playWhenReady) {
                val position = player.currentPosition
                if (!channel.live) lastPosition = position
                if (position == last) frozenFor += 1 else frozenFor = 0
                last = position
                if (channel.live && frozenFor >= 4) {
                    frozenFor = 0
                    failOver()
                }
            } else {
                frozenFor = 0
            }
        }
    }
    LaunchedEffect(channel.url, titleRequest) {
        delay(6000)
        showTitle = false
    }

    // Position and length, once a second, for the skip button and the next-episode card.
    LaunchedEffect(channel.url) {
        while (!channel.live) {
            delay(1_000)
            clockPosition = player.currentPosition.coerceAtLeast(0L)
            clockDuration = player.duration.coerceAtLeast(0L)
        }
    }
    val upNext = extras.upNext
    val showSkip = UpNexts.showSkipIntro(extras.episode, skipIntroSeconds, clockPosition, introDismissed)
    val showEndCard = !endCardDismissed && UpNexts.showEndCard(upNext != null, clockPosition, clockDuration, ended)
    val skipFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }

    val playNextNow: () -> Unit = {
        val step = upNext
        if (step != null && !loadingNext) {
            loadingNext = true
            scope.launch {
                val play = runCatching { step.load() }.getOrNull()
                if (play != null) {
                    onPlayNext(play)
                } else {
                    loadingNext = false
                    endCardDismissed = true
                    notice = "Couldn't find streams for the next episode."
                }
            }
        }
    }
    // The card counts down and then plays the next episode by itself, unless it is cancelled.
    LaunchedEffect(showEndCard) {
        if (showEndCard) {
            runCatching { nextFocus.requestFocus() }
            countdown = UpNexts.COUNTDOWN_SECONDS
            while (countdown > 0) {
                delay(1_000)
                countdown -= 1
            }
            if (autoplayNext) playNextNow()
        }
    }
    LaunchedEffect(showSkip) {
        if (showSkip) runCatching { skipFocus.requestFocus() }
    }
    // Give the keys back to the player when an overlay goes away.
    LaunchedEffect(showSkip, showEndCard) {
        if (!showSkip && !showEndCard) runCatching { playerView?.requestFocus() }
    }

    // Sleep timer: warns for the last half minute, then closes the player.
    LaunchedEffect(sleepDeadline) {
        if (sleepDeadline == 0L) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            sleepTick = now
            if (com.streamplus.tv.playback.SleepTimer.expired(sleepDeadline, now)) {
                onBack()
                return@LaunchedEffect
            }
            if (com.streamplus.tv.playback.SleepTimer.shouldWarn(sleepDeadline, now)) {
                notice = "Sleep timer: stopping in ${com.streamplus.tv.playback.SleepTimer.remainingLabel(sleepDeadline, now)}"
            }
            delay(1_000)
        }
    }
    LaunchedEffect(showOptions) {
        if (showOptions) runCatching { optionsFocus.requestFocus() } else runCatching { playerView?.requestFocus() }
    }

    BackHandler(onBack = onBack)
    BackHandler(enabled = showOptions) { showOptions = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    // Menu, Info, Settings and the red button all open the options.
                    82, 165, 176, 183 -> { showOptions = !showOptions; true }
                    // Up, with the playback bar hidden, opens them too: Google TV remotes have no Menu key.
                    19 -> if (!showOptions && playerView?.isControllerFullyVisible != true && !showSkip && !showEndCard) {
                        showOptions = true
                        true
                    } else false
                    // OK brings the channel bar back along with the playback bar.
                    23, 66 -> { if (!showOptions) { showTitle = true; titleRequest += 1 }; false }
                    // Last channel key, or 0 on the number pad.
                    229, 7, 144 -> if (onFlip != null && channel.live && !showOptions) { onFlip(); true } else false
                    else -> false
                }
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    val look = com.streamplus.tv.playback.PlaybackQuality.look(subtitleStyle)
                    subtitleView?.apply {
                        setApplyEmbeddedStyles(false)
                        setApplyEmbeddedFontSizes(false)
                        setFractionalTextSize(com.streamplus.tv.playback.PlaybackQuality.textFraction(subtitleSize))
                        setStyle(
                            androidx.media3.ui.CaptionStyleCompat(
                                look.text, look.background, look.window, look.edge, look.edgeColor, null,
                            ),
                        )
                    }
                    useController = true
                    playerView = this
                }
            },
            update = { view -> view.useController = !pip },
        )

        AnimatedVisibility(
            visible = (showTitle || showOptions) && !pip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .padding(horizontal = 48.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!channel.logo.isNullOrBlank()) {
                        AsyncImage(
                            model = channel.logo,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(48.dp).width(84.dp),
                        )
                    }
                    if (channel.live) LiveBadge()
                    Text(channel.name, color = Palette.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                }
                if (channel.live) {
                    val nowShow = onAir.first
                    val nextShow = onAir.second
                    if (nowShow != null) {
                        Text(
                            "${PlayerInfo.clock(nowShow.start)} - ${PlayerInfo.clock(nowShow.stop)}   ${nowShow.title}   (${PlayerInfo.minutesLeft(nowShow.stop, guideTick)} min left)",
                            color = Palette.TextPrimary,
                            fontSize = 18.sp,
                        )
                        Box(Modifier.fillMaxWidth(0.4f).height(4.dp).background(Palette.Border, RoundedCornerShape(2.dp))) {
                            Box(
                                Modifier
                                    .fillMaxWidth(PlayerInfo.progress(nowShow.start, nowShow.stop, guideTick))
                                    .height(4.dp)
                                    .background(Palette.Gold, RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                    if (nextShow != null) {
                        Text("Next  ${PlayerInfo.clock(nextShow.start)}   ${nextShow.title}", color = Palette.TextSecondary, fontSize = 16.sp)
                    }
                    if (nowShow == null && nextShow == null) {
                        Text("No guide information for this channel", color = Palette.TextSecondary, fontSize = 16.sp)
                    }
                    if (!showOptions) {
                        Text("Press Up or Menu for options", color = Palette.TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }

        notice?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 32.dp)
                    .background(Color(0xE60B0F14), RoundedCornerShape(50))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text(message, color = Palette.Gold, fontSize = 16.sp)
            }
        }

        if (showSkip) {
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 120.dp)) {
                Pill(
                    "Skip intro",
                    onClick = {
                        player.seekTo(player.currentPosition + skipIntroSeconds * 1000L)
                        introDismissed = true
                    },
                    primary = true,
                    modifier = Modifier.focusRequester(skipFocus),
                )
            }
        }

        if (showEndCard && upNext != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 48.dp, bottom = 120.dp)
                    .background(Color(0xEE0B0F14), RoundedCornerShape(16.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Up next", color = Palette.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(upNext.label, color = Palette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Text(
                    when {
                        loadingNext -> "Finding streams…"
                        autoplayNext && countdown > 0 -> "Playing in $countdown s"
                        else -> "Ready when you are"
                    },
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill("Play now", onClick = playNextNow, primary = true, modifier = Modifier.focusRequester(nextFocus))
                    Pill("Cancel", onClick = { endCardDismissed = true })
                }
            }
        }

        if (showOptions) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 48.dp)
                    .background(Color(0xEE0B0F14), RoundedCornerShape(16.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Options", color = Palette.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Pill(
                    "Sleep timer: " + if (sleepDeadline == 0L) "Off" else com.streamplus.tv.playback.SleepTimer.remainingLabel(sleepDeadline, sleepTick),
                    onClick = {
                        sleepMinutes = com.streamplus.tv.playback.SleepTimer.next(sleepMinutes)
                        sleepDeadline = com.streamplus.tv.playback.SleepTimer.deadline(System.currentTimeMillis(), sleepMinutes)
                        sleepTick = System.currentTimeMillis()
                    },
                    modifier = Modifier.focusRequester(optionsFocus),
                )
                Pill(
                    "Subtitles: " + if (subsOn) "On" else "Off",
                    onClick = {
                        subsOn = !subsOn
                        val builder = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, !subsOn)
                        if (subsOn) {
                            // Without a preferred language nothing picks a track, so take the first one the stream has.
                            val group = player.currentTracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT && it.isSupported }
                            if (group != null) builder.setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, 0))
                            else notice = "This stream has no subtitles"
                        }
                        player.trackSelectionParameters = builder.build()
                    },
                )
                if (onFlip != null && channel.live) {
                    Pill("Previous channel", onClick = { showOptions = false; onFlip() })
                }
                extraOptions.forEach { (label, action) -> Pill(label, onClick = { showOptions = false; action() }) }
                Pill("Close", onClick = { showOptions = false })
            }
        }

        error?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xE60B0F14), RoundedCornerShape(16.dp))
                    .padding(28.dp),
            ) {
                Text(message, color = Palette.TextPrimary, fontSize = 18.sp)
            }
        }
    }
}
