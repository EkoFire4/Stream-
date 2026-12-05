package com.streamplus.tv

import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.CatchupInfo
import com.streamplus.tv.iptv.Xtream
import com.streamplus.tv.iptv.XtreamAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XtreamTest {
    private val account = XtreamAccount("http://host.test:8080", "u1", "p1")
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val now = 1_800_000_000_000L

    @Test
    fun readsAccountFromPlaylistLinkOnly() {
        assertEquals(account, Xtream.fromPlaylistUrl("http://host.test:8080/get.php?username=u1&password=p1&type=m3u_plus"))
        assertEquals(XtreamAccount("https://h.test", "a", "b"), Xtream.fromPlaylistUrl("https://h.test/get.php?username=a&password=b"))
        assertNull(Xtream.fromPlaylistUrl("http://host.test/list.m3u"))
        assertNull(Xtream.fromPlaylistUrl("not a url"))
    }

    @Test
    fun findsStreamIdInBothLinkStyles() {
        assertEquals(123, Xtream.streamId("http://host.test:8080/live/u1/p1/123.m3u8", account))
        assertEquals(45, Xtream.streamId("http://host.test:8080/u1/p1/45", account))
        assertNull(Xtream.streamId("http://host.test:8080/live/other/p1/123.m3u8", account))
        assertNull(Xtream.streamId("http://elsewhere.test:8080/live/u1/p1/123.m3u8", account))
    }

    @Test
    fun archiveListKeepsOnlyChannelsWithAnArchive() {
        val body = """[
            {"stream_id":1,"tv_archive":1,"tv_archive_duration":"3"},
            {"stream_id":"2","tv_archive":"1","tv_archive_duration":0},
            {"stream_id":3,"tv_archive":0,"tv_archive_duration":"7"},
            {"name":"no id","tv_archive":1}
        ]"""
        assertEquals(mapOf(1 to 3, 2 to 1), Xtream.parseArchive(body))
        assertEquals(emptyMap<Int, Int>(), Xtream.parseArchive("not json"))
    }

    @Test
    fun replayLinkOnlyForFinishedProgrammesInsideTheArchive() {
        val info = CatchupInfo(account, 123, days = 2)
        val done = Programme("c", "Show", "", now - 5 * hour, now - 4 * hour)
        val url = Xtream.catchupUrl(info, done, now)!!
        assertEquals(true, url.startsWith("http://host.test:8080/timeshift/u1/p1/60/"))
        assertEquals(true, url.endsWith("/123.ts"))
        val airing = Programme("c", "Live", "", now - hour, now + hour)
        assertNull(Xtream.catchupUrl(info, airing, now))
        val old = Programme("c", "Old", "", now - 3 * day, now - 3 * day + hour)
        assertNull(Xtream.catchupUrl(info, old, now))
    }

    @Test
    fun startTimeIsWrittenInUtc() {
        val info = CatchupInfo(account, 9, days = 7)
        val start = 1_700_000_000_000L
        val p = Programme("c", "T", "", start, start + 90 * 60_000L)
        val url = Xtream.catchupUrl(info, p, start + day)!!
        assertEquals("http://host.test:8080/timeshift/u1/p1/90/2023-11-14:22-13/9.ts", url)
    }
}
