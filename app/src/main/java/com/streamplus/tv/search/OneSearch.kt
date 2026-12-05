package com.streamplus.tv.search

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.media.Title
import com.streamplus.tv.sports.Game

data class SearchResults(
    val channels: List<Channel>,
    val games: List<Game>,
    val movies: List<Title>,
    val series: List<Title>,
) {
    val isEmpty: Boolean get() = channels.isEmpty() && games.isEmpty() && movies.isEmpty() && series.isEmpty()
}

/** One query across channels, games, movies and series that are already loaded. */
object OneSearch {
    private fun words(query: String): List<String> =
        query.lowercase().split(' ').filter { it.isNotBlank() }

    private fun matches(words: List<String>, text: String): Boolean {
        val hay = text.lowercase()
        return words.isNotEmpty() && words.all { hay.contains(it) }
    }

    fun search(
        query: String,
        channels: List<Channel>,
        games: List<Game>,
        movies: List<Title>,
        series: List<Title>,
        limit: Int = 40,
    ): SearchResults {
        val w = words(query)
        if (w.isEmpty()) return SearchResults(emptyList(), emptyList(), emptyList(), emptyList())
        return SearchResults(
            channels = channels.filter { matches(w, it.name + " " + (it.group ?: "")) }.take(limit),
            games = games.filter { matches(w, "${it.home} ${it.away} ${it.league.label}") }.distinctBy { it.key }.take(limit),
            movies = movies.filter { matches(w, it.name) }.distinctBy { it.id }.take(limit),
            series = series.filter { matches(w, it.name) }.distinctBy { it.id }.take(limit),
        )
    }
}
