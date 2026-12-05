package com.streamplus.tv.history

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A film or episode the person started and has not finished. */
@Serializable
data class HistoryEntry(
    val url: String,
    val name: String,
    val logo: String? = null,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Pure logic behind "Continue watching". No Android classes. */
object WatchHistory {
    const val MAX_ENTRIES = 30
    const val MIN_START_MS = 30_000L
    const val FINISHED_FRACTION = 0.95f
    private const val REWIND_MS = 5_000L
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Returns [list] with [entry] on top. Barely started items are ignored, and finished
     * items are removed, so only things worth resuming stay.
     */
    fun record(list: List<HistoryEntry>, entry: HistoryEntry): List<HistoryEntry> {
        val others = list.filter { it.url != entry.url }
        return when {
            entry.durationMs <= 0 -> list
            entry.fraction >= FINISHED_FRACTION -> others
            entry.positionMs < MIN_START_MS -> list
            else -> (listOf(entry) + others).take(MAX_ENTRIES)
        }
    }

    /** Where to start [url] from: a few seconds before the saved point, or 0. */
    fun resumeAt(list: List<HistoryEntry>, url: String): Long {
        val saved = list.firstOrNull { it.url == url } ?: return 0L
        return (saved.positionMs - REWIND_MS).coerceAtLeast(0L)
    }

    fun remove(list: List<HistoryEntry>, url: String): List<HistoryEntry> = list.filter { it.url != url }

    fun encode(list: List<HistoryEntry>): String = json.encodeToString(ListSerializer(HistoryEntry.serializer()), list)

    fun decode(text: String): List<HistoryEntry> =
        if (text.isBlank()) emptyList()
        else runCatching { json.decodeFromString(ListSerializer(HistoryEntry.serializer()), text) }.getOrDefault(emptyList())
}
