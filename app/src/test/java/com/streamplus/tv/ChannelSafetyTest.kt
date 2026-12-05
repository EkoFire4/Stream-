package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelSafety
import com.streamplus.tv.iptv.StreamHealth
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelSafetyTest {
    private fun channels(n: Int) = (1..n).map { Channel("$it", "Ch $it", "http://x/$it", null, null) }

    @Test
    fun hidesAFewDeadChannels() {
        val all = channels(20)
        val health = StreamHealth()
        health.recordFailure("http://x/1", 0)
        health.recordFailure("http://x/2", 0)
        assertEquals(18, ChannelSafety.hideDead(all, health, 1000).size)
    }

    @Test
    fun keepsEverythingWhenMostChannelsFailAtOnce() {
        val all = channels(20)
        val health = StreamHealth()
        all.take(15).forEach { health.recordFailure(it.url, 0) }
        assertEquals(20, ChannelSafety.hideDead(all, health, 1000).size)
    }

    @Test
    fun emptyReloadKeepsThePreviousList() {
        val old = channels(3)
        assertEquals(old, ChannelSafety.keepPrevious(old, emptyList()))
        assertEquals(channels(2), ChannelSafety.keepPrevious(old, channels(2)))
    }
}
