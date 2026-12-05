package com.streamplus.tv.data

import android.content.Context

data class AppSettings(
    val playlistUrl: String = "",
    val extraPlaylists: List<String> = emptyList(),
    val favoriteChannels: List<String> = emptyList(),
    val stalkerPortals: List<String> = emptyList(),
    val xtreamLogins: List<String> = emptyList(),
    val hiddenGroups: List<String> = emptyList(),
    val groupOrder: List<String> = emptyList(),
    val epgUrl: String = "",
    val tmdbKey: String = "",
    /** Lets TMDB be switched off while keeping the key, for people who use their own catalogue addons. */
    val useTmdb: Boolean = true,
    val leagues: Set<String> = setOf("PREMIER_LEAGUE", "NFL", "NBA"),
    val favoriteTeams: List<String> = emptyList(),
    val addons: List<String> = emptyList(),
    val plugins: List<String> = emptyList(),
    // Playback
    val autoFailover: Boolean = true,
    val autoRestart: Boolean = true,
    val autoplayNext: Boolean = true,
    val skipIntroSeconds: Int = 85,
    val stallSeconds: Int = 15,
    val bufferSeconds: Int = 30,
    // Home screen
    val showLiveRow: Boolean = true,
    val showOnYourChannels: Boolean = true,
    // Sports
    val hideSpoilers: Boolean = false,
    val homeMyTeamsOnly: Boolean = false,
    val kickoffAlerts: Boolean = true,
    val alertLeadMinutes: Int = 10,
    val spotlightTrailers: Boolean = true,
    val trailerSound: Boolean = true,
    val reduceMotion: Boolean = false,
    // Playlists
    val refreshHours: Int = 0,
    val hideDeadChannels: Boolean = false,
    val mergeDuplicates: Boolean = true,
    val smartGroups: Boolean = true,
    val parentalPinHash: String = "",
    val parentalSalt: String = "",
    val lockedGroups: List<String> = emptyList(),
    val lockedChannels: List<String> = emptyList(),
    val channelOverrides: List<String> = emptyList(),
    val tidyNames: Boolean = true,
    val guideMap: List<String> = emptyList(),
    val audioOutput: String = "auto",
    val frameMatch: String = "movies",
    val subtitleSize: String = "normal",
    val subtitleStyle: String = "classic",
    val pictureInPicture: Boolean = true,
    val backgroundAudio: Boolean = false,
    val probeFirst: Boolean = true,
    val traktClientId: String = "",
    val traktClientSecret: String = "",
    val traktAccess: String = "",
    val traktRefresh: String = "",
    val traktExpiresAt: Long = 0L,
    val cardSize: String = "standard",
    val cardShape: String = "rounded",
    val cardTitles: Boolean = true,
    // Language and ratings
    val audioLanguage: String = "",
    val subtitleLanguage: String = "",
    val mdblistKey: String = "",
) {
    /** The TMDB key to use: blank when TMDB is switched off. */
    val tmdbActive: String get() = if (useTmdb) tmdbKey else ""
}

/** The values each choice-style setting offers, so the screen and the app agree. */
object SettingsOptions {
    val stallSeconds = listOf(8, 15, 30)
    val bufferSeconds = listOf(15, 30, 60)
    val refreshHours = listOf(0, 6, 12, 24)
    val alertLeadMinutes = listOf(5, 10, 30, 60)
    val skipIntroSeconds = listOf(0, 60, 85, 120)
    val audioLanguages = listOf("", "en", "es", "fr", "de", "it", "pt")
    val subtitleLanguages = listOf("", "off", "en", "es", "fr", "de", "it", "pt")

    fun languageName(code: String): String = when (code) {
        "" -> "Auto"
        "off" -> "Off"
        "en" -> "English"
        "es" -> "Spanish"
        "fr" -> "French"
        "de" -> "German"
        "it" -> "Italian"
        "pt" -> "Portuguese"
        else -> code
    }

