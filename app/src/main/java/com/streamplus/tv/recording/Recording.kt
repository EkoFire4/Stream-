package com.streamplus.tv.recording

import java.text.SimpleDateFormat
import java.util.Locale

enum class RecStatus { Scheduled, Recording, Done, Failed, Cancelled }

data class Recording(
    val id: String,
    val channelName: String,
    /** The channel address. Portal channels are turned into a real link when recording starts. */
    val url: String,
    val title: String,
    val startMs: Long,
    val stopMs: Long,
    val status: RecStatus = RecStatus.Scheduled,
    val file: String? = null,
    val bytes: Long = 0,
    val error: String? = null,
)

/** Saving recordings as text lines so they survive closing the app. */
object RecordingCodec {
    private fun clean(s: String?): String = s.orEmpty().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun encode(r: Recording): String = listOf(
        clean(r.id), clean(r.channelName), clean(r.url), clean(r.title),
        r.startMs.toString(), r.stopMs.toString(), r.status.name, clean(r.file), r.bytes.toString(), clean(r.error),
    ).joinToString("\t")

    fun decode(line: String): Recording? {
        val p = line.split('\t')
        if (p.size < 10) return null
        return Recording(
            id = p[0],
            channelName = p[1],
            url = p[2],
            title = p[3],
            startMs = p[4].toLongOrNull() ?: return null,
            stopMs = p[5].toLongOrNull() ?: return null,
            status = runCatching { RecStatus.valueOf(p[6]) }.getOrNull() ?: return null,
            file = p[7].ifBlank { null },
            bytes = p[8].toLongOrNull() ?: 0,
            error = p[9].ifBlank { null },
        )
    }
}

/** Decisions about what to record and when, kept apart from Android so they can be tested. */
object RecordingPlan {
    /** Scheduled recordings whose time has come and not yet ended. */
    fun due(list: List<Recording>, now: Long): List<Recording> =
        list.filter { it.status == RecStatus.Scheduled && it.startMs <= now && now < it.stopMs }

    /** Scheduled recordings whose whole slot has already passed, so they were missed. */
    fun missed(list: List<Recording>, now: Long): List<Recording> =
        list.filter { it.status == RecStatus.Scheduled && it.stopMs <= now }

    /** After a restart nothing is really recording, so anything marked Recording was cut off. */
    fun afterRestart(list: List<Recording>): List<Recording> =
        list.map {
            if (it.status == RecStatus.Recording) {
                it.copy(status = RecStatus.Failed, error = "The app closed during recording")
            } else {
                it
            }
        }

    /** True if the same channel already has a recording that overlaps this slot. */
    fun overlaps(list: List<Recording>, url: String, startMs: Long, stopMs: Long): Boolean =
        list.any {
            it.url == url && it.status in setOf(RecStatus.Scheduled, RecStatus.Recording) &&
                it.startMs < stopMs && startMs < it.stopMs
        }

    fun fileName(r: Recording): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(r.startMs)
        val raw = "${r.channelName} - ${r.title} - $stamp"
        val safe = raw.filter { it.isLetterOrDigit() || it in " ._-" }.trim().take(120)
        return "${safe.ifBlank { "recording-$stamp" }}.ts"
    }
}
