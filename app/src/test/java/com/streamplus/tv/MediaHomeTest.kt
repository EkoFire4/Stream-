package com.streamplus.tv

import com.streamplus.tv.media.Title
import com.streamplus.tv.media.TmdbClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHomeTest {
    private fun title(tv: Boolean) = Title(
        id = 603, name = "X", overview = "", posterPath = null, backdropPath = null,
        rating = 0.0, year = "1999", isTv = tv,
    )

    @Test
    fun movieImdbNumberComesFromTheMovieExternalIds() {
        val http = FakeHttp.ok("""{"id":603,"imdb_id":"tt0133093"}""")

        val id = runBlocking { TmdbClient(http.client, "key").imdbId(title(tv = false)) }

        assertEquals("tt0133093", id)
        val url = http.requests.single().url.toString()
        assertTrue(url, url.contains("/3/movie/603/external_ids"))
    }

    @Test
    fun seriesUsesTheTvExternalIds() {
        val http = FakeHttp.ok("""{"id":603,"imdb_id":"tt0944947"}""")

        runBlocking { TmdbClient(http.client, "key").imdbId(title(tv = true)) }

        assertTrue(http.requests.single().url.toString().contains("/3/tv/603/external_ids"))
    }

    @Test
    fun missingOrOddImdbNumberGivesNull() {
        assertNull(runBlocking { TmdbClient(FakeHttp.ok("""{"id":1}""").client, "k").imdbId(title(false)) })
        assertNull(runBlocking { TmdbClient(FakeHttp.ok("""{"imdb_id":null}""").client, "k").imdbId(title(false)) })
        assertNull(runBlocking { TmdbClient(FakeHttp.ok("""{"imdb_id":"nm0000206"}""").client, "k").imdbId(title(false)) })
    }
}
