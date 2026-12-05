package com.streamplus.tv

import com.streamplus.tv.iptv.Playlists
import com.streamplus.tv.iptv.XtreamAccount
import com.streamplus.tv.iptv.XtreamLogin
import com.streamplus.tv.iptv.XtreamStatus
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamLoginTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun parsesServerUserAndPassword() {
        assertEquals(
            XtreamAccount("http://tv.example.com:8080", "bob", "pw1"),
            XtreamLogin.parse("http://tv.example.com:8080 bob pw1"),
        )
    }

    @Test
    fun addsHttpWhenTheSchemeIsMissingAndDropsAnyPath() {
        assertEquals(
            XtreamAccount("http://tv.example.com:8080", "bob", "pw"),
            XtreamLogin.parse("tv.example.com:8080/c/ bob pw"),
        )
        assertEquals(
            XtreamAccount("https://tv.example.com", "bob", "pw"),
            XtreamLogin.parse("https://tv.example.com:443/ bob pw"),
        )
    }

    @Test
    fun readsAPlaylistLinkThatCarriesTheLogin() {
        val account = XtreamLogin.parse("http://tv.example.com:8080/get.php?username=bob&password=pw&type=m3u_plus")
        assertEquals(XtreamAccount("http://tv.example.com:8080", "bob", "pw"), account)
    }

    @Test
    fun rejectsAnythingThatIsNotThreeParts() {
        assertNull(XtreamLogin.parse(""))
        assertNull(XtreamLogin.parse("tv.example.com bob"))
        assertNull(XtreamLogin.parse("tv.example.com bob pw extra"))
        assertNull(XtreamLogin.parse("not a url bob pw"))
    }

    @Test
    fun savedLineParsesBackToTheSameLogin() {
        val account = XtreamAccount("http://tv.example.com:8080", "bob", "pw")
        assertEquals(account, XtreamLogin.parse(XtreamLogin.toLine(account)))
    }

    @Test
    fun playlistLinkEncodesSpecialCharacters() {
        val url = XtreamLogin.playlistUrl(XtreamAccount("http://s.example.com", "bob", "p&w=1"))
        assertEquals("http://s.example.com/get.php?username=bob&password=p%26w%3D1&type=m3u_plus&output=ts", url)
    }

    @Test
    fun playlistLinkIsRecognisedForCatchUp() {
        val account = XtreamAccount("http://s.example.com:8080", "bob", "pw")
        val back = com.streamplus.tv.iptv.Xtream.fromPlaylistUrl(XtreamLogin.playlistUrl(account))
        assertEquals(account, back)
    }

    @Test
    fun loginsJoinThePlaylistListWithoutRepeats() {
        val line = "http://s.example.com bob pw"
        val urls = Playlists.urls("http://a/list.m3u", listOf("http://b/list.m3u"), listOf(line, line, "garbage"))
        assertEquals(
            listOf("http://a/list.m3u", "http://b/list.m3u", "http://s.example.com/get.php?username=bob&password=pw&type=m3u_plus&output=ts"),
            urls,
        )
    }

    @Test
    fun twoArgumentCallStillWorks() {
        assertEquals(listOf("http://a"), Playlists.urls("http://a", emptyList()))
    }

    // Status

    @Test
    fun readsAnActiveAccount() {
        val body = """{"user_info":{"auth":1,"status":"Active","exp_date":"1798675200","max_connections":"2"}}"""
        val status = XtreamLogin.parseStatus(body)!!

        assertTrue(status.accepted)
        assertEquals("Active", status.status)
        assertEquals(1_798_675_200_000L, status.expiresAtMs)
        assertEquals(2, status.maxConnections)
    }

    @Test
    fun readsARejectedLogin() {
        val status = XtreamLogin.parseStatus("""{"user_info":{"auth":0}}""")!!
        assertFalse(status.accepted)
    }

    @Test
    fun noExpiryMeansNoLimit() {
        val status = XtreamLogin.parseStatus("""{"user_info":{"auth":"1","status":"Active","exp_date":null,"max_connections":"1"}}""")!!
        assertNull(status.expiresAtMs)
        assertEquals("Active, 1 screen", status.summary(0, utc))
    }

    @Test
    fun otherReplyIsNotAnXtreamStatus() {
        assertNull(XtreamLogin.parseStatus("<html>nope</html>"))
        assertNull(XtreamLogin.parseStatus("""{"hello":1}"""))
    }

    @Test
    fun summaryDescribesExpiryAndScreens() {
        val future = XtreamStatus(true, "Active", 1_798_675_200_000L, 3)
        assertEquals("Active, expires 31 Dec 2026, 3 screens", future.summary(1_700_000_000_000L, utc))
        val past = XtreamStatus(true, "Active", 1_000_000_000_000L, null)
        assertEquals("Active, expired", past.summary(1_700_000_000_000L, utc))
        val rejected = XtreamStatus(false, "Disabled", null, null)
        assertEquals("The provider didn't accept this login (Disabled)", rejected.summary(0, utc))
    }
}
