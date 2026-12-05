package com.streamplus.tv.addons

import android.net.Uri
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

/** One catalogue an addon offers. [extraName] and [extraValue] pick one option, for example genre=Action. */
data class AddonCatalog(
    val type: String,
    val id: String,
    val name: String,
    val extraName: String? = null,
    val extraValue: String? = null,
    /** Genres the addon lets this catalogue be filtered by, when it offers any. */
    val genres: List<String> = emptyList(),
)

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

/** A row of titles. [key], [base] and [catalog] say where it came from so more pages can be fetched. */
data class AddonRow(
    val title: String,
    val items: List<AddonItem>,
    val key: String = title,
    val base: String = "",
    val catalog: AddonCatalog? = null,
    val hasMore: Boolean = false,
    /** The genre this row is currently filtered to, or null for everything. */
    val genre: String? = null,
)

data class Episode(val id: String, val season: Int, val number: Int, val title: String)

/**
 * One stream from an addon. [source] is the addon's name (Torrentio, AIOStreams...), [detail]
 * is what that addon says about the stream, and [health] is 0 for a link that worked lately,
 * 1 for unknown and 2 for one that just failed.
 */
data class AddonStream(
    val label: String,
    val url: String?,
    val source: String = "",
    val detail: String = "",
    val health: Int = 1,
)

data class StreamResult(val streams: List<AddonStream>, val skipped: Int)

object AddonUrls {
    /** The same catalogue narrowed to one genre, or back to everything when [genre] is null. */
    fun withGenre(c: AddonCatalog, genre: String?): AddonCatalog =
        if (genre == null) c.copy(extraName = null, extraValue = null) else c.copy(extraName = "genre", extraValue = genre)

    private fun enc(v: String) = java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    /** The address of one page of a catalogue. [skip] is how many titles to skip, 0 for the first page. */
    fun catalog(base: String, c: AddonCatalog, skip: Int = 0): String {
        val extras = buildList {
            if (c.extraName != null && c.extraValue != null) add("${enc(c.extraName)}=${enc(c.extraValue)}")
            if (skip > 0) add("skip=$skip")
        }
        val tail = if (extras.isEmpty()) "" else "/" + extras.joinToString("&")
        return "$base/catalog/${c.type}/${enc(c.id)}$tail.json"
    }

    /** Turns whatever the person pasted into the addon's base address. */
    fun base(raw: String): String {
        var url = raw.trim()
        if (url.startsWith("stremio://", ignoreCase = true)) url = "https://" + url.substring(10)
        url = url.substringBefore('?').removeSuffix("/")
        if (url.endsWith("/manifest.json")) url = url.removeSuffix("/manifest.json")
        return url.removeSuffix("/")
    }
}

private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull

private val YOUTUBE_ID = Regex("^[A-Za-z0-9_-]{6,16}$")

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

        val catalogs = AddonCatalogs.fromJson(obj["catalogs"] as? JsonArray)

        return AddonManifest(base, name, catalogs, provides, streamTypes, prefixes)
    }

    suspend fun catalog(manifest: AddonManifest, catalog: AddonCatalog, skip: Int = 0): AddonRow {
        val obj = get(AddonUrls.catalog(manifest.base, catalog, skip))
        val items = (obj["metas"] as? JsonArray)?.mapNotNull { element ->
            (element as? JsonObject)?.toItem(manifest.base, catalog.type)
        }.orEmpty()
        val title = "${manifest.name}  ·  ${catalog.name}"
        return AddonRow(
            genre = if (catalog.extraName == "genre") catalog.extraValue else null,
            title = title,
            items = items,
            key = "${manifest.base}|${catalog.type}|${catalog.id}|${catalog.extraValue.orEmpty()}",
            base = manifest.base,
            catalog = catalog,
            hasMore = items.isNotEmpty(),
        )
    }

    suspend fun episodes(item: AddonItem): List<Episode> {
        val obj = get("${item.addonBase}/meta/${item.type}/${Uri.encode(item.id, ":")}.json")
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

    /** YouTube ids the addon lists as trailers for [item], best first. Empty when it lists none. */
    suspend fun trailerKeys(item: AddonItem): List<String> {
        val obj = get("${item.addonBase}/meta/${item.type}/${Uri.encode(item.id, ":")}.json")
        val meta = obj["meta"] as? JsonObject ?: return emptyList()
        return trailerKeysFrom(meta)
    }

    internal fun trailerKeysFrom(meta: JsonObject): List<String> {
        val listed = (meta["trailers"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val ordered = listed.filter { it["type"].str() == "Trailer" } + listed.filter { it["type"].str() != "Trailer" }
        val fromTrailers = ordered.mapNotNull { it["source"].str() ?: it["ytId"].str() }
        val fromStreams = (meta["trailerStreams"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.get("ytId").str() }
        return (fromTrailers + fromStreams).filter { YOUTUBE_ID.matches(it) }.distinct()
    }

    suspend fun streams(manifest: AddonManifest, type: String, videoId: String): List<AddonStream> {
        val obj = get("${manifest.base}/stream/$type/${Uri.encode(videoId, ":")}.json")
        return (obj["streams"] as? JsonArray)?.mapNotNull { element ->
            val s = element as? JsonObject ?: return@mapNotNull null
            val url = s["url"].str()?.takeIf { it.startsWith("http", ignoreCase = true) }
            val details = listOfNotNull(
                s["name"].str()?.replace('\n', ' '),
                (s["title"].str() ?: s["description"].str())?.replace('\n', ' '),
            ).joinToString("  ·  ")
            AddonStream(
                label = "${manifest.name}  ·  $details".trimEnd(' ', '·'),
                url = url,
                source = manifest.name,
                detail = details.ifBlank { manifest.name },
            )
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

/** Works out every catalogue an addon offers, including ones that need a choice such as a genre. */
object AddonCatalogs {
    /** Most options of one catalogue turned into rows of their own, so a long genre list can't flood the screen. */
    const val MAX_OPTIONS = 12

    fun fromJson(array: JsonArray?, maxOptions: Int = MAX_OPTIONS): List<AddonCatalog> =
        array.orEmpty().flatMap { element ->
            val c = element as? JsonObject ?: return@flatMap emptyList()
            val type = c["type"].str() ?: return@flatMap emptyList()
            val id = c["id"].str() ?: return@flatMap emptyList()
            val name = c["name"].str() ?: id
            val extras = (c["extra"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            val required = extras.filter { (it["isRequired"] as? JsonPrimitive)?.booleanOrNull == true }
            val legacyRequired = (c["extraRequired"] as? JsonArray).orEmpty().isNotEmpty()
            when {
                required.isEmpty() && !legacyRequired -> {
                    val genres = extras.firstOrNull { it["name"].str() == "genre" }?.get("options").strings()
                    listOf(AddonCatalog(type, id, name, genres = genres))
                }
                // One required choice with a list of options: one row per option. Search style catalogues have no options and stay out.
                required.size == 1 && (required[0]["options"] as? JsonArray).orEmpty().isNotEmpty() -> {
                    val extraName = required[0]["name"].str() ?: return@flatMap emptyList()
                    required[0]["options"].strings().take(maxOptions).map { AddonCatalog(type, id, "$name · $it", extraName, it) }
                }
                else -> emptyList()
            }
        }
}
