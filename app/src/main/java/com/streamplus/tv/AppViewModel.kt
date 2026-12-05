package com.streamplus.tv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.MdbList
import com.streamplus.tv.history.HistoryEntry
import com.streamplus.tv.history.WatchHistory
import com.streamplus.tv.addons.AddonManifest
import com.streamplus.tv.addons.AddonRow
import com.streamplus.tv.addons.AddonUrls
import com.streamplus.tv.addons.Episode
import com.streamplus.tv.addons.StreamResult
import com.streamplus.tv.addons.StremioClient
import com.streamplus.tv.data.AppSettings
import com.streamplus.tv.data.SettingsStore
import com.streamplus.tv.epg.EpgIndex
import com.streamplus.tv.epg.XmltvParser
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.CatchupInfo
import com.streamplus.tv.iptv.ChannelLinks
import com.streamplus.tv.iptv.ChannelSafety
import com.streamplus.tv.iptv.M3uParser
import com.streamplus.tv.iptv.Playlists
import com.streamplus.tv.iptv.StalkerAccount
import com.streamplus.tv.iptv.XtreamLogin
import com.streamplus.tv.iptv.XtreamStatus
import com.streamplus.tv.iptv.StalkerLink
import com.streamplus.tv.iptv.StalkerClient
import com.streamplus.tv.iptv.StreamHealth
import com.streamplus.tv.iptv.Xtream
import com.streamplus.tv.media.Title
import com.streamplus.tv.pairing.PairingServer
import fi.iki.elonen.NanoHTTPD
import com.streamplus.tv.media.TmdbClient
import com.streamplus.tv.sports.EspnClient
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.Match
import com.streamplus.tv.sports.MatchDetail
import com.streamplus.tv.sports.SportsIntel
import com.streamplus.tv.sports.StandingsGroup
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.streamplus.tv.recording.RecStatus
import com.streamplus.tv.recording.Recorder
import com.streamplus.tv.recording.Recording
import com.streamplus.tv.recording.RecordingPlan
import com.streamplus.tv.recording.RecordingStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import java.io.File
import okhttp3.OkHttpClient
import okhttp3.Request

