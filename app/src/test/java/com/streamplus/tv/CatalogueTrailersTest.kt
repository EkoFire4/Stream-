package com.streamplus.tv

import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.StremioClient
import com.streamplus.tv.ui.HomeSpotlights
import com.streamplus.tv.ui.Spotlight
import com.streamplus.tv.ui.TrailerUrls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTrailersTest {
    private fun item(id: String, background: String?) =
        AddonItem(id, "movie", "Item $id", null, background, "About", "2026", "7.1", "http://addon")

    @Test
    fun trailersListedByTheAddonComeBestFirstAndBadIdsAreDropped() {
        val meta = Json.parseToJsonElement(
            """{"trailers":[{"source":"abcDEF12345","type":"Teaser"},{"source":"zzzzzzzzzz1","type":"Trailer"}],
                "trailerStreams":[{"ytId":"abcDEF12345"},{"ytId":"bad id!"}]}""",
        ) as JsonObject

        val keys = StremioClient(OkHttpClient()).trailerKeysFrom(meta)

        assertEquals(listOf("zzzzzzzzzz1", "abcDEF12345"), keys)
    }

    @Test
    fun metaWithoutTrailersGivesNone() {
        val meta = Json.parseToJsonElement("""{"name":"x"}""") as JsonObject

        assertTrue(StremioClient(OkHttpClient()).trailerKeysFrom(meta).isEmpty())
    }

    @Test
    fun catalogueTitlesJoinTheSpotlightAfterFilmsAndNeedAPicture() {
        val slides = HomeSpotlights.build(
            games = emptyList(),
            favorites = emptyList(),
            trending = emptyList(),
            catalogue = listOf(item("a", null), item("b", "http://b.jpg"), item("b", "http://b.jpg"), item("c", "http://c.jpg")),
            maxCatalogue = 3,
        )

        assertEquals(listOf("b", "c"), slides.map { (it as Spotlight.Catalogue).item.id })
    }

    @Test
    fun playerErrorsAreExplained() {
        assertEquals("the owner blocked embedding", TrailerUrls.explain(150))
        assertEquals("unknown", TrailerUrls.explain(999))
    }
}
