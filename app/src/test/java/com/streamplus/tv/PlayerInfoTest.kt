package com.streamplus.tv

import com.streamplus.tv.playback.PlayerInfo
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerInfoTest {
    @Test
    fun progressRunsFromZeroToOneAndStaysInRange() {
        assertEquals(0f, PlayerInfo.progress(1_000, 3_000, 500), 0.001f)
        assertEquals(0.5f, PlayerInfo.progress(1_000, 3_000, 2_000), 0.001f)
        assertEquals(1f, PlayerInfo.progress(1_000, 3_000, 9_000), 0.001f)
    }

    @Test
    fun programmeWithNoLengthCountsAsNotStarted() {
        assertEquals(0f, PlayerInfo.progress(5_000, 5_000, 6_000), 0.001f)
    }

    @Test
    fun clockIsTwentyFourHour() {
        // 19:30 UTC on 2026-12-05.
        val millis = 1_796_499_000_000L
        assertEquals("19:30", PlayerInfo.clock(millis, TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun minutesLeftNeverGoesNegative() {
        assertEquals(10, PlayerInfo.minutesLeft(600_000, 0))
        assertEquals(0, PlayerInfo.minutesLeft(0, 600_000))
    }
}
