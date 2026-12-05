package com.streamplus.tv

import com.streamplus.tv.data.AppSettings
import com.streamplus.tv.data.SettingsOptions
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.League
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsOptionsTest {
    @Test
    fun snapPicksTheClosestOffer() {
        assertEquals(15, SettingsOptions.snap(14, SettingsOptions.stallSeconds))
        assertEquals(8, SettingsOptions.snap(1, SettingsOptions.stallSeconds))
        assertEquals(24, SettingsOptions.snap(99, SettingsOptions.refreshHours))
        assertEquals(0, SettingsOptions.snap(0, SettingsOptions.refreshHours))
    }

    @Test
    fun defaultsKeepTodaysBehaviour() {
        val d = AppSettings()
        assertTrue(d.autoFailover)
        assertEquals(15, d.stallSeconds)
        assertEquals(3, d.homeChannelRows)
        assertTrue(d.showLiveRow && d.showOnYourChannels)
        assertEquals(0, d.refreshHours)
    }

    @Test
    fun everyDefaultIsOneOfItsOptions() {
        val d = AppSettings()
        assertTrue(d.stallSeconds in SettingsOptions.stallSeconds)
        assertTrue(d.bufferSeconds in SettingsOptions.bufferSeconds)
        assertTrue(d.homeChannelRows in SettingsOptions.homeChannelRows)
        assertTrue(d.refreshHours in SettingsOptions.refreshHours)
    }

    @Test
    fun eventGamesShowJustTheirName() {
        val race = Game("1", League.FORMULA_1, "Monaco Grand Prix", "Formula 1", null, null, "pre", "", isEvent = true)
        assertEquals("Monaco Grand Prix", race.title)
    }
}
