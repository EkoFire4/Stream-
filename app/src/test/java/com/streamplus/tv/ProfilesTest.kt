package com.streamplus.tv

import com.streamplus.tv.profiles.Profile
import com.streamplus.tv.profiles.Profiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfilesTest {
    private val main = Profile("p1", "Main")

    @Test
    fun emptyListBecomesMain() {
        assertEquals(listOf(main), Profiles.ensure(emptyList()))
        assertEquals(listOf(Profile("p2", "Kids")), Profiles.ensure(listOf(Profile("p2", "Kids"))))
    }

    @Test
    fun roundTripSkipsBrokenLines() {
        val list = listOf(main, Profile("p3", "Kids"))
        assertEquals(list, Profiles.parse(Profiles.encode(list)))
        assertEquals(listOf(main), Profiles.parse(listOf("p1\tMain", "bad", "p2\t", "\tx", "p1\tDup")))
    }

    @Test
    fun addGivesFreshIdsAndRefusesBadNames() {
        val one = Profiles.add(listOf(main), "  Kids  ")!!
        assertEquals(listOf("p1", "p2"), one.map { it.id })
        assertEquals("Kids", one[1].name)
        assertNull(Profiles.add(one, "kids"))
        assertNull(Profiles.add(one, "   "))
        val afterDelete = Profiles.remove(one, "p1", "p2")!!
        assertEquals("p3", Profiles.add(afterDelete, "Guest")!!.last().id)
    }

    @Test
    fun capsTheNumberAndLengthOfProfiles() {
        var list = listOf(main)
        for (i in 2..Profiles.MAX) list = Profiles.add(list, "P$i")!!
        assertNull(Profiles.add(list, "One more"))
        assertEquals(Profiles.MAX_NAME, Profiles.cleanName("x".repeat(50)).length)
    }

    @Test
    fun renameKeepsTheIdAndRefusesClashes() {
        val list = Profiles.add(listOf(main), "Kids")!!
        assertEquals("Mum", Profiles.rename(list, "p1", "Mum")!![0].name)
        assertNull(Profiles.rename(list, "p1", "kids"))
        assertEquals("main", Profiles.rename(list, "p1", "main")!![0].name)
        assertNull(Profiles.rename(list, "p9", "Whoever"))
    }

    @Test
    fun theActiveOrLastProfileCannotBeRemoved() {
        val list = Profiles.add(listOf(main), "Kids")!!
        assertNull(Profiles.remove(list, "p1", "p1"))
        assertNull(Profiles.remove(listOf(main), "p1", "p9"))
        assertEquals(listOf(main), Profiles.remove(list, "p2", "p1"))
    }
}
