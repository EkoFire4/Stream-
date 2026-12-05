package com.streamplus.tv

import com.streamplus.tv.addons.AddonCatalog
import com.streamplus.tv.addons.AddonCatalogs
import com.streamplus.tv.addons.AddonUrls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Test

class AddonCataloguesTest {
    private fun parse(text: String) = AddonCatalogs.fromJson(Json.parseToJsonElement(text) as JsonArray)

    @Test
    fun keepsEveryPlainCatalogueNotJustTen() {
        val json = (1..25).joinToString(",", "[", "]") { """{"type":"movie","id":"c$it","name":"Cat $it"}""" }
        assertEquals(25, parse(json).size)
    }

    @Test
    fun requiredGenreBecomesOneRowPerOption() {
        val json = """[{"type":"movie","id":"top","name":"Top","extra":[{"name":"genre","isRequired":true,"options":["Action","Drama"]}]}]"""
        val out = parse(json)
        assertEquals(listOf("Top · Action", "Top · Drama"), out.map { it.name })
        assertEquals("genre", out[0].extraName)
        assertEquals("Drama", out[1].extraValue)
    }

    @Test
    fun searchOnlyCataloguesStayOut() {
        val json = """[{"type":"movie","id":"s","name":"Search","extra":[{"name":"search","isRequired":true}]}]"""
        assertEquals(0, parse(json).size)
    }

    @Test
    fun optionalExtrasDoNotBlockTheCatalogue() {
        val json = """[{"type":"series","id":"p","name":"Popular","extra":[{"name":"genre","options":["A"]},{"name":"skip"}]}]"""
        assertEquals(1, parse(json).size)
    }

    @Test
    fun longOptionListsAreCapped() {
        val opts = (1..40).joinToString(",", "[", "]") { "\"g$it\"" }
        val json = """[{"type":"movie","id":"t","name":"T","extra":[{"name":"genre","isRequired":true,"options":$opts}]}]"""
        assertEquals(AddonCatalogs.MAX_OPTIONS, parse(json).size)
    }

    @Test
    fun pageAddressesFollowTheStremioFormat() {
        val plain = AddonCatalog("movie", "top", "Top")
        assertEquals("https://a/catalog/movie/top.json", AddonUrls.catalog("https://a", plain))
        assertEquals("https://a/catalog/movie/top/skip=100.json", AddonUrls.catalog("https://a", plain, 100))
        val genre = AddonCatalog("movie", "top", "Top", "genre", "Sci-Fi")
        assertEquals("https://a/catalog/movie/top/genre=Sci-Fi&skip=50.json", AddonUrls.catalog("https://a", genre, 50))
        val spaced = AddonCatalog("movie", "top", "Top", "genre", "Film Noir")
        assertEquals("https://a/catalog/movie/top/genre=Film%20Noir.json", AddonUrls.catalog("https://a", spaced))
    }

    @Test
    fun optionalGenreOptionsAreKeptForFiltering() {
        val json = """[{"type":"movie","id":"p","name":"Popular","extra":[{"name":"genre","options":["Action","Drama"]},{"name":"skip"}]}]"""
        assertEquals(listOf("Action", "Drama"), parse(json)[0].genres)
    }

    @Test
    fun genreFilterAndClearBuildTheRightAddress() {
        val c = AddonCatalog("movie", "p", "Popular", genres = listOf("Action"))
        val filtered = AddonUrls.withGenre(c, "Action")
        assertEquals("https://a/catalog/movie/p/genre=Action.json", AddonUrls.catalog("https://a", filtered))
        assertEquals("https://a/catalog/movie/p.json", AddonUrls.catalog("https://a", AddonUrls.withGenre(filtered, null)))
    }
}
