package com.streamplus.tv

import com.streamplus.tv.addons.AddonStream
import com.streamplus.tv.addons.DeviceCaps
import com.streamplus.tv.addons.SourceResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceResolverTest {
    private fun s(text: String, health: Int = 1) = AddonStream(label = text, url = "http://x/${text.hashCode()}", detail = text, health = health)

    @Test
    fun parsesTheUsualTags() {
        val i = SourceResolver.parse("Movie 2160p UHD BluRay REMUX HEVC HDR10 12.4 GB 👤 85")
        assertEquals(2160, i.resolution)
        assertEquals("HEVC", i.codec)
        assertTrue(i.hdr)
        assertTrue(i.remux)
        assertEquals(12.4, i.sizeGb!!, 0.01)
        assertEquals(85, i.seeders)
        assertEquals("4K · HEVC · HDR · Remux · 12.4 GB", i.badges())
    }

    @Test
    fun megabytesBecomeGigabytes() {
        assertEquals(0.5, SourceResolver.parse("720p 512 MB").sizeGb!!, 0.01)
        assertNull(SourceResolver.parse("720p").sizeGb)
    }

    @Test
    fun deviceThatCannotDecodeHevcPrefersH264() {
        val caps = DeviceCaps(hevc = false)
        val ranked = SourceResolver.rank(listOf(s("Film 2160p HEVC"), s("Film 1080p x264")), caps)
        assertTrue(ranked.first().detail.contains("x264"))
    }

    @Test
    fun capableDevicePrefersFourK() {
        val ranked = SourceResolver.rank(listOf(s("Film 1080p x264"), s("Film 2160p HEVC")), DeviceCaps(hevc = true, hdr = true))
        assertTrue(ranked.first().detail.contains("2160"))
    }

    @Test
    fun camCopiesAndFailedLinksSinkToTheBottom() {
        val ranked = SourceResolver.rank(listOf(s("Film 1080p CAM"), s("Film 720p", health = 2), s("Film 720p x264")), DeviceCaps())
        assertEquals("Film 720p x264", ranked.first().detail)
        assertTrue(ranked.last().detail.contains("CAM"))
    }

    @Test
    fun hugeFilesAreMarkedDownForBuffering() {
        val ranked = SourceResolver.rank(listOf(s("Film 2160p HEVC 60 GB"), s("Film 2160p HEVC 14 GB")), DeviceCaps())
        assertTrue(ranked.first().detail.contains("14 GB"))
    }
}
