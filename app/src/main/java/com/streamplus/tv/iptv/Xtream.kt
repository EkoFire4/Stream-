package com.streamplus.tv.iptv

import com.streamplus.tv.epg.Programme
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** An Xtream-style login, found inside a playlist link that carries a username and password. */
data class XtreamAccount(val server: String, val user: String, val pass: String)

/** A channel that keeps a recording of past programmes, and for how many days. */
data class CatchupInfo(val account: XtreamAccount, val streamId: Int, val days: Int)

object Xtream {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Reads "http://host:port/get.php?username=u&password=p&type=m3u_plus". Null for any other link. */
    fun fromPlaylistUrl(url: String): XtreamAccount? {
        val http = url.toHttpUrlOrNull() ?: return null
        val user = http.queryParameter("username")?.takeIf { it.isNotBlank() } ?: return null
        val pass = http.queryParameter("password")?.takeIf { it.isNotBlank() } ?: return null
        val port = if (http.port == HttpUrlDefault.of(http.scheme)) "" else ":${http.port}"
        return XtreamAccount("${http.scheme}://${http.host}$port", user, pass)
    }

    private object HttpUrlDefault {
        fun of(scheme: String): Int = if (scheme == "https") 443 else 80
    }

    fun apiUrl(account: XtreamAccount, action: String): String =
        "${account.server}/player_api.php?username=${account.user}&password=${account.pass}&action=$action"

    /** The stream number inside a channel link like server/live/user/pass/123.m3u8, or null if it isn't one of ours. */
    fun streamId(channelUrl: String, account: XtreamAccount): Int? {
        val url = channelUrl.toHttpUrlOrNull() ?: return null
        val server = account.server.toHttpUrlOrNull() ?: return null
        if (url.host != server.host || url.port != server.port) return null
        val segments = url.pathSegments.filter { it.isNotEmpty() }.let { if (it.firstOrNull() == "live") it.drop(1) else it }
        if (segments.size != 3 || segments[0] != account.user || segments[1] != account.pass) return null
        return segments[2].substringBefore('.').toIntOrNull()
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

    /** Stream number to days of catch-up, for channels the provider says keep an archive. */
    fun parseArchive(body: String): Map<Int, Int> {
        val list = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyMap()
        val out = HashMap<Int, Int>()
        for (e in list) {
            val o = e as? JsonObject ?: continue
            val id = o["stream_id"].text()?.toIntOrNull() ?: continue
            if (o["tv_archive"].text()?.toIntOrNull() != 1) continue
            out[id] = (o["tv_archive_duration"].text()?.toIntOrNull() ?: 0).coerceAtLeast(1)
        }
        return out
    }

    /**
     * The link that replays a past programme, or null if it hasn't finished yet or is older
     * than the channel's archive. The start time is written in UTC, which is what most
     * providers expect, but a few use their own local time.
     */
    fun catchupUrl(info: CatchupInfo, programme: Programme, now: Long): String? {
        if (programme.stop > now) return null
        if (programme.start < now - info.days * 86_400_000L) return null
        val minutes = ((programme.stop - programme.start + 59_999) / 60_000).toInt().coerceAtLeast(1)
        val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val a = info.account
        return "${a.server}/timeshift/${a.user}/${a.pass}/$minutes/${fmt.format(programme.start)}/${info.streamId}.ts"
    }

    /**
     * Every link worth trying for a programme's recording, most common form first. With
     * [allowAiring] the programme may still be on, which gives "start over". Providers differ,
     * so the player tries these one after the other.
     */
    fun catchupUrls(info: CatchupInfo, programme: Programme, now: Long, allowAiring: Boolean = false): List<String> {
        if (!allowAiring && programme.stop > now) return emptyList()
        if (programme.start > now) return emptyList()
        if (programme.start < now - info.days * 86_400_000L) return emptyList()
        val end = if (programme.stop > now) now else programme.stop
        val minutes = (((if (allowAiring) programme.stop else end) - programme.start + 59_999) / 60_000).toInt().coerceAtLeast(1)
        val fmt = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val start = fmt.format(programme.start)
        val a = info.account
        return listOf(
            "${a.server}/timeshift/${a.user}/${a.pass}/$minutes/$start/${info.streamId}.ts",
            "${a.server}/streaming/timeshift.php?username=${a.user}&password=${a.pass}&stream=${info.streamId}&start=$start&duration=$minutes",
        )
    }
}
