package com.streamplus.tv

import com.streamplus.tv.addons.Episode
import com.streamplus.tv.library.Library
import com.streamplus.tv.library.LibraryData
import com.streamplus.tv.library.LibraryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    private fun item(id: String) = LibraryItem(id, "movie", "Film $id")
    private fun ep(s: Int, n: Int) = Episode("tt1:$s:$n", s, n, "Ep $n")

    @Test
    fun toggleAddsToTopThenRemoves() {
        val one = Library.toggle(emptyList(), item("a"))
        val two = Library.toggle(one, item("b"))
        assertEquals(listOf("b", "a"), two.map { it.id })
        assertEquals(listOf("b"), Library.toggle(two, item("a")).map { it.id })
    }

    @Test
    fun watchedMarksAddRemoveAndDoNotDuplicate() {
        var w = Library.setWatched(emptyList(), "x", true)
        w = Library.setWatched(w, "x", true)
        assertEquals(listOf("x"), w)
        assertTrue(Library.setWatched(w, "x", false).isEmpty())
    }

    @Test
    fun watchedListIsCapped() {
        var w = emptyList<String>()
        repeat(Library.MAX_WATCHED + 10) { w = Library.setWatched(w, "id$it", true) }
        assertEquals(Library.MAX_WATCHED, w.size)
        assertEquals("id${Library.MAX_WATCHED + 9}", w.last())
    }

    @Test
    fun seriesProgressIgnoresSpecialsAndFindsNextEpisode() {
        val eps = listOf(ep(0, 1), ep(1, 1), ep(1, 2), ep(2, 1))
        val watched = setOf("tt1:0:1", "tt1:1:1")
        assertEquals(1 to 3, Library.progress(eps, watched))
        assertEquals("tt1:1:2", Library.nextUnwatched(eps, watched)?.id)
        assertNull(Library.nextUnwatched(eps, eps.map { it.id }.toSet()))
    }

    @Test
    fun savesAndRestoresAndSurvivesGarbage() {
        val data = LibraryData(listOf(item("a")), listOf("w1"))
        assertEquals(data, Library.decode(Library.encode(data)))
        assertEquals(LibraryData(), Library.decode("not json"))
        assertEquals(LibraryData(), Library.decode(""))
    }
}
