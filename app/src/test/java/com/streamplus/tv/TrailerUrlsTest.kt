package com.streamplus.tv

import com.streamplus.tv.ui.TrailerUrls
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerUrlsTest {
    @Test
    fun embedAutoplaysMutedWithAnOrigin() {
        val url = TrailerUrls.embed("abc123", muted = true)
        assertTrue(url.startsWith("https://www.youtube.com/embed/abc123?"))
        assertTrue("autoplay=1" in url && "mute=1" in url && "origin=" in url)
        assertTrue("mute=0" in TrailerUrls.embed("abc123", muted = false))
    }
}
