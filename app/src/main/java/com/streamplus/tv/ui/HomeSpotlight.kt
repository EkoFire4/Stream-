package com.streamplus.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
import kotlinx.coroutines.delay
import com.streamplus.tv.media.Title
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.SportsIntel

/** One slide of the home screen's rotating backdrop. */
sealed class Spotlight {
    data class Match(val game: Game) : Spotlight()
    data class Film(val title: Title) : Spotlight()
    /** A title from an imported catalogue (a Stremio addon). */
    data class Catalogue(val item: com.streamplus.tv.addons.AddonItem) : Spotlight()
}

object HomeSpotlights {
    /**
     * Slides in order: a live game for your teams, any live game, then up to
     * [maxTitles] trending titles that have a backdrop picture. At most [maxGames] games.
     */
    fun build(
        games: List<Game>,
        favorites: List<String>,
        trending: List<Title>,
        maxGames: Int = 2,
        maxTitles: Int = 5,
        catalogue: List<com.streamplus.tv.addons.AddonItem> = emptyList(),
        maxCatalogue: Int = 3,
    ): List<Spotlight> {
        val liveGames = games.filter { it.isLive }
        val ordered = (liveGames.filter { SportsIntel.isFavorite(it, favorites) } + liveGames)
            .distinctBy { it.key }
            .take(maxGames)
        val titles = trending.filter { it.backdropPath != null }.take(maxTitles)
        val picks = catalogue.filter { !it.background.isNullOrBlank() }.distinctBy { it.id }.take(maxCatalogue)
        return ordered.map { Spotlight.Match(it) } + titles.map { Spotlight.Film(it) } + picks.map { Spotlight.Catalogue(it) }
    }
}

/** Full-bleed backdrop for the top of the home screen, with scrims that fade into the rails. */
@Composable
fun SpotlightBackdrop(
    slide: Spotlight?,
    modifier: Modifier = Modifier,
    trailerKey: String? = null,
    reduceMotion: Boolean = false,
    trailerSound: Boolean = false,
    onTrailerFailed: () -> Unit = {},
    onTrailerNote: (String) -> Unit = {},
) {
    Box(modifier.fillMaxSize()) {
        Crossfade(
            targetState = slide,
            animationSpec = tween(if (reduceMotion) 300 else 1200),
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f),
            label = "spotlight",
        ) { s ->
            when (s) {
                is Spotlight.Film -> PushInImage(
                    url = s.title.backdropUrl,
                    slideKey = s.title.id,
                    pan = SpotlightMotion.panDirection(s.title.id),
                    still = reduceMotion,
                )
                is Spotlight.Catalogue -> PushInImage(
                    url = s.item.background,
                    slideKey = s.item.id.hashCode(),
                    pan = SpotlightMotion.panDirection(s.item.id.hashCode()),
                    still = reduceMotion,
                )
                is Spotlight.Match -> {
                    val away = Color(s.game.awayColor ?: 0xFF2A3447)
                    val home = Color(s.game.homeColor ?: 0xFF3A2F1A)
                    // Each side's colour glows from its own corner over a dark base.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Palette.Background)
                            .drawBehind {
                                val radius = size.width * 0.6f
                                drawRect(
                                    Brush.radialGradient(
                                        listOf(away.copy(alpha = 0.75f), Color.Transparent),
                                        center = Offset(size.width * 0.15f, size.height * 0.35f),
                                        radius = radius,
                                    ),
                                )
                                drawRect(
                                    Brush.radialGradient(
                                        listOf(home.copy(alpha = 0.75f), Color.Transparent),
                                        center = Offset(size.width * 0.85f, size.height * 0.65f),
                                        radius = radius,
                                    ),
                                )
                            },
                    )
                }
                null -> Box(Modifier.fillMaxSize())
            }
        }
        // After a short pause on the still picture, the trailer fades in over it.
        if (trailerKey != null) {
            var waited by remember(trailerKey) { mutableStateOf(false) }
            var playing by remember(trailerKey) { mutableStateOf(false) }
            LaunchedEffect(trailerKey) {
                waited = false
                delay(SpotlightMotion.TRAILER_DELAY_MS)
                waited = true
            }
            val alpha by animateFloatAsState(if (waited && playing) 1f else 0f, tween(900), label = "trailerAlpha")
            TrailerPlayer(
                videoKey = trailerKey,
                muted = !trailerSound,
                onPlaying = { playing = true },
                onFailed = onTrailerFailed,
                onNote = onTrailerNote,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .graphicsLayer {
                        this.alpha = alpha
                        // The player letterboxes a wide picture; this scale fills the bars.
                        scaleX = 1.2f
                        scaleY = 1.2f
                    },
            )
        }
        // Left scrim keeps text readable, bottom scrim melts the picture into the rails,
        // and a light top scrim keeps the greeting readable.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Palette.Background.copy(alpha = 0.94f),
                        0.5f to Palette.Background.copy(alpha = 0.45f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Palette.Background.copy(alpha = 0.55f),
                        0.18f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.85f to Palette.Background,
                        1f to Palette.Background,
                    ),
                ),
        )
    }
}

