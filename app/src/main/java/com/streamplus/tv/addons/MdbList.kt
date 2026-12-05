package com.streamplus.tv.addons

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** Scores from MDBList for a film or show, for example "IMDb 7.8". */
data class RatingScore(val label: String, val value: String)

object MdbList {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val labels = linkedMapOf(
        "imdb" to "IMDb",
        "tomatoes" to "Rotten Tomatoes",
        "tomatoesaudience" to "Audience",
        "metacritic" to "Metacritic",
        "letterboxd" to "Letterboxd",
        "trakt" to "Trakt",
        "tmdb" to "TMDB",
    )

    /** Reads MDBList's `ratings` array, keeping known sources in a fixed order. */
    fun parse(body: String): List<RatingScore> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return emptyList()
        val array = root["ratings"] as? JsonArray ?: return emptyList()
        val bySource = HashMap<String, String>()
        for (element in array) {
            val o = element as? JsonObject ?: continue
            val source = o["source"].text()?.lowercase() ?: continue
            val number = (o["value"] as? JsonPrimitive)?.doubleOrNull ?: continue
            if (number <= 0.0) continue
            bySource.putIfAbsent(source, if (number % 1.0 == 0.0) number.toInt().toString() else "%.1f".format(java.util.Locale.US, number))
        }
        return labels.mapNotNull { (key, label) -> bySource[key]?.let { RatingScore(label, it) } }
    }

    fun summary(scores: List<RatingScore>): String = scores.joinToString("   ") { "${it.label} ${it.value}" }

    fun fetch(http: OkHttpClient, key: String, imdbId: String): List<RatingScore> {
        if (key.isBlank() || !imdbId.startsWith("tt")) return emptyList()
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("mdblist.com").addPathSegment("api")
            .addPathSegment("").addQueryParameter("apikey", key.trim()).addQueryParameter("i", imdbId).build()
        return http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) emptyList() else parse(r.body?.string().orEmpty())
        }
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull
}
