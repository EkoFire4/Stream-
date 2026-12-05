package com.streamplus.tv

import com.streamplus.tv.playback.Reconnect
import com.streamplus.tv.playback.Reconnect.Step
import org.junit.Assert.assertEquals
import org.junit.Test

class ReconnectTest {
    private fun next(live: Boolean = true, restart: Boolean = true, failover: Boolean = true, same: Int = 0, total: Int = 0, index: Int = 0, count: Int = 1) =
        Reconnect.next(live, restart, failover, same, total, index, count)

    @Test
    fun aDroppedLiveStreamRetriesTheSameLinkFirst() {
        assertEquals(Step.RetrySame, next(same = 0, count = 3))
        assertEquals(Step.RetrySame, next(same = 2, count = 3))
    }

    @Test
    fun afterRetriesItMovesToAnotherLinkAndWraps() {
        assertEquals(Step.NextLink, next(same = 3, count = 3, index = 0))
        assertEquals(Step.NextLink, next(same = 3, count = 3, index = 2))
        assertEquals(1, Reconnect.nextIndex(0, 3))
        assertEquals(0, Reconnect.nextIndex(2, 3))
    }

    @Test
    fun aSingleLinkKeepsRetryingUntilTheCap() {
        assertEquals(Step.RetrySame, next(same = 5, total = 5, count = 1))
        assertEquals(Step.GiveUp, next(same = 12, total = 12, count = 1))
    }

    @Test
    fun givesUpWhenTheTotalCapIsReached() {
        assertEquals(Step.GiveUp, next(total = Reconnect.LIVE_TOTAL_CAP, count = 3))
        assertEquals(Step.GiveUp, next(live = false, total = Reconnect.FILM_TOTAL_CAP, count = 3))
    }

    @Test
    fun withRestartOffItBehavesLikeBefore() {
        assertEquals(Step.NextLink, next(restart = false, count = 3, index = 0))
        assertEquals(Step.GiveUp, next(restart = false, count = 3, index = 2))
        assertEquals(Step.GiveUp, next(restart = false, count = 1))
    }

    @Test
    fun failoverOffMeansNoOtherLinks() {
        assertEquals(Step.RetrySame, next(failover = false, same = 3, count = 3))
    }

    @Test
    fun waitsGrowThenLevelOff() {
        assertEquals(listOf(1000L, 2000L, 4000L, 8000L, 8000L), (0..4).map { Reconnect.delayMs(it) })
    }
}
