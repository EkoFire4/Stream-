package com.streamplus.tv

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.M3uParser
import com.streamplus.tv.sports.EspnClient
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class UiState(
    val playlistUrl: String = "",
    val channels: List<Channel> = emptyList(),
    val games: List<Game> = emptyList(),
    val message: String? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("stream_plus", Context.MODE_PRIVATE)
    private val http = OkHttpClient()
    private val espn = EspnClient(http)

    private val followedLeagues = listOf(League.PREMIER_LEAGUE, League.NFL, League.NBA)

    private val _state = MutableStateFlow(
        UiState(playlistUrl = prefs.getString(KEY_PLAYLIST, "").orEmpty())
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun setPlaylistUrl(url: String) {
        val clean = url.trim()
        prefs.edit().putString(KEY_PLAYLIST, clean).apply()
        _state.update { it.copy(playlistUrl = clean) }
        loadChannels()
    }

    fun refresh() {
        loadGames()
        loadChannels()
    }

    private fun loadGames() {
        viewModelScope.launch {
            val games = followedLeagues.flatMap { league ->
                runCatching { espn.scoreboard(league) }.getOrDefault(emptyList())
            }
            _state.update { it.copy(games = games.sortedBy { g ->
                when (g.state) {
                    "in" -> 0
                    "pre" -> 1
                    else -> 2
                }
            }) }
        }
    }

    private fun loadChannels() {
        val url = _state.value.playlistUrl
        if (url.isBlank()) {
            _state.update { it.copy(channels = emptyList(), message = null) }
            return
        }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) error("Playlist returned ${response.code}")
                        M3uParser.parse(response.body?.string().orEmpty())
                    }
                }
            }
            _state.update {
                result.fold(
                    onSuccess = { channels ->
                        it.copy(
                            channels = channels,
                            message = if (channels.isEmpty()) "No channels found in that playlist" else null,
                        )
                    },
                    onFailure = { e -> it.copy(message = "Could not load playlist: ${e.message}") },
                )
            }
        }
    }

    private companion object {
        const val KEY_PLAYLIST = "playlist_url"
    }
}
