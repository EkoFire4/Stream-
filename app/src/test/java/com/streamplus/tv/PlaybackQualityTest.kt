package com.streamplus.tv

import com.streamplus.tv.playback.PlaybackQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQualityTest {
    @Test
    fun frameRateMatchingFollowsTheMode() {
        assertFalse(PlaybackQuality.matchFrameRate("off", live = false))
        assertTrue(PlaybackQuality.matchFrameRate("movies", live = false))
        assertFalse(PlaybackQuality.matchFrameRate("movies", live = true))
        assertTrue(PlaybackQuality.matchFrameRate("always", live = true))
        assertTrue(PlaybackQuality.matchFrameRate("anything else", live = false))
    }

    @Test
    fun subtitleSizesGrowAndUnknownFallsBackToNormal() {
        val sizes = PlaybackQuality.subtitleSizes.map { PlaybackQuality.textFraction(it) }
        assertEquals(sizes.sorted(), sizes)
        assertEquals(PlaybackQuality.textFraction("normal"), PlaybackQuality.textFraction("nope"), 0f)
    }

    @Test
    fun everyStyleHasALookAndTheLightOneIsDarkOnLight() {
        PlaybackQuality.subtitleStyles.forEach { PlaybackQuality.look(it) }
        val light = PlaybackQuality.look("light")
        assertEquals(0xFF000000.toInt(), light.text)
        assertTrue((light.background ushr 24) > 0xC0)
        assertEquals(1, PlaybackQuality.look("yellow").edge)
        assertEquals(2, PlaybackQuality.look("unknown").edge)
    }

    @Test
    fun everyOptionHasALabel() {
        (PlaybackQuality.audioOutputs.map(PlaybackQuality::audioLabel) +
            PlaybackQuality.frameModes.map(PlaybackQuality::frameLabel) +
            PlaybackQuality.subtitleSizes.map(PlaybackQuality::sizeLabel) +
            PlaybackQuality.subtitleStyles.map(PlaybackQuality::styleLabel)).forEach { assertTrue(it.isNotBlank()) }
    }
}
