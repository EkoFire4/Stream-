package com.streamplus.tv

import com.streamplus.tv.recording.HlsPlan
import com.streamplus.tv.recording.RecStatus
import com.streamplus.tv.recording.Recording
import com.streamplus.tv.recording.RecordingCodec
import com.streamplus.tv.recording.RecordingPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingTest {
    private fun rec(id: String, start: Long, stop: Long, status: RecStatus = RecStatus.Scheduled, url: String = "u") =
        Recording(id, "BBC One", url, "News at Ten", start, stop, status)

    @Test
    fun codecRoundTripsAndSurvivesTabsInTitles() {
        val r = rec("a", 1000, 2000, RecStatus.Done).copy(title = "Tab\there", file = "/x/y.ts", bytes = 42, error = null)
        val back = RecordingCodec.decode(RecordingCodec.encode(r))!!
        assertEquals("Tab here", back.title)
        assertEquals(r.copy(title = "Tab here"), back)
        assertNull(RecordingCodec.decode("garbage"))
    }

    @Test
    fun dueMissedAndRestartRules() {
        val list = listOf(rec("now", 0, 100), rec("later", 200, 300), rec("past", 0, 50))
        assertEquals(listOf("now", "past"), RecordingPlan.due(list, 10).map { it.id })
        assertEquals(listOf("past"), RecordingPlan.missed(list, 60).map { it.id })
        val after = RecordingPlan.afterRestart(listOf(rec("x", 0, 9, RecStatus.Recording)))
        assertEquals(RecStatus.Failed, after.single().status)
    }

    @Test
    fun overlapOnlyCountsActiveRecordingsOnTheSameChannel() {
        val list = listOf(rec("a", 100, 200), rec("b", 100, 200, RecStatus.Done, "other"))
        assertTrue(RecordingPlan.overlaps(list, "u", 150, 250))
        assertFalse(RecordingPlan.overlaps(list, "u", 200, 300))
        assertFalse(RecordingPlan.overlaps(list, "other", 150, 250))
    }

    @Test
    fun fileNamesAreSafe() {
        val name = RecordingPlan.fileName(rec("a", 1_700_000_000_000L, 1_700_000_100_000L).copy(channelName = "UK: BBC/One?", title = "Q&A <live>"))
        assertTrue(name.endsWith(".ts"))
        assertTrue(name.none { it in ":/?&<>" })
    }

    @Test
    fun readsHlsPlaylists() {
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\nlow/index.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=2400000\nhigh/index.m3u8\n"
        assertTrue(HlsPlan.isMaster(master))
        assertEquals("http://h.test/live/high/index.m3u8", HlsPlan.bestVariant("http://h.test/live/master.m3u8", master))
        val media = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\nseg1.ts\n#EXTINF:4,\nhttp://cdn.test/seg2.ts\n"
        assertEquals(listOf("http://h.test/live/seg1.ts", "http://cdn.test/seg2.ts"), HlsPlan.segments("http://h.test/live/index.m3u8", media))
        assertEquals(4000L, HlsPlan.targetDurationMs(media))
        assertFalse(HlsPlan.hasEnded(media))
        assertTrue(HlsPlan.isEncrypted("#EXT-X-KEY:METHOD=AES-128,URI=\"k\""))
        assertFalse(HlsPlan.isEncrypted("#EXT-X-KEY:METHOD=NONE"))
        assertTrue(HlsPlan.looksHls("http://h.test/a.m3u8?token=1"))
    }
}
