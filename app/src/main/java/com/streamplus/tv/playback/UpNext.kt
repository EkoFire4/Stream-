package com.streamplus.tv.playback

import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.AddonStream
import com.streamplus.tv.addons.Episode
import com.streamplus.tv.addons.StreamGroups
import com.streamplus.tv.addons.StreamResult
import com.streamplus.tv.iptv.Channel

/** What the player needs to know about the thing it is playing, beyond the link itself. */
data class PlayExtras(val upNext: UpNext? = null, val episode: Boolean = false, val watchedId: String? = null)

/** The next episode: [label] to show, and [load] to find its streams when it's time. */
data class UpNext(val label: String, val load: suspend () -> UpNextPlay?)

data class UpNextPlay(val channel: Channel, val alternates: List<Channel>, val extras: PlayExtras)

/** Series helpers and the rules for when the player shows its overlays. Pure logic. */
object UpNexts {
    const val END_CARD_MS = 20_000L
    const val COUNTDOWN_SECONDS = 10
    private const val INTRO_FROM_MS = 10_000L
    private const val INTRO_UNTIL_MS = 240_000L

    /** The episode after [current], or null for the last one. Specials (season 0) don't lead into the next season. */
    fun nextEpisode(list: List<Episode>, current: Episode): Episode? {
        val ordered = list.sortedWith(compareBy({ if (it.season == 0) Int.MAX_VALUE else it.season }, { it.number }))
        val index = ordered.indexOfFirst { it.id == current.id }
        if (index < 0) return null
        val next = ordered.getOrNull(index + 1) ?: return null
        return next.takeIf { (it.season == 0) == (current.season == 0) }
    }

    /** All playable streams in the order to try them, with [preferredSource] first so quality stays steady across episodes. */
    fun order(streams: List<AddonStream>, preferredSource: String?): List<AddonStream> {
        val groups = StreamGroups.build(streams.filter { it.url != null })
        val first = groups.filter { it.source == preferredSource }
        val rest = groups.filter { it.source != preferredSource }
        return (first + rest).flatMap { it.streams }
    }

    fun showSkipIntro(episode: Boolean, skipSeconds: Int, positionMs: Long, dismissed: Boolean): Boolean =
        episode && skipSeconds > 0 && !dismissed && positionMs in INTRO_FROM_MS..INTRO_UNTIL_MS

    fun showEndCard(hasNext: Boolean, positionMs: Long, durationMs: Long, ended: Boolean): Boolean =
        hasNext && (ended || (durationMs > 120_000L && durationMs - positionMs in 0..END_CARD_MS))

    /** The next-episode step for [episode], or null when it is the last. [source] is the addon the current stream came from. */
    fun upNextFor(
        item: AddonItem,
        episodes: List<Episode>,
        episode: Episode,
        source: String?,
        loadStreams: suspend (AddonItem, String) -> StreamResult,
    ): UpNext? {
        val next = nextEpisode(episodes, episode) ?: return null
        return UpNext("S${next.season} E${next.number}  ·  ${next.title}") {
            val result = runCatching { loadStreams(item, next.id) }.getOrNull() ?: return@UpNext null
            val ordered = order(result.streams, source)
            val first = ordered.firstOrNull() ?: return@UpNext null
            fun channel(url: String) = Channel(
                id = url,
                name = "${item.name}  S${next.season} E${next.number}",
                url = url,
                group = "Addon",
                logo = item.poster,
                live = false,
            )
            UpNextPlay(
                channel = channel(first.url.orEmpty()),
                alternates = ordered.drop(1).mapNotNull { it.url }.map(::channel),
                extras = PlayExtras(upNextFor(item, episodes, next, first.source, loadStreams), episode = true, watchedId = next.id),
            )
        }
    }
}
