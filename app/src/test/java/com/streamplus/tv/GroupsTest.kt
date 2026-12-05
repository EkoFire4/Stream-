package com.streamplus.tv

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.Groups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupsTest {
    private fun ch(name: String, group: String?) = Channel(name, name, "http://x/$name", group, null)
    private val channels = listOf(
        ch("BBC One", "UK News"),
        ch("Sky Sports 1", "UK Sports"),
        ch("Film4", "UK Movies"),
        ch("Mystery", null),
    )

    @Test
    fun sportsFirstByDefaultAndMissingGroupGetsAName() {
        val names = Groups.defaultOrder(channels).map { it.name }
        assertEquals("UK Sports", names.first())
        assertTrue("Channels" in names)
    }

    @Test
    fun hiddenGroupsAreLeftOutButStillArranged() {
        val visible = Groups.visible(channels, hidden = listOf("UK News"), order = emptyList()).map { it.name }
        assertTrue("UK News" !in visible)
        assertEquals(4, Groups.arranged(channels, emptyList()).size)
    }

    @Test
    fun savedOrderWinsAndNewGroupsFollow() {
        val arranged = Groups.arranged(channels, listOf("UK Movies", "Gone Group")).map { it.name }
        assertEquals("UK Movies", arranged.first())
        assertEquals(4, arranged.size)
        assertTrue("Gone Group" !in arranged)
    }

    @Test
    fun moveSwapsWithNeighbourAndStopsAtEnds() {
        val start = Groups.arranged(channels, emptyList()).map { it.name }
        val down = Groups.move(channels, emptyList(), start[0], 1)
        assertEquals(listOf(start[1], start[0]), down.take(2))
        assertEquals(start, Groups.move(channels, emptyList(), start[0], -1))
        assertEquals(start, Groups.move(channels, emptyList(), start.last(), 1))
    }

    @Test
    fun setHiddenAddsAndRemovesWithoutDuplicates() {
        val hidden = Groups.setHidden(Groups.setHidden(emptyList(), "A", true), "A", true)
        assertEquals(listOf("A"), hidden)
        assertTrue(Groups.setHidden(hidden, "A", false).isEmpty())
    }

    @Test
    fun searchMatchesAllWordsInNameOrGroup() {
        assertEquals(listOf("Sky Sports 1"), Groups.search(channels, "sky sport").map { it.name })
        assertEquals(listOf("BBC One"), Groups.search(channels, "uk news").map { it.name })
        assertTrue(Groups.search(channels, "  ").isEmpty())
    }
}
