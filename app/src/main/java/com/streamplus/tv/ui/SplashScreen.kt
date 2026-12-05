package com.streamplus.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay

/**
 * The opening screen: the mark fades and grows in over a gold glow, the name
 * and tagline follow, and a thin line fills while the app loads behind it.
 * [onFinished] is called once the animation has played.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(durationMillis = 1000, easing = FastOutSlowInEasing))
        delay(700)
        onFinished()
    }
    val progress = reveal.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(640.dp)
                .alpha(progress)
                .background(Brush.radialGradient(listOf(Palette.Gold.copy(alpha = 0.20f), Color.Transparent))),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(
                size = 128.dp,
                modifier = Modifier.graphicsLayer {
                    val scale = 0.8f + 0.2f * progress
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                },
            )
            Spacer(Modifier.height(28.dp))
            Text(
                "SPORTIVA",
                color = Palette.TextPrimary,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (4 + 8 * progress).sp,
                modifier = Modifier.alpha(progress),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Live sport. Your channels.",
                color = Palette.Gold,
                fontSize = 16.sp,
                modifier = Modifier.alpha(progress),
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 72.dp)
                .width(220.dp)
                .height(3.dp)
                .background(Palette.Border, RoundedCornerShape(2.dp)),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(Palette.Gold, RoundedCornerShape(2.dp)),
            )
        }
    }
}
