package com.streamplus.tv.iptv

import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What the provider says about a login: whether it is accepted, when it ends and how many screens it allows. */
data class XtreamStatus(
    val accepted: Boolean,
    val status: String,
    val expiresAtMs: Long?,
    val maxConnections: Int?,
) {
    /** One line for Settings, such as "Active, expires 12 Mar 2027, 2 screens". */
    fun summary(now: Long, zone: TimeZone = TimeZone.getDefault()): String {
        if (!accepted) return "The provider didn't accept this login" + status.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val parts = ArrayList<String>()
        parts += status.ifBlank { "Active" }
        expiresAtMs?.let { expiry ->
            parts += if (expiry <= now) {
                "expired"
            } else {
                "expires " + SimpleDateFormat("d MMM yyyy", Locale.UK).apply { timeZone = zone }.format(expiry)
            }
        }
        maxConnections?.let { parts += if (it == 1) "1 screen" else "$it screens" }
        return parts.joinToString(", ")
    }
}

/** Reading, saving and checking an Xtream login that the person types in as server, username and password. */
object XtreamLogin {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Reads "server username password" separated by spaces, or a playlist or player_api link that carries
     * the username and password. The server may leave out "http://" and may include a path, which is dropped.
     */
    fun parse(text: String): XtreamAccount? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        Xtream.fromPlaylistUrl(trimmed)?.let { return it }
        val parts = trimmed.split(Regex("\\s+"))
        if (parts.size != 3) return null
        val server = normalizeServer(parts[0]) ?: return null
        return XtreamAccount(server, parts[1], parts[2])
    }

    private fun normalizeServer(raw: String): String? {
        val withScheme = if (raw.contains("://")) raw else "http://$raw"
        val url = withScheme.toHttpUrlOrNull() ?: return null
        val default = if (url.scheme == "https") 443 else 80
        val port = if (url.port == default) "" else ":${url.port}"
        return "${url.scheme}://${url.host}$port"
    }

    /** The saved form: one line, three parts. */
    fun toLine(account: XtreamAccount): String = "${account.server} ${account.user} ${account.pass}"

    /** The playlist link the rest of the app already knows how to load. */
    fun playlistUrl(account: XtreamAccount): String =
        "${account.server}/get.php?username=${enc(account.user)}&password=${enc(account.pass)}&type=m3u_plus&output=ts"

    /** The link that returns the account's own details. */
    fun statusUrl(account: XtreamAccount): String =
        "${account.server}/player_api.php?username=${enc(account.user)}&password=${enc(account.pass)}"

    /** Reads the provider's reply to [statusUrl], or null if it isn't the reply of an Xtream server. */
    fun parseStatus(body: String): XtreamStatus? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val info = root["user_info"] as? JsonObject ?: return null
        val accepted = info["auth"].text()?.trim()?.let { it == "1" || it.equals("true", ignoreCase = true) } ?: false
        val expires = info["exp_date"].text()?.toLongOrNull()?.takeIf { it > 0 }?.let { it * 1000L }
        return XtreamStatus(
            accepted = accepted,
            status = info["status"].text().orEmpty(),
            expiresAtMs = expires,
            maxConnections = info["max_connections"].text()?.toIntOrNull()?.takeIf { it > 0 },
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull
}
