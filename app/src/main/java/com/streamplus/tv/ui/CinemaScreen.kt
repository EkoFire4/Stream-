package com.streamplus.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.streamplus.tv.UiState
import com.streamplus.tv.addons.AddonItem
import com.streamplus.tv.addons.AddonRow
import com.streamplus.tv.media.Title
import kotlinx.coroutines.delay

private fun cardSpecOf(state: UiState) =
    com.streamplus.tv.data.CardStyles.spec(state.settings.cardSize, state.settings.cardShape, state.settings.cardTitles)

@Composable
fun CinemaScreen(
    state: UiState,
    trailerFor: suspend (Title, Set<String>) -> String?,
    onOpenSettings: () -> Unit,
    onOpenTitle: (Title) -> Unit = {},
    onOpenAddonItem: (AddonItem) -> Unit = {},
    onLoadMore: (AddonRow) -> Unit = {},
    onGenre: (AddonRow, String?) -> Unit = { _, _ -> },
) {
    // Every catalogue from the person's addons is shown as it comes, whatever kind of title it holds.
    val rows = remember(state.addonRows, state.library) {
        val mine = if (state.library.isEmpty()) emptyList() else listOf(
            AddonRow("My List", state.library.map(com.streamplus.tv.library.Library::toAddon), key = "my-list"),
        )
        mine + state.addonRows.filter { it.items.isNotEmpty() }
    }
    if (state.settings.tmdbActive.isBlank()) {
        if (rows.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(48.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    "Media",
                    color = Palette.TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                )
                PromptCard(
                    title = "Add a catalogue",
                    body = "Movies and series come from catalogue addons (add one in Addons) and from The Movie Database. Add a TMDB key in Settings for trending lists and trailers that play on their own, or send it from your phone.",
                    action = "Open settings",
                    onAction = onOpenSettings,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
            ) {
                item(key = "title") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Media",
                            color = Palette.TextPrimary,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Add a TMDB key in Settings for trending lists and automatic trailers.", color = Palette.TextSecondary, fontSize = 15.sp)
                    }
                }
                addonCatalogueRows(rows, onOpenAddonItem, onLoadMore, onGenre, cardSpecOf(state))
            }
        }
    } else {
        CinemaContent(state, trailerFor, onOpenTitle, rows, onOpenAddonItem, onLoadMore, onGenre)
    }
}

/** One poster row per catalogue, exactly as the addon lists it. */
private fun androidx.compose.foundation.lazy.LazyListScope.addonCatalogueRows(
    rows: List<AddonRow>,
    onOpen: (AddonItem) -> Unit,
    onLoadMore: (AddonRow) -> Unit,
    onGenre: (AddonRow, String?) -> Unit,
    spec: com.streamplus.tv.data.CardSpec,
) {
    items(rows.size, key = { "catalogue-${rows[it].key}" }) { index ->
        CatalogueRow(rows[index], onOpen, onLoadMore, onGenre, spec)
    }
}

@Composable
private fun CinemaContent(
    state: UiState,
    trailerFor: suspend (Title, Set<String>) -> String?,
    onOpenTitle: (Title) -> Unit,
    catalogues: List<AddonRow>,
    onOpenAddonItem: (AddonItem) -> Unit,
    onLoadMore: (AddonRow) -> Unit,
    onGenre: (AddonRow, String?) -> Unit,
) {
    val tabs = (state.recommendations.map { it.label to it.titles } + listOf(
        "Trending movies" to state.trendingMovies,
        "Trending series" to state.trendingSeries,
        "Popular movies" to state.popularMovies,
        "Popular series" to state.popularSeries,
    )).filter { it.second.isNotEmpty() }
    var tab by remember { mutableIntStateOf(0) }
    val list = tabs.getOrNull(tab)?.second ?: tabs.firstOrNull()?.second.orEmpty()
    var selected by remember(tab) { mutableStateOf<Title?>(null) }
    val current = selected ?: list.firstOrNull()
    var trailer by remember { mutableStateOf<String?>(null) }
    var showTrailer by remember { mutableStateOf(false) }
    var trailerPlaying by remember { mutableStateOf(false) }
    var badVideos by remember(current?.id) { mutableStateOf(emptySet<String>()) }
    var fullscreen by remember { mutableStateOf(false) }

    LaunchedEffect(current?.id, badVideos) {
        trailer = null
        showTrailer = false
        trailerPlaying = false
        val title = current ?: return@LaunchedEffect
        delay(1200)
        val key = trailerFor(title, badVideos)
        trailer = key
        if (key != null) {
            delay(2500)
            showTrailer = true
        }
    }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    val trailerAlpha by animateFloatAsState(if (showTrailer && trailerPlaying) 1f else 0f, tween(900), label = "trailerAlpha")

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
    ) {
        current?.backdropUrl?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = current.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        trailer?.let { key ->
            TrailerPlayer(
                videoKey = key,
                muted = !fullscreen,
                onPlaying = { trailerPlaying = true },
                onFailed = { badVideos = badVideos + key; trailer = null; showTrailer = false; trailerPlaying = false; fullscreen = false },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = trailerAlpha },
            )
        }

        if (!fullscreen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.4f to Color.Transparent,
                                1f to Palette.Background.copy(alpha = 0.97f),
                            )
                        )
                    )
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to Palette.Background.copy(alpha = 0.9f),
                                0.55f to Color.Transparent,
                            )
                        )
                    )
            )

            LazyColumn(Modifier.fillMaxSize()) {
            item(key = "hero") {
            Box(Modifier.fillParentMaxHeight(0.98f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 48.dp, end = 48.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (current == null) {
                    Text(
                        state.cinemaMessage ?: "Loading…",
                        color = Palette.TextSecondary,
                        fontSize = 18.sp,
                    )
                } else {
                    Text(
                        current.name,
                        color = Palette.TextPrimary,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(
                            if (current.rating > 0) "%.1f rating".format(current.rating) else "",
                            current.year,
                            if (current.isTv) "Series" else "Movie",
                        ).filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = Palette.Gold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        current.overview,
                        color = Palette.TextSecondary,
                        fontSize = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(640.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (current != null) {
                        Pill("Watch", onClick = { onOpenTitle(current) }, primary = true)
                        if (trailer != null) Pill("Trailer", onClick = { fullscreen = true })
                    }
                    tabs.forEachIndexed { index, (label, _) ->
                        Pill(label, onClick = { tab = index }, primary = false)
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 4.dp),
                ) {
                    items(list) { title ->
                        FocusCard(
                            onClick = { onOpenTitle(title) },
                            onLongClick = { if (trailer != null) fullscreen = true },
                            onFocus = { selected = title },
                            modifier = Modifier
                                .width(132.dp)
                                .height(198.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (title.posterUrl != null) {
                                AsyncImage(
                                    model = title.posterUrl,
                                    contentDescription = title.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    title.name,
                                    color = Palette.TextPrimary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
            }
            }
            if (catalogues.isNotEmpty()) {
                item(key = "cataloguesPad") { Spacer(Modifier.height(4.dp)) }
                addonCatalogueRows(catalogues, onOpenAddonItem, onLoadMore, onGenre, cardSpecOf(state))
            }
            }
        }
    }
}
