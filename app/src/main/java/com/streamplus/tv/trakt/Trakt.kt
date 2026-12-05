package com.streamplus.tv.trakt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class DeviceCode(val deviceCode: String, val userCode: String, val verificationUrl: String, val expiresIn: Int, val interval: Int)

data class TraktToken(val access: String, val refresh: String, val expiresAtMillis: Long)

sealed class Poll {
    data class Granted(val token: TraktToken) : Poll()
    object Pending : Poll()
    object SlowDown : Poll()
    data class Failed(val message: String) : Poll()
}

/** Reads and writes Trakt's JSON. Pure logic, so it can be tested without a network. */
object TraktJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseDeviceCode(body: String): DeviceCode? = runCatching {
        val o = json.parseToJsonElement(body).jsonObject
        DeviceCode(
            deviceCode = o.getValue("device_code").jsonPrimitive.content,
            userCode = o.getValue("user_code").jsonPrimitive.content,
            verificationUrl = o["verification_url"]?.jsonPrimitive?.contentOrNull ?: "https://trakt.tv/activate",
            expiresIn = o["expires_in"]?.jsonPrimitive?.intOrNull ?: 600,
            interval = (o["interval"]?.jsonPrimitive?.intOrNull ?: 5).coerceAtLeast(1),
        )
    }.getOrNull()

    fun parseToken(body: String): TraktToken? = runCatching {
        val o = json.parseToJsonElement(body).jsonObject
        val created = o["created_at"]?.jsonPrimitive?.longOrNull ?: 0L
        val lifetime = o["expires_in"]?.jsonPrimitive?.longOrNull ?: 0L
        TraktToken(
            access = o.getValue("access_token").jsonPrimitive.content,
            refresh = o.getValue("refresh_token").jsonPrimitive.content,
            expiresAtMillis = (created + lifetime) * 1000L,
        )
    }.getOrNull()

    /** What the token request's reply means while the person is still typing the code in. */
    fun classifyPoll(code: Int, body: String): Poll = when (code) {
        200 -> parseToken(body)?.let { Poll.Granted(it) } ?: Poll.Failed("Trakt sent a reply the app couldn't read")
        400 -> Poll.Pending
        429 -> Poll.SlowDown
        404 -> Poll.Failed("Trakt didn't recognise the code. Press Connect again")
        409 -> Poll.Failed("That code was already used. Press Connect again")
        410 -> Poll.Failed("The code expired. Press Connect again")
        418 -> Poll.Failed("The request was denied on Trakt")
        else -> Poll.Failed("Trakt answered $code")
    }

    /** True when the token is missing or will run out within [marginMillis]. */
    fun needsRefresh(expiresAtMillis: Long, now: Long, marginMillis: Long = 24 * 3_600_000L): Boolean =
        expiresAtMillis - now < marginMillis

    private fun imdbOf(element: JsonElement?): String? =
        element?.jsonObject?.get("ids")?.jsonObject?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }

    /** Watched ids in the app's own form: "tt1" for a film, "tt1:2:5" for season 2 episode 5. */
    fun watchedIds(moviesBody: String, showsBody: String): List<String> {
        val out = LinkedHashSet<String>()
        runCatching {
            for (entry in json.parseToJsonElement(moviesBody).jsonArray) {
                imdbOf(entry.jsonObject["movie"])?.let { out += it }
            }
        }
        runCatching {
            for (entry in json.parseToJsonElement(showsBody).jsonArray) {
                val show = imdbOf(entry.jsonObject["show"]) ?: continue
                for (season in entry.jsonObject["seasons"]?.jsonArray.orEmpty()) {
                    val number = season.jsonObject["number"]?.jsonPrimitive?.intOrNull ?: continue
                    if (number == 0) continue
                    for (episode in season.jsonObject["episodes"]?.jsonArray.orEmpty()) {
                        val n = episode.jsonObject["number"]?.jsonPrimitive?.intOrNull ?: continue
                        out += "$show:$number:$n"
                    }
                }
            }
        }
        return out.toList()
    }

    /** The body for Trakt's "add to history" call, or null when none of the ids can be sent. */
    fun historyBody(ids: Collection<String>): String? {
        val movies = ids.filter { it.startsWith("tt") && !it.contains(':') }.distinct()
        val episodes = ids.filter { it.startsWith("tt") && it.count { c -> c == ':' } == 2 }
            .mapNotNull { id ->
                val p = id.split(':')
                val s = p[1].toIntOrNull()
                val e = p[2].toIntOrNull()
                if (s == null || e == null) null else Triple(p[0], s, e)
            }
        if (movies.isEmpty() && episodes.isEmpty()) return null
        val root = buildJsonObject {
            if (movies.isNotEmpty()) putJsonArray("movies") {
                movies.forEach { imdb -> add(buildJsonObject { putJsonObject("ids") { put("imdb", imdb) } }) }
            }
            if (episodes.isNotEmpty()) putJsonArray("shows") {
                episodes.groupBy { it.first }.forEach { (imdb, list) ->
                    add(
                        buildJsonObject {
                            putJsonObject("ids") { put("imdb", imdb) }
                            putJsonArray("seasons") {
                                list.groupBy { it.second }.forEach { (season, eps) ->
                                    add(
                                        buildJsonObject {
                                            put("number", season)
                                            putJsonArray("episodes") {
                                                eps.forEach { add(buildJsonObject { put("number", it.third) }) }
                                            }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }
}

/** Talks to trakt.tv with the person's own app credentials. */
class TraktClient(private val http: OkHttpClient, private val clientId: String, private val clientSecret: String) {
    private val jsonType = "application/json".toMediaType()

    private fun request(path: String, token: String? = null): Request.Builder =
        Request.Builder().url("https://api.trakt.tv$path")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId)
            .header("User-Agent", "Sportiva")
            .apply { if (token != null) header("Authorization", "Bearer $token") }

    private fun post(path: String, body: String, token: String? = null): Pair<Int, String> =
        http.newCall(request(path, token).post(body.toRequestBody(jsonType)).build()).execute().use { it.code to it.body?.string().orEmpty() }

    suspend fun deviceCode(): DeviceCode = withContext(Dispatchers.IO) {
        val (code, body) = post("/oauth/device/code", """{"client_id":"$clientId"}""")
        if (code != 200) error("Trakt answered $code. Check the client ID")
        TraktJson.parseDeviceCode(body) ?: error("Trakt sent a reply the app couldn't read")
    }

    suspend fun poll(deviceCode: String): Poll = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("code", deviceCode); put("client_id", clientId); put("client_secret", clientSecret) }.toString()
        val (code, text) = post("/oauth/device/token", body)
        TraktJson.classifyPoll(code, text)
    }

    suspend fun refresh(refreshToken: String): TraktToken? = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("refresh_token", refreshToken); put("client_id", clientId); put("client_secret", clientSecret)
            put("redirect_uri", "urn:ietf:wg:oauth:2.0:oob"); put("grant_type", "refresh_token")
        }.toString()
        val (code, text) = post("/oauth/token", body)
        if (code == 200) TraktJson.parseToken(text) else null
    }

    suspend fun watched(token: String): List<String> = withContext(Dispatchers.IO) {
        fun get(path: String) = http.newCall(request(path, token).get().build()).execute().use {
            if (!it.isSuccessful) error("Trakt answered ${it.code}")
            it.body?.string().orEmpty()
        }
        TraktJson.watchedIds(get("/sync/watched/movies"), get("/sync/watched/shows"))
    }

    /** Adds the ids to the person's Trakt history. Returns false when Trakt refused. */
    suspend fun addToHistory(token: String, ids: Collection<String>): Boolean = withContext(Dispatchers.IO) {
        val body = TraktJson.historyBody(ids) ?: return@withContext true
        post("/sync/history", body, token).first in 200..299
    }
}
