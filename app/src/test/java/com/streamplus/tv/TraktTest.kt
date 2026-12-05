package com.streamplus.tv

import com.streamplus.tv.trakt.Poll
import com.streamplus.tv.trakt.TraktJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TraktTest {
    @Test
    fun deviceCodeIsRead() {
        val c = TraktJson.parseDeviceCode("""{"device_code":"d","user_code":"AB12CD34","verification_url":"https://trakt.tv/activate","expires_in":600,"interval":5}""")!!
        assertEquals("AB12CD34", c.userCode)
        assertEquals(5, c.interval)
        assertNull(TraktJson.parseDeviceCode("nope"))
    }

    @Test
    fun tokenExpiryIsCreatedPlusLifetimeInMillis() {
        val t = TraktJson.parseToken("""{"access_token":"a","refresh_token":"r","expires_in":100,"created_at":1000}""")!!
        assertEquals(1_100_000L, t.expiresAtMillis)
        assertEquals("r", t.refresh)
        assertNull(TraktJson.parseToken("""{"access_token":"a"}"""))
    }

    @Test
    fun pollRepliesAreClassified() {
        val ok = """{"access_token":"a","refresh_token":"r","expires_in":1,"created_at":1}"""
        assertTrue(TraktJson.classifyPoll(200, ok) is Poll.Granted)
        assertTrue(TraktJson.classifyPoll(200, "junk") is Poll.Failed)
        assertEquals(Poll.Pending, TraktJson.classifyPoll(400, ""))
        assertEquals(Poll.SlowDown, TraktJson.classifyPoll(429, ""))
        listOf(404, 409, 410, 418, 500).forEach { assertTrue(TraktJson.classifyPoll(it, "") is Poll.Failed) }
    }

    @Test
    fun refreshIsNeededWhenExpiryIsNearOrUnknown() {
        assertTrue(TraktJson.needsRefresh(0L, 1_000L))
        assertTrue(TraktJson.needsRefresh(1_000L + 3_600_000L, 1_000L))
        assertFalse(TraktJson.needsRefresh(1_000L + 3 * 24 * 3_600_000L, 1_000L))
    }

    @Test
    fun watchedMoviesAndEpisodesBecomeAppIds() {
        val movies = """[{"plays":1,"movie":{"title":"A","ids":{"imdb":"tt1"}}},{"movie":{"ids":{"imdb":null}}},{"movie":{"ids":{"trakt":5}}}]"""
        val shows = """[{"show":{"ids":{"imdb":"tt9"}},"seasons":[{"number":0,"episodes":[{"number":1}]},{"number":1,"episodes":[{"number":1},{"number":2}]}]}]"""
        assertEquals(listOf("tt1", "tt9:1:1", "tt9:1:2"), TraktJson.watchedIds(movies, shows))
        assertTrue(TraktJson.watchedIds("junk", "[]").isEmpty())
    }

    @Test
    fun historyBodyGroupsEpisodesAndSkipsUnusableIds() {
        assertNull(TraktJson.historyBody(listOf("custom", "tt1:x:y")))
        val body = TraktJson.historyBody(listOf("tt1", "tt9:1:1", "tt9:1:2", "tt9:2:1", "junk"))!!
        assertNotNull(body)
        assertTrue(body.contains("\"movies\""))
        assertEquals(1, Regex("\"shows\"").findAll(body).count())
        assertEquals(5, Regex("\"number\"").findAll(body).count())
    }
}
