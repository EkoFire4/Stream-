package com.streamplus.tv.net

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps the last crash (and the first error the app survived) in a small file, so the next
 * start can show what went wrong. Without it a crash on a TV leaves nothing to read.
 */
object CrashLog {
    private const val CRASH_FILE = "last_crash.txt"
    private const val ERROR_FILE = "last_error.txt"
    private const val MAX_CHARS = 6000

    @Volatile private var dir: File? = null

    fun install(context: Context) {
        dir = context.filesDir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(error, thread.name, fatal = true)
            previous?.uncaughtException(thread, error)
        }
    }

    fun format(error: Throwable, where: String, fatal: Boolean, nowMillis: Long): String {
        val writer = StringWriter()
        PrintWriter(writer).use { error.printStackTrace(it) }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK).format(Date(nowMillis))
        val head = "${if (fatal) "Crash" else "Handled error"} at $stamp in $where\n"
        return (head + writer.toString()).take(MAX_CHARS)
    }

    /** A crash always replaces the stored one; a handled error is kept only if none is stored yet. */
    fun record(error: Throwable, where: String = "background task", fatal: Boolean = false) {
        runCatching {
            val folder = dir ?: return
            val target = File(folder, if (fatal) CRASH_FILE else ERROR_FILE)
            if (!fatal && target.exists()) return
            target.writeText(format(error, where, fatal, System.currentTimeMillis()))
        }
    }

    /** Everything stored, or null when the last run was clean. */
    fun read(): String? = runCatching {
        val folder = dir ?: return null
        listOf(CRASH_FILE, ERROR_FILE)
            .mapNotNull { name -> File(folder, name).takeIf { it.exists() }?.readText() }
            .joinToString("\n\n")
            .takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear() {
        runCatching {
            val folder = dir ?: return
            File(folder, CRASH_FILE).delete()
            File(folder, ERROR_FILE).delete()
        }
    }

    /** The lines worth photographing: the headline, the first frames, and every line in this app's own code. */
    fun summary(text: String, maxLines: Int = 18): String =
        text.lines()
            .filterIndexed { index, line -> index < 4 || line.startsWith("Caused by") || line.startsWith("Crash") || line.startsWith("Handled") || line.contains("com.streamplus") }
            .take(maxLines)
            .joinToString("\n")
}
