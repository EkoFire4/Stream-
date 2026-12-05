package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.streamplus.tv.epg.Programme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.Match

/** True when the user wants scores hidden on cards. */
val LocalHideSpoilers = androidx.compose.runtime.compositionLocalOf { false }

@Composable
internal fun HeroGame(game: Game?, onTv: Boolean) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF1C2433), Color(0xFF0E121A))))
            .border(1.dp, Palette.Border, shape),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Palette.Gold.copy(alpha = 0.14f), Color.Transparent),
                        radius = 900f,
                    )
                )
        )
        if (game == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 48.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Welcome to Sportiva", color = Palette.TextPrimary, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("Live scores and your channels, together.", color = Palette.TextSecondary, fontSize = 18.sp)
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    game.league.label.uppercase(),
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                )
                if (game.isLive) LiveBadge()
                if (onTv) {
                    Text("ON YOUR CHANNELS", color = Palette.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroTeam(game.away, game.awayLogo)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (game.state == "pre") {
                        Text(game.kickoff.ifBlank { "Soon" }, color = Palette.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text(
                            if (LocalHideSpoilers.current) "-  -  -" else "${game.awayScore ?: "0"}  -  ${game.homeScore ?: "0"}",
                            color = Palette.TextPrimary,
                            fontSize = 56.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(game.detail, color = Palette.TextSecondary, fontSize = 16.sp)
                }
                HeroTeam(game.home, game.homeLogo)
            }
        }
    }
}

@Composable
private fun HeroTeam(name: String, logo: String?) {
    Column(
        modifier = Modifier.width(240.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TeamLogo(url = logo, name = name, size = 88.dp)
        Text(
            name,
            color = Palette.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun GameCard(
    game: Game,
    favorite: Boolean,
    onTv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openMatch = LocalOpenMatch.current
    FocusCard(
        onClick = onClick,
        onLongClick = { openMatch(game) },
        modifier = modifier.width(280.dp),
        borderColor = if (favorite) Palette.Gold.copy(alpha = 0.6f) else Palette.Border,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(game.league.label, color = Palette.TextSecondary, fontSize = 12.sp)
                if (game.isLive) {
                    LiveBadge()
                } else {
                    Text(
                        if (game.state == "pre") game.kickoff.ifBlank { game.detail } else game.detail,
                        color = Palette.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            val hide = LocalHideSpoilers.current
            TeamRow(game.away, game.awayLogo, game.awayScore.takeIf { game.state != "pre" }?.let { if (hide) "-" else it })
            TeamRow(game.home, game.homeLogo, game.homeScore.takeIf { game.state != "pre" }?.let { if (hide) "-" else it })
            val info = when {
                onTv -> "Watch on your channels"
                game.networks.isNotEmpty() -> game.networks.joinToString(", ")
                else -> ""
            }
            if (info.isNotEmpty()) {
                Text(
                    info,
                    color = if (onTv) Palette.Gold else Palette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (onTv) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TeamRow(name: String, logo: String?, score: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(url = logo, name = name, size = 28.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            name,
            color = Palette.TextPrimary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(score.orEmpty(), color = Palette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ChannelTile(
    channel: Channel,
    now: Programme?,
    nowMs: Long,
    onClick: () -> Unit,
    favorite: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    FocusCard(onClick = onClick, onLongClick = onLongClick, modifier = Modifier.width(196.dp)) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(Palette.SurfaceHigh)
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (channel.logo != null) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        channel.name.split(' ').take(2).joinToString("") { it.take(1) }.uppercase(),
                        color = Palette.Gold,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (favorite) {
                    Text(
                        "\u2605",
                        color = Palette.Gold,
                        fontSize = 18.sp,
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                }
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    channel.name,
                    color = Palette.TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (now != null) {
                    Text(
                        now.title,
                        color = Palette.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val length = (now.stop - now.start).coerceAtLeast(1L)
                    val progress = ((nowMs - now.start).toFloat() / length).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Palette.Border)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .height(3.dp)
                                .background(Palette.Gold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MatchTile(match: Match, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.width(300.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (match.game.isLive) LiveBadge()
                Text(match.game.league.label, color = Palette.TextSecondary, fontSize = 12.sp)
            }
            Text(
                match.game.title,
                color = Palette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                match.channel.name,
                color = Palette.Gold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PromptCard(title: String, body: String, action: String, onAction: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.Border, shape)
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, color = Palette.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(body, color = Palette.TextSecondary, fontSize = 16.sp)
        Pill(action, onClick = onAction, primary = true)
    }
}
