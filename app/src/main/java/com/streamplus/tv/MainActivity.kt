package com.streamplus.tv

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.media.Title
import com.streamplus.tv.sports.Game
import kotlinx.coroutines.launch
import com.streamplus.tv.ui.AddonDetailScreen
import com.streamplus.tv.ui.AddonsScreen
import com.streamplus.tv.ui.CinemaScreen
import com.streamplus.tv.ui.HomeScreen
import com.streamplus.tv.ui.LiveTvScreen
import com.streamplus.tv.ui.LocalHideSpoilers
import com.streamplus.tv.ui.LocalOpenMatch
import com.streamplus.tv.ui.MatchCentreScreen
import com.streamplus.tv.ui.Palette
import com.streamplus.tv.ui.PlayerScreen
import com.streamplus.tv.ui.RecordingsScreen
import com.streamplus.tv.ui.Screen
import com.streamplus.tv.ui.SearchScreen
import com.streamplus.tv.ui.SettingsScreen
import com.streamplus.tv.ui.Sidebar
import com.streamplus.tv.ui.SidebarCollapsedWidth
import com.streamplus.tv.ui.SplashScreen
import com.streamplus.tv.ui.SportsScreen

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()
    private val askForNotifications =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    /** True while a live channel is playing and picture-in-picture is allowed. Read when the person presses Home. */
    @Volatile
    private var pipReady = false
    private var inPip by mutableStateOf(false)

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pipReady && android.os.Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            runCatching {
                enterPictureInPictureMode(
                    android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build(),
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        com.streamplus.tv.net.CrashLog.install(applicationContext)
        val startupCrash = com.streamplus.tv.net.CrashLog.read()?.let { com.streamplus.tv.net.CrashLog.summary(it) }
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var crashText by remember { mutableStateOf(startupCrash) }
                crashText?.let { text ->
                    com.streamplus.tv.ui.CrashNotice(text) { com.streamplus.tv.net.CrashLog.clear(); crashText = null }
                    return@MaterialTheme
                }
                val state by viewModel.state.collectAsStateWithLifecycle()
                var playing by remember { mutableStateOf<Channel?>(null) }
                var playingAlternates by remember { mutableStateOf<List<Channel>>(emptyList()) }
                val flip = remember { com.streamplus.tv.playback.ChannelFlip() }
                var flipTick by remember { mutableStateOf(0) }
                var playingExtras by remember { mutableStateOf(com.streamplus.tv.playback.PlayExtras()) }
                var unlockedAt by remember { mutableStateOf(0L) }
                var pendingPin by remember { mutableStateOf<(() -> Unit)?>(null) }
                var renaming by remember { mutableStateOf<Channel?>(null) }
                val settingsNow = state.settings
                val requirePin: (() -> Unit) -> Unit = { action ->
                    if (settingsNow.parentalPinHash.isEmpty() || com.streamplus.tv.parental.Parental.sessionActive(unlockedAt, System.currentTimeMillis())) action()
                    else pendingPin = action
                }
                var multiChannels by remember { mutableStateOf<List<Channel>>(emptyList()) }
                var showMulti by remember { mutableStateOf(false) }
                var detail by remember { mutableStateOf<AddonItem?>(null) }
                var screen by rememberSaveable { mutableStateOf(Screen.Home) }
                var matchGame by remember { mutableStateOf<Game?>(null) }
                var splashDone by rememberSaveable { mutableStateOf(false) }
                val sidebarFocus = remember { FocusRequester() }
                val scope = rememberCoroutineScope()
                val openTitle: (Title) -> Unit = { title ->
                    scope.launch {
                        val found = viewModel.addonItemFor(title)
                        if (found != null) {
                            detail = found
                        } else {
                            Toast.makeText(this@MainActivity, "Couldn't find streams for ${title.name}", Toast.LENGTH_LONG).show()
                        }
                    }
                }

                val channel = playing
                androidx.compose.runtime.SideEffect {
                    pipReady = channel != null && channel.live && state.settings.pictureInPicture
                }
                val baseCandidates = remember(channel?.url) {
                    channel?.let { c ->
                        if (playingAlternates.isNotEmpty()) listOf(c) + playingAlternates else viewModel.candidatesFor(c)
                    }.orEmpty()
                }
                var probedFor by remember { mutableStateOf<String?>(null) }
                var probedList by remember { mutableStateOf<List<Channel>>(emptyList()) }
                val item = detail
                val gated = channel != null && settingsNow.parentalPinHash.isNotEmpty() &&
                    !com.streamplus.tv.parental.Parental.sessionActive(unlockedAt, System.currentTimeMillis()) &&
                    com.streamplus.tv.parental.Parental.isLocked(channel, settingsNow.smartGroups, settingsNow.lockedGroups, settingsNow.lockedChannels)
                if (!splashDone) {
                    SplashScreen(onFinished = { splashDone = true })
                } else if (pendingPin != null) {
                    com.streamplus.tv.ui.PinDialog(
                        title = "Enter your PIN",
                        onSubmit = { pin ->
                            if (com.streamplus.tv.parental.Parental.verify(pin, settingsNow.parentalSalt, settingsNow.parentalPinHash)) {
                                unlockedAt = System.currentTimeMillis()
                                val action = pendingPin
                                pendingPin = null
                                action?.invoke()
                                null
                            } else "Wrong PIN"
                        },
                        onCancel = { pendingPin = null },
                    )
                } else if (gated) {
                    com.streamplus.tv.ui.PinDialog(
                        title = "This channel is locked",
                        onSubmit = { pin ->
                            if (com.streamplus.tv.parental.Parental.verify(pin, settingsNow.parentalSalt, settingsNow.parentalPinHash)) {
                                unlockedAt = System.currentTimeMillis(); null
                            } else "Wrong PIN"
                        },
                        onCancel = { playing = null; playingAlternates = emptyList() },
                    )
                } else if (renaming != null) {
                    val target = renaming!!
                    var newName by remember(target.url) { mutableStateOf(target.name) }
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.fillMaxSize().padding(48.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    ) {
                        androidx.tv.material3.Text("Rename channel", color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp))
                        com.streamplus.tv.ui.SettingsField("Name (leave empty to go back to the original)", target.name, newName) { newName = it }
                        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                            com.streamplus.tv.ui.Pill("Save", primary = true, onClick = {
                                viewModel.renameChannel(target, newName)
                                if (playing?.url == target.url) playing = playing?.copy(name = newName.ifBlank { target.name })
                                renaming = null
                            })
                            com.streamplus.tv.ui.Pill("Cancel", onClick = { renaming = null })
                        }
                    }
                } else if (channel != null && probedFor != channel.url && viewModel.shouldProbe(baseCandidates)) {
                    BackHandler { playing = null; playingAlternates = emptyList() }
                    androidx.compose.runtime.LaunchedEffect(channel.url) {
                        probedList = viewModel.probeOrder(baseCandidates)
                        probedFor = channel.url
                    }
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxSize().background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.tv.material3.Text("Checking links for ${channel.name}", color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp))
                    }
                } else if (channel != null) {
                    val candidates = if (probedFor == channel.url) probedList else baseCandidates
                    androidx.compose.runtime.LaunchedEffect(channel.url) {
                        if (channel.live) { flip.visit(channel); flipTick += 1 }
                    }
                    PlayerScreen(
                        channel = channel,
                        extraOptions = run {
                            val info = state.catchup[channel.url]
                            val now = System.currentTimeMillis()
                            val current = if (channel.live && info != null) state.epg?.nowNext(channel, now)?.first else null
                            val links = if (current != null && info != null) com.streamplus.tv.iptv.Xtream.catchupUrls(info, current, now, allowAiring = true) else emptyList()
                            val tools = if (!channel.live) emptyList<Pair<String, () -> Unit>>() else buildList<Pair<String, () -> Unit>> {
                                val isFavourite = channel.url in settingsNow.favoriteChannels
                                add((if (isFavourite) "Remove from favourites" else "Add to favourites") to {
                                    viewModel.toggleFavorite(channel)
                                    Toast.makeText(this@MainActivity, if (isFavourite) "Removed from favourites" else "Added to favourites", Toast.LENGTH_SHORT).show()
                                })
                                val airing = state.epg?.nowNext(channel, now)?.first
                                add((if (airing != null) "Record: ${airing.title}" else "Record the next hour") to {
                                    if (airing != null) viewModel.scheduleRecording(channel, airing.title, airing.start, airing.stop)
                                    else viewModel.scheduleRecording(channel, channel.name, now, now + 3_600_000L)
                                })
                                val inMulti = multiChannels.any { it.url == channel.url }
                                add((if (inMulti) "Remove from multiview" else "Add to multiview") to {
                                    multiChannels = if (inMulti) multiChannels.filterNot { it.url == channel.url } else (multiChannels + channel).distinctBy { it.url }
                                    Toast.makeText(this@MainActivity, if (inMulti) "Removed from multiview" else "Added to multiview (${multiChannels.size})", Toast.LENGTH_SHORT).show()
                                })
                                if (multiChannels.size >= 2) {
                                    add("Open multiview (${multiChannels.size})" to { playing = null; playingAlternates = emptyList(); showMulti = true })
                                }
                                add("Rename channel" to { renaming = channel })
                                add("Hide this channel" to { viewModel.hideChannel(channel); playing = null; playingAlternates = emptyList() })
                                if (settingsNow.parentalPinHash.isNotEmpty()) {
                                    val key = com.streamplus.tv.iptv.ChannelKey.of(channel.url)
                                    val locked = key in settingsNow.lockedChannels
                                    add((if (locked) "Unlock this channel" else "Lock this channel") to { requirePin { viewModel.toggleLockChannel(channel) } })
                                    val group = com.streamplus.tv.parental.Parental.groupOf(channel, settingsNow.smartGroups)
                                    val groupLocked = group in settingsNow.lockedGroups
                                    add((if (groupLocked) "Unlock category: $group" else "Lock category: $group") to { requirePin { viewModel.toggleLockGroup(group) } })
                                }
                            }
                            if (links.isEmpty() || current == null) {
                                tools
                            } else {
                                tools + listOf<Pair<String, () -> Unit>>("Start over: ${current.title}" to {
                                    val start = links.mapIndexed { i, link ->
                                        Channel("catchup-$i-${current.start}-${channel.id}", "${channel.name}: ${current.title}", link, null, channel.logo, live = false)
                                    }
                                    playingAlternates = start.drop(1)
                                    playing = start.first()
                                })
                            }
                        },
                        onFlip = if (flipTick >= 0 && flip.previous != null) {
                            { flip.previous?.let { prev -> playingAlternates = emptyList(); playing = prev } }
                        } else {
                            null
                        },
                        onBack = { playing = null; playingAlternates = emptyList(); playingExtras = com.streamplus.tv.playback.PlayExtras() },
                        extras = playingExtras,
                        onPlayNext = { next ->
                            playingAlternates = next.alternates
                            playingExtras = next.extras
                            playing = next.channel
                        },
                        autoplayNext = state.settings.autoplayNext,
                        skipIntroSeconds = state.settings.skipIntroSeconds,
                        candidates = candidates,
                        onLinkResult = viewModel::reportLink,
                        resolve = viewModel::resolveStream,
                        autoFailover = state.settings.autoFailover,
                        autoRestart = state.settings.autoRestart,
                        stallSeconds = state.settings.stallSeconds,
                        pip = inPip,
                        guide = { at -> state.epg?.nowNext(channel, at) ?: (null to null) },
                        backgroundAudio = state.settings.backgroundAudio,
                        audioOutput = state.settings.audioOutput,
                        frameMatch = state.settings.frameMatch,
                        subtitleSize = state.settings.subtitleSize,
                        subtitleStyle = state.settings.subtitleStyle,
                        bufferSeconds = state.settings.bufferSeconds,
                        startPositionMs = remember(channel.url) { viewModel.resumePosition(channel.url) },
                        onProgress = { pos, dur ->
                            viewModel.saveProgress(channel, pos, dur)
                            // Counts as watched from 90 percent on, so credits don't keep it unwatched.
                            if (dur > 0 && pos * 10 >= dur * 9) playingExtras.watchedId?.let(viewModel::markWatched)
                        },
                        audioLanguage = state.settings.audioLanguage,
                        subtitleLanguage = state.settings.subtitleLanguage,
                    )
                } else if (showMulti && multiChannels.size >= 2) {
                    com.streamplus.tv.ui.MultiViewScreen(
                        channels = multiChannels,
                        resolve = viewModel::resolveStream,
                        onOpen = { chosen -> showMulti = false; playingAlternates = emptyList(); playing = chosen },
                        onBack = { showMulti = false },
                    )
                } else if (item != null) {
                    AddonDetailScreen(
                        item = item,
                        loadEpisodes = viewModel::episodesFor,
                        loadStreams = viewModel::streamsFor,
                        loadRatings = viewModel::ratingsFor,
                        inLibrary = state.library.any { it.id == item.id },
                        watched = state.watched,
                        onToggleLibrary = viewModel::toggleLibrary,
                        onSetWatched = viewModel::setWatched,
                        onPlay = { chosen, alternates, extras -> playingAlternates = alternates; playingExtras = extras; playing = chosen },
                        onBack = { detail = null },
                    )
                } else {
                    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

                    val playGame: (Game) -> Unit = { game ->
                        val found = state.matches[game.key].orEmpty()
                        val best = found.firstOrNull()
                        if (best != null) {
                            // Other matching channels become backups if this one drops.
                            playingAlternates = found.drop(1).map { it.channel }
                            playing = best.channel
                        } else {
                            // No channel found: say so and show the match instead of doing nothing.
                            Toast.makeText(this@MainActivity, "No channel found for this game. Opening the match centre.", Toast.LENGTH_SHORT).show()
                            matchGame = game
                        }
                    }
                    val openSettings = { screen = Screen.Settings }
                    val openMatch: (Game) -> Unit = { matchGame = it }

                    CompositionLocalProvider(
                        LocalOpenMatch provides openMatch,
                        LocalHideSpoilers provides state.settings.hideSpoilers,
                    ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Palette.Background)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(Palette.Gold.copy(alpha = 0.06f), Color.Transparent),
                                    radius = 1500f,
                                )
                            ),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(start = SidebarCollapsedWidth),
                        ) {
                            when (screen) {
                                Screen.Home -> HomeScreen(
                                    state = state,
                                    onPlay = { playingAlternates = emptyList(); playing = it },
                                    onPlayGame = playGame,
                                    onDismissHistory = viewModel::dismissHistory,
                                    onOpenGuide = { screen = Screen.LiveTv },
                                    onOpenTitle = openTitle,
                                    trailerFor = viewModel::trailerFor,
                                    trailerForItem = viewModel::trailerForItem,
                                    onOpenItem = { detail = it },
                                    logoFor = viewModel::logoFor,
                                    onRetryScores = viewModel::retryScores,
                                    onTrailerNote = viewModel::noteTrailer,
                                    onRefresh = viewModel::refreshAll,
                                    onOpenSettings = openSettings,
                                )
                                Screen.LiveTv -> LiveTvScreen(
                                    state = state,
                                    onPlay = { playing = it },
                                    onOpenSettings = openSettings,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onSettingsChange = viewModel::saveSettings,
                                    requirePin = requirePin,
                                    onRecord = { channel, p -> viewModel.scheduleRecording(channel, p.title, p.start, p.stop) },
                                    onPlayCatchup = { first, rest -> playingAlternates = rest; playing = first },
                                )
                                Screen.Search -> SearchScreen(
                                    state = state,
                                    onPlay = { playing = it },
                                    onPlayGame = playGame,
                                    onOpen = { screen = it },
                                )
                                Screen.Diagnostics -> com.streamplus.tv.ui.DiagnosticsScreen(
                                    state = state,
                                    onProbe = viewModel::probeChannels,
                                    onRetryScores = viewModel::retryScores,
                                    onRefresh = viewModel::refreshAll,
                                )
                                Screen.GuideFix -> com.streamplus.tv.ui.GuideFixScreen(
                                    state = state,
                                    onMap = viewModel::mapGuide,
                                    onBack = { screen = Screen.Settings },
                                )
                                Screen.Recordings -> RecordingsScreen(
                                    state = state,
                                    onCancel = viewModel::cancelRecording,
                                    onDelete = viewModel::deleteRecording,
                                )
                                Screen.Sports -> SportsScreen(
                                    state = state,
                                    onPlayGame = playGame,
                                    onLoadStandings = viewModel::loadStandings,
                                    onLoadHub = viewModel::loadHub,
                                    onOpenSettings = openSettings,
                                    onPlay = { playing = it },
                                )
                                Screen.Media -> CinemaScreen(
                                    state = state,
                                    trailerFor = viewModel::trailerFor,
                                    onOpenSettings = openSettings,
                                    onOpenTitle = openTitle,
                                    onOpenAddonItem = { detail = it },
                                    onLoadMore = viewModel::loadMoreRow,
                                    onGenre = viewModel::selectGenre,
                                )
                                Screen.Addons -> AddonsScreen(
                                    state = state,
                                    onOpen = { detail = it },
                                    onOpenSettings = openSettings,
                                    onLoadMore = viewModel::loadMoreRow,
                                    onGenre = viewModel::selectGenre,
                                )
                                Screen.Settings -> SettingsScreen(
                                    state = state,
                                    onSave = viewModel::saveSettings,
                                    onAddAddon = viewModel::addAddon,
                                    checkXtream = viewModel::xtreamStatus,
                                    onOpenRecordings = { screen = Screen.Recordings },
                                    onOpenDiagnostics = { screen = Screen.Diagnostics },
                                    onOpenGuideFix = { screen = Screen.GuideFix },
                                    onTraktConnect = viewModel::traktConnect,
                                    onTraktSync = viewModel::traktPull,
                                    onTraktDisconnect = viewModel::traktDisconnect,
                                    onAddProfile = viewModel::addProfile,
                                    onRenameProfile = viewModel::renameProfile,
                                    onDeleteProfile = { id -> var result: String? = null; requirePin { result = viewModel.deleteProfile(id) }; result },
                                    onSwitchProfile = { id -> requirePin { viewModel.switchProfile(id) } },
                                    onSetPin = viewModel::setPin,
                                )
                            }
                        }
                        if (matchGame == null) Sidebar(
                            selected = screen,
                            onSelect = { screen = it },
                            selectedRequester = sidebarFocus,
                            onFocusChange = {},
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                        matchGame?.let { game ->
                            MatchCentreScreen(
                                game = game,
                                state = state,
                                load = viewModel::matchDetail,
                                onPlay = { channel ->
                                    // The other channels showing this game become backups if this one drops.
                                    playingAlternates = state.matches[game.key].orEmpty()
                                        .map { it.channel }
                                        .filter { it.url != channel.url }
                                    matchGame = null
                                    playing = channel
                                },
                                onClose = { matchGame = null },
                                multiViewCount = multiChannels.size,
                                inMultiView = { c -> multiChannels.any { it.url == c.url } },
                                onAddToMultiView = { c -> multiChannels = (multiChannels + c).distinctBy { it.url } },
                                onStartMultiView = { matchGame = null; showMulti = true },
                                onClearMultiView = { multiChannels = emptyList() },
                                onToggleTeam = { team ->
                                    viewModel.toggleTeam(team)
                                    // Android 13 and later ask before showing reminders.
                                    if (android.os.Build.VERSION.SDK_INT >= 33 && !com.streamplus.tv.alerts.AlertScheduler.canNotify(this@MainActivity)) {
                                        askForNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}
