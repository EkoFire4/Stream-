package com.streamplus.tv.iptv

/**
 * Guards that stop the channel list from emptying when the network changes,
 * for example when a VPN is switched on and every stream fails for a while.
 */
object ChannelSafety {
    /** Above this share of hidden channels we assume the network is at fault, not the channels. */
    const val MAX_HIDDEN_SHARE = 0.4
    private const val MIN_HIDDEN = 5

    /**
     * Drops channels that recently failed, unless that would remove a large part of
     * the list. A mass failure means the connection changed, so nothing is hidden.
     */
    fun hideDead(channels: List<Channel>, health: StreamHealth, now: Long): List<Channel> {
        val alive = channels.filter { health.status(it.url, now) != StreamHealth.Status.Bad }
        val hidden = channels.size - alive.size
        if (hidden >= MIN_HIDDEN && hidden > channels.size * MAX_HIDDEN_SHARE) return channels
        return alive
    }

    /** A reload that came back empty never replaces a list we already have. */
    fun keepPrevious(previous: List<Channel>, fetched: List<Channel>): List<Channel> =
        if (fetched.isEmpty() && previous.isNotEmpty()) previous else fetched
}