    /** [value] if it is one of [options], otherwise the closest option. */
    fun snap(value: Int, options: List<Int>): Int = options.minByOrNull { kotlin.math.abs(it - value) } ?: value
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("stream_plus", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            playlistUrl = prefs.getString("playlist_url", "").orEmpty(),
            extraPlaylists = prefs.getString("extra_playlists", "").orEmpty().lines().filter { it.isNotBlank() },
            favoriteChannels = prefs.getString("fav_channels", "").orEmpty().lines().filter { it.isNotBlank() },
            stalkerPortals = prefs.getString("stalker_portals", "").orEmpty().lines().filter { it.isNotBlank() },
            xtreamLogins = prefs.getString("xtream_logins", "").orEmpty().lines().filter { it.isNotBlank() },
            hiddenGroups = prefs.getString("hidden_groups", "").orEmpty().lines().filter { it.isNotBlank() },
            groupOrder = prefs.getString("group_order", "").orEmpty().lines().filter { it.isNotBlank() },
            epgUrl = prefs.getString("epg_url", "").orEmpty(),
            tmdbKey = prefs.getString("tmdb_key", "").orEmpty(),
            useTmdb = prefs.getBoolean("use_tmdb", defaults.useTmdb),
            leagues = prefs.getStringSet("leagues", null)?.toSet() ?: defaults.leagues,
            favoriteTeams = prefs.getString("teams", "").orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            addons = prefs.getString("addons", "").orEmpty().lines().filter { it.isNotBlank() },
            plugins = prefs.getString("plugins", "").orEmpty().lines().filter { it.isNotBlank() },
            autoFailover = prefs.getBoolean("auto_failover", defaults.autoFailover),
            autoRestart = prefs.getBoolean("auto_restart", defaults.autoRestart),
            autoplayNext = prefs.getBoolean("autoplay_next", defaults.autoplayNext),
            skipIntroSeconds = SettingsOptions.snap(prefs.getInt("skip_intro", defaults.skipIntroSeconds), SettingsOptions.skipIntroSeconds),
            stallSeconds = SettingsOptions.snap(prefs.getInt("stall_seconds", defaults.stallSeconds), SettingsOptions.stallSeconds),
            bufferSeconds = SettingsOptions.snap(prefs.getInt("buffer_seconds", defaults.bufferSeconds), SettingsOptions.bufferSeconds),
            showLiveRow = prefs.getBoolean("show_live_row", defaults.showLiveRow),
            showOnYourChannels = prefs.getBoolean("show_on_channels", defaults.showOnYourChannels),
            hideSpoilers = prefs.getBoolean("hide_spoilers", defaults.hideSpoilers),
            homeMyTeamsOnly = prefs.getBoolean("home_my_teams", defaults.homeMyTeamsOnly),
            kickoffAlerts = prefs.getBoolean("kickoff_alerts", defaults.kickoffAlerts),
            alertLeadMinutes = SettingsOptions.snap(prefs.getInt("alert_lead", defaults.alertLeadMinutes), SettingsOptions.alertLeadMinutes),
            spotlightTrailers = prefs.getBoolean("spotlight_trailers", defaults.spotlightTrailers),
            trailerSound = prefs.getBoolean("trailer_sound", defaults.trailerSound),
            reduceMotion = prefs.getBoolean("reduce_motion", defaults.reduceMotion),
            refreshHours = SettingsOptions.snap(prefs.getInt("refresh_hours", defaults.refreshHours), SettingsOptions.refreshHours),
            hideDeadChannels = prefs.getBoolean("hide_dead", defaults.hideDeadChannels),
            mergeDuplicates = prefs.getBoolean("merge_dupes", defaults.mergeDuplicates),
            smartGroups = prefs.getBoolean("smart_groups", defaults.smartGroups),
            parentalPinHash = prefs.getString("pin_hash", "").orEmpty(),
            parentalSalt = prefs.getString("pin_salt", "").orEmpty(),
            lockedGroups = prefs.getString("locked_groups", "").orEmpty().lines().filter { it.isNotBlank() },
            lockedChannels = prefs.getString("locked_channels", "").orEmpty().lines().filter { it.isNotBlank() },
            channelOverrides = prefs.getString("channel_overrides", "").orEmpty().lines().filter { it.isNotBlank() },
            tidyNames = prefs.getBoolean("tidy_names", defaults.tidyNames),
            guideMap = prefs.getString("guide_map", "").orEmpty().lines().filter { it.isNotBlank() },
            audioOutput = prefs.getString("audio_output", defaults.audioOutput).orEmpty(),
            frameMatch = prefs.getString("frame_match", defaults.frameMatch).orEmpty(),
            subtitleSize = prefs.getString("subtitle_size", defaults.subtitleSize).orEmpty(),
            subtitleStyle = prefs.getString("subtitle_style", defaults.subtitleStyle).orEmpty(),
            pictureInPicture = prefs.getBoolean("pip", defaults.pictureInPicture),
            backgroundAudio = prefs.getBoolean("background_audio", defaults.backgroundAudio),
            probeFirst = prefs.getBoolean("probe_first", defaults.probeFirst),
            traktClientId = prefs.getString("trakt_id", "").orEmpty(),
            traktClientSecret = prefs.getString("trakt_secret", "").orEmpty(),
            traktAccess = prefs.getString("trakt_access", "").orEmpty(),
            traktRefresh = prefs.getString("trakt_refresh", "").orEmpty(),
            traktExpiresAt = prefs.getLong("trakt_expires", 0L),
            cardSize = prefs.getString("card_size", defaults.cardSize).orEmpty().ifBlank { defaults.cardSize },
            cardShape = prefs.getString("card_shape", defaults.cardShape).orEmpty().ifBlank { defaults.cardShape },
            cardTitles = prefs.getBoolean("card_titles", defaults.cardTitles),
            audioLanguage = prefs.getString("audio_lang", "").orEmpty(),
            subtitleLanguage = prefs.getString("subtitle_lang", "").orEmpty(),
            mdblistKey = prefs.getString("mdblist_key", "").orEmpty(),
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString("playlist_url", settings.playlistUrl.trim())
            .putString("extra_playlists", settings.extraPlaylists.joinToString("\n"))
            .putString("fav_channels", settings.favoriteChannels.joinToString("\n"))
            .putString("stalker_portals", settings.stalkerPortals.joinToString("\n"))
            .putString("xtream_logins", settings.xtreamLogins.joinToString("\n"))
            .putString("hidden_groups", settings.hiddenGroups.joinToString("\n"))
            .putString("group_order", settings.groupOrder.joinToString("\n"))
            .putString("epg_url", settings.epgUrl.trim())
            .putString("tmdb_key", settings.tmdbKey.trim())
            .putBoolean("use_tmdb", settings.useTmdb)
            .putStringSet("leagues", settings.leagues)
            .putString("teams", settings.favoriteTeams.joinToString(","))
            .putString("addons", settings.addons.joinToString("\n"))
            .putString("plugins", settings.plugins.joinToString("\n"))
            .putBoolean("auto_failover", settings.autoFailover)
            .putBoolean("auto_restart", settings.autoRestart)
            .putBoolean("autoplay_next", settings.autoplayNext)
            .putInt("skip_intro", settings.skipIntroSeconds)
            .putInt("stall_seconds", settings.stallSeconds)
            .putInt("buffer_seconds", settings.bufferSeconds)
            .putBoolean("show_live_row", settings.showLiveRow)
            .putBoolean("show_on_channels", settings.showOnYourChannels)
            .putBoolean("hide_spoilers", settings.hideSpoilers)
            .putBoolean("home_my_teams", settings.homeMyTeamsOnly)
            .putBoolean("kickoff_alerts", settings.kickoffAlerts)
            .putInt("alert_lead", settings.alertLeadMinutes)
            .putBoolean("spotlight_trailers", settings.spotlightTrailers)
            .putBoolean("trailer_sound", settings.trailerSound)
            .putBoolean("reduce_motion", settings.reduceMotion)
            .putInt("refresh_hours", settings.refreshHours)
            .putBoolean("hide_dead", settings.hideDeadChannels)
            .putBoolean("merge_dupes", settings.mergeDuplicates)
            .putBoolean("smart_groups", settings.smartGroups)
            .putString("pin_hash", settings.parentalPinHash)
            .putString("pin_salt", settings.parentalSalt)
            .putString("locked_groups", settings.lockedGroups.joinToString("\n"))
            .putString("locked_channels", settings.lockedChannels.joinToString("\n"))
            .putString("channel_overrides", settings.channelOverrides.joinToString("\n"))
            .putBoolean("tidy_names", settings.tidyNames)
            .putString("guide_map", settings.guideMap.joinToString("\n"))
            .putString("audio_output", settings.audioOutput)
            .putString("frame_match", settings.frameMatch)
            .putString("subtitle_size", settings.subtitleSize)
            .putString("subtitle_style", settings.subtitleStyle)
            .putBoolean("pip", settings.pictureInPicture)
            .putBoolean("background_audio", settings.backgroundAudio)
            .putBoolean("probe_first", settings.probeFirst)
            .putString("trakt_id", settings.traktClientId)
            .putString("trakt_secret", settings.traktClientSecret)
            .putString("trakt_access", settings.traktAccess)
            .putString("trakt_refresh", settings.traktRefresh)
            .putLong("trakt_expires", settings.traktExpiresAt)
            .putString("card_size", settings.cardSize)
            .putString("card_shape", settings.cardShape)
            .putBoolean("card_titles", settings.cardTitles)
            .putString("audio_lang", settings.audioLanguage)
            .putString("subtitle_lang", settings.subtitleLanguage)
            .putString("mdblist_key", settings.mdblistKey.trim())
            .apply()
    }
}
