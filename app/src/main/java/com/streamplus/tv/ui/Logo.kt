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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** The Sportiva mark: a gold badge with a play triangle and a plus. */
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

        val cx = 0.775f * s
        val cy = 0.235f * s
        val arm = 0.075f * s
        val thickness = 0.038f * s
        drawLine(dark, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = thickness, cap = StrokeCap.Round)
        drawLine(dark, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = thickness, cap = StrokeCap.Round)
    }
}
