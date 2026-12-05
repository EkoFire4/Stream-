package com.streamplus.tv

import com.streamplus.tv.iptv.ProbeResult
import com.streamplus.tv.iptv.StreamProbe
import com.streamplus.tv.net.Diagnostics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamProbeTest {
    @Test
    fun mediaReplyIsOk() {
        assertNull(StreamProbe.classify(206, "video/mp2t", "GGGG"))
        assertNull(StreamProbe.classify(200, "application/vnd.apple.mpegurl", "#EXTM3U"))
    }

    @Test
    fun blockedReplyIsExplained() {
        assertTrue(StreamProbe.classify(403, null, "")!!.contains("VPN"))
        assertNotNull(StreamProbe.classify(200, "text/html; charset=utf-8", "<html>blocked</html>"))
        assertNotNull(StreamProbe.classify(200, null, "  <!DOCTYPE html><body>"))
        assertTrue(StreamProbe.classify(429, null, "")!!.contains("rate"))
    }

    @Test
    fun rankPutsFastestWorkingFirst() {
        val ranked = StreamProbe.rank(
            listOf(
                ProbeResult("a", false, 50, "x"),
                ProbeResult("b", true, 900, "OK"),
                ProbeResult("c", true, 100, "OK"),
            ),
        )
        assertEquals(listOf("c", "b", "a"), ranked.map { it.url })
    }

    @Test
    fun diagnosticsExplainsEachArea() {
        val lines = Diagnostics.lines(
            Diagnostics.Input(true, 1, 120, "Couldn't load 1 of 2 playlists", 0, "Couldn't load scores (timeout).", true, false, null),
        ).toMap()
        assertTrue(lines.getValue("Network").contains("VPN"))
        assertTrue(lines.getValue("Playlists").contains("120 channels kept"))
        assertTrue(lines.getValue("Scores").contains("timeout"))
        assertTrue(lines.getValue("TMDB").contains("no key"))
        assertTrue(lines.getValue("Last trailer").contains("Nothing tried"))
    }
}
