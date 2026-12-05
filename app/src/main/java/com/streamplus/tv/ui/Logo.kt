package com.streamplus.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** The Sportiva mark: a gold badge with a play triangle and a ball. */
@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val dark = Color(0xFF0E0B04)

        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFADA8C), Color(0xFFDEA434))),
            size = Size(s, s),
            cornerRadius = CornerRadius(s * 0.23f),
        )

        val triangle = Path().apply {
            moveTo(0.335f * s, 0.25f * s)
            lineTo(0.335f * s, 0.75f * s)
            lineTo(0.745f * s, 0.50f * s)
            close()
        }
        drawPath(triangle, dark)
        drawPath(triangle, dark, style = Stroke(width = 0.055f * s, join = StrokeJoin.Round))

        drawCircle(
            color = dark,
            radius = 0.085f * s,
            center = Offset(0.775f * s, 0.235f * s),
            style = Stroke(width = 0.04f * s),
        )
    }
}
