package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelLanguage
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import com.streamplus.tv.sports.SportsIntel
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelLanguageTest {
    private fun rank(name: String, group: String? = null) = ChannelLanguage.rank(name, group)

    @Test
    fun readsCountryTagsAtTheStart() {
        assertEquals(ChannelLanguage.ENGLISH, rank("UK: Sky Sports Main Event"))
        assertEquals(ChannelLanguage.ENGLISH, rank("[US] ESPN 2"))
        assertEquals(ChannelLanguage.OTHER, rank("FR| Canal+ Sport"))
        assertEquals(ChannelLanguage.OTHER, rank("DE - Sky Sport Bundesliga 1"))
        assertEquals(ChannelLanguage.OTHER, rank("ES: LaLiga TV"))
    }

    @Test
    fun readsTheCategoryToo() {
        assertEquals(ChannelLanguage.ENGLISH, rank("Sports 1", "UK | Sports"))
        assertEquals(ChannelLanguage.OTHER, rank("Sports 1", "Arabic Sports"))
    }

    @Test
    fun knowsCommonEnglishBroadcastersAndLeavesTheRestUnknown() {
        assertEquals(ChannelLanguage.ENGLISH, rank("TNT Sports 1 HD"))
        assertEquals(ChannelLanguage.ENGLISH, rank("BBC One"))
        assertEquals(ChannelLanguage.UNKNOWN, rank("Eurosport 1"))
    }

    @Test
    fun anEnglishWordBeatsAForeignTag() {
        assertEquals(ChannelLanguage.ENGLISH, rank("AR| beIN Sports English"))
    }

    @Test
    fun englishChannelsComeFirstAmongRealMatches() {
        val now = 1_000_000L
        val game = Game("1", League.PREMIER_LEAGUE, "Arsenal", "Chelsea", null, null, "in", "", networks = listOf("Sky Sports"))
        fun ch(name: String, url: String) = Channel(id = url, name = name, url = url, group = "", logo = null)
        val matches = SportsIntel.matchGame(
            game,
            listOf(ch("FR| Sky Sports Main Event HD", "fr"), ch("UK| Sky Sports Main Event", "uk")),
            null, emptyMap(), now,
        )
        assertEquals(listOf("uk", "fr"), matches.map { it.channel.url })
    }
}
