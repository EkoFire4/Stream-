package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Playlists
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistsTest {
    private fun channel(name: String, url: String) = Channel(id = name, name = name, url = url, group = null, logo = null)

    @Test
    fun urlsPutThePrimaryFirstAndDropBlanksAndRepeats() {
        val urls = Playlists.urls(
            " http://a/one.m3u ",
            listOf("http://b/two.m3u", "", "  ", "http://a/one.m3u", "http://b/two.m3u"),
        )

        assertEquals(listOf("http://a/one.m3u", "http://b/two.m3u"), urls)
    }

    @Test
    fun urlsWorkWithoutAPrimaryPlaylist() {
        assertEquals(listOf("http://b/two.m3u"), Playlists.urls("", listOf("http://b/two.m3u")))
        assertEquals(emptyList<String>(), Playlists.urls("  ", emptyList()))
    }

    @Test
    fun mergeKeepsOrderAndDropsRepeatedStreams() {
        val first = listOf(channel("One", "http://s/1"), channel("Two", "http://s/2"))
        val second = listOf(channel("Two again", "http://s/2"), channel("Three", "http://s/3"))

        val merged = Playlists.merge(listOf(first, second))

        assertEquals(listOf("One", "Two", "Three"), merged.map { it.name })
    }

    @Test
    fun mergeKeepsDifferentStreamsWithTheSameName() {
        val merged = Playlists.merge(
            listOf(listOf(channel("BBC One", "http://a/1")), listOf(channel("BBC One", "http://b/1"))),
        )

        assertEquals(2, merged.size)
    }

    @Test
    fun mergeOfNothingIsEmpty() {
        assertEquals(0, Playlists.merge(emptyList()).size)
    }

    @Test
    fun toggleAddsToTheEndThenRemoves() {
        val added = Playlists.toggle(listOf("a", "b"), "c")
        assertEquals(listOf("a", "b", "c"), added)
        assertEquals(listOf("a", "c"), Playlists.toggle(added, "b"))
    }

    @Test
    fun favouritesFollowStarOrderAndSkipChannelsThatAreGone() {
        val channels = listOf(channel("One", "http://s/1"), channel("Two", "http://s/2"), channel("Three", "http://s/3"))

        val favourites = Playlists.favourites(channels, listOf("http://s/3", "http://gone/9", "http://s/1"))

        assertEquals(listOf("Three", "One"), favourites.map { it.name })
    }
}
