package com.streamplus.tv

import com.streamplus.tv.backup.Backup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val sample = mapOf(
        "stream_plus" to mapOf<String, Any?>(
            "playlist_url" to "http://x/list.m3u",
            "card_titles" to true,
            "stall_seconds" to 12,
            "big" to 5_000_000_000L,
            "ratio" to 1.5f,
            "leagues" to setOf("EPL", "NBA"),
            "weird" to null,
        ),
        "library" to mapOf<String, Any?>("data" to "line1\nline2"),
        "not_ours" to mapOf<String, Any?>("secret" to "x"),
    )

    @Test
    fun everyKindOfValueSurvivesARoundTrip() {
        val (restored, error) = Backup.decode(Backup.encode(sample, 123L))
        assertNull(error)
        val prefs = restored!!.sections.getValue("stream_plus")
        assertEquals("http://x/list.m3u", prefs["playlist_url"])
        assertEquals(true, prefs["card_titles"])
        assertEquals(12, prefs["stall_seconds"])
        assertEquals(5_000_000_000L, prefs["big"])
        assertEquals(1.5f, prefs["ratio"])
        assertEquals(setOf("EPL", "NBA"), prefs["leagues"])
        assertEquals("line1\nline2", restored.sections.getValue("library")["data"])
        assertEquals(123L, restored.exportedAt)
    }

    @Test
    fun onlyKnownSectionsAreKept() {
        val (restored, _) = Backup.decode(Backup.encode(sample, 1L))
        assertEquals(setOf("stream_plus", "library"), restored!!.sections.keys)
        assertTrue("weird" !in restored.sections.getValue("stream_plus"))
    }

    @Test
    fun badFilesAreRefusedWithAReason() {
        assertNotNull(Backup.decode("not json").second)
        assertNotNull(Backup.decode("{\"app\":\"Other\",\"version\":1,\"sections\":{}}").second)
        assertNotNull(Backup.decode("{\"app\":\"Sportiva\",\"version\":99,\"sections\":{}}").second)
        assertNotNull(Backup.decode("{\"app\":\"Sportiva\",\"version\":1,\"sections\":{}}").second)
        assertNotNull(Backup.decode("x".repeat(Backup.MAX_BYTES + 1)).second)
        assertNull(Backup.decode("not json").first)
    }

    @Test
    fun malformedValuesAreSkippedNotFatal() {
        val text = """{"app":"Sportiva","version":1,"sections":{"stream_plus":{
            "ok":{"t":"s","v":"fine"},"badType":{"t":"zz","v":"x"},"mismatch":{"t":"i","v":"abc"},"notObject":3}}}"""
        val prefs = Backup.decode(text).first!!.sections.getValue("stream_plus")
        assertEquals(mapOf<String, Any>("ok" to "fine"), prefs)
    }
}