/**
 * A still picture with a slow one-way push-in and a gentle sideways drift, restarting
 * for each slide. With [still] it just sits there.
 */
@Composable
private fun PushInImage(url: String?, slideKey: Int, pan: Float, still: Boolean) {
    val progress = remember(slideKey) { Animatable(0f) }
    LaunchedEffect(slideKey, still) {
        progress.snapTo(0f)
        if (!still) progress.animateTo(1f, tween(SpotlightMotion.PUSH_IN_MS, easing = LinearEasing))
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val zoom = SpotlightMotion.zoomAt(progress.value)
                scaleX = zoom
                scaleY = zoom
                translationX = pan * size.width * 0.02f * progress.value
            },
    )
}

/** Fades and lifts its content in after [delayMs], so a slide's text arrives one line at a time. */
@Composable
private fun Reveal(delayMs: Int, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            delay(delayMs.toLong())
            appear.animateTo(1f, tween(500))
        }
    }
    Box(
        Modifier.graphicsLayer {
            alpha = appear.value
            translationY = (1f - appear.value) * 24f
        },
    ) { content() }
}

/** The big text block over the backdrop: kicker, title, a short line, and a watch button when possible. */
@Composable
fun SpotlightInfo(
    slide: Spotlight?,
    onTv: Boolean,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFilm: (Title) -> Unit = {},
    onOpenItem: (com.streamplus.tv.addons.AddonItem) -> Unit = {},
    logoUrl: String? = null,
    reduceMotion: Boolean = false,
) {
    val openMatch = LocalOpenMatch.current
    Column(
        modifier = modifier.fillMaxWidth(0.55f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (slide) {
            is Spotlight.Match -> {
                val g = slide.game
                Reveal(0, reduceMotion) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiveBadge()
                        Text(g.league.label.uppercase(), color = Palette.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    }
                }
                Reveal(120, reduceMotion) {
                    Text(g.title, color = Palette.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Reveal(240, reduceMotion) {
                    Text("${g.awayScore ?: "0"}  -  ${g.homeScore ?: "0"}   ${g.detail}", color = Palette.TextSecondary, fontSize = 18.sp)
                }
                Reveal(360, reduceMotion) {
                    // Always offered: with no channel found, pressing it says so and opens the match centre.
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pill("Watch now", onClick = onWatch, primary = true)
                        Pill("Match centre", onClick = { openMatch(g) })
                    }
                }
            }
            is Spotlight.Film -> {
                val t = slide.title
                var logoFailed by remember(logoUrl) { mutableStateOf(false) }
                Reveal(0, reduceMotion) {
                    Text(if (t.isTv) "TRENDING SERIES" else "TRENDING MOVIE", color = Palette.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                }
                Reveal(120, reduceMotion) {
                    if (logoUrl != null && !logoFailed) {
                        // The film's own title artwork looks far better than plain text.
                        AsyncImage(
                            model = logoUrl,
                            contentDescription = t.name,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.CenterStart,
                            onError = { logoFailed = true },
                            modifier = Modifier.height(96.dp).fillMaxWidth(0.8f),
                        )
                    } else {
                        Text(t.name, color = Palette.TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Reveal(240, reduceMotion) {
                    Text(
                        listOfNotNull(t.year.takeIf { it.isNotBlank() }, if (t.rating > 0) "★ %.1f".format(t.rating) else null).joinToString("   "),
                        color = Palette.TextSecondary,
                        fontSize = 16.sp,
                    )
                }
                Reveal(360, reduceMotion) {
                    Text(t.overview, color = Palette.TextSecondary, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Reveal(480, reduceMotion) {
                    Pill("Watch now", onClick = { onOpenFilm(t) }, primary = true)
                }
            }
            is Spotlight.Catalogue -> {
                val item = slide.item
                Reveal(0, reduceMotion) {
                    Text("FROM YOUR CATALOGUES", color = Palette.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                }
                Reveal(120, reduceMotion) {
                    Text(item.name, color = Palette.TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Reveal(240, reduceMotion) {
                    Text(
                        listOf(item.year, if (item.rating.isNotBlank()) "★ ${item.rating}" else "").filter { it.isNotBlank() }.joinToString("   "),
                        color = Palette.TextSecondary,
                        fontSize = 16.sp,
                    )
                }
                Reveal(360, reduceMotion) {
                    Text(item.description, color = Palette.TextSecondary, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Reveal(480, reduceMotion) {
                    Pill("Watch now", onClick = { onOpenItem(item) }, primary = true)
                }
            }
            null -> {
                Text("Welcome to Sportiva", color = Palette.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text("Live scores and your channels, together.", color = Palette.TextSecondary, fontSize = 18.sp)
            }
        }
    }
}

/** Small progress dots under the spotlight text: the current slide is a longer gold bar. */
@Composable
fun SlideDots(count: Int, index: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == index
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (active) 28.dp else 6.dp)
                    .background(if (active) Palette.Gold else Palette.Border, CircleShape),
            )
        }
    }
}
