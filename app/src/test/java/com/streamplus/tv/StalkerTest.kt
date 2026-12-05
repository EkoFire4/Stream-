package com.streamplus.tv

import com.streamplus.tv.iptv.StalkerAccount
import com.streamplus.tv.iptv.StalkerClient
import com.streamplus.tv.iptv.StalkerLink
import com.streamplus.tv.iptv.StalkerParse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StalkerTest {
    private val account = StalkerAccount("http://host.test/c/", "00:1A:79:12:34:56")

    @Test
    fun parsesAccountLinesAndRejectsBadOnes() {
        assertEquals(account, StalkerAccount.parse("http://host.test/c/ 00-1a-79-12-34-56"))
        assertNull(StalkerAccount.parse("http://host.test/c/"))
        assertNull(StalkerAccount.parse("not a url 00:1A:79:12:34:56"))
        assertNull(StalkerAccount.parse("http://host.test/c/ 00:1A:79"))
    }

    @Test
    fun linkRoundTripsAwkwardCommands() {
        val cmd = "ffmpeg http://localhost/ch/123?a=1&b=2"
        val url = StalkerLink.encode(account, cmd)
        assertTrue(StalkerLink.isStalker(url))
        assertEquals(account to cmd, StalkerLink.decode(url))
        assertNull(StalkerLink.decode("http://plain.example/stream.m3u8"))
    }

    @Test
    fun parsesTokenGenresAndChannelsInBothShapes() {
        assertEquals("abc", StalkerParse.token("""{"js":{"token":"abc"}}"""))
        assertNull(StalkerParse.token("""{"js":{}}"""))
        val genres = StalkerParse.genres("""{"js":[{"id":"1","title":"Sports"}]}""")
        assertEquals("Sports", genres["1"])
        val direct = StalkerParse.channels(
            """{"js":[{"id":7,"name":"Sky One","cmd":"ffmpeg http://x/1","tv_genre_id":"1"}]}""", genres, account,
        )
        val nested = StalkerParse.channels(
            """{"js":{"data":[{"id":"7","name":"Sky One","cmd":"ffmpeg http://x/1","tv_genre_id":"1"}]}}""", genres, account,
        )
        assertEquals("Sky One", direct.single().name)
        assertEquals("Sports", direct.single().group)
        assertEquals(direct.single().url, nested.single().url)
        assertTrue(StalkerParse.channels("""{"js":[{"name":"No command"}]}""", genres, account).isEmpty())
    }

    @Test
    fun linkReplyDropsThePrefix() {
        assertEquals("http://real/stream?token=1", StalkerParse.link("""{"js":{"cmd":"ffmpeg http://real/stream?token=1"}}"""))
        assertNull(StalkerParse.link("""{"js":{"cmd":""}}"""))
    }

    @Test
    fun endpointsCoverTheCommonPortalLayouts() {
        val client = StalkerClient(FakeHttp.ok("{}").client)
        val eps = client.endpoints("http://host.test/c/")
        assertTrue("http://host.test/stalker_portal/server/load.php" in eps)
        assertTrue("http://host.test/portal.php" in eps)
        assertEquals(listOf("http://h.test/x/load.php"), client.endpoints("http://h.test/x/load.php"))
    }

    @Test
    fun loadsChannelsAndResolvesALinkThroughTheHandshake() {
        val http = FakeHttp { req ->
            val action = req.url.queryParameter("action")
            when (action) {
                "handshake" -> 200 to """{"js":{"token":"tok"}}"""
                "get_profile" -> 200 to """{"js":{}}"""
                "get_genres" -> 200 to """{"js":[{"id":"1","title":"News"}]}"""
                "get_all_channels" -> 200 to """{"js":{"data":[{"id":"9","name":"BBC News","cmd":"ffmpeg http://x/9","tv_genre_id":"1"}]}}"""
                "create_link" -> 200 to """{"js":{"cmd":"ffmpeg http://real/9.ts"}}"""
                else -> 404 to ""
            }
        }
        val client = StalkerClient(http.client)
        val channels = runBlocking { client.channels(account) }
        assertEquals("News", channels.single().group)
        val link = runBlocking { client.resolve(channels.single().url) }
        assertEquals("http://real/9.ts", link)
        assertNotNull(http.requests.firstOrNull { it.header("Authorization") == "Bearer tok" })
        assertTrue(http.requests.all { it.header("Cookie")?.contains("mac=00:1A:79:12:34:56") == true })
    }
}
