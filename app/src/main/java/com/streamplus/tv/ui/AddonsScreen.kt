package com.streamplus.tv.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.streamplus.tv.addons.Episode
import com.streamplus.tv.addons.StreamGroups
import com.streamplus.tv.playback.PlayExtras
import com.streamplus.tv.playback.UpNexts
import com.streamplus.tv.addons.StreamResult
import com.streamplus.tv.iptv.Channel

@Composable
fun AddonsScreen(
    state: UiState,
    onOpen: (AddonItem) -> Unit,
    onOpenSettings: () -> Unit,
    onLoadMore: (AddonRow) -> Unit = {},
    onGenre: (AddonRow, String?) -> Unit = { _, _ -> },
) {
    val cardSpec = remember(state.settings.cardSize, state.settings.cardShape, state.settings.cardTitles) {
        com.streamplus.tv.data.CardStyles.spec(state.settings.cardSize, state.settings.cardShape, state.settings.cardTitles)
    }
    val shelves = remember(state.addonRows, state.library) {
        val mine = if (state.library.isEmpty()) emptyList() else listOf(
            AddonRow("My List", state.library.map(com.streamplus.tv.library.Library::toAddon), key = "my-list"),
        )
        mine + state.addonRows
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Column {
                Text("Addons", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                val count = state.settings.addons.size
                Text(
                    if (count == 0) "No addons yet" else if (count == 1) "1 addon" else "$count addons",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        state.addonStatus?.let { status ->
            item(key = "status") { Text(status, color = Palette.Live, fontSize = 15.sp) }
        }

        when {
            state.settings.addons.isEmpty() -> item(key = "pair") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PairCard(url = state.pairUrl, message = state.pairMessage)
                    Pill("Open settings", onClick = onOpenSettings)
                }
            }
            shelves.isEmpty() -> item(key = "empty") {
                Text(
                    if (state.addonsLoading) "Loading your addons…" else "Your addons didn't return any catalogs.",
                    color = Palette.TextSecondary,
                    fontSize = 16.sp,
                )
            }
            else -> items(shelves.size, key = { shelves[it].key }) { index ->
                CatalogueRow(shelves[index], onOpen, onLoadMore, onGenre, cardSpec)
            }
        }
    }
}

/** One poster row. Reaching its end fetches the next page, so a catalogue isn't cut off at its first batch. */
@Composable
internal fun CatalogueRow(
    row: AddonRow,
    onOpen: (AddonItem) -> Unit,
    onLoadMore: (AddonRow) -> Unit,
    onGenre: (AddonRow, String?) -> Unit = { _, _ -> },
    spec: com.streamplus.tv.data.CardSpec = com.streamplus.tv.data.CardStyles.spec("standard", "rounded", true),
) {
    Column {
        Spacer(Modifier.height(12.dp))
        SectionTitle(row.title)
        val genres = row.catalog?.genres.orEmpty()
        if (genres.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 8.dp, start = 4.dp, end = 4.dp),
            ) {
                item(key = "all") { Pill("All", onClick = { onGenre(row, null) }, primary = row.genre == null) }
                items(genres.size, key = { genres[it] }) { i ->
                    Pill(genres[i], onClick = { onGenre(row, genres[i]) }, primary = row.genre == genres[i])
                }
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 16.dp, horizontal = 4.dp),
        ) {
            items(row.items.size, key = { row.items[it].id }) { i ->
                if (row.hasMore && i >= row.items.size - 4) {
                    androidx.compose.runtime.LaunchedEffect(row.items.size) { onLoadMore(row) }
                }
                PosterCard(row.items[i], spec) { onOpen(row.items[i]) }
            }
        }
    }
}