data class UiState(
    val settings: AppSettings = AppSettings(),
    val channels: List<Channel> = emptyList(),
    val games: List<Game> = emptyList(),
    val hubGames: List<Game> = emptyList(),
    val catchup: Map<String, CatchupInfo> = emptyMap(),
    val recordings: List<Recording> = emptyList(),
    val hubLoading: Boolean = false,
    /** Set when no competition could be loaded at all, so the screens can say so and offer a retry. */
    val scoresError: String? = null,
    val epg: EpgIndex? = null,
    val matches: Map<String, List<Match>> = emptyMap(),
    val standings: Map<League, List<StandingsGroup>> = emptyMap(),
    val standingsLoading: Boolean = false,
    val trendingMovies: List<Title> = emptyList(),
    val trendingSeries: List<Title> = emptyList(),
    val popularMovies: List<Title> = emptyList(),
    val popularSeries: List<Title> = emptyList(),
    val message: String? = null,
    val cinemaMessage: String? = null,
    val pairUrl: String? = null,
    val history: List<HistoryEntry> = emptyList(),
    val pairMessage: String? = null,
    val addonRows: List<AddonRow> = emptyList(),
    val addonsLoading: Boolean = false,
    val addonStatus: String? = null,
    val library: List<com.streamplus.tv.library.LibraryItem> = emptyList(),
    val watched: Set<String> = emptySet(),
    val vpn: Boolean = false,
    val trailerNote: String? = null,
    val probeResults: List<com.streamplus.tv.iptv.ProbeResult> = emptyList(),
    val probing: Boolean = false,
    val recommendations: List<com.streamplus.tv.recommend.RecRow> = emptyList(),
    val traktStatus: String = "",
    val profiles: List<com.streamplus.tv.profiles.Profile> = emptyList(),
    val activeProfile: String = "",
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val http = OkHttpClient()
    private val direct = com.streamplus.tv.net.DirectNetwork(app)
    /** A background task that fails is written to the crash log instead of closing the app. */
    private val guard = CoroutineExceptionHandler { _, error -> com.streamplus.tv.net.CrashLog.record(error, "background task") }
    private val playlistCache = com.streamplus.tv.iptv.PlaylistCache(java.io.File(app.cacheDir, "playlists"))
    private val espn = EspnClient(http) { direct.client(http) }
    private val trailerCache = ConcurrentHashMap<String, String>()
    private val alertScheduler = com.streamplus.tv.alerts.AlertScheduler(app)
    private val logoCache = ConcurrentHashMap<String, String>()
    private val matchCache = ConcurrentHashMap<String, MatchDetail>()
    private var streamHealth = StreamHealth().also { health ->
        runCatching {
            health.restore(app.getSharedPreferences(HEALTH_PREFS, 0).getString(HEALTH_KEY, "").orEmpty())
        }
    }
    private val stalker = StalkerClient(http)
    private val initialLibrary = com.streamplus.tv.library.Library.decode(
        app.getSharedPreferences(LIBRARY_PREFS, 0).getString(LIBRARY_KEY, "").orEmpty(),
    )
    private val recorder = Recorder(http)
    private val recordingStore = RecordingStore(app)
    private val recordingJobs = ConcurrentHashMap<String, Job>()
    private val appContext = app

    private val _state = MutableStateFlow(
        UiState(
            settings = store.load(),
            library = initialLibrary.list,
            watched = initialLibrary.watched.toSet(),
            history = WatchHistory.decode(app.getSharedPreferences(HISTORY_PREFS, 0).getString(HISTORY_KEY, "").orEmpty()),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var server: PairingServer? = null
    private var manifests: List<AddonManifest> = emptyList()

    private fun startPairing() {
        viewModelScope.launch(Dispatchers.IO + guard) {
            val ip = PairingServer.localIp() ?: return@launch
            for (port in 8765..8768) {
                val candidate = PairingServer(
                    port = port,
                    currentSettings = { _state.value.settings },
                    onUpdate = { updated ->
                        viewModelScope.launch(guard) {
                            saveSettings(updated)
                            _state.update { it.copy(pairMessage = "Updated from your phone") }
                        }
                    },
                    exportBackup = ::exportBackup,
                    onRestore = ::importBackup,
                )
                val started = runCatching { candidate.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }.isSuccess
                if (started) {
                    server = candidate
                    _state.update { it.copy(pairUrl = "http://$ip:$port/?k=${candidate.token}") }
                    return@launch
                }
            }
        }
    }

    private val profilePrefs get() = appContext.getSharedPreferences("profiles", 0)

    private fun activeProfileId(): String = profilePrefs.getString("active", com.streamplus.tv.profiles.Profiles.DEFAULT_ID).orEmpty()

    private fun storedProfiles(): List<com.streamplus.tv.profiles.Profile> =
        com.streamplus.tv.profiles.Profiles.ensure(
            com.streamplus.tv.profiles.Profiles.parse(profilePrefs.getString("list", "").orEmpty().lines().filter { it.isNotBlank() }),
        )

    private fun refreshProfileState() {
        val list = storedProfiles()
        val active = activeProfileId().takeIf { id -> list.any { it.id == id } } ?: list.first().id
        _state.update { it.copy(profiles = list, activeProfile = active) }
    }

    init { refreshProfileState() }

    private fun liveSnapshot(): String = com.streamplus.tv.backup.Backup.encode(
        com.streamplus.tv.backup.Backup.PROFILE_SECTIONS.associateWith { appContext.getSharedPreferences(it, 0).all },
        System.currentTimeMillis(),
    )

    private fun saveProfileSnapshot(id: String) {
        profilePrefs.edit().putString("snap_$id", liveSnapshot()).putString("list", com.streamplus.tv.profiles.Profiles.encode(storedProfiles()).joinToString("\n")).commit()
    }

    /** Adds a profile. With [copyCurrent] it starts as a copy of what is on screen now, otherwise it starts empty. */
    fun addProfile(name: String, copyCurrent: Boolean): String? {
        val list = com.streamplus.tv.profiles.Profiles.add(storedProfiles(), name)
            ?: return "Pick a name that isn't used, up to ${com.streamplus.tv.profiles.Profiles.MAX} profiles"
        val created = list.last()
        val edit = profilePrefs.edit().putString("list", com.streamplus.tv.profiles.Profiles.encode(list).joinToString("\n"))
        if (copyCurrent) edit.putString("snap_${created.id}", liveSnapshot())
        edit.commit()
        refreshProfileState()
        return null
    }

    fun renameProfile(id: String, name: String): String? {
        val list = com.streamplus.tv.profiles.Profiles.rename(storedProfiles(), id, name) ?: return "Pick a name that isn't used"
        profilePrefs.edit().putString("list", com.streamplus.tv.profiles.Profiles.encode(list).joinToString("\n")).commit()
        refreshProfileState()
        return null
    }

    fun deleteProfile(id: String): String? {
        val list = com.streamplus.tv.profiles.Profiles.remove(storedProfiles(), id, _state.value.activeProfile)
            ?: return "You can't delete the profile you're using, or the only one"
        profilePrefs.edit().putString("list", com.streamplus.tv.profiles.Profiles.encode(list).joinToString("\n")).remove("snap_$id").commit()
        refreshProfileState()
        return null
    }

    /** Saves what is on screen into the current profile, then loads the other one. */
    fun switchProfile(id: String) {
        val list = storedProfiles()
        val active = _state.value.activeProfile
        val target = list.firstOrNull { it.id == id } ?: return
        if (id == active) return
        val snapshot = profilePrefs.getString("snap_$id", null)
        val decoded = snapshot?.let { com.streamplus.tv.backup.Backup.decode(it) }
        if (snapshot != null && decoded?.first == null) {
            _state.update { it.copy(message = "That profile's saved data couldn't be read") }
            return
        }
        profilePrefs.edit().putString("snap_$active", liveSnapshot())
            .putString("list", com.streamplus.tv.profiles.Profiles.encode(list).joinToString("\n")).commit()
        if (decoded?.first != null) applySections(decoded.first!!.sections) else com.streamplus.tv.backup.Backup.PROFILE_SECTIONS.forEach { appContext.getSharedPreferences(it, 0).edit().clear().commit() }
        profilePrefs.edit().putString("active", id).commit()
        reloadAfterRestore("Switched to ${target.name}")
        refreshProfileState()
    }

    private fun exportBackup(): String {
        // Keep the saved copy of the profile in use current, so the backup holds every profile as it is now.
        saveProfileSnapshot(_state.value.activeProfile.ifEmpty { com.streamplus.tv.profiles.Profiles.DEFAULT_ID })
        val sections = com.streamplus.tv.backup.Backup.SECTIONS.associateWith { name ->
            appContext.getSharedPreferences(name, 0).all
        }
        return com.streamplus.tv.backup.Backup.encode(sections, System.currentTimeMillis())
    }

    /** Returns an error message, or null when the backup was put back. Nothing is touched when the file is bad. */
    private fun importBackup(text: String): String? {
        val (restored, error) = com.streamplus.tv.backup.Backup.decode(text)
        if (restored == null) return error ?: "That backup couldn't be read."
        applySections(restored.sections)
        reloadAfterRestore("Backup restored from your phone")
        refreshProfileState()
        return null
    }

    private fun applySections(sections: Map<String, Map<String, Any>>) {
        for ((name, values) in sections) {
            val edit = appContext.getSharedPreferences(name, 0).edit().clear()
            for ((key, value) in values) {
                @Suppress("UNCHECKED_CAST")
                when (value) {
                    is String -> edit.putString(key, value)
                    is Boolean -> edit.putBoolean(key, value)
                    is Int -> edit.putInt(key, value)
                    is Long -> edit.putLong(key, value)
                    is Float -> edit.putFloat(key, value)
                    is Set<*> -> edit.putStringSet(key, value as Set<String>)
                }
            }
            edit.commit()
        }
    }

    /** Re-reads everything saved and loads fresh data, so nothing from the previous setup stays on screen. */
    private fun reloadAfterRestore(message: String) {
        lastMerged = emptyList()
        val lib = com.streamplus.tv.library.Library.decode(
            appContext.getSharedPreferences(LIBRARY_PREFS, 0).getString(LIBRARY_KEY, "").orEmpty(),
        )
        _state.update {
            it.copy(
                settings = store.load(),
                library = lib.list,
                watched = lib.watched.toSet(),
                history = WatchHistory.decode(appContext.getSharedPreferences(HISTORY_PREFS, 0).getString(HISTORY_KEY, "").orEmpty()),
                pairMessage = message,
                channels = emptyList(),
                epg = null,
                matches = emptyMap(),
            )
        }
        viewModelScope.launch(guard) { refreshAll() }
    }

    override fun onCleared() {
        server?.stop()
        networkWatcher.stop()
    }

    private var networkJob: Job? = null
    private val networkWatcher = com.streamplus.tv.net.NetworkWatcher(app) { vpn -> onNetworkChanged(vpn) }

    /** The stream memory is kept per network type, because what works direct often fails over a VPN. */
    private fun healthKey(vpn: Boolean) = if (vpn) HEALTH_KEY + "_vpn" else HEALTH_KEY

    private fun onNetworkChanged(vpn: Boolean) {
        networkJob?.cancel()
        networkJob = viewModelScope.launch(guard) {
            delay(3_000) // the connection often flaps for a moment while a VPN connects
            val previous = _state.value.vpn
            if (vpn != previous) {
                val prefs = appContext.getSharedPreferences(HEALTH_PREFS, 0)
                prefs.edit().putString(healthKey(previous), streamHealth.export()).apply()
                streamHealth = StreamHealth().also { runCatching { it.restore(prefs.getString(healthKey(vpn), "").orEmpty()) } }
                _state.update { it.copy(vpn = vpn) }
            }
            refreshAll()
            loadHub(force = true)
        }
    }

    init {
        _state.update { it.copy(vpn = networkWatcher.isVpn()) }
        if (_state.value.vpn) {
            streamHealth = StreamHealth().also {
                runCatching { it.restore(appContext.getSharedPreferences(HEALTH_PREFS, 0).getString(healthKey(true), "").orEmpty()) }
            }
        }
        networkWatcher.start()
        startPairing()
        refreshAll()
        // Reminders need a week of fixtures, which the Sports screen would otherwise only load when opened.
        _state.value.settings.let { if (it.favoriteTeams.isNotEmpty() && it.kickoffAlerts) loadHub() }
        _state.update { it.copy(recordings = RecordingPlan.afterRestart(recordingStore.load())) }
        viewModelScope.launch(guard) {
            while (true) {
                recordingTick()
                delay(10_000)
            }
        }
        viewModelScope.launch(guard) {
            while (true) {
                delay(60_000)
                loadGames()
            }
        }
    }

    fun refreshAll() {
        loadGames()
        loadChannels()
        loadEpg()
        loadCinema()
        refreshRecommendations()
        loadAddons()
        if (_state.value.settings.traktAccess.isNotBlank()) traktPull()
    }

    private var lastMerged: List<Channel> = emptyList()

    private fun presentChannels(merged: List<Channel>, settings: AppSettings, now: Long): List<Channel> {
        // Tidying is cosmetic, so if it ever fails the plain list is shown instead of closing the app.
        return runCatching {
            val alive = if (settings.hideDeadChannels) ChannelSafety.hideDead(merged, streamHealth, now) else merged
            val base = if (settings.tidyNames) com.streamplus.tv.iptv.ChannelNames.tidy(alive) else alive
            com.streamplus.tv.iptv.ChannelOverrides.apply(base, settings.channelOverrides)
        }.getOrElse { com.streamplus.tv.net.CrashLog.record(it, "channel list"); merged }
    }

    fun renameChannel(channel: Channel, name: String?) {
        val s = _state.value.settings
        saveSettings(s.copy(channelOverrides = com.streamplus.tv.iptv.ChannelOverrides.rename(s.channelOverrides, channel.url, name)))
    }

    fun hideChannel(channel: Channel) {
        val s = _state.value.settings
        saveSettings(s.copy(channelOverrides = com.streamplus.tv.iptv.ChannelOverrides.setHidden(s.channelOverrides, channel.url, true)))
    }

    fun toggleLockChannel(channel: Channel) {
        val s = _state.value.settings
        saveSettings(s.copy(lockedChannels = com.streamplus.tv.parental.Parental.toggle(s.lockedChannels, com.streamplus.tv.iptv.ChannelKey.of(channel.url))))
    }

    fun toggleLockGroup(group: String) {
        val s = _state.value.settings
        saveSettings(s.copy(lockedGroups = com.streamplus.tv.parental.Parental.toggle(s.lockedGroups, group)))
    }

    fun setPin(pin: String?) {
        val s = _state.value.settings
        if (pin == null) {
            saveSettings(s.copy(parentalPinHash = "", parentalSalt = "", lockedGroups = emptyList(), lockedChannels = emptyList()))
        } else {
            val salt = com.streamplus.tv.parental.Parental.newSalt()
            saveSettings(s.copy(parentalSalt = salt, parentalPinHash = com.streamplus.tv.parental.Parental.hash(pin, salt)))
        }
    }

    fun saveSettings(new: AppSettings) {
        val old = _state.value.settings
        store.save(new)
        _state.update { it.copy(settings = new) }
        if (new.guideMap != old.guideMap) {
            _state.value.epg?.manual = com.streamplus.tv.iptv.GuideMatch.parse(new.guideMap)
            recomputeMatches()
        }
        if ((new.channelOverrides != old.channelOverrides || new.tidyNames != old.tidyNames) && lastMerged.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.Default + guard) {
                val shown = presentChannels(lastMerged, new, System.currentTimeMillis())
                _state.update { it.copy(channels = shown) }
                recomputeMatches()
            }
        }
        if (new.leagues != old.leagues) loadGames()
        if (Playlists.urls(new.playlistUrl, new.extraPlaylists, new.xtreamLogins) !=
            Playlists.urls(old.playlistUrl, old.extraPlaylists, old.xtreamLogins) ||
            new.stalkerPortals != old.stalkerPortals
        ) loadChannels()
        if (new.hideDeadChannels != old.hideDeadChannels) loadChannels()
        if (new.refreshHours != old.refreshHours) scheduleRefresh()
        if (new.epgUrl != old.epgUrl) loadEpg()
        if (new.tmdbActive != old.tmdbActive) { loadCinema(); refreshRecommendations() }
        if (new.addons != old.addons) loadAddons()
        if (new.favoriteTeams != old.favoriteTeams || new.kickoffAlerts != old.kickoffAlerts ||
            new.alertLeadMinutes != old.alertLeadMinutes
        ) {
            if (new.favoriteTeams.isNotEmpty() && new.kickoffAlerts) loadHub()
            syncAlerts()
        }
    }

    /** Follows the team if it isn't followed, or stops following it. */
    fun toggleTeam(team: String) {
        val s = _state.value.settings
        val followed = s.favoriteTeams.any { it.equals(team, ignoreCase = true) }
        saveSettings(
            s.copy(
                favoriteTeams = if (followed) s.favoriteTeams.filterNot { it.equals(team, ignoreCase = true) } else s.favoriteTeams + team,
            ),
        )
    }

    /** Sets a reminder for every upcoming game of a followed team, and clears ones no longer wanted. */
    private fun syncAlerts() {
        viewModelScope.launch(Dispatchers.Default + guard) {
            val s = _state.value
            val plan = if (s.settings.kickoffAlerts) {
                com.streamplus.tv.alerts.KickoffAlerts.plan(
                    games = s.games + s.hubGames,
                    followed = s.settings.favoriteTeams,
                    now = System.currentTimeMillis(),
                    leadMinutes = s.settings.alertLeadMinutes,
                )
            } else {
                emptyList()
            }
            runCatching { alertScheduler.sync(plan) }
        }
    }

    private var hubLoadedAt = 0L

    /** Loads the next week of fixtures for every competition, for the Sports hub. */
    fun loadHub(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (_state.value.hubLoading || (!force && now - hubLoadedAt < 2 * 60_000L)) return
        hubLoadedAt = now
        viewModelScope.launch(guard) {
            _state.update { it.copy(hubLoading = true) }
            val gate = kotlinx.coroutines.sync.Semaphore(8)
            val results = coroutineScope {
                League.values().map { league ->
                    async { gate.withPermit { runCatching { espn.scoreboard(league, days = 7) } } }
                }.awaitAll()
            }
            val games = results.flatMap { it.getOrDefault(emptyList()) }
            val allFailed = results.isNotEmpty() && results.all { it.isFailure }
            _state.update {
                it.copy(
                    hubGames = if (allFailed) it.hubGames else games.distinctBy { g -> g.key },
                    hubLoading = false,
                    scoresError = if (allFailed) {
                        "Couldn't load scores (${results.firstNotNullOfOrNull { r -> r.exceptionOrNull() }?.message ?: "no connection"})."
                    } else {
                        it.scoresError
                    },
                )
            }
            recomputeMatches()
            syncAlerts()
        }
    }

    fun loadStandings(league: League) {
        if (_state.value.standings.containsKey(league)) return
        viewModelScope.launch(guard) {
            _state.update { it.copy(standingsLoading = true) }
            val result = runCatching { espn.standings(league) }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    standings = if (result.isNotEmpty()) it.standings + (league to result) else it.standings,
                    standingsLoading = false,
                )
            }
        }
    }

    /** Finished games are cached; live and upcoming ones are fetched fresh each time. */
    suspend fun matchDetail(game: Game): MatchDetail? {
        if (game.state == "post") matchCache[game.key]?.let { return it }
        val result = runCatching { espn.matchDetail(game) }.getOrNull() ?: return null
        if (game.state == "post" && !result.isEmpty) matchCache[game.key] = result
        return result
    }

    /** The best trailer for [title] that isn't in [skip] (videos that already failed to play). */
    suspend fun trailerFor(title: Title, skip: Set<String> = emptySet()): String? {
        val cacheKey = "${title.isTv}-${title.id}"
        val cached = trailerCache[cacheKey]
        val keys = if (cached != null) {
            cached.split(',').filter { it.isNotEmpty() }
        } else {
            val key = _state.value.settings.tmdbActive
            if (key.isBlank()) {
                noteTrailer("No TMDB key active, so there is nothing to look up")
                return null
            }
            val result = runCatching { TmdbClient(http, key).trailerKeys(title) }
            if (result.isSuccess) trailerCache[cacheKey] = result.getOrDefault(emptyList()).joinToString(",")
            result.exceptionOrNull()?.let { noteTrailer("TMDB request failed for ${title.name}: ${it.message ?: it.javaClass.simpleName}") }
            result.getOrDefault(emptyList())
        }
        val next = keys.firstOrNull { it !in skip }
        if (next == null && keys.isEmpty() && cached != null) noteTrailer("TMDB lists no trailer for ${title.name}")
        if (next == null && keys.isNotEmpty()) noteTrailer("Every trailer for ${title.name} was refused by YouTube (${keys.size} tried)")
        if (next != null) noteTrailer("Found a trailer for ${title.name}, waiting for YouTube to play it")
        return next
    }

    /**
     * The best trailer for an item from an imported catalogue: the addon's own list first,
     * then TMDB when the item has an IMDb number and a TMDB key is active.
     */
    suspend fun trailerForItem(item: com.streamplus.tv.addons.AddonItem, skip: Set<String> = emptySet()): String? {
        val cacheKey = "addon-${item.addonBase}-${item.id}"
        val cached = trailerCache[cacheKey]
        val keys = if (cached != null) {
            cached.split(',').filter { it.isNotEmpty() }
        } else {
            val own = runCatching { StremioClient(http).trailerKeys(item) }.getOrDefault(emptyList())
            val found = own.ifEmpty { tmdbTrailersFor(item) }
            trailerCache[cacheKey] = found.joinToString(",")
            found
        }
        val next = keys.firstOrNull { it !in skip }
        when {
            next != null -> noteTrailer("Found a trailer for ${item.name} from your catalogue, waiting for YouTube to play it")
            keys.isEmpty() -> noteTrailer("No trailer listed for ${item.name} by its addon or TMDB")
            else -> noteTrailer("Every trailer for ${item.name} was refused by YouTube (${keys.size} tried)")
        }
        return next
    }

    private suspend fun tmdbTrailersFor(item: com.streamplus.tv.addons.AddonItem): List<String> {
        val key = _state.value.settings.tmdbActive
        val imdb = item.id.substringBefore(':')
        if (key.isBlank() || !imdb.startsWith("tt")) return emptyList()
        return runCatching {
            val client = TmdbClient(http, key)
            val tv = item.type == "series"
            val id = client.tmdbId(imdb, tv) ?: return@runCatching emptyList<String>()
            client.trailerKeys(Title(id, item.name, "", null, null, 0.0, item.year, tv))
        }.getOrDefault(emptyList())
    }

    fun noteTrailer(note: String) {
        _state.update { it.copy(trailerNote = note) }
    }

    /** Checks whether the first few channel links answer, and says why not when they don't. */
    fun probeChannels() {
        if (_state.value.probing) return
        viewModelScope.launch(guard) {
            _state.update { it.copy(probing = true, probeResults = emptyList()) }
            val urls = _state.value.channels.map { it.url }.filter { it.startsWith("http") }.shuffled().take(6)
            val results = com.streamplus.tv.iptv.StreamProbe.probeAll(http, urls)
            _state.update { it.copy(probing = false, probeResults = com.streamplus.tv.iptv.StreamProbe.rank(results)) }
        }
    }

    /** A full address for the title's logo artwork, or null when there isn't one. */
    suspend fun logoFor(title: Title): String? {
        val cacheKey = "${title.isTv}-${title.id}"
        logoCache[cacheKey]?.let { return it.ifEmpty { null } }
        val key = _state.value.settings.tmdbActive
        if (key.isBlank()) return null
        val result = runCatching { TmdbClient(http, key).logoPath(title) }
        if (result.isSuccess) logoCache[cacheKey] = result.getOrNull()?.let(com.streamplus.tv.media.TmdbLogos::url).orEmpty()
        return result.getOrNull()?.let(com.streamplus.tv.media.TmdbLogos::url)
    }

    fun addAddon(raw: String, onResult: (String) -> Unit) {
        viewModelScope.launch(guard) {
            val base = AddonUrls.base(raw)
            val manifest = runCatching { StremioClient(http).manifest(base) }.getOrNull()
            if (manifest == null) {
                onResult("Couldn't reach that addon. Check the link.")
                return@launch
            }
            val current = _state.value.settings
            if (current.addons.any { AddonUrls.base(it) == base }) {
                onResult("Already added")
                return@launch
            }
            saveSettings(current.copy(addons = current.addons + base))
            onResult("Added ${manifest.name}")
        }
    }

    private val loadingMore = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Shows one catalogue row filtered to [genre], or everything again when it is null. */
    fun selectGenre(row: AddonRow, genre: String?) {
        val catalog = row.catalog ?: return
        val manifest = manifests.firstOrNull { it.base == row.base } ?: return
        if (row.genre == genre) return
        viewModelScope.launch(guard) {
            val filtered = AddonUrls.withGenre(catalog, genre)
            val page = runCatching { StremioClient(http).catalog(manifest, filtered) }.getOrNull() ?: return@launch
            _state.update { st ->
                st.copy(
                    addonRows = st.addonRows.map { r ->
                        if (r.key == row.key) r.copy(items = page.items, hasMore = page.hasMore, catalog = filtered, genre = genre) else r
                    },
                )
            }
        }
    }

    /** Fetches the next page of one catalogue row and adds it to the end. Safe to call again while one is running. */
    fun loadMoreRow(row: AddonRow) {
        val catalog = row.catalog ?: return
        if (!row.hasMore || row.items.size >= MAX_ROW_ITEMS || !loadingMore.add(row.key)) return
        val manifest = manifests.firstOrNull { it.base == row.base } ?: run { loadingMore.remove(row.key); return }
        viewModelScope.launch(guard) {
            val page = runCatching { StremioClient(http).catalog(manifest, catalog, skip = row.items.size) }.getOrNull()
            _state.update { st ->
                st.copy(
                    addonRows = st.addonRows.map { r ->
                        if (r.key != row.key) {
                            r
                        } else {
                            val known = r.items.mapTo(HashSet()) { it.id }
                            val fresh = page?.items.orEmpty().filter { known.add(it.id) }
                            r.copy(items = r.items + fresh, hasMore = fresh.isNotEmpty())
                        }
                    },
                )
            }
            loadingMore.remove(row.key)
        }
    }

    private fun loadAddons() {
        val urls = _state.value.settings.addons
        if (urls.isEmpty()) {
            manifests = emptyList()
            _state.update { it.copy(addonRows = emptyList(), addonsLoading = false, addonStatus = null) }
            return
        }
        viewModelScope.launch(guard) {
            _state.update { it.copy(addonsLoading = true) }
            val client = StremioClient(http)
            val loaded = coroutineScope {
                urls.map { url -> async { runCatching { client.manifest(url) } } }.awaitAll()
            }
            manifests = loaded.mapNotNull { it.getOrNull() }
            val failed = loaded.count { it.isFailure }
            // Every catalogue of every addon, a few at a time. Rows appear as they arrive instead of all at once.
            val wanted = manifests.flatMap { m -> m.catalogs.map { c -> m to c } }
            val slots = arrayOfNulls<AddonRow>(wanted.size)
            val gate = kotlinx.coroutines.sync.Semaphore(8)
            coroutineScope {
                wanted.mapIndexed { i, (m, c) ->
                    async {
                        gate.withPermit {
                            val row = runCatching { client.catalog(m, c) }.getOrNull()
                            synchronized(slots) {
                                slots[i] = row
                                val rows = slots.filterNotNull().filter { it.items.isNotEmpty() }
                                _state.update { it.copy(addonRows = rows) }
                            }
                        }
                    }
                }.awaitAll()
            }
            val rows = synchronized(slots) { slots.filterNotNull().filter { it.items.isNotEmpty() } }
            _state.update {
                it.copy(
                    addonRows = rows,
                    addonsLoading = false,
                    addonStatus = if (failed > 0) {
                        if (failed == 1) "1 addon couldn't be loaded" else "$failed addons couldn't be loaded"
                    } else {
                        null
                    },
                )
            }
        }
    }

    /**
     * Turns a TMDB title into something the addon screens can open: it looks up the IMDb number,
     * and uses the public Cinemeta addon for the episode list of a series. Null when TMDB has no
     * IMDb number or can't be reached.
     */
    suspend fun addonItemFor(title: Title): AddonItem? {
        val key = _state.value.settings.tmdbActive
        if (key.isBlank()) return null
        val imdb = runCatching { TmdbClient(http, key).imdbId(title) }.getOrNull() ?: return null
        return AddonItem(
            id = imdb,
            type = if (title.isTv) "series" else "movie",
            name = title.name,
            poster = title.posterUrl,
            background = title.backdropUrl,
            description = title.overview,
            year = title.year,
            rating = if (title.rating > 0) "%.1f".format(title.rating) else "",
            addonBase = CINEMETA,
        )
    }

    /** Optional scores from MDBList; empty without a key or when the lookup fails. */
    suspend fun ratingsFor(item: AddonItem): String {
        val key = _state.value.settings.mdblistKey
        if (key.isBlank()) return ""
        return runCatching {
            withContext(Dispatchers.IO) { MdbList.summary(MdbList.fetch(http, key, item.id)) }
        }.getOrDefault("")
    }

    /** Remembers how far a film or episode got, for Continue watching. */
    fun saveProgress(channel: Channel, positionMs: Long, durationMs: Long) {
        if (channel.live) return
        val entry = HistoryEntry(channel.url, channel.name, channel.logo, positionMs, durationMs, System.currentTimeMillis())
        val updated = WatchHistory.record(_state.value.history, entry)
        if (updated == _state.value.history) return
        _state.update { it.copy(history = updated) }
        saveHistory(updated)
    }

    private fun persistLibrary() {
        val st = _state.value
        getApplication<Application>().getSharedPreferences(LIBRARY_PREFS, 0).edit()
            .putString(LIBRARY_KEY, com.streamplus.tv.library.Library.encode(com.streamplus.tv.library.LibraryData(st.library, st.watched.toList())))
            .apply()
    }

    fun toggleLibrary(item: AddonItem) {
        val entry = com.streamplus.tv.library.Library.toLibrary(item, System.currentTimeMillis())
        _state.update { it.copy(library = com.streamplus.tv.library.Library.toggle(it.library, entry)) }
        persistLibrary()
        refreshRecommendations(4_000)
    }

    fun setWatched(ids: List<String>, on: Boolean) {
        val current = _state.value.watched
        val next = com.streamplus.tv.library.Library.setAllWatched(current.toList(), ids, on).toSet()
        if (next == current) return
        _state.update { it.copy(watched = next) }
        persistLibrary()
        refreshRecommendations(30_000)
        if (on) traktPush(next - current)
    }

    /** Called often while something plays, so it does nothing when the mark is already there. */
    fun markWatched(id: String) = setWatched(listOf(id), true)

    fun dismissHistory(url: String) {
        val updated = WatchHistory.remove(_state.value.history, url)
        _state.update { it.copy(history = updated) }
        saveHistory(updated)
    }

    fun resumePosition(url: String): Long = WatchHistory.resumeAt(_state.value.history, url)

    private fun saveHistory(list: List<HistoryEntry>) {
        getApplication<Application>().getSharedPreferences(HISTORY_PREFS, 0)
            .edit().putString(HISTORY_KEY, WatchHistory.encode(list)).apply()
    }

    suspend fun episodesFor(item: AddonItem): List<Episode> =
        runCatching { StremioClient(http).episodes(item) }.getOrDefault(emptyList())

    suspend fun streamsFor(item: AddonItem, videoId: String): StreamResult {
        val client = StremioClient(http)
        val sources = manifests.filter { m ->
            m.providesStreams &&
                (m.streamTypes.isEmpty() || item.type in m.streamTypes) &&
                (m.idPrefixes.isEmpty() || m.idPrefixes.any { videoId.startsWith(it) })
        }
        val all = coroutineScope {
            sources.map { m ->
                async { runCatching { client.streams(m, item.type, videoId) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }
        val now = System.currentTimeMillis()
        // Streams that worked before come first, ones that recently failed come last.
        val playable = all.filter { it.url != null }.map { s ->
            s.copy(
                health = when (streamHealth.status(s.url.orEmpty(), now)) {
                    StreamHealth.Status.Good -> 0
                    StreamHealth.Status.Unknown -> 1
                    StreamHealth.Status.Bad -> 2
                },
            )
        }
        return StreamResult(streams = playable, skipped = all.count { it.url == null })
    }

    private fun loadGames(retry: Boolean = true) {
        viewModelScope.launch(guard) {
            val selected = League.values().filter { it.name in _state.value.settings.leagues }
            // A few at a time: asking for dozens of competitions at once gets refused.
            val gate = kotlinx.coroutines.sync.Semaphore(6)
            val results = coroutineScope {
                selected.map { league ->
                    async { gate.withPermit { runCatching { espn.scoreboard(league) } } }
                }.awaitAll()
            }
            val games = results.flatMap { it.getOrDefault(emptyList()) }
            val allFailed = results.isNotEmpty() && results.all { it.isFailure }
            val sorted = games.distinctBy { it.key }.sortedBy { g ->
                when (g.state) {
                    "in" -> 0
                    "pre" -> 1
                    else -> 2
                }
            }
            val error = if (allFailed) {
                "Couldn't load scores (${results.firstNotNullOfOrNull { it.exceptionOrNull() }?.message ?: "no connection"})."
            } else {
                null
            }
            _state.update { it.copy(games = if (allFailed) it.games else sorted, scoresError = error) }
            recomputeMatches()
            syncAlerts()
            if (allFailed && retry) {
                delay(5_000)
                loadGames(retry = false)
                if (_state.value.scoresError != null) {
                    // A VPN can take a while to settle; try once more before giving up.
                    delay(20_000)
                    if (_state.value.scoresError != null) loadGames(retry = false)
                }
            }
        }
    }

    /** Tries the scores again now, for the Retry button. */
    fun retryScores() {
        loadGames()
        loadHub(force = true)
    }

    /** Asks the provider about a saved Xtream login. Null when it can't be reached or isn't an Xtream server. */
    suspend fun xtreamStatus(line: String): XtreamStatus? = withContext(Dispatchers.IO) {
        val account = XtreamLogin.parse(line) ?: return@withContext null
        runCatching {
            http.newCall(Request.Builder().url(XtreamLogin.statusUrl(account)).build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                XtreamLogin.parseStatus(response.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private var refreshJob: kotlinx.coroutines.Job? = null

    /** Reloads playlists every [AppSettings.refreshHours] hours while the app is open. */
    private fun scheduleRefresh() {
        refreshJob?.cancel()
        val hours = _state.value.settings.refreshHours
        if (hours <= 0) return
        refreshJob = viewModelScope.launch(guard) {
            while (true) {
                delay(hours * 3_600_000L)
                loadChannels()
            }
        }
    }

    private fun loadChannels() {
        scheduleRefresh()
        val settings = _state.value.settings
        val urls = Playlists.urls(settings.playlistUrl, settings.extraPlaylists, settings.xtreamLogins)
        val accounts = settings.stalkerPortals.mapNotNull { StalkerAccount.parse(it) }
        if (urls.isEmpty() && accounts.isEmpty()) {
            _state.update { it.copy(channels = emptyList(), message = null) }
            recomputeMatches()
            return
        }
        viewModelScope.launch(guard) {
            val usedSaved = java.util.concurrent.atomic.AtomicInteger()
            val results = (urls.map { url ->
                async(Dispatchers.IO) {
                    runCatching {
                        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                            if (!response.isSuccessful) error("Playlist returned ${response.code}")
                            val text = response.body?.string().orEmpty()
                            M3uParser.parse(text)
                                .also { if (it.isEmpty()) error("Playlist came back empty (a VPN can make providers block you)") }
                                .also { playlistCache.save(url, text) }
                        }
                    }.recoverCatching { problem ->
                        // The provider didn't answer, often right after a VPN change: use the last copy that worked.
                        val saved = playlistCache.load(url)?.let { M3uParser.parse(it) }.orEmpty()
                        if (saved.isEmpty()) throw problem
                        usedSaved.incrementAndGet()
                        saved
                    }
                }
            } + accounts.map { account ->
                async(Dispatchers.IO) { runCatching { stalker.channels(account) } }
            }).awaitAll()
            val now = System.currentTimeMillis()
            // Merging and tidying tens of thousands of channels is heavy, so it stays off the main thread.
            val (merged, channels) = withContext(Dispatchers.Default) {
                val all = Playlists.merge(results.mapNotNull { it.getOrNull() })
                if (all.isNotEmpty()) lastMerged = all
                all to presentChannels(all, settings, now)
            }
            val failed = results.filter { it.isFailure }
            val message = when {
                failed.size == results.size ->
                    "Couldn't load your playlist: ${failed.first().exceptionOrNull()?.message}"
                failed.isNotEmpty() -> "Couldn't load ${failed.size} of ${results.size} playlists"
                usedSaved.get() > 0 -> "Your provider didn't answer, so the saved channel list is shown"
                channels.isEmpty() -> "No channels found in that playlist"
                else -> null
            }
            _state.update {
                // When every playlist fails, keep what was on screen instead of blanking it.
                it.copy(channels = if (failed.size == results.size) it.channels else ChannelSafety.keepPrevious(it.channels, channels), message = message)
            }
            recomputeMatches()
            if (failed.size != results.size) loadCatchup(urls, channels)
        }
    }

    /** Finds which channels keep a catch-up archive, for playlists that are Xtream logins. */
    private fun loadCatchup(urls: List<String>, channels: List<Channel>) {
        val accounts = urls.mapNotNull { Xtream.fromPlaylistUrl(it) }.distinct()
        if (accounts.isEmpty()) {
            _state.update { it.copy(catchup = emptyMap()) }
            return
        }
        viewModelScope.launch(Dispatchers.IO + guard) {
            val found = HashMap<String, CatchupInfo>()
            for (account in accounts) {
                val archive = runCatching {
                    http.newCall(Request.Builder().url(Xtream.apiUrl(account, "get_live_streams")).build()).execute().use { response ->
                        if (!response.isSuccessful) error("Provider returned ${response.code}")
                        Xtream.parseArchive(response.body?.string().orEmpty())
                    }
                }.getOrDefault(emptyMap())
                if (archive.isEmpty()) continue
                for (channel in channels) {
                    val id = Xtream.streamId(channel.url, account) ?: continue
                    archive[id]?.let { days -> found[channel.url] = CatchupInfo(account, id, days) }
                }
            }
            _state.update { it.copy(catchup = found) }
        }
    }

    /**
     * The links to try for [channel], best first: the link itself plus other links to
     * the same channel from the loaded playlists. Anything that isn't a playlist
     * channel (for example an addon stream) is played on its own.
     */
    private fun recordingsDir(): File {
        val base = appContext.getExternalFilesDir(android.os.Environment.DIRECTORY_MOVIES) ?: appContext.filesDir
        return File(base, "Stream+")
    }

    private fun toast(text: String) {
        android.widget.Toast.makeText(appContext, text, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun changeRecordings(persist: Boolean = true, change: (List<Recording>) -> List<Recording>) {
        _state.update { it.copy(recordings = change(it.recordings)) }
        if (persist) recordingStore.save(_state.value.recordings)
    }

    private fun updateRecording(id: String, persist: Boolean = true, change: (Recording) -> Recording) =
        changeRecordings(persist) { list -> list.map { if (it.id == id) change(it) else it } }

    /** Records [title] on [channel] between the two times. Starts straight away if it has already begun. */
    fun scheduleRecording(channel: Channel, title: String, startMs: Long, stopMs: Long) {
        val now = System.currentTimeMillis()
        if (stopMs <= now) {
            toast("That programme has already finished")
            return
        }
        if (RecordingPlan.overlaps(_state.value.recordings, channel.url, startMs, stopMs)) {
            toast("Already set to record on this channel")
            return
        }
        val rec = Recording(
            id = "rec-$startMs-${channel.id}",
            channelName = channel.name,
            url = channel.url,
            title = title,
            startMs = startMs,
            stopMs = stopMs,
        )
        changeRecordings { it + rec }
        toast(if (startMs <= now) "Recording started: $title" else "Recording scheduled: $title")
        recordingTick()
    }

    /** Starts anything that is due and marks missed slots. Runs every few seconds while the app is open. */
    private fun recordingTick() {
        val now = System.currentTimeMillis()
        val list = _state.value.recordings
        RecordingPlan.missed(list, now).forEach { m ->
            updateRecording(m.id) { it.copy(status = RecStatus.Failed, error = "Missed: the app wasn't running") }
        }
        RecordingPlan.due(list, now).forEach { startRecording(it) }
    }

    private fun startRecording(rec: Recording) {
        if (recordingJobs.containsKey(rec.id)) return
        val file = File(recordingsDir(), RecordingPlan.fileName(rec))
        updateRecording(rec.id) { it.copy(status = RecStatus.Recording, file = file.absolutePath, error = null) }
        recordingJobs[rec.id] = viewModelScope.launch(Dispatchers.IO + guard) {
            try {
                val link = if (StalkerLink.isStalker(rec.url)) stalker.resolve(rec.url) else rec.url
                val bytes = recorder.record(link, file, rec.stopMs) { total ->
                    updateRecording(rec.id, persist = false) { it.copy(bytes = total) }
                }
                updateRecording(rec.id) {
                    if (bytes > 0) it.copy(status = RecStatus.Done, bytes = bytes) else it.copy(status = RecStatus.Failed, error = "Nothing was received")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateRecording(rec.id) { it.copy(status = RecStatus.Failed, error = e.message ?: "Recording failed") }
            } finally {
                recordingJobs.remove(rec.id)
            }
        }
    }

    /** Stops a recording that is running, or cancels one that hasn't started. The part already saved is kept. */
    fun cancelRecording(id: String) {
        updateRecording(id) { it.copy(status = RecStatus.Cancelled) }
        recordingJobs.remove(id)?.cancel()
    }

    /** Removes the entry and deletes its file. */
    fun deleteRecording(id: String) {
        recordingJobs.remove(id)?.cancel()
        _state.value.recordings.firstOrNull { it.id == id }?.file?.let { runCatching { File(it).delete() } }
        changeRecordings { list -> list.filter { it.id != id } }
    }

    /** Turns portal channel addresses into playable links; other addresses pass through. */
    suspend fun resolveStream(url: String): String = stalker.resolve(url)

    fun candidatesFor(channel: Channel): List<Channel> {
        val all = _state.value.channels
        if (all.none { it.url == channel.url }) return listOf(channel)
        val options = com.streamplus.tv.iptv.ChannelIntel.bestFirst(listOf(channel) + ChannelLinks.alternatives(channel, all))
        return streamHealth.order(options, System.currentTimeMillis())
    }

    /** True when playing [options] should start with a quick check of the first two links. */
    fun shouldProbe(options: List<Channel>): Boolean =
        _state.value.settings.probeFirst && probeTargets(options).size >= 2 &&
            streamHealth.status(options.first().url, System.currentTimeMillis()) != StreamHealth.Status.Good

    private fun probeTargets(options: List<Channel>) =
        options.filter { it.url.startsWith("http") && !StalkerLink.isStalker(it.url) }.take(2)

    /**
     * Checks the first two links in parallel for up to a few seconds and puts a dead one behind the rest,
     * so playback starts on a link that answers instead of failing over after a wait. Two checks at most,
     * because some providers allow only one or two connections per account.
     */
    suspend fun probeOrder(options: List<Channel>): List<Channel> {
        val targets = probeTargets(options)
        if (!_state.value.settings.probeFirst || targets.size < 2) return options
        val results = kotlinx.coroutines.withTimeoutOrNull(2_000) {
            com.streamplus.tv.iptv.StreamProbe.probeAll(http, targets.map { it.url }, 1_800)
        } ?: return options
        return com.streamplus.tv.iptv.StreamProbe.reorder(options, results)
    }

    fun reportLink(channel: Channel, worked: Boolean) {
        val now = System.currentTimeMillis()
        if (worked) streamHealth.recordSuccess(channel.url, now) else streamHealth.recordFailure(channel.url, now)
        getApplication<Application>().getSharedPreferences(HEALTH_PREFS, 0)
            .edit().putString(healthKey(_state.value.vpn), streamHealth.export()).apply()
        recomputeMatches()
    }

    fun toggleFavorite(channel: Channel) {
        val current = _state.value.settings
        saveSettings(current.copy(favoriteChannels = Playlists.toggle(current.favoriteChannels, channel.url)))
    }

    private fun loadEpg() {
        val url = _state.value.settings.epgUrl
        if (url.isBlank()) {
            _state.update { it.copy(epg = null) }
            recomputeMatches()
            return
        }
        viewModelScope.launch(guard) {
            val index = runCatching {
                withContext(Dispatchers.IO) {
                    http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) error("Guide returned ${response.code}")
                        val body = response.body ?: error("Guide was empty")
                        XmltvParser.parse(maybeGunzip(body.byteStream()), System.currentTimeMillis())
                    }
                }
            }.getOrNull()
            index?.manual = com.streamplus.tv.iptv.GuideMatch.parse(_state.value.settings.guideMap)
            _state.update { it.copy(epg = index) }
            recomputeMatches()
        }
    }

    fun mapGuide(channel: Channel, guideId: String?) {
        val s = _state.value.settings
        saveSettings(s.copy(guideMap = com.streamplus.tv.iptv.GuideMatch.set(s.guideMap, channel.url, guideId)))
    }

    private fun maybeGunzip(raw: InputStream): InputStream {
        val buffered = BufferedInputStream(raw)
        buffered.mark(2)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered) else buffered
    }

    private var traktJob: Job? = null

    private fun traktStatus(text: String) = _state.update { it.copy(traktStatus = text) }

    private fun traktClient(s: AppSettings) = com.streamplus.tv.trakt.TraktClient(http, s.traktClientId.trim(), s.traktClientSecret.trim())

    /** A token that works now, refreshing it when it is about to run out. Null when not connected or the refresh failed. */
    private suspend fun traktToken(): String? {
        val s = _state.value.settings
        if (s.traktAccess.isBlank()) return null
        if (!com.streamplus.tv.trakt.TraktJson.needsRefresh(s.traktExpiresAt, System.currentTimeMillis())) return s.traktAccess
        val fresh = runCatching { traktClient(s).refresh(s.traktRefresh) }.getOrNull() ?: return null
        saveSettings(_state.value.settings.copy(traktAccess = fresh.access, traktRefresh = fresh.refresh, traktExpiresAt = fresh.expiresAtMillis))
        return fresh.access
    }

    /** Shows a code to type in at trakt.tv/activate, waits for it to be approved, then pulls the watched list. */
    fun traktConnect() {
        val s = _state.value.settings
        if (s.traktClientId.isBlank() || s.traktClientSecret.isBlank()) {
            traktStatus("Enter your Trakt client ID and secret above and press Save first")
            return
        }
        traktJob?.cancel()
        traktJob = viewModelScope.launch(guard) {
            val client = traktClient(s)
            val code = runCatching { client.deviceCode() }.getOrElse {
                traktStatus("Couldn't start the Trakt login: ${it.message}")
                return@launch
            }
            traktStatus("On your phone or computer open ${code.verificationUrl} and enter ${code.userCode}")
            val deadline = System.currentTimeMillis() + code.expiresIn * 1000L
            var wait = code.interval
            while (System.currentTimeMillis() < deadline) {
                delay(wait * 1000L)
                when (val poll = runCatching { client.poll(code.deviceCode) }.getOrElse { com.streamplus.tv.trakt.Poll.Pending }) {
                    is com.streamplus.tv.trakt.Poll.Granted -> {
                        val t = poll.token
                        saveSettings(_state.value.settings.copy(traktAccess = t.access, traktRefresh = t.refresh, traktExpiresAt = t.expiresAtMillis))
                        traktStatus("Connected to Trakt")
                        traktPull()
                        return@launch
                    }
                    com.streamplus.tv.trakt.Poll.SlowDown -> wait += 5
                    is com.streamplus.tv.trakt.Poll.Failed -> { traktStatus(poll.message); return@launch }
                    com.streamplus.tv.trakt.Poll.Pending -> Unit
                }
            }
            traktStatus("The code expired. Press Connect to get a new one")
        }
    }

    fun traktDisconnect() {
        traktJob?.cancel()
        saveSettings(_state.value.settings.copy(traktAccess = "", traktRefresh = "", traktExpiresAt = 0L))
        traktStatus("Disconnected from Trakt")
    }

    /** Adds what Trakt says you've watched to the watched list here. Nothing is removed. */
    fun traktPull() {
        viewModelScope.launch(guard) {
            val token = traktToken() ?: run { traktStatus("Not connected to Trakt"); return@launch }
            traktStatus("Getting your watched list from Trakt")
            val ids = runCatching { traktClient(_state.value.settings).watched(token) }.getOrElse {
                traktStatus("Couldn't read your Trakt history: ${it.message}")
                return@launch
            }
            val current = _state.value.watched
            val next = com.streamplus.tv.library.Library.setAllWatched(current.toList(), ids, true).toSet()
            if (next != current) {
                _state.update { it.copy(watched = next) }
                persistLibrary()
                refreshRecommendations(2_000)
            }
            traktStatus("Synced ${ids.size} watched items from Trakt")
        }
    }

    private fun traktPush(ids: Collection<String>) {
        if (_state.value.settings.traktAccess.isBlank()) return
        viewModelScope.launch(guard) {
            val token = traktToken() ?: return@launch
            val ok = runCatching { traktClient(_state.value.settings).addToHistory(token, ids) }.getOrDefault(false)
            if (!ok) traktStatus("Couldn't send to Trakt just now")
        }
    }

    private var recJob: Job? = null
    private val tmdbIds = ConcurrentHashMap<String, String>()

    /** Rebuilds the Media suggestions from the library and watched list. Waits [delayMs] so quick changes batch up. */
    fun refreshRecommendations(delayMs: Long = 0) {
        recJob?.cancel()
        recJob = viewModelScope.launch(guard) {
            if (delayMs > 0) delay(delayMs)
            val st = _state.value
            val key = st.settings.tmdbActive
            val seeds = com.streamplus.tv.recommend.Recommend.seeds(st.library, st.watched)
            if (key.isBlank() || seeds.isEmpty()) {
                _state.update { it.copy(recommendations = emptyList()) }
                return@launch
            }
            val client = TmdbClient(http, key)
            val perSeed = coroutineScope {
                seeds.map { seed ->
                    async {
                        runCatching {
                            val cacheKey = "${seed.imdb}-${seed.isTv}"
                            val known = tmdbIds[cacheKey] ?: (client.tmdbId(seed.imdb, seed.isTv)?.toString().orEmpty()).also { tmdbIds[cacheKey] = it }
                            val id = known.toIntOrNull() ?: return@runCatching null
                            seed to client.recommendations(id, seed.isTv)
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            val rows = com.streamplus.tv.recommend.Recommend.rows(perSeed, st.library.map { it.name })
            _state.update { it.copy(recommendations = rows) }
        }
    }

    private fun loadCinema() {
        val key = _state.value.settings.tmdbActive
        if (key.isBlank()) {
            _state.update {
                it.copy(
                    trendingMovies = emptyList(),
                    trendingSeries = emptyList(),
                    popularMovies = emptyList(),
                    popularSeries = emptyList(),
                    cinemaMessage = null,
                )
            }
            return
        }
        viewModelScope.launch(guard) {
            val client = TmdbClient(http, key)
            val result = runCatching {
                coroutineScope {
                    val a = async { client.trending(false) }
                    val b = async { client.trending(true) }
                    val c = async { client.popular(false) }
                    val d = async { client.popular(true) }
                    listOf(a.await(), b.await(), c.await(), d.await())
                }
            }
            _state.update {
                result.fold(
                    onSuccess = { lists ->
                        it.copy(
                            trendingMovies = lists[0],
                            trendingSeries = lists[1],
                            popularMovies = lists[2],
                            popularSeries = lists[3],
                            cinemaMessage = null,
                        )
                    },
                    onFailure = { e -> it.copy(cinemaMessage = e.message ?: "Couldn't load movies and series") },
                )
            }
        }
    }

    private fun recomputeMatches() {
        viewModelScope.launch(Dispatchers.Default + guard) {
            val s = _state.value
            val epg = s.epg
            val byEpg: Map<String, List<Channel>> = if (epg == null) {
                emptyMap()
            } else {
                s.channels
                    .mapNotNull { c -> epg.idFor(c)?.let { id -> id to c } }
                    .groupBy({ it.first }, { it.second })
            }
            val now = System.currentTimeMillis()
            val matches = (s.games + s.hubGames).distinctBy { it.key }
                .filter { it.state != "post" }
                .associate { it.key to SportsIntel.matchGame(it, s.channels, epg, byEpg, now, streamHealth) }
                .filterValues { it.isNotEmpty() }
            _state.update { it.copy(matches = matches) }
        }
    }
}

private const val HISTORY_PREFS = "watch_history"
private const val HISTORY_KEY = "data"
private const val MAX_ROW_ITEMS = 1000
private const val LIBRARY_PREFS = "library"
private const val LIBRARY_KEY = "data"
private const val HEALTH_PREFS = "stream_health"
private const val HEALTH_KEY = "data"

private const val CINEMETA = "https://v3-cinemeta.strem.io"
