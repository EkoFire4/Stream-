package com.streamplus.tv.iptv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** What a quick look at one link found. [reason] explains a failure in plain words. */
data class ProbeResult(val url: String, val ok: Boolean, val millis: Long, val reason: String)

/**
 * Looks at a link before it is played: does the server answer quickly, and is it
 * really sending media rather than an error or "blocked" page? That second part
 * matters with a VPN, because providers often reply 200 with a web page.
 */
object StreamProbe {
    /** Null when the reply looks like media, otherwise the reason it doesn't. */
    fun classify(code: Int, contentType: String?, head: String): String? {
        val type = contentType.orEmpty().lowercase()
        return when {
            code == 403 || code == 451 -> "Provider refused this connection ($code). A VPN or region block is likely"
            code == 401 -> "Login rejected (401)"
            code == 404 || code == 410 -> "Link no longer exists ($code)"
            code == 429 -> "Provider is rate limiting you (429)"
            code >= 400 -> "Provider returned $code"
            type.startsWith("text/html") || head.trimStart().startsWith("<!doctype html", ignoreCase = true) ||
                head.trimStart().startsWith("<html", ignoreCase = true) -> "Got a web page instead of a stream, probably a block page"
            else -> null
        }
    }

    /** Working links first, fastest on top; broken ones last in their original order. */
    fun rank(results: List<ProbeResult>): List<ProbeResult> =
        results.filter { it.ok }.sortedBy { it.millis } + results.filterNot { it.ok }

    suspend fun probe(http: OkHttpClient, url: String, timeoutMs: Long = 4_000): ProbeResult =
        withContext(Dispatchers.IO) {
            val client = http.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
            val start = System.currentTimeMillis()
            runCatching {
                client.newCall(Request.Builder().url(url).header("Range", "bytes=0-1023").build()).execute().use { response ->
                    val head = response.body?.source()?.let { src ->
                        runCatching { src.request(512); src.buffer.snapshot(minOf(512L, src.buffer.size).toInt()).utf8() }.getOrDefault("")
                    }.orEmpty()
                    val reason = classify(response.code, response.header("Content-Type"), head)
                    ProbeResult(url, reason == null, System.currentTimeMillis() - start, reason ?: "OK")
                }
            }.getOrElse {
                ProbeResult(url, false, System.currentTimeMillis() - start, "No answer: ${it.message ?: it.javaClass.simpleName}")
            }
        }

    suspend fun probeAll(http: OkHttpClient, urls: List<String>, timeoutMs: Long = 4_000): List<ProbeResult> = coroutineScope {
        urls.map { async { probe(http, it, timeoutMs) } }.awaitAll()
    }

    /**
     * Moves links that failed the check behind the rest, keeping the order they were in otherwise
     * (which already reflects quality and past reliability). Links that weren't checked stay where they are.
     */
    fun reorder(options: List<Channel>, results: List<ProbeResult>): List<Channel> {
        val failed = results.filterNot { it.ok }.map { it.url }.toSet()
        if (failed.isEmpty()) return options
        return options.filter { it.url !in failed } + options.filter { it.url in failed }
    }
}
