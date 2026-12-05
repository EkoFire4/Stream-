package com.streamplus.tv.iptv

import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** A Stalker (Ministra) portal login: the portal address and the MAC address registered with it. */
data class StalkerAccount(val portal: String, val mac: String) {
    fun toLine(): String = "$portal $mac"

    companion object {
        private val macPattern = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$")

        fun normalizeMac(raw: String): String? {
            val clean = raw.trim().uppercase().replace('-', ':')
            return clean.takeIf { macPattern.matches(it) }
        }

        /** Reads "http://host/c/ 00:1A:79:12:34:56". Returns null if either part is unusable. */
        fun parse(line: String): StalkerAccount? {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size != 2) return null
            val portal = parts[0].takeIf { it.toHttpUrlOrNull() != null } ?: return null
            val mac = normalizeMac(parts[1]) ?: return null
            return StalkerAccount(portal, mac)
        }
    }
}

/**
 * Channel links from a portal can't be played directly: the portal hands out a short-lived
 * link when you press play. So a portal channel is stored as a "stalker://" address that
 * remembers the portal, the MAC and the channel command, and is turned into a real link at play time.
 */
object StalkerLink {
    private const val PREFIX = "stalker://link"

    fun isStalker(url: String): Boolean = url.startsWith(PREFIX)

    fun encode(account: StalkerAccount, cmd: String): String {
        fun e(v: String) = URLEncoder.encode(v, "UTF-8")
        return "$PREFIX?p=${e(account.portal)}&m=${e(account.mac)}&c=${e(cmd)}"
    }

    fun decode(url: String): Pair<StalkerAccount, String>? {
        if (!isStalker(url)) return null
        val query = url.substringAfter('?', "")
        val map = query.split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i < 0) null else it.substring(0, i) to URLDecoder.decode(it.substring(i + 1), "UTF-8")
        }.toMap()
        val portal = map["p"] ?: return null
        val mac = map["m"] ?: return null
        val cmd = map["c"] ?: return null
        return StalkerAccount(portal, mac) to cmd
    }
}

/** Pure parsing of portal replies, kept apart from the network code so it can be tested. */
object StalkerParse {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun root(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

    fun token(body: String): String? =
        ((root(body)?.get("js") as? JsonObject)?.get("token")).text()?.takeIf { it.isNotBlank() }

    fun genres(body: String): Map<String, String> {
        val js = root(body)?.get("js") as? JsonArray ?: return emptyMap()
        return js.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["id"].text() ?: return@mapNotNull null
            val title = o["title"].text() ?: o["name"].text() ?: return@mapNotNull null
            id to title
        }.toMap()
    }

    /** Portals return the list either directly under "js" or under "js.data". */
    fun channels(body: String, genres: Map<String, String>, account: StalkerAccount): List<Channel> {
        val js = root(body)?.get("js")
        val list = (js as? JsonArray) ?: ((js as? JsonObject)?.get("data") as? JsonArray) ?: return emptyList()
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val name = o["name"].text()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val cmd = o["cmd"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val id = o["id"].text() ?: name
            val logo = o["logo"].text()?.takeIf { it.startsWith("http") }
            Channel(
                id = "stalker-$id",
                name = name,
                url = StalkerLink.encode(account, cmd),
                group = genres[o["tv_genre_id"].text()],
                logo = logo,
            )
        }
    }

    /** The playable address in a create_link reply, without the "ffmpeg " style prefix. */
    fun link(body: String): String? {
        val cmd = ((root(body)?.get("js") as? JsonObject)?.get("cmd")).text() ?: return null
        return cleanCmd(cmd)
    }

    fun cleanCmd(cmd: String): String? {
        val trimmed = cmd.trim()
        val url = trimmed.substringAfterLast(' ').trim()
        return url.takeIf { it.startsWith("http") }
    }
}

class StalkerClient(private val http: OkHttpClient) {
    private val ua = "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3"

    private class Session(val endpoint: String, val token: String)

    private val sessions = HashMap<StalkerAccount, Session>()

    /** Candidate API addresses for a portal address like "http://host/c/". */
    fun endpoints(portal: String): List<String> {
        val trimmed = portal.trim().trimEnd('/')
        if (trimmed.endsWith("load.php") || trimmed.endsWith("portal.php")) return listOf(trimmed)
        val root = trimmed.removeSuffix("/c").trimEnd('/')
        return listOf("$root/portal.php", "$root/stalker_portal/server/load.php", "$root/server/load.php").distinct()
    }

    private fun call(endpoint: String, account: StalkerAccount, token: String?, params: String): String {
        val builder = Request.Builder()
            .url("$endpoint?$params&JsHttpRequest=1-xml")
            .header("User-Agent", ua)
            .header("X-User-Agent", "Model: MAG250; Link: WiFi")
            .header("Cookie", "mac=${account.mac}; stb_lang=en; timezone=Europe/London")
        if (token != null) builder.header("Authorization", "Bearer $token")
        return http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) error("Portal returned ${response.code}")
            response.body?.string().orEmpty()
        }
    }

    private fun session(account: StalkerAccount, fresh: Boolean = false): Session {
        if (!fresh) sessions[account]?.let { return it }
        var last: Throwable? = null
        for (endpoint in endpoints(account.portal)) {
            val result = runCatching {
                val token = StalkerParse.token(call(endpoint, account, null, "type=stb&action=handshake&token="))
                    ?: error("Portal didn't give a token")
                runCatching { call(endpoint, account, token, "type=stb&action=get_profile") }
                Session(endpoint, token)
            }
            result.getOrNull()?.let { sessions[account] = it; return it }
            last = result.exceptionOrNull()
        }
        error(last?.message ?: "Couldn't reach the portal")
    }

    suspend fun channels(account: StalkerAccount): List<Channel> = withContext(Dispatchers.IO) {
        val s = session(account, fresh = true)
        val genres = runCatching { StalkerParse.genres(call(s.endpoint, account, s.token, "type=itv&action=get_genres")) }
            .getOrDefault(emptyMap())
        StalkerParse.channels(call(s.endpoint, account, s.token, "type=itv&action=get_all_channels"), genres, account)
    }

    /** Turns a "stalker://" channel address into a link the player can open. */
    suspend fun resolve(url: String): String = withContext(Dispatchers.IO) {
        val (account, cmd) = StalkerLink.decode(url) ?: return@withContext url
        fun create(s: Session): String? {
            val enc = URLEncoder.encode(cmd, "UTF-8")
            val body = call(s.endpoint, account, s.token, "type=itv&action=create_link&cmd=$enc&series=&forced_storage=undefined&disable_ad=0&download=0")
            return StalkerParse.link(body)
        }
        val first = runCatching { create(session(account)) }.getOrNull()
        first ?: create(session(account, fresh = true)) ?: error("Portal didn't give a link")
    }
}
