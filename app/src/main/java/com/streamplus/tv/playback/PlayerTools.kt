package com.streamplus.tv.playback

import com.streamplus.tv.iptv.Channel

/** Sleep timer choices and timing. Pure logic. */
object SleepTimer {
    /** Minutes to choose from. 0 is off. */
    val options = listOf(0, 15, 30, 45, 60, 90, 120)
    const val WARNING_MS = 30_000L

    /** The next choice after [minutes], wrapping back to off. */
    fun next(minutes: Int): Int = options[(options.indexOf(minutes).let { if (it < 0) 0 else it } + 1) % options.size]

    fun label(minutes: Int): String = if (minutes == 0) "Off" else "$minutes min"

    /** Deadline in epoch milliseconds, or 0 when off. */
    fun deadline(now: Long, minutes: Int): Long = if (minutes == 0) 0L else now + minutes * 60_000L

    fun remainingMs(deadline: Long, now: Long): Long = if (deadline == 0L) Long.MAX_VALUE else (deadline - now).coerceAtLeast(0L)

    fun shouldWarn(deadline: Long, now: Long): Boolean = deadline != 0L && remainingMs(deadline, now) <= WARNING_MS

    fun expired(deadline: Long, now: Long): Boolean = deadline != 0L && now >= deadline

    /** "12 min left" or "40 s left". */
    fun remainingLabel(deadline: Long, now: Long): String {
        val ms = remainingMs(deadline, now)
        return if (ms >= 60_000L) "${(ms + 59_999L) / 60_000L} min left" else "${(ms + 999L) / 1000L} s left"
    }
}

/** Remembers the last two live channels so one key can flip between them. Pure logic. */
class ChannelFlip {
    var current: Channel? = null
        private set
    var previous: Channel? = null
        private set

    /** Call whenever a live channel starts playing. Replaying the same channel changes nothing. */
    fun visit(channel: Channel) {
        if (current?.url == channel.url) return
        previous = current
        current = channel
    }
}