@Composable
internal fun PosterCard(item: AddonItem, spec: com.streamplus.tv.data.CardSpec = com.streamplus.tv.data.CardStyles.spec("standard", "rounded", true), onClick: () -> Unit) {
    Column(Modifier.width(spec.widthDp.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier
                .width(spec.widthDp.dp)
                .height(spec.heightDp.dp),
            shape = RoundedCornerShape(spec.cornerDp.dp),
        ) {
            val picture = if (spec.landscape) item.background ?: item.poster else item.poster
            if (picture != null) {
                AsyncImage(
                    model = picture,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    item.name,
                    color = Palette.TextPrimary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        if (spec.showTitle) {
            Text(
                item.name,
                color = Palette.TextSecondary,
                fontSize = spec.titleSp.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AddonDetailScreen(
    item: AddonItem,
    loadEpisodes: suspend (AddonItem) -> List<Episode>,
    loadStreams: suspend (AddonItem, String) -> StreamResult,
    onPlay: (Channel, List<Channel>, PlayExtras) -> Unit,
    onBack: () -> Unit,
    loadRatings: suspend (AddonItem) -> String = { "" },
    inLibrary: Boolean = false,
    watched: Set<String> = emptySet(),
    onToggleLibrary: (AddonItem) -> Unit = {},
    onSetWatched: (List<String>, Boolean) -> Unit = { _, _ -> },
) {
    BackHandler(onBack = onBack)
    var ratings by remember(item) { mutableStateOf("") }
    LaunchedEffect(item) { ratings = runCatching { loadRatings(item) }.getOrDefault("") }
    val isSeries = item.type == "series"
    var episodes by remember(item) { mutableStateOf<List<Episode>?>(null) }
    var season by remember(item) { mutableIntStateOf(1) }
    var chosen by remember(item) { mutableStateOf<Episode?>(null) }
    var result by remember(item) { mutableStateOf<StreamResult?>(null) }
    var expandedSources by remember(item) { mutableStateOf(emptySet<String>()) }
    var loading by remember(item) { mutableStateOf(false) }
    val backFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val caps = remember { com.streamplus.tv.addons.DeviceCapsDetector.detect(context) }

    LaunchedEffect(item) {
        runCatching { backFocus.requestFocus() }
        if (isSeries) {
            val list = runCatching { loadEpisodes(item) }.getOrDefault(emptyList())
            episodes = list
            season = list.map { it.season }.filter { it > 0 }.minOrNull() ?: list.firstOrNull()?.season ?: 1
        } else {
            loading = true
            result = runCatching { loadStreams(item, item.id) }.getOrDefault(StreamResult(emptyList(), 0))
            loading = false
        }
    }
    LaunchedEffect(chosen) {
        val episode = chosen ?: return@LaunchedEffect
        loading = true
        result = null
        result = runCatching { loadStreams(item, episode.id) }.getOrDefault(StreamResult(emptyList(), 0))
        loading = false
    }

    val seasons = episodes.orEmpty().map { it.season }.distinct()
    val seasonEpisodes = episodes.orEmpty().filter { it.season == season }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
    ) {
        item.background?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Palette.Background.copy(alpha = 0.97f),
                            0.7f to Palette.Background.copy(alpha = 0.85f),
                            1f to Palette.Background.copy(alpha = 0.6f),
                        )
                    )
                )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pill("Back", onClick = onBack, modifier = Modifier.focusRequester(backFocus))
                        Pill(if (inLibrary) "Remove from My List" else "Add to My List", onClick = { onToggleLibrary(item) }, primary = inLibrary)
                        if (!isSeries) {
                            val done = item.id in watched
                            Pill(if (done) "Watched, tap to undo" else "Mark watched", onClick = { onSetWatched(listOf(item.id), !done) }, primary = done)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        item.name,
                        color = Palette.TextPrimary,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOf(
                        if (item.rating.isNotBlank()) "${item.rating} rating" else "",
                        item.year,
                        if (isSeries) "Series" else "Movie",
                    ).filter { it.isNotBlank() }.joinToString("  ·  ")
                    Text(meta, color = Palette.Gold, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (ratings.isNotBlank()) Text(ratings, color = Palette.TextPrimary, fontSize = 15.sp)
                    if (item.description.isNotBlank()) {
                        Text(
                            item.description,
                            color = Palette.TextSecondary,
                            fontSize = 16.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(720.dp),
                        )
                    }
                }
            }

            if (isSeries) {
                if (episodes == null) {
                    item(key = "eploading") { Text("Loading episodes…", color = Palette.TextSecondary, fontSize = 16.sp) }
                } else if (episodes.orEmpty().isEmpty()) {
                    item(key = "epempty") {
                        Text("This addon didn't list any episodes.", color = Palette.TextSecondary, fontSize = 16.sp)
                    }
                } else {
                    item(key = "progress") {
                        val (done, total) = com.streamplus.tv.library.Library.progress(episodes.orEmpty(), watched)
                        val upcoming = com.streamplus.tv.library.Library.nextUnwatched(episodes.orEmpty(), watched)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("$done of $total episodes watched", color = Palette.TextSecondary, fontSize = 15.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (upcoming != null && done > 0) {
                                    Pill("Next up: S${upcoming.season} E${upcoming.number}", onClick = { season = upcoming.season; chosen = upcoming })
                                }
                                val ids = episodes.orEmpty().filter { it.season == season }.map { it.id }
                                val allDone = ids.isNotEmpty() && ids.all { it in watched }
                                Pill(if (allDone) "Mark season unwatched" else "Mark season watched", onClick = { onSetWatched(ids, !allDone) })
                            }
                        }
                    }
                    item(key = "seasons") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            items(seasons) { s ->
                                Pill(
                                    if (s == 0) "Specials" else "Season $s",
                                    onClick = {
                                        season = s
                                        chosen = null
                                        result = null
                                    },
                                    primary = s == season,
                                )
                            }
                        }
                    }
                    items(seasonEpisodes, key = { it.id }) { episode ->
                        FocusCard(
                            onClick = { chosen = episode },
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (episode == chosen) Palette.Gold else Palette.Border,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text(
                                    if (episode.id in watched) "✓" else episode.number.toString(),
                                    color = Palette.Gold,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(32.dp),
                                )
                                Text(
                                    episode.title,
                                    color = Palette.TextPrimary,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            val showStreams = !isSeries || chosen != null
            if (showStreams) {
                item(key = "streams-title") {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        SectionTitle(
                            if (isSeries && chosen != null) {
                                "Streams for S${chosen?.season} E${chosen?.number}"
                            } else {
                                "Streams"
                            }
                        )
                    }
                }
                val current = result
                when {
                    loading || current == null -> item(key = "streams-loading") {
                        Text("Looking for streams…", color = Palette.TextSecondary, fontSize = 16.sp)
                    }
                    else -> {
                        if (current.streams.none { it.url != null }) {
                            item(key = "streams-none") {
                                Text("No playable streams found.", color = Palette.TextSecondary, fontSize = 16.sp)
                            }
                        }
                        val groups = StreamGroups.build(current.streams.filter { it.url != null }) { list ->
                            com.streamplus.tv.addons.SourceResolver.rank(list, caps)
                        }
                        // Streams that fail fall through to the others in the order they are shown here.
                        val playable = groups.flatMap { it.streams }
                        fun playStream(stream: com.streamplus.tv.addons.AddonStream) {
                                        val url = stream.url ?: return
                                        val label = chosen?.let { "${item.name}  S${it.season} E${it.number}" } ?: item.name
                                        fun asChannel(u: String) = Channel(
                                            id = u,
                                            name = label,
                                            url = u,
                                            group = "Addon",
                                            logo = item.poster,
                                            live = false,
                                        )
                                        val episode = chosen
                                        onPlay(
                                            asChannel(url),
                                            com.streamplus.tv.addons.SourceResolver.rank(playable, caps).mapNotNull { it.url }.filter { it != url }.map(::asChannel),
                                            PlayExtras(
                                                upNext = if (episode != null) {
                                                    UpNexts.upNextFor(item, episodes.orEmpty(), episode, stream.source, loadStreams)
                                                } else {
                                                    null
                                                },
                                                episode = episode != null,
                                watchedId = episode?.id ?: item.id,
                                            ),
                                        )
                        }
                        com.streamplus.tv.addons.SourceResolver.rank(playable, caps).firstOrNull()?.let { best ->
                            item(key = "best-match") {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Pill("Play best match", onClick = { playStream(best) })
                                    val badges = com.streamplus.tv.addons.SourceResolver.parse(best.detail.ifBlank { best.label }).badges()
                                    if (badges.isNotEmpty()) Text("Picked for this TV: $badges", color = Palette.TextSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                        groups.forEach { group ->
                            val open = group.source in expandedSources
                            val shown = if (open) group.streams else group.streams.take(STREAMS_PER_SOURCE)
                            item(key = "source-${group.source}") {
                                Column {
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "${group.source}  ·  ${group.streams.size}",
                                        color = Palette.Gold,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            items(shown.size, key = { "stream-${group.source}-$it" }) { index ->
                                val stream = shown[index]
                                FocusCard(
                                    onClick = { playStream(stream) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                                        val badges = com.streamplus.tv.addons.SourceResolver.parse(stream.detail.ifBlank { stream.label }).badges()
                                        if (badges.isNotEmpty()) Text(badges, color = Palette.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            stream.detail.ifBlank { stream.label },
                                            color = Palette.TextPrimary,
                                            fontSize = 15.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (!open && group.streams.size > STREAMS_PER_SOURCE) {
                                item(key = "more-${group.source}") {
                                    Pill(
                                        "Show all ${group.streams.size}",
                                        onClick = { expandedSources = expandedSources + group.source },
                                    )
                                }
                            }
                        }
                        if (current.skipped > 0) {
                            item(key = "streams-skipped") {
                                Text(
                                    "${current.skipped} more need a torrent client or an external app and can't play in Sportiva.",
                                    color = Palette.TextSecondary,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val STREAMS_PER_SOURCE = 6
