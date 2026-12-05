package com.streamplus.tv

import com.streamplus.tv.media.TmdbLogos
import com.streamplus.tv.ui.SpotlightMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotlightMotionTest {
    @Test
    fun slideWithTrailerStaysLonger() {
        assertTrue(SpotlightMotion.dwellMs(true) > SpotlightMotion.dwellMs(false))
        assertTrue(SpotlightMotion.TRAILER_DELAY_MS < SpotlightMotion.dwellMs(false))
    }

    @Test
    fun reduceMotionTurnsTrailersOff() {
        assertTrue(SpotlightMotion.trailersEnabled(setting = true, reduceMotion = false))
        assertFalse(SpotlightMotion.trailersEnabled(setting = true, reduceMotion = true))
        assertFalse(SpotlightMotion.trailersEnabled(setting = false, reduceMotion = false))
    }

    @Test
    fun zoomRunsOneWayAndIsClamped() {
        assertEquals(1f, SpotlightMotion.zoomAt(0f), 0.0001f)
        assertEquals(SpotlightMotion.ZOOM_END, SpotlightMotion.zoomAt(1f), 0.0001f)
        assertEquals(SpotlightMotion.ZOOM_END, SpotlightMotion.zoomAt(3f), 0.0001f)
        assertEquals(1f, SpotlightMotion.zoomAt(-1f), 0.0001f)
    }

    @Test
    fun neighbouringSlidesDriftOppositeWays() {
        assertNotEquals(SpotlightMotion.panDirection(10), SpotlightMotion.panDirection(11))
    }

    @Test
    fun logoPrefersEnglishThenNeutralThenVotes() {
        val body = """{"logos":[
            {"file_path":"/fr.png","iso_639_1":"fr","vote_average":9.0},
            {"file_path":"/none.png","iso_639_1":null,"vote_average":8.0},
            {"file_path":"/en-low.png","iso_639_1":"en","vote_average":1.0},
            {"file_path":"/en-high.png","iso_639_1":"en","vote_average":5.0},
            {"file_path":"/en.svg","iso_639_1":"en","vote_average":99.0}
        ]}"""
        assertEquals("/en-high.png", TmdbLogos.pick(body))
    }

    @Test
    fun logoFallsBackToNeutralAndHandlesNothing() {
        assertEquals("/none.png", TmdbLogos.pick("""{"logos":[{"file_path":"/fr.png","iso_639_1":"fr"},{"file_path":"/none.png"}]}"""))
        assertNull(TmdbLogos.pick("""{"logos":[]}"""))
        assertNull(TmdbLogos.pick("not json"))
        assertEquals("https://image.tmdb.org/t/p/w500/a.png", TmdbLogos.url("/a.png"))
    }
}
