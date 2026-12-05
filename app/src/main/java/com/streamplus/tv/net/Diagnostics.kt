package com.streamplus.tv.net

/** Plain-language lines for the Diagnostics screen. Kept free of Android types so it can be tested. */
object Diagnostics {
    data class Input(
        val vpn: Boolean,
        val playlistsConfigured: Int,
        val channelCount: Int,
        val playlistMessage: String?,
        val gameCount: Int,
        val scoresError: String?,
        val tmdbOn: Boolean,
        val tmdbKeySet: Boolean,
        val trailerNote: String?,
    )

    fun lines(i: Input): List<Pair<String, String>> = listOf(
        "Network" to if (i.vpn) "VPN active. Stream memory is kept separately for VPN use." else "Direct connection",
        "Playlists" to when {
            i.playlistsConfigured == 0 -> "None added yet"
            i.playlistMessage != null -> "${i.playlistMessage} (${i.channelCount} channels kept)"
            else -> "${i.channelCount} channels loaded from ${i.playlistsConfigured} source(s)"
        },
        "Scores" to (i.scoresError ?: if (i.gameCount == 0) "Loaded, no games today" else "${i.gameCount} games loaded"),
        "TMDB" to when {
            !i.tmdbOn -> "Switched off in Settings"
            !i.tmdbKeySet -> "On, but no key saved, so no posters or trailers"
            else -> "On with a key"
        },
        "Last trailer" to (i.trailerNote ?: "Nothing tried yet. Open Home with spotlight trailers on."),
    )
}
