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

class TrailerPageTest {
    @Test
    fun pageReportsPlayingAndFailureAndMutesWhenAsked() {
        val html = TrailerUrls.page("abc123", muted = true)
        assertTrue("videoId: 'abc123'" in html)
        assertTrue("Bridge.playing()" in html && "Bridge.failed(" in html)
        assertTrue("mute: 1" in html)
        assertTrue("mute: 0" in TrailerUrls.page("abc123", muted = false))
    }

    @Test
    fun oddKeysCannotBreakOutOfThePage() {
        val html = TrailerUrls.page("a');alert(1);('", muted = true)
        assertTrue("alert(1)" !in html.replace("alert1", ""))
        assertTrue("videoId: 'aalert1'" in html)
    }
}
