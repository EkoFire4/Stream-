package com.streamplus.tv.addons

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

data class AddonCatalog(val type: String, val id: String, val name: String)

data class AddonManifest(
    val base: String,
    val name: String,
    val catalogs: List<AddonCatalog>,
    val providesStreams: Boolean,
    val streamTypes: Set<String>,
    val idPrefixes: List<String>,
)

data class AddonItem(
    val id: String,
    val type: String,
    val name: String,
    val poster: String?,
    val background: String?,
    val description: String,
    val year: String,
    val rating: String,
    val addonBase: String,
)

data class AddonRow(val title: String, val items: List<AddonItem>)

data class Episode(val id: String, val season: Int, val number: Int, val title: String)

data class AddonStream(val label: String, val url: String?)

data class StreamResult(val streams: List<AddonStream>, val skipped: Int)

object AddonUrls {
    /** Turns whatever the person pasted into the addon's base address. */
    fun base(raw: String): String {
        var url = raw.trim()
        if (url.startsWith("stremio://", ignoreCase = true)) url = "https://" + url.substring(10)
        url = url.substringBefore('?').removeSuffix("/")
        if (url.endsWith("/manifest.json")) url = url.removeSuffix("/manifest.json")
        return url.removeSuffix("/")
    }

    /**
     * Percent-encodes a URL path segment the same way android.net.Uri.encode does:
     * letters, digits and _-!.~'()* stay as they are, as does anything in [allow].
     * It runs on a plain JVM, so it can be unit tested.
     */
    fun encode(value: String, allow: String = ""): String {
        val out = StringBuilder()
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val code = byte.toInt() and 0xFF
            val c = code.toChar()
            val keep = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "_-!.~'()*" || c in allow
            if (keep) out.append(c) else out.append('%').append("%02X".format(code))
        }
        return out.toString()
    }
}

private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull

private fun JsonElement?.strings(): List<String> =
    (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

/**
 * Talks to Stremio-compatible addons over plain HTTP: manifest, catalog, meta
 * and stream. Only streams that come as a direct web link can be played here.
 */
class StremioClient(private val http: OkHttpClient) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private suspend fun get(url: String): JsonObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Addon returned ${response.code}")
            json.parseToJsonElement(response.body?.string().orEmpty()) as? JsonObject
                ?: error("Unexpected addon response")
        }
    }

    suspend fun manifest(raw: String): AddonManifest {
        val base = AddonUrls.base(raw)
        val obj = get("$base/manifest.json")
        val name = obj["name"].str() ?: error("That link isn't a Stremio addon")

        val manifestTypes = obj["types"].strings()
        val manifestPrefixes = obj["idPrefixes"].strings()
        var provides = false
        var streamTypes: Set<String> = emptySet()
        var prefixes: List<String> = emptyList()
        (obj["resources"] as? JsonArray)?.forEach { resource ->
            when (resource) {
                is JsonPrimitive -> if (resource.contentOrNull == "stream") {
                    provides = true
                    streamTypes = manifestTypes.toSet()
                    prefixes = manifestPrefixes
                }
                is JsonObject -> if (resource["name"].str() == "stream") {
                    provides = true
                    streamTypes = resource["types"].strings().ifEmpty { manifestTypes }.toSet()
                    prefixes = resource["idPrefixes"].strings().ifEmpty { manifestPrefixes }
                }
                else -> Unit
            }
        }

        val catalogs = (obj["catalogs"] as? JsonArray)?.mapNotNull { element ->
            val c = element as? JsonObject ?: return@mapNotNull null
            val type = c["type"].str() ?: return@mapNotNull null
            val id = c["id"].str() ?: return@mapNotNull null
            val requiresExtra = (c["extra"] as? JsonArray)?.any {
                ((it as? JsonObject)?.get("isRequired") as? JsonPrimitive)?.booleanOrNull == true
            } == true || (c["extraRequired"] as? JsonArray)?.isNotEmpty() == true
            if (requiresExtra) null else AddonCatalog(type, id, c["name"].str() ?: id)
        }.orEmpty()

        return AddonManifest(base, name, catalogs, provides, streamTypes, prefixes)
    }

    suspend fun catalog(manifest: AddonManifest, catalog: AddonCatalog): AddonRow {
        val obj = get("${manifest.base}/catalog/${catalog.type}/${AddonUrls.encode(catalog.id)}.json")
        val items = (obj["metas"] as? JsonArray)?.mapNotNull { element ->
            (element as? JsonObject)?.toItem(manifest.base, catalog.type)
        }.orEmpty()
        return AddonRow("${manifest.name}  ·  ${catalog.name}", items)
    }

    suspend fun episodes(item: AddonItem): List<Episode> {
        val obj = get("${item.addonBase}/meta/${item.type}/${AddonUrls.encode(item.id, ":")}.json")
        val meta = obj["meta"] as? JsonObject ?: return emptyList()
        return (meta["videos"] as? JsonArray)?.mapNotNull { element ->
            val v = element as? JsonObject ?: return@mapNotNull null
            val id = v["id"].str() ?: return@mapNotNull null
            val season = (v["season"] as? JsonPrimitive)?.intOrNull ?: 0
            val number = (v["episode"] as? JsonPrimitive)?.intOrNull
                ?: (v["number"] as? JsonPrimitive)?.intOrNull
                ?: 0
            val title = v["title"].str() ?: v["name"].str() ?: "Episode $number"
            Episode(id, season, number, title)
        }?.sortedWith(compareBy({ if (it.season == 0) Int.MAX_VALUE else it.season }, { it.number })).orEmpty()
    }

    suspend fun streams(manifest: AddonManifest, type: String, videoId: String): List<AddonStream> {
        val obj = get("${manifest.base}/stream/$type/${AddonUrls.encode(videoId, ":")}.json")
        return (obj["streams"] as? JsonArray)?.mapNotNull { element ->
            val s = element as? JsonObject ?: return@mapNotNull null
            val url = s["url"].str()?.takeIf { it.startsWith("http", ignoreCase = true) }
            val details = listOfNotNull(
                s["name"].str()?.replace('\n', ' '),
                (s["title"].str() ?: s["description"].str())?.replace('\n', ' '),
            ).joinToString("  ·  ")
            AddonStream(label = "${manifest.name}  ·  $details".trimEnd(' ', '·'), url = url)
        }.orEmpty()
    }

    private fun JsonObject.toItem(base: String, fallbackType: String): AddonItem? {
        val id = this["id"].str() ?: return null
        val name = this["name"].str() ?: return null
        return AddonItem(
            id = id,
            type = this["type"].str() ?: fallbackType,
            name = name,
            poster = this["poster"].str(),
            background = this["background"].str(),
            description = this["description"].str().orEmpty(),
            year = (this["releaseInfo"].str() ?: this["year"].str()).orEmpty(),
            rating = this["imdbRating"].str().orEmpty(),
            addonBase = base,
        )
    }
}
