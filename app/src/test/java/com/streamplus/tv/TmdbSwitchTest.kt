package com.streamplus.tv

import com.streamplus.tv.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class TmdbSwitchTest {
    @Test
    fun switchingTmdbOffHidesTheKeyButKeepsIt() {
        val on = AppSettings(tmdbKey = "abc", useTmdb = true)
        val off = on.copy(useTmdb = false)
        assertEquals("abc", on.tmdbActive)
        assertEquals("", off.tmdbActive)
        assertEquals("abc", off.tmdbKey)
    }
}
