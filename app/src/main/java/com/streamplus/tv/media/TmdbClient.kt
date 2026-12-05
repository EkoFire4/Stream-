package com.streamplus.tv.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class Title(
    val id: Int,
    val name: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val rating: Double,
    val year: String,
    val isTv: Boolean,
) {
    val posterUrl: String? get() = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" }
    val backdropUrl: String? get() = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
}

class TmdbClient(private val http: OkHttpClient, private val apiKey: String) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun get(path: String): String {
        val isToken = apiKey.startsWith("eyJ")
        val separator = if (path.contains('?')) "&" else "?"
        val url = buildString {
            append("https://api.themoviedb.org/3/").append(path).append(separator).append("language=en-GB")
            if (!isToken) append("&api_key=").append(apiKey)
        }
        val request = Request.Builder().url(url).apply {
            if (isToken) header("Authorization", "Bearer $apiKey")
        }.build()
        return http.newCall(request).execute().use { response ->
            if (response.code == 401) error("TMDB rejected that API key")
            if (!response.isSuccessful) error("TMDB returned ${response.code}")
            response.body?.string() ?: error("TMDB returned an empty response")
        }
    }

    suspend fun trending(tv: Boolean): List<Title> = list(if (tv) "trending/tv/week" else "trending/movie/week", tv)

    suspend fun popular(tv: Boolean): List<Title> = list(if (tv) "tv/popular" else "movie/popular", tv)

    private suspend fun list(path: String, tv: Boolean): List<Title> = withContext(Dispatchers.IO) {
        json.decodeFromString<ListDto>(get(path)).results
            .filter { it.backdropPath != null || it.posterPath != null }
            .map {
                Title(
                    id = it.id,
                    name = it.title ?: it.name ?: "",
                    overview = it.overview,
                    posterPath = it.posterPath,
                    backdropPath = it.backdropPath,
                    rating = it.voteAverage,
                    year = (it.releaseDate ?: it.firstAirDate).orEmpty().take(4),
                    isTv = tv,
                )
            }
    }

    /** TMDB's own number for an IMDb title, or null when TMDB doesn't know it. */
    suspend fun tmdbId(imdb: String, tv: Boolean): Int? = withContext(Dispatchers.IO) {
        val found = json.decodeFromString<FindDto>(get("find/$imdb?external_source=imdb_id"))
        (if (tv) found.tv else found.movies).firstOrNull()?.id
    }

    /** What TMDB suggests to people who liked this title. */
    suspend fun recommendations(tmdbId: Int, tv: Boolean): List<Title> =
        list("${if (tv) "tv" else "movie"}/$tmdbId/recommendations", tv)

    /** The IMDb number ("tt...") that addons use to find streams, or null when TMDB doesn't have one. */
    suspend fun imdbId(title: Title): String? = withContext(Dispatchers.IO) {
        val path = "${if (title.isTv) "tv" else "movie"}/${title.id}/external_ids"
        json.decodeFromString<ExternalIdsDto>(get(path)).imdbId?.takeIf { it.startsWith("tt") }
    }

    /** The path of the best title logo (transparent artwork of the film's name), or null. */
    suspend fun logoPath(title: Title): String? = withContext(Dispatchers.IO) {
        val path = "${if (title.isTv) "tv" else "movie"}/${title.id}/images?include_image_language=en,null"
        TmdbLogos.pick(get(path))
    }

    suspend fun trailerKey(title: Title): String? = trailerKeys(title).firstOrNull()

    /** Every playable YouTube video for the title, best first: official trailers, trailers, then teasers. */
    suspend fun trailerKeys(title: Title): List<String> = withContext(Dispatchers.IO) {
        val path = "${if (title.isTv) "tv" else "movie"}/${title.id}/videos"
        val videos = json.decodeFromString<VideosDto>(get(path)).results.filter { it.site == "YouTube" && it.key.isNotBlank() }
        (videos.filter { it.type == "Trailer" && it.official } +
            videos.filter { it.type == "Trailer" } +
            videos.filter { it.type == "Teaser" })
            .map { it.key }
            .distinct()
    }
}

@Serializable
private data class FindDto(
    @SerialName("movie_results") val movies: List<ItemDto> = emptyList(),
    @SerialName("tv_results") val tv: List<ItemDto> = emptyList(),
)

@Serializable
private data class ListDto(val results: List<ItemDto> = emptyList())

@Serializable
private data class ItemDto(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val overview: String = "",
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
)

@Serializable
private data class VideosDto(val results: List<VideoDto> = emptyList())

@Serializable
private data class VideoDto(
    val key: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false,
)

@Serializable
private data class ExternalIdsDto(@SerialName("imdb_id") val imdbId: String? = null)

/** Picks a title logo from a TMDB images response. Pure, so it can be tested. */
object TmdbLogos {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun url(path: String): String = "https://image.tmdb.org/t/p/w500$path"

    /** English first, then language-neutral, then by community vote. Vector files are skipped. */
    fun pick(body: String): String? {
        val logos = runCatching { json.decodeFromString<ImagesDto>(body).logos }.getOrDefault(emptyList())
        return logos
            .filter { it.filePath.isNotBlank() && !it.filePath.endsWith(".svg") }
            .sortedWith(
                compareByDescending<LogoDto> { it.language == "en" }
                    .thenByDescending { it.language == null }
                    .thenByDescending { it.voteAverage },
            )
            .firstOrNull()?.filePath
    }
}

@Serializable
private data class ImagesDto(val logos: List<LogoDto> = emptyList())

@Serializable
private data class LogoDto(
    @SerialName("file_path") val filePath: String = "",
    @SerialName("iso_639_1") val language: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
)
