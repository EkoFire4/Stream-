package com.streamplus.tv

import com.streamplus.tv.sports.League
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingWebPageTest {
    private fun page(): String {
        val candidates = listOf("../docs/index.html", "docs/index.html")
        val file = candidates.map(::File).first { it.exists() }
        return file.readText()
    }

    @Test
    fun webPageHasEveryFieldTheTvFormHas() {
        val html = page()
        listOf(
            "playlist", "playlists_extra", "stalker_portals", "xtream_logins",
            "epg", "tmdb", "addons", "plugins", "teams",
        ).forEach { name ->
            assertTrue("missing field $name", html.contains("name=\"$name\""))
        }
    }

    @Test
    fun webPageListsEveryLeague() {
        val html = page()
        League.values().forEach { league ->
            assertTrue("missing league ${league.name}", html.contains("value=\"${league.name}\""))
        }
    }

    @Test
    fun webPageIsBrandedSportivaAndPostsToTheTv() {
        val html = page()
        assertTrue(html.contains("Sportiva"))
        assertFalse(html.contains("Stream+"))
        assertTrue(html.contains("method=\"post\""))
        assertTrue(html.contains("leagues_present"))
    }
}
