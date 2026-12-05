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
    val leagues: Set<String> = setOf("PREMIER_LEAGUE", "NFL", "NBA"),
    val favoriteTeams: List<String> = emptyList(),
    val addons: List<String> = emptyList(),
    val plugins: List<String> = emptyList(),
)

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
            leagues = prefs.getStringSet("leagues", null)?.toSet() ?: defaults.leagues,
            favoriteTeams = prefs.getString("teams", "").orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            addons = prefs.getString("addons", "").orEmpty().lines().filter { it.isNotBlank() },
            plugins = prefs.getString("plugins", "").orEmpty().lines().filter { it.isNotBlank() },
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
            .putStringSet("leagues", settings.leagues)
            .putString("teams", settings.favoriteTeams.joinToString(","))
            .putString("addons", settings.addons.joinToString("\n"))
            .putString("plugins", settings.plugins.joinToString("\n"))
            .apply()
    }
}
