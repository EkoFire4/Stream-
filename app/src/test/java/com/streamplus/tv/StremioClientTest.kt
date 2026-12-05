package com.streamplus.tv

import com.streamplus.tv.addons.StremioClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
