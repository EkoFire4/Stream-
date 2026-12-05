package com.streamplus.tv.library

import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.Episode
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A title the person saved to My List. */
@Serializable
data class LibraryItem(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val background: String? = null,
    val description: String = "",
    val year: String = "",
    val rating: String = "",
    val addonBase: String = "",
    val addedAt: Long = 0L,
)

@Serializable
data class LibraryData(val list: List<LibraryItem> = emptyList(), val watched: List<String> = emptyList())

/** My List and watched marks. Pure logic, no Android classes. */
object Library {
    private val json = Json { ignoreUnknownKeys = true }
    const val MAX_WATCHED = 5000

    fun toLibrary(item: AddonItem, now: Long) = LibraryItem(
        item.id, item.type, item.name, item.poster, item.background, item.description, item.year, item.rating, item.addonBase, now,
    )

    fun toAddon(item: LibraryItem) = AddonItem(
        item.id, item.type, item.name, item.poster, item.background, item.description, item.year, item.rating, item.addonBase,
    )

    fun contains(list: List<LibraryItem>, id: String) = list.any { it.id == id }

    /** Adds the item to the top, or removes it when it is already there. */
    fun toggle(list: List<LibraryItem>, item: LibraryItem): List<LibraryItem> =
        if (contains(list, item.id)) list.filterNot { it.id == item.id } else listOf(item) + list

    /** Watched ids with [id] added or removed. Newest last, and trimmed so it can't grow without limit. */
    fun setWatched(watched: List<String>, id: String, on: Boolean): List<String> = when {
        on && id in watched -> watched
        on -> (watched + id).takeLast(MAX_WATCHED)
        else -> watched.filterNot { it == id }
    }

    fun setAllWatched(watched: List<String>, ids: List<String>, on: Boolean): List<String> =
        ids.fold(watched) { acc, id -> setWatched(acc, id, on) }

    /** Episodes watched out of all regular episodes. Specials (season 0) are left out of the count. */
    fun progress(episodes: List<Episode>, watched: Set<String>): Pair<Int, Int> {
        val regular = episodes.filter { it.season > 0 }
        return regular.count { it.id in watched } to regular.size
    }

    /** The first regular episode not yet watched, in season and episode order. Null when all are. */
    fun nextUnwatched(episodes: List<Episode>, watched: Set<String>): Episode? =
        episodes.filter { it.season > 0 }
            .sortedWith(compareBy({ it.season }, { it.number }))
            .firstOrNull { it.id !in watched }

    fun encode(data: LibraryData): String = json.encodeToString(LibraryData.serializer(), data)

    fun decode(text: String): LibraryData =
        if (text.isBlank()) LibraryData()
        else runCatching { json.decodeFromString(LibraryData.serializer(), text) }.getOrDefault(LibraryData())
}
