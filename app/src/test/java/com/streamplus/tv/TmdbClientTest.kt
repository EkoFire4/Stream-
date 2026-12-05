package com.streamplus.tv

import com.streamplus.tv.media.Title
import com.streamplus.tv.media.TmdbClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbClientTest {
    private val listJson = """
        {"results":[
          {"id":1,"title":"Movie One","overview":"o","poster_path":"/p1.jpg","backdrop_path":"/b1.jpg","vote_average":7.5,"release_date":"2024-05-01"},
          {"id":2,"name":"Show Two","overview":"s","poster_path":"/p2.jpg","vote_average":8.1,"first_air_date":"2023-09-15"},
          {"id":3,"title":"No images","overview":"x"}
        ]}
    """.trimIndent()

    private fun title(isTv: Boolean) = Title(5, "T", "", null, null, 0.0, "", isTv)

    private fun videosJson(vararg videos: String) = """{"results":[${videos.joinToString(",")}]}"""

    private fun video(key: String, site: String, type: String, official: Boolean) =
        """{"key":"$key","site":"$site","type":"$type","official":$official}"""

    @Test
    fun listMapsFieldsAndDropsTitlesWithoutImages() {
        val http = FakeHttp.ok(listJson)

        val titles = runBlocking { TmdbClient(http.client, "abc123").popular(tv = true) }

        assertEquals(2, titles.size)
        val show = titles[1]
        assertEquals("Show Two", show.name)
        assertEquals("2023", show.year)
        assertEquals(8.1, show.rating, 0.0001)
        assertTrue(show.isTv)
        assertEquals("https://image.tmdb.org/t/p/w342/p2.jpg", show.posterUrl)
        assertNull(show.backdropUrl)

        val movie = titles[0]
        assertEquals("Movie One", movie.name)
        assertEquals("2024", movie.year)
        assertEquals("https://image.tmdb.org/t/p/w1280/b1.jpg", movie.backdropUrl)
    }

    @Test
    fun trendingPicksTheRightEndpointForMoviesAndShows() {
        val http = FakeHttp.ok("""{"results":[]}""")
        val client = TmdbClient(http.client, "abc123")

        runBlocking {
            client.trending(tv = false)
            client.trending(tv = true)
            client.popular(tv = false)
            client.popular(tv = true)
        }

        assertEquals(
            listOf("/3/trending/movie/week", "/3/trending/tv/week", "/3/movie/popular", "/3/tv/popular"),
            http.requests.map { it.url.encodedPath },
        )
    }

    @Test
    fun plainApiKeyGoesInTheQueryString() {
        val http = FakeHttp.ok("""{"results":[]}""")

        runBlocking { TmdbClient(http.client, "abc123").trending(tv = false) }

        val request = http.requests.single()
        assertEquals("abc123", request.url.queryParameter("api_key"))
        assertEquals("en-GB", request.url.queryParameter("language"))
        assertNull(request.header("Authorization"))
    }

    @Test
    fun readAccessTokenGoesInTheAuthorizationHeader() {
        val http = FakeHttp.ok("""{"results":[]}""")
        val token = "eyJhbGciOi.test.token"

        runBlocking { TmdbClient(http.client, token).trending(tv = false) }

        val request = http.requests.single()
        assertEquals("Bearer $token", request.header("Authorization"))
        assertNull(request.url.queryParameter("api_key"))
    }

    @Test
    fun rejectedKeyGivesAFriendlyError() {
        val http = FakeHttp.status(401)

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { TmdbClient(http.client, "bad").trending(tv = false) }
        }

        assertEquals("TMDB rejected that API key", error.message)
    }

    @Test
    fun otherHttpErrorsIncludeTheStatusCode() {
        val http = FakeHttp.status(500)

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { TmdbClient(http.client, "k").popular(tv = false) }
        }

        assertEquals("TMDB returned 500", error.message)
    }

    @Test
    fun trailerPrefersOfficialYouTubeTrailer() {
        val http = FakeHttp.ok(
            videosJson(
                video("vimeo1", "Vimeo", "Trailer", true),
                video("teaser", "YouTube", "Teaser", true),
                video("unofficial", "YouTube", "Trailer", false),
                video("official", "YouTube", "Trailer", true),
            ),
        )

        val key = runBlocking { TmdbClient(http.client, "k").trailerKey(title(isTv = true)) }

        assertEquals("official", key)
        assertEquals("/3/tv/5/videos", http.requests.single().url.encodedPath)
    }

    @Test
    fun trailerFallsBackToUnofficialThenTeaser() {
        val unofficial = FakeHttp.ok(
            videosJson(
                video("teaser", "YouTube", "Teaser", true),
                video("unofficial", "YouTube", "Trailer", false),
            ),
        )
        val teaserOnly = FakeHttp.ok(videosJson(video("teaser", "YouTube", "Teaser", false)))

        val first = runBlocking { TmdbClient(unofficial.client, "k").trailerKey(title(isTv = false)) }
        val second = runBlocking { TmdbClient(teaserOnly.client, "k").trailerKey(title(isTv = false)) }

        assertEquals("unofficial", first)
        assertEquals("teaser", second)
        assertEquals("/3/movie/5/videos", unofficial.requests.single().url.encodedPath)
    }

    @Test
    fun trailerIsNullWhenNothingPlayableExists() {
        val http = FakeHttp.ok(
            videosJson(
                video("v", "Vimeo", "Trailer", true),
                video("clip", "YouTube", "Clip", true),
            ),
        )

        val key = runBlocking { TmdbClient(http.client, "k").trailerKey(title(isTv = false)) }

        assertNull(key)
        assertFalse(http.requests.isEmpty())
    }
}
