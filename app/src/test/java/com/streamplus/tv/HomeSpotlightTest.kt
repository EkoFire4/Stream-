package com.streamplus.tv

import com.streamplus.tv.media.Title
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.ui.HomeSpotlights
import com.streamplus.tv.ui.Spotlight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSpotlightTest {
    private fun game(id: String, home: String, state: String) =
        Game(id, League.PREMIER_LEAGUE, home, "Away$id", null, null, state, "")

    private fun title(id: Int, backdrop: String?) =
        Title(id, "T$id", "", null, backdrop, 7.0, "2026", false)

    @Test
    fun favouriteLiveGameLeadsThenTitlesWithBackdrops() {
        val slides = HomeSpotlights.build(
            games = listOf(game("1", "Other", "in"), game("2", "Arsenal", "in"), game("3", "Arsenal", "pre")),
            favorites = listOf("Arsenal"),
            trending = listOf(title(1, null), title(2, "/b.jpg")),
        )
        assertEquals("2", (slides[0] as Spotlight.Match).game.id)
        assertEquals("1", (slides[1] as Spotlight.Match).game.id)
        assertEquals(2, (slides[2] as Spotlight.Film).title.id)
        assertEquals(3, slides.size)
    }

    @Test
    fun emptyWhenNothingToShow() {
        assertTrue(HomeSpotlights.build(emptyList(), emptyList(), emptyList()).isEmpty())
    }
}
