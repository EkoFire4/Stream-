package com.streamplus.tv

import com.streamplus.tv.addons.AddonCatalog
import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.AddonManifest
import com.streamplus.tv.addons.AddonUrls
import com.streamplus.tv.addons.StremioClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StremioClientTest {
    private val manifestJson = """
        {"id":"x","name":"Cinemeta","types":["movie","series"],"idPrefixes":["tt"],
         "resources":["catalog",{"name":"stream","types":["movie"],"idPrefixes":["tt","kitsu"]},{"name":"meta"}],
         "catalogs":[
           {"type":"movie","id":"top","name":"Popular"},
           {"type":"series","id":"top"},
           {"type":"movie","id":"search","name":"Search","extra":[{"name":"search","isRequired":true}]},
           {"type":"movie","id":"genre","name":"Genre","extraRequired":["genre"]},
           {"type":"movie","id":"opt","name":"Optional","extra":[{"name":"skip","isRequired":false}]}
         ]}
    """.trimIndent()

    @Test
    fun manifestNormalisesTheLinkBeforeRequesting() {
        val http = FakeHttp.ok(manifestJson)

        val manifest = runBlocking { StremioClient(http.client).manifest("stremio://addon.example.com/manifest.json") }

        assertEquals("https://addon.example.com", manifest.base)
        assertEquals("https://addon.example.com/manifest.json", http.requests.single().url.toString())
    }

    @Test
    fun manifestReadsObjectStyleStreamResource() {
        val http = FakeHttp.ok(manifestJson)

        val manifest = runBlocking { StremioClient(http.client).manifest("https://addon.example.com") }

        assertEquals("Cinemeta", manifest.name)
        assertTrue(manifest.providesStreams)
        assertEquals(setOf("movie"), manifest.streamTypes)
        assertEquals(listOf("tt", "kitsu"), manifest.idPrefixes)
    }

    @Test
    fun manifestSkipsCatalogsThatNeedExtraInput() {
        val http = FakeHttp.ok(manifestJson)

        val manifest = runBlocking { StremioClient(http.client).manifest("https://addon.example.com") }

        assertEquals(listOf("top", "top", "opt"), manifest.catalogs.map { it.id })
        assertEquals(listOf("movie", "series", "movie"), manifest.catalogs.map { it.type })
        assertEquals("Popular", manifest.catalogs[0].name)
        assertEquals("top", manifest.catalogs[1].name)
    }

    @Test
    fun manifestWithPlainStreamResourceInheritsTopLevelTypes() {
        val json = """
            {"name":"Plain","types":["movie","series"],"idPrefixes":["tt"],"resources":["stream"]}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val manifest = runBlocking { StremioClient(http.client).manifest("https://plain.example.com/") }

        assertTrue(manifest.providesStreams)
        assertEquals(setOf("movie", "series"), manifest.streamTypes)
        assertEquals(listOf("tt"), manifest.idPrefixes)
    }

    @Test
    fun manifestWithoutStreamResourceDoesNotProvideStreams() {
        val http = FakeHttp.ok("""{"name":"Catalog only","types":["movie"],"resources":["catalog"]}""")

        val manifest = runBlocking { StremioClient(http.client).manifest("https://c.example.com") }

        assertFalse(manifest.providesStreams)
        assertTrue(manifest.streamTypes.isEmpty())
    }

    @Test
    fun manifestRejectsLinksThatAreNotAddons() {
        val http = FakeHttp.ok("""{"hello":"world"}""")

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { StremioClient(http.client).manifest("https://example.com") }
        }

        assertEquals("That link isn't a Stremio addon", error.message)
    }

    @Test
    fun manifestRejectsNonObjectResponses() {
        val http = FakeHttp.ok("[]")

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { StremioClient(http.client).manifest("https://example.com") }
        }

        assertEquals("Unexpected addon response", error.message)
    }

    @Test
    fun manifestReportsHttpErrors() {
        val http = FakeHttp.status(404)

        val error = assertThrows(IllegalStateException::class.java) {
            runBlocking { StremioClient(http.client).manifest("https://example.com") }
        }

        assertEquals("Addon returned 404", error.message)
    }

    private val manifest = AddonManifest(
        base = "https://addon.example.com",
        name = "Cinemeta",
        catalogs = emptyList(),
        providesStreams = true,
        streamTypes = setOf("movie", "series"),
        idPrefixes = listOf("tt"),
    )

    private fun item(type: String) = AddonItem(
        id = "tt123", type = type, name = "N", poster = null, background = null,
        description = "", year = "", rating = "", addonBase = manifest.base,
    )

    @Test
    fun encodeMatchesAndroidUriEncoding() {
        assertEquals("tt0111161", AddonUrls.encode("tt0111161"))
        assertEquals("tt1:1:2", AddonUrls.encode("tt1:1:2", ":"))
        assertEquals("tt1%3A1%3A2", AddonUrls.encode("tt1:1:2"))
        assertEquals("a%20b%2Fc", AddonUrls.encode("a b/c"))
        assertEquals("%C3%A9", AddonUrls.encode("\u00e9"))
        assertEquals("_-!.~'()*", AddonUrls.encode("_-!.~'()*"))
        assertEquals("100%25", AddonUrls.encode("100%"))
    }

    @Test
    fun catalogBuildsRowFromMetas() {
        val json = """
            {"metas":[
              {"id":"tt1","name":"One","type":"movie","poster":"http://p/1.jpg","releaseInfo":"2020","imdbRating":"7.1","description":"d"},
              {"id":"tt2","name":"Two","year":"2019"},
              {"id":"tt3"},
              {"name":"No id"}
            ]}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val row = runBlocking {
            StremioClient(http.client).catalog(manifest, AddonCatalog("movie", "top rated", "Popular"))
        }

        assertEquals("Cinemeta  \u00b7  Popular", row.title)
        assertEquals("/catalog/movie/top%20rated.json", http.requests.single().url.encodedPath)
        assertEquals(listOf("tt1", "tt2"), row.items.map { it.id })
        assertEquals("2020", row.items[0].year)
        assertEquals("7.1", row.items[0].rating)
        assertEquals("http://p/1.jpg", row.items[0].poster)
        assertEquals("movie", row.items[1].type)
        assertEquals("2019", row.items[1].year)
        assertEquals("https://addon.example.com", row.items[0].addonBase)
    }

    @Test
    fun episodesAreSortedBySeasonWithSpecialsLast() {
        val json = """
            {"meta":{"videos":[
              {"id":"tt123:0:1","season":0,"episode":1,"title":"Special"},
              {"id":"tt123:2:1","season":2,"episode":1},
              {"id":"tt123:1:2","season":1,"number":2,"name":"Second"},
              {"id":"tt123:1:1","season":1,"episode":1,"title":"First"},
              {"season":1,"episode":9}
            ]}}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val episodes = runBlocking { StremioClient(http.client).episodes(item("series")) }

        assertEquals(listOf("tt123:1:1", "tt123:1:2", "tt123:2:1", "tt123:0:1"), episodes.map { it.id })
        assertEquals(listOf("First", "Second", "Episode 1", "Special"), episodes.map { it.title })
        assertEquals("/meta/series/tt123.json", http.requests.single().url.encodedPath)
    }

    @Test
    fun episodesAreEmptyWhenThereIsNoMeta() {
        val http = FakeHttp.ok("""{"other":1}""")

        assertEquals(0, runBlocking { StremioClient(http.client).episodes(item("movie")) }.size)
    }

    @Test
    fun streamsKeepOnlyDirectWebLinksPlayable() {
        val json = """
            {"streams":[
              {"url":"https://cdn.example.com/a.mp4","name":"1080p","title":"Great\nrelease"},
              {"infoHash":"abc","name":"Torrent"},
              {"url":"magnet:?xt=urn:btih:abc","title":"Magnet"},
              {"url":"HTTP://cdn.example.com/b.m3u8"}
            ]}
        """.trimIndent()
        val http = FakeHttp.ok(json)

        val streams = runBlocking { StremioClient(http.client).streams(manifest, "series", "tt123:1:2") }

        assertEquals(4, streams.size)
        assertEquals("https://cdn.example.com/a.mp4", streams[0].url)
        assertEquals("Cinemeta  \u00b7  1080p  \u00b7  Great release", streams[0].label)
        assertNull(streams[1].url)
        assertNull(streams[2].url)
        assertEquals("HTTP://cdn.example.com/b.m3u8", streams[3].url)
        assertEquals("Cinemeta", streams[3].label)
        assertEquals("/stream/series/tt123:1:2.json", http.requests.single().url.encodedPath)
    }
}
