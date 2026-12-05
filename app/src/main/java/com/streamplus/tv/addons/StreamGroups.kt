package com.streamplus.tv.addons

/** The streams from one addon, best first. */
data class StreamGroup(val source: String, val streams: List<AddonStream>)

/** Arranges addon streams into one group per source, ordered by how likely they are to work. Pure logic. */
object StreamGroups {
    private const val OTHER = "Other"

    /** 0 is best: 4K, then 1080p, 720p, anything else, and lastly camera or telesync copies. */
    fun quality(text: String): Int {
        val t = text.lowercase()
        return when {
            Regex("""\b(cam|camrip|hdcam|ts|telesync|tc)\b""").containsMatchIn(t) -> 4
            "2160" in t || "4k" in t || "uhd" in t -> 0
            "1080" in t -> 1
            "720" in t -> 2
            else -> 3
        }
    }

    /**
     * Groups keep the order the addons were added in. Inside a group, links that worked
     * lately come first, links that just failed come last, and higher quality wins ties.
     */
    fun build(streams: List<AddonStream>, order: ((List<AddonStream>) -> List<AddonStream>)? = null): List<StreamGroup> =
        streams
            .groupBy { it.source.ifBlank { OTHER } }
            .map { (source, list) ->
                StreamGroup(
                    source,
                    order?.invoke(list) ?: list.sortedWith(compareBy<AddonStream>({ it.health }, { quality(it.detail.ifBlank { it.label }) })),
                )
            }
}
