package com.streamplus.tv.recording

import android.content.Context

class RecordingStore(context: Context) {
    private val prefs = context.getSharedPreferences("stream_plus_recordings", Context.MODE_PRIVATE)

    fun load(): List<Recording> =
        prefs.getString("items", "").orEmpty().lines().mapNotNull { if (it.isBlank()) null else RecordingCodec.decode(it) }

    fun save(list: List<Recording>) {
        prefs.edit().putString("items", list.joinToString("\n") { RecordingCodec.encode(it) }).apply()
    }
}
