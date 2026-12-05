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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.data.AppSettings
import com.streamplus.tv.data.SettingsOptions
import com.streamplus.tv.iptv.StalkerAccount
import com.streamplus.tv.iptv.XtreamLogin
import com.streamplus.tv.iptv.XtreamStatus
import com.streamplus.tv.sports.League

@Composable
fun SettingsScreen(
    state: UiState,
    onSave: (AppSettings) -> Unit,
    onAddAddon: (String, (String) -> Unit) -> Unit,
    checkXtream: suspend (String) -> XtreamStatus? = { null },
    onOpenRecordings: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onSetPin: (String?) -> Unit = {},
    onOpenGuideFix: () -> Unit = {},
    onAddProfile: (String, Boolean) -> String? = { _, _ -> null },
    onRenameProfile: (String, String) -> String? = { _, _ -> null },
    onDeleteProfile: (String) -> String? = { null },
    onSwitchProfile: (String) -> Unit = {},
    onTraktConnect: () -> Unit = {},
    onTraktSync: () -> Unit = {},
    onTraktDisconnect: () -> Unit = {},
) {
    var profileName by remember { mutableStateOf("") }
    var profileMessage by remember { mutableStateOf<String?>(null) }
    // 0 none, 1 check current PIN to change, 2 check current PIN to remove, 3 choose, 4 repeat
    var pinStep by remember { mutableStateOf(0) }
    var firstPin by remember { mutableStateOf("") }
    var draft by remember(state.settings) { mutableStateOf(state.settings) }
    var teams by remember(state.settings) { mutableStateOf(state.settings.favoriteTeams.joinToString(", ")) }
    var saved by remember { mutableStateOf(false) }
    var newAddon by remember { mutableStateOf("") }
    var newPlaylist by remember { mutableStateOf("") }
    var newPortal by remember { mutableStateOf("") }
    var newMac by remember { mutableStateOf("") }
    var portalError by remember { mutableStateOf<String?>(null) }
    var newXtreamServer by remember { mutableStateOf("") }
    var newXtreamUser by remember { mutableStateOf("") }
    var newXtreamPass by remember { mutableStateOf("") }
    var xtreamError by remember { mutableStateOf<String?>(null) }
    var addonMessage by remember { mutableStateOf<String?>(null) }

    fun withTeams(d: AppSettings): AppSettings =
        d.copy(favoriteTeams = teams.split(',').map { it.trim() }.filter { it.isNotEmpty() })

    if (pinStep != 0) {
        val s = state.settings
        val check: (String) -> String? = { pin ->
            if (!com.streamplus.tv.parental.Parental.verify(pin, s.parentalSalt, s.parentalPinHash)) "Wrong PIN" else null
        }
        when (pinStep) {
            1 -> PinDialog("Enter your current PIN", onSubmit = { pin -> check(pin) ?: run { pinStep = 3; null } }, onCancel = { pinStep = 0 })
            2 -> PinDialog("Enter your PIN to remove it", onSubmit = { pin -> check(pin) ?: run { onSetPin(null); pinStep = 0; null } }, onCancel = { pinStep = 0 })
            3 -> PinDialog("Choose a PIN", onSubmit = { pin -> firstPin = pin; pinStep = 4; null }, onCancel = { pinStep = 0 })
            else -> PinDialog("Repeat the PIN", onSubmit = { pin ->
                if (pin == firstPin) { onSetPin(pin); firstPin = ""; pinStep = 0; null } else { pinStep = 3; "PINs did not match, try again" }
            }, onCancel = { pinStep = 0; firstPin = "" })
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "title") {
            Text("Settings", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }

        item(key = "pair") {
            PairCard(url = state.pairUrl, message = state.pairMessage)
        }

        item(key = "sources") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionTitle("Sources")
                SettingsField("M3U playlist URL", "https://example.com/playlist.m3u", draft.playlistUrl) {
                    draft = draft.copy(playlistUrl = it)
                }
                SettingsField("Guide (XMLTV) URL", "https://example.com/guide.xml", draft.epgUrl) {
                    draft = draft.copy(epgUrl = it)
                }
                SettingsField("TMDB API key", "For movies, series and trailers", draft.tmdbKey) {
                    draft = draft.copy(tmdbKey = it)
                }
                ToggleRow("Use TMDB (trending lists, trailers, title logos)", draft.useTmdb) { draft = draft.copy(useTmdb = it) }
            }
        }

        item(key = "sports") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionTitle("My sports")
                SettingsField("My teams", "Arsenal, Lakers, Chiefs", teams) { teams = it }
                Text("Leagues to follow", color = Palette.TextSecondary, fontSize = 14.sp)
                League.values().groupBy { it.group }.forEach { (group, inGroup) ->
                    Text(group, color = Palette.Gold, fontSize = 14.sp)
                    inGroup.chunked(4).forEach { rowLeagues ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowLeagues.forEach { league ->
                                val on = league.name in draft.leagues
                                Pill(
                                    label = league.label,
                                    primary = on,
                                    onClick = {
                                        draft = draft.copy(
                                            leagues = if (on) draft.leagues - league.name else draft.leagues + league.name,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "playlists") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("More playlists")
                Text(
                    "Channels from every playlist are combined. Repeats of the same stream are dropped.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                draft.extraPlaylists.forEach { url ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            url,
                            color = Palette.TextPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Pill("Remove", onClick = { onSave(withTeams(draft.copy(extraPlaylists = draft.extraPlaylists - url))) })
                    }
                }
                SettingsField("Add a playlist", "https://example.com/another.m3u", newPlaylist) { newPlaylist = it }
                Pill(
                    "Add playlist",
                    onClick = {
                        val url = newPlaylist.trim()
                        if (url.isNotEmpty() && url !in draft.extraPlaylists) {
                            onSave(withTeams(draft.copy(extraPlaylists = draft.extraPlaylists + url)))
                        }
                        newPlaylist = ""
                    },
                )
            }
        }

        item(key = "xtream") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Xtream logins")
                Text(
                    "For a server, username and password from your provider. Its live channels join the rest of your channels.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                draft.xtreamLogins.forEach { line ->
                    val account = XtreamLogin.parse(line)
                    val status by produceState<XtreamStatus?>(initialValue = null, line) { value = checkXtream(line) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (account != null) "${account.server}   ${account.user}   ••••••" else line,
                                color = Palette.TextPrimary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                status?.summary(System.currentTimeMillis()) ?: "Checking with the provider…",
                                color = if (status?.accepted == false) Palette.Live else Palette.TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                        Pill("Remove", onClick = { onSave(withTeams(draft.copy(xtreamLogins = draft.xtreamLogins - line))) })
                    }
                }
                SettingsField("Server", "http://server.example.com:8080", newXtreamServer) { newXtreamServer = it }
                SettingsField("Username", "Your username", newXtreamUser) { newXtreamUser = it }
                SettingsField("Password", "Your password", newXtreamPass) { newXtreamPass = it }
                xtreamError?.let { Text(it, color = Palette.Live, fontSize = 14.sp) }
                Pill(
                    "Add login",
                    onClick = {
                        val account = XtreamLogin.parse("${newXtreamServer.trim()} ${newXtreamUser.trim()} ${newXtreamPass.trim()}")
                        if (account == null) {
                            xtreamError = "Enter a server address, a username and a password, with no spaces in any of them."
                        } else {
                            xtreamError = null
                            val line = XtreamLogin.toLine(account)
                            if (line !in draft.xtreamLogins) {
                                onSave(withTeams(draft.copy(xtreamLogins = draft.xtreamLogins + line)))
                            }
                            newXtreamServer = ""
                            newXtreamUser = ""
                            newXtreamPass = ""
                        }
                    },
                )
            }
        }

        item(key = "stalker") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Stalker portals")
                Text(
                    "For a portal and MAC address your provider registered to you. Channels join the rest of your channels.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                draft.stalkerPortals.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            line,
                            color = Palette.TextPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Pill("Remove", onClick = { onSave(withTeams(draft.copy(stalkerPortals = draft.stalkerPortals - line))) })
                    }
                }
                SettingsField("Portal address", "http://portal.example.com/c/", newPortal) { newPortal = it }
                SettingsField("MAC address", "00:1A:79:12:34:56", newMac) { newMac = it }
                portalError?.let { Text(it, color = Palette.Live, fontSize = 14.sp) }
                Pill(
                    "Add portal",
                    onClick = {
                        val account = StalkerAccount.parse("${newPortal.trim()} ${newMac.trim()}")
                        if (account == null) {
                            portalError = "Enter a full web address and a MAC like 00:1A:79:12:34:56."
                        } else {
                            portalError = null
                            val line = account.toLine()
                            if (line !in draft.stalkerPortals) {
                                onSave(withTeams(draft.copy(stalkerPortals = draft.stalkerPortals + line)))
                            }
                            newPortal = ""
                            newMac = ""
                        }
                    },
                )
            }
        }

        item(key = "addons") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Addons")
                Text(
                    "Stremio-compatible addons. Paste a link here or send it from your phone.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                draft.addons.forEach { url ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            url,
                            color = Palette.TextPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Pill("Remove", onClick = { onSave(withTeams(draft.copy(addons = draft.addons - url))) })
                    }
                }
                SettingsField("Add an addon", "https://addon.example.com/manifest.json", newAddon) {
                    newAddon = it
                    addonMessage = null
                }
                Pill(
                    "Add addon",
                    onClick = {
                        if (newAddon.isBlank()) {
                            addonMessage = "Paste an addon link first"
                        } else {
                            addonMessage = "Checking…"
                            onSave(withTeams(draft))
                            onAddAddon(newAddon) { message ->
                                addonMessage = message
                                if (message.startsWith("Added")) newAddon = ""
                            }
                        }
                    },
                )
                addonMessage?.let { Text(it, color = Palette.Gold, fontSize = 15.sp) }
            }
        }

        item(key = "plugins") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Plugins")
                Text(
                    "Plugin support is coming soon. Links you send from your phone are saved for then.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                draft.plugins.forEach {
                    Text(it, color = Palette.TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        item(key = "options") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Playback")
                ToggleRow("Restart a stream by itself when it drops", draft.autoRestart) { draft = draft.copy(autoRestart = it) }
                ToggleRow("Play the next episode automatically", draft.autoplayNext) { draft = draft.copy(autoplayNext = it) }
                ChoiceRow("Skip intro button jumps", SettingsOptions.skipIntroSeconds, draft.skipIntroSeconds, { if (it == 0) "Off" else "$it s" }) { draft = draft.copy(skipIntroSeconds = it) }
                ToggleRow("Small picture-in-picture window when you press Home during live TV", draft.pictureInPicture) { draft = draft.copy(pictureInPicture = it) }
                ToggleRow("Keep the sound playing when you leave the app", draft.backgroundAudio) { draft = draft.copy(backgroundAudio = it) }
                ToggleRow("Switch to another link when a stream fails", draft.autoFailover) { draft = draft.copy(autoFailover = it) }
                ToggleRow("Check backup links first and skip dead ones (can use a connection slot on strict providers)", draft.probeFirst) { draft = draft.copy(probeFirst = it) }
                ChoiceRow("Give up on a stalled stream after", SettingsOptions.stallSeconds, draft.stallSeconds, { "$it s" }) { draft = draft.copy(stallSeconds = it) }
                ChoiceRow("Buffer ahead", SettingsOptions.bufferSeconds, draft.bufferSeconds, { "$it s" }) { draft = draft.copy(bufferSeconds = it) }

                ChoiceRow("Preferred audio language", SettingsOptions.audioLanguages, draft.audioLanguage, { SettingsOptions.languageName(it) }) { draft = draft.copy(audioLanguage = it) }
                ChoiceRow("Subtitles", SettingsOptions.subtitleLanguages, draft.subtitleLanguage, { SettingsOptions.languageName(it) }) { draft = draft.copy(subtitleLanguage = it) }

                ChoiceRow("Audio output", com.streamplus.tv.playback.PlaybackQuality.audioOutputs, draft.audioOutput, { com.streamplus.tv.playback.PlaybackQuality.audioLabel(it) }) { draft = draft.copy(audioOutput = it) }
                ChoiceRow("Match the TV's frame rate", com.streamplus.tv.playback.PlaybackQuality.frameModes, draft.frameMatch, { com.streamplus.tv.playback.PlaybackQuality.frameLabel(it) }) { draft = draft.copy(frameMatch = it) }
                ChoiceRow("Subtitle size", com.streamplus.tv.playback.PlaybackQuality.subtitleSizes, draft.subtitleSize, { com.streamplus.tv.playback.PlaybackQuality.sizeLabel(it) }) { draft = draft.copy(subtitleSize = it) }
                ChoiceRow("Subtitle style", com.streamplus.tv.playback.PlaybackQuality.subtitleStyles, draft.subtitleStyle, { com.streamplus.tv.playback.PlaybackQuality.styleLabel(it) }) { draft = draft.copy(subtitleStyle = it) }

                SectionTitle("Catalogue cards")
                ChoiceRow("Card size", com.streamplus.tv.data.CardStyles.sizes, draft.cardSize, { com.streamplus.tv.data.CardStyles.sizeLabel(it) }) { draft = draft.copy(cardSize = it) }
                ChoiceRow("Card shape", com.streamplus.tv.data.CardStyles.shapes, draft.cardShape, { com.streamplus.tv.data.CardStyles.shapeLabel(it) }) { draft = draft.copy(cardShape = it) }
                ToggleRow("Show titles under cards", draft.cardTitles) { draft = draft.copy(cardTitles = it) }

                SectionTitle("Home screen")
                ToggleRow("Show the Live and upcoming row", draft.showLiveRow) { draft = draft.copy(showLiveRow = it) }
                ToggleRow("Show Sports on your channels", draft.showOnYourChannels) { draft = draft.copy(showOnYourChannels = it) }
                ToggleRow("Play a trailer behind the spotlight", draft.spotlightTrailers) { draft = draft.copy(spotlightTrailers = it) }
                ToggleRow("Play the trailer with sound", draft.trailerSound) { draft = draft.copy(trailerSound = it) }
                ToggleRow("Reduce motion (no zoom, fades or trailers)", draft.reduceMotion) { draft = draft.copy(reduceMotion = it) }

                SectionTitle("Sports options")
                ToggleRow("Hide scores on cards (no spoilers)", draft.hideSpoilers) { draft = draft.copy(hideSpoilers = it) }
                ToggleRow("Home shows only my teams' games", draft.homeMyTeamsOnly) { draft = draft.copy(homeMyTeamsOnly = it) }
                ToggleRow("Remind me before my teams kick off", draft.kickoffAlerts) { draft = draft.copy(kickoffAlerts = it) }
                ChoiceRow("Remind me", SettingsOptions.alertLeadMinutes, draft.alertLeadMinutes, { "$it min before" }) { draft = draft.copy(alertLeadMinutes = it) }

                SettingsField("MDBList key (optional, shows IMDb and Rotten Tomatoes scores)", "Your mdblist.com API key", draft.mdblistKey) { draft = draft.copy(mdblistKey = it) }

                SectionTitle("Parental controls")
                if (state.settings.parentalPinHash.isEmpty()) {
                    Text("Set a PIN, then lock categories or channels from Live TV or the player options.", color = Palette.TextSecondary, fontSize = 14.sp)
                    Pill("Set PIN", onClick = { pinStep = 3 })
                } else {
                    Text("PIN is on. Locked: ${state.settings.lockedGroups.size} categories, ${state.settings.lockedChannels.size} channels.", color = Palette.TextSecondary, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pill("Change PIN", onClick = { pinStep = 1 })
                        Pill("Remove PIN and locks", onClick = { pinStep = 2 })
                    }
                }
                val hiddenN = com.streamplus.tv.iptv.ChannelOverrides.hiddenCount(state.settings.channelOverrides)
                val renamedN = com.streamplus.tv.iptv.ChannelOverrides.renamedCount(state.settings.channelOverrides)
                if (hiddenN > 0 || renamedN > 0) {
                    Text("Your channel changes: $hiddenN hidden, $renamedN renamed.", color = Palette.TextSecondary, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (hiddenN > 0) Pill("Show hidden channels", onClick = { onSave(state.settings.copy(channelOverrides = com.streamplus.tv.iptv.ChannelOverrides.clearHidden(state.settings.channelOverrides))) })
                        if (renamedN > 0) Pill("Reset names", onClick = { onSave(state.settings.copy(channelOverrides = com.streamplus.tv.iptv.ChannelOverrides.clearNames(state.settings.channelOverrides))) })
                    }
                }

                SectionTitle("Profiles")
                Text("Each profile has its own playlists, favourites, library and history. Switching saves the one you're on.", color = Palette.TextSecondary, fontSize = 14.sp)
                state.profiles.forEach { profile ->
                    val active = profile.id == state.activeProfile
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (active) "${profile.name}  (in use)" else profile.name, color = Palette.TextPrimary, fontSize = 17.sp, modifier = Modifier.padding(top = 10.dp))
                        if (!active) Pill("Switch", onClick = { onSwitchProfile(profile.id) })
                        Pill("Rename to the name below", onClick = { profileMessage = onRenameProfile(profile.id, profileName) })
                        if (!active) Pill("Delete", onClick = { profileMessage = onDeleteProfile(profile.id) })
                    }
                }
                SettingsField("Profile name", "For example Kids", profileName) { profileName = it }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill("Add as a copy of this setup", onClick = { profileMessage = onAddProfile(profileName, true); if (profileMessage == null) profileName = "" })
                    Pill("Add an empty profile", onClick = { profileMessage = onAddProfile(profileName, false); if (profileMessage == null) profileName = "" })
                }
                profileMessage?.let { Text(it, color = Palette.Live, fontSize = 14.sp) }

                SectionTitle("Trakt")
                Text("Keeps your watched list in step with trakt.tv. Make your own app at trakt.tv/oauth/applications (redirect address urn:ietf:wg:oauth:2.0:oob), then paste its client ID and secret here. They stay on this TV and in your backup file.", color = Palette.TextSecondary, fontSize = 14.sp)
                SettingsField("Trakt client ID", "Paste the client ID", draft.traktClientId) { draft = draft.copy(traktClientId = it) }
                SettingsField("Trakt client secret", "Paste the client secret", draft.traktClientSecret) { draft = draft.copy(traktClientSecret = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.settings.traktAccess.isBlank()) {
                        Pill("Connect to Trakt", onClick = { onSave(withTeams(draft)); onTraktConnect() })
                    } else {
                        Pill("Sync now", onClick = onTraktSync)
                        Pill("Disconnect", onClick = onTraktDisconnect)
                    }
                }
                if (state.traktStatus.isNotBlank()) Text(state.traktStatus, color = Palette.Gold, fontSize = 15.sp)

                SectionTitle("Backup and restore")
                Text("Scan the QR code at the top of Settings with your phone. The page it opens has Download backup and Restore buttons, so your setup can move to a new TV. The file holds your playlist logins, so keep it private.", color = Palette.TextSecondary, fontSize = 14.sp)

                SectionTitle("Recordings")
                Pill("Open recordings", onClick = onOpenRecordings)

                SectionTitle("Guide quality")
                val guide = state.epg
                if (guide == null) {
                    Text("Add a guide (XMLTV) link above to see which channels have listings.", color = Palette.TextSecondary, fontSize = 14.sp)
                } else {
                    val live = state.channels.filter { it.live }
                    val missing = live.count { guide.idFor(it) == null }
                    Text("${live.size - missing} of ${live.size} live channels have guide data.", color = Palette.TextSecondary, fontSize = 14.sp)
                }
                Pill("Fix guide matches", onClick = onOpenGuideFix)

                SectionTitle("Troubleshooting")
                Pill("Open diagnostics", onClick = onOpenDiagnostics)

                SectionTitle("Playlists")
                ChoiceRow("Refresh playlists every", SettingsOptions.refreshHours, draft.refreshHours, { if (it == 0) "Off" else "$it h" }) { draft = draft.copy(refreshHours = it) }
                ToggleRow("Hide channels that recently failed", draft.hideDeadChannels) { draft = draft.copy(hideDeadChannels = it) }
                ToggleRow("Tidy channel names and fill in missing logos", draft.tidyNames) { draft = draft.copy(tidyNames = it) }
                ToggleRow("Group the guide by theme (Sports, News, Movies...)", draft.smartGroups) { draft = draft.copy(smartGroups = it) }
                ToggleRow("Show duplicate channels once (best link first)", draft.mergeDuplicates) { draft = draft.copy(mergeDuplicates = it) }
            }
        }

        item(key = "save") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.height(4.dp))
                Pill(
                    "Save changes",
                    primary = true,
                    onClick = {
                        onSave(withTeams(draft))
                        saved = true
                    },
                )
                if (saved) Text("Saved", color = Palette.Gold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
internal fun SettingsField(label: String, hint: String, value: String, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Palette.TextSecondary, fontSize = 14.sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Palette.SurfaceHigh)
                .border(if (focused) 2.dp else 1.dp, if (focused) Palette.Gold else Palette.Border, shape)
                .onFocusChanged { focused = it.hasFocus }
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            if (value.isEmpty()) {
                Text(hint, color = Palette.TextSecondary, fontSize = 16.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Palette.TextPrimary, fontSize = 16.sp),
                cursorBrush = SolidColor(Palette.Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Palette.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Pill(if (on) "On" else "Off", primary = on, onClick = { onChange(!on) })
    }
}

@Composable
internal fun <T> ChoiceRow(label: String, options: List<T>, selected: T, text: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Palette.TextPrimary, fontSize = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEach { option ->
                Pill(text(option), primary = option == selected, onClick = { onSelect(option) })
            }
        }
    }
}
