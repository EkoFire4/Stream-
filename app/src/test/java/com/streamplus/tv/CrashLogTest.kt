package com.streamplus.tv

import com.streamplus.tv.net.CrashLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test
    fun formatNamesTheErrorAndWhereItHappened() {
        val text = CrashLog.format(IllegalStateException("boom"), "channel list", fatal = true, nowMillis = 0L)

        assertTrue(text.startsWith("Crash at "))
        assertTrue(text.contains("in channel list"))
        assertTrue(text.contains("IllegalStateException: boom"))
    }

    @Test
    fun handledErrorsAreLabelledDifferently() {
        val text = CrashLog.format(RuntimeException("x"), "background task", fatal = false, nowMillis = 0L)

        assertTrue(text.startsWith("Handled error at "))
    }

    @Test
    fun summaryKeepsHeadlineAndOwnCodeLines() {
        val trace = listOf(
            "Crash at 2026-12-05 20:00:00 in main",
            "java.lang.IllegalStateException: boom",
            "\tat a.B.c(B.java:1)",
            "\tat a.B.d(B.java:2)",
            "\tat kotlin.Other.run(Other.kt:3)",
            "\tat com.streamplus.tv.iptv.ChannelNames.tidy(ChannelNames.kt:80)",
            "\tat android.os.Handler.handleCallback(Handler.java:1)",
        ).joinToString("\n")

        val lines = CrashLog.summary(trace).lines()

        assertEquals(5, lines.size)
        assertTrue(lines.last().contains("ChannelNames.tidy"))
    }
}
