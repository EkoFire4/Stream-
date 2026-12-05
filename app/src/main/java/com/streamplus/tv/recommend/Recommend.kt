package com.streamplus.tv.recommend

import com.streamplus.tv.library.LibraryItem
import com.streamplus.tv.media.Title

/** A film or series the person has shown interest in, identified by its IMDb number. */
data class Seed(val imdb: String, val isTv: Boolean, val name: String)

/** A tab of suggestions on the Media screen. */
data class RecRow(val label: String, val titles: List<Title>)

/** Turns the library and watched list into suggestions. Pure logic; the TMDB calls happen elsewhere. */
object Recommend {
    const val MAX_SEEDS = 5
    private const val MIN_ROW = 3
    private const val ROW_SIZE = 20

    private fun base(id: String) = id.substringBefore(':')

    /** Newest library items first, then anything watched that isn't in the library. Only real IMDb numbers count. */
    fun seeds(library: List<LibraryItem>, watched: Set<String>, limit: Int = MAX_SEEDS): List<Seed> {
        val out = LinkedHashMap<String, Seed>()
        for (item in library.sortedByDescending { it.addedAt }) {
            val imdb = base(item.id)
            if (!imdb.startsWith("tt") || imdb in out) continue
            out[imdb] = Seed(imdb, item.type == "series", item.name)
        }
        for (id in watched.toList().asReversed()) {
            val imdb = base(id)
            if (!imdb.startsWith("tt") || imdb in out) continue
            out[imdb] = Seed(imdb, id.contains(':'), "")
        }
        return out.values.take(limit)
    }

    private fun norm(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /**
     * One "Recommended for you" tab that favours titles several seeds agree on, plus a
     * "Because you watched X" tab for the first [maxSeedRows] named seeds. Titles already
     * in the library are left out, and a tab needs at least three titles to show.
     */
    fun rows(perSeed: List<Pair<Seed, List<Title>>>, ownedNames: Collection<String>, maxSeedRows: Int = 2): List<RecRow> {
        val owned = ownedNames.map(::norm).toSet()
        val cleaned = perSeed.map { (seed, titles) ->
            seed to titles.filter { norm(it.name) !in owned }.distinctBy { it.id to it.isTv }
        }
        val votes = LinkedHashMap<Pair<Int, Boolean>, Pair<Title, Int>>()
        for ((_, titles) in cleaned) for (t in titles) {
            val key = t.id to t.isTv
            val seen = votes[key]
            votes[key] = if (seen == null) t to 1 else seen.first to seen.second + 1
        }
        val merged = votes.values
            .sortedWith(compareByDescending<Pair<Title, Int>> { it.second }.thenByDescending { it.first.rating })
            .map { it.first }
            .take(ROW_SIZE)
        val rows = ArrayList<RecRow>()
        if (merged.size >= MIN_ROW) rows += RecRow("Recommended for you", merged)
        cleaned.filter { it.first.name.isNotBlank() && it.second.size >= MIN_ROW }
            .take(maxSeedRows)
            .forEach { (seed, titles) -> rows += RecRow("Because you watched ${seed.name}", titles.take(ROW_SIZE)) }
        return rows
    }
}
