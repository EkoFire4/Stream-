package com.streamplus.tv

import com.streamplus.tv.iptv.PlaylistCache
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistCacheTest {
    private fun folder(): File = kotlin.io.path.createTempDirectory("playlists").toFile()

    @Test
    fun savedPlaylistComesBack() {
        val cache = PlaylistCache(folder())

        cache.save("http://p/list.m3u?u=a&p=b", "#EXTM3U\n#EXTINF:-1,One\nhttp://s/1")

        assertEquals("#EXTM3U\n#EXTINF:-1,One\nhttp://s/1", cache.load("http://p/list.m3u?u=a&p=b"))
    }

    @Test
    fun unknownOrBlankPlaylistGivesNothing() {
        val cache = PlaylistCache(folder())

        cache.save("http://p/blank", "   ")

        assertNull(cache.load("http://p/blank"))
        assertNull(cache.load("http://p/never"))
    }

    @Test
    fun newCopyReplacesTheOldOne() {
        val cache = PlaylistCache(folder())
        cache.save("http://p/x", "old")
        cache.save("http://p/x", "new")

        assertEquals("new", cache.load("http://p/x"))
    }
}
