package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.sports.Game
import com.streamplus.tv.sports.Match

@Composable
fun SportsHero(
    game: Game?,
    matches: List<Match>,
    liveCount: Int,
    upcomingCount: Int,
    onTvCount: Int,
    onWatch: () -> Unit,
) {
    val shape = RoundedCornerShape(32.dp)
    val away = Color(game?.awayColor ?: 0xFF2A3447)
    val home = Color(game?.homeColor ?: 0xFF3A2F1A)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(shape)
                .background(Palette.Background)
                .border(1.dp, Palette.Border, shape),
        ) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0f to away.copy(alpha = 0.55f),
                                0.5f to Color.Transparent,
                                1f to home.copy(alpha = 0.55f),
                            )
                        )
                    )
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color(0x66000000),
                                0.55f to Color.Transparent,
                                1f to Color(0xCC000000),
                            )
                        )
                    )
            )

            if (game == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Sports", color = Palette.TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "No fixtures right now. Pick your leagues in Settings.",
                        color = Palette.TextSecondary,
                        fontSize = 18.sp,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 36.dp, vertical = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        game.league.label.uppercase(),
                        color = Palette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                    if (game.isLive) LiveBadge()
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 56.dp)
                        .padding(top = 24.dp, bottom = 56.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BigTeam(game.away, game.awayLogo)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (game.state == "pre") {
                            Text(
                                game.kickoff.ifBlank { "Soon" },
                                color = Palette.TextPrimary,
                                fontSize = 52.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        } else {
                            Text(
                                "${game.awayScore ?: "0"}  :  ${game.homeScore ?: "0"}",
                                color = Palette.TextPrimary,
                                fontSize = 84.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(game.detail, color = Palette.TextPrimary.copy(alpha = 0.8f), fontSize = 18.sp)
                    }
                    BigTeam(game.home, game.homeLogo)
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp, vertical = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val where = when {
                        matches.isNotEmpty() -> "${matches.first().label}: ${matches.first().channel.name}"
                        game.networks.isNotEmpty() -> game.networks.joinToString(", ")
                        else -> ""
                    }
                    Text(
                        where,
                        color = if (matches.isNotEmpty()) Palette.Gold else Palette.TextSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (matches.isNotEmpty()) {
                        Pill("Watch now", onClick = onWatch, primary = true)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatTile("Live now", liveCount.toString(), highlight = liveCount > 0, modifier = Modifier.weight(1f))
            StatTile("Coming up", upcomingCount.toString(), modifier = Modifier.weight(1f))
            StatTile("On your channels", onTvCount.toString(), highlight = onTvCount > 0, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun BigTeam(name: String, logo: String?) {
    Column(
        modifier = Modifier.width(260.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TeamLogo(url = logo, name = name, size = 132.dp)
        Text(
            name,
            color = Palette.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, if (highlight) Palette.Gold.copy(alpha = 0.5f) else Palette.Border, shape)
            .padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            value,
            color = if (highlight) Palette.Gold else Palette.TextPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(label, color = Palette.TextSecondary, fontSize = 15.sp)
    }
}
