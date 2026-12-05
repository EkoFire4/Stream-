package com.streamplus.tv

import com.streamplus.tv.addons.MdbList
import com.streamplus.tv.history.HistoryEntry
import com.streamplus.tv.history.WatchHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchNextTest {
    private fun e(url: String, pos: Long, dur: Long = 100_000L, at: Long = 1L) =
        HistoryEntry(url, "T$url", null, pos, dur, at)

    @Test
    fun startedItemsAreKeptNewestFirst() {
        var list = WatchHistory.record(emptyList(), e("a", 40_000))
        list = WatchHistory.record(list, e("b", 50_000))
        list = WatchHistory.record(list, e("a", 60_000))
        assertEquals(listOf("a", "b"), list.map { it.url })
        assertEquals(60_000L, list.first().positionMs)
    }

    @Test
    fun barelyStartedAndFinishedItemsDoNotStay() {
        val started = WatchHistory.record(emptyList(), e("a", 40_000))
        assertEquals(started, WatchHistory.record(started, e("a", 5_000)))
        assertTrue(WatchHistory.record(started, e("a", 97_000)).isEmpty())
        assertTrue(WatchHistory.record(emptyList(), e("x", 50_000, dur = 0)).isEmpty())
    }

    @Test
    fun historyIsCappedAndRoundTrips() {
        var list = emptyList<HistoryEntry>()
        for (i in 1..40) list = WatchHistory.record(list, e("u$i", 40_000))
        assertEquals(WatchHistory.MAX_ENTRIES, list.size)
        assertEquals("u40", list.first().url)
        assertEquals(list, WatchHistory.decode(WatchHistory.encode(list)))
        assertTrue(WatchHistory.decode("not json").isEmpty())
    }

    @Test
    fun resumeRewindsAFewSeconds() {
        val list = WatchHistory.record(emptyList(), e("a", 60_000))
        assertEquals(55_000L, WatchHistory.resumeAt(list, "a"))
        assertEquals(0L, WatchHistory.resumeAt(list, "zzz"))
    }

    @Test
    fun mdblistRatingsComeOutInAFixedOrder() {
        val body = """{"ratings":[{"source":"tomatoes","value":91},{"source":"imdb","value":7.84},{"source":"metacritic","value":null},{"source":"trakt","value":0}]}"""
        val scores = MdbList.parse(body)
        assertEquals(listOf("IMDb", "Rotten Tomatoes"), scores.map { it.label })
        assertEquals("IMDb 7.8   Rotten Tomatoes 91", MdbList.summary(scores))
        assertTrue(MdbList.parse("oops").isEmpty())
    }
}
