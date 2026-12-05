package com.streamplus.tv.recording

import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Saves a live stream to a file until [stopAtMs]. Plain streams are copied as they arrive.
 * HLS streams are saved segment by segment. Encrypted streams are not supported.
 */
class Recorder(base: OkHttpClient) {
    private val http = base.newBuilder()
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

    private fun text(url: String): String =
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("Stream returned ${r.code}")
            r.body?.string().orEmpty()
        }

    suspend fun record(url: String, file: File, stopAtMs: Long, onBytes: (Long) -> Unit): Long =
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            FileOutputStream(file, true).use { out ->
                if (HlsPlan.looksHls(url)) hls(url, out, stopAtMs, onBytes) else raw(url, out, stopAtMs, onBytes)
            }
        }

    private suspend fun raw(url: String, out: FileOutputStream, stopAtMs: Long, onBytes: (Long) -> Unit): Long {
        var total = 0L
        var lastReport = 0L
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("Stream returned ${response.code}")
            val source = response.body?.byteStream() ?: error("Stream was empty")
            val buffer = ByteArray(64 * 1024)
            while (System.currentTimeMillis() < stopAtMs) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val n = source.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                total += n
                if (total - lastReport >= 1_000_000) {
                    lastReport = total
                    onBytes(total)
                }
            }
        }
        onBytes(total)
        return total
    }

    private suspend fun hls(url: String, out: FileOutputStream, stopAtMs: Long, onBytes: (Long) -> Unit): Long {
        var mediaUrl = url
        var playlist = text(mediaUrl)
        if (HlsPlan.isMaster(playlist)) {
            mediaUrl = HlsPlan.bestVariant(mediaUrl, playlist) ?: error("No stream found in playlist")
            playlist = text(mediaUrl)
        }
        if (HlsPlan.isEncrypted(playlist)) error("This stream is encrypted and can't be recorded")
        val seen = HashSet<String>()
        var total = 0L
        while (System.currentTimeMillis() < stopAtMs) {
            kotlin.coroutines.coroutineContext.ensureActive()
            for (segment in HlsPlan.segments(mediaUrl, playlist)) {
                if (System.currentTimeMillis() >= stopAtMs) break
                if (!seen.add(segment)) continue
                http.newCall(Request.Builder().url(segment).build()).execute().use { r ->
                    if (!r.isSuccessful) error("Stream returned ${r.code}")
                    val body = r.body ?: return@use
                    val bytes = body.bytes()
                    out.write(bytes)
                    total += bytes.size
                }
                onBytes(total)
            }
            if (HlsPlan.hasEnded(playlist)) break
            delay(HlsPlan.targetDurationMs(playlist) / 2)
            playlist = text(mediaUrl)
        }
        return total
    }
}
