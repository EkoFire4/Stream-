package com.streamplus.tv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.runtime.getValue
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
import com.streamplus.tv.media.Title
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.SportsIntel

/** One slide of the home screen's rotating backdrop. */
sealed class Spotlight {
    data class Match(val game: Game) : Spotlight()
    data class Film(val title: Title) : Spotlight()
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
    ): List<Spotlight> {
        val liveGames = games.filter { it.isLive }
        val ordered = (liveGames.filter { SportsIntel.isFavorite(it, favorites) } + liveGames)
            .distinctBy { it.key }
            .take(maxGames)
        val titles = trending.filter { it.backdropPath != null }.take(maxTitles)
        return ordered.map { Spotlight.Match(it) } + titles.map { Spotlight.Film(it) }
    }
}

/** Full-bleed backdrop for the top of the home screen, with scrims that fade into the rails. */
@Composable
fun SpotlightBackdrop(slide: Spotlight?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Crossfade(
            targetState = slide,
            animationSpec = tween(1200),
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f),
            label = "spotlight",
        ) { s ->
            when (s) {
                is Spotlight.Film -> {
                    // A slow push-in, so a still picture feels like film.
                    val drift = rememberInfiniteTransition(label = "drift")
                    val zoom by drift.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.08f,
                        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
                        label = "zoom",
                    )
                    AsyncImage(
                        model = s.title.backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                            },
                    )
                }
                is Spotlight.Match -> {
                    val away = Color(s.game.awayColor ?: 0xFF2A3447)
                    val home = Color(s.game.homeColor ?: 0xFF3A2F1A)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.horizontalGradient(listOf(away.copy(alpha = 0.7f), home.copy(alpha = 0.7f)))),
                    )
                }
                null -> Box(Modifier.fillMaxSize())
            }
        }
        // Left scrim keeps text readable, bottom scrim melts the picture into the rails.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Palette.Background.copy(alpha = 0.92f),
                        0.55f to Palette.Background.copy(alpha = 0.35f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.85f to Palette.Background,
                        1f to Palette.Background,
                    ),
                ),
        )
    }
}

/** The big text block over the backdrop: kicker, title, a short line, and a watch button when possible. */
@Composable
fun SpotlightInfo(
    slide: Spotlight?,
    onTv: Boolean,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFilm: (Title) -> Unit = {},
) {
    val openMatch = LocalOpenMatch.current
    Column(
        modifier = modifier.fillMaxWidth(0.55f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (slide) {
            is Spotlight.Match -> {
                val g = slide.game
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiveBadge()
                    Text(g.league.label.uppercase(), color = Palette.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                }
                Text(g.title, color = Palette.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${g.awayScore ?: "0"}  -  ${g.homeScore ?: "0"}   ${g.detail}", color = Palette.TextSecondary, fontSize = 18.sp)
                if (onTv) {
                    Pill("Watch live", onClick = onWatch, primary = true)
                } else {
                    Pill("Match centre", onClick = { openMatch(g) }, primary = true)
                }
            }
            is Spotlight.Film -> {
                val t = slide.title
                Text(if (t.isTv) "TRENDING SERIES" else "TRENDING MOVIE", color = Palette.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text(t.name, color = Palette.TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(t.year.takeIf { it.isNotBlank() }, if (t.rating > 0) "★ %.1f".format(t.rating) else null).joinToString("   "),
                    color = Palette.TextSecondary,
                    fontSize = 16.sp,
                )
                Text(t.overview, color = Palette.TextSecondary, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Pill("Watch now", onClick = { onOpenFilm(t) }, primary = true)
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
