package com.streamplus.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val matrix = remember(text) {
        runCatching {
            QRCodeWriter().encode(
                text,
                BarcodeFormat.QR_CODE,
                1,
                1,
                mapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to 0),
            )
        }.getOrNull()
    }
    Box(
        modifier = modifier
            .size(size)
            .background(Color.White, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        if (matrix != null) {
            Canvas(Modifier.fillMaxSize()) {
                val n = matrix.width
                val cell = this.size.width / n
                for (y in 0 until n) {
                    for (x in 0 until n) {
                        if (matrix.get(x, y)) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(x * cell, y * cell),
                                size = Size(cell + 0.5f, cell + 0.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PairCard(url: String?, message: String?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Surface)
            .border(1.dp, Palette.Border, shape)
            .padding(28.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (url != null) {
            QrCode(url, 210.dp)
        } else {
            Box(Modifier.size(210.dp).background(Palette.SurfaceHigh, RoundedCornerShape(16.dp)))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Set up from your phone", color = Palette.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "Scan the code with your phone camera, then add your playlist, guide, addon and plugin links in the form. Your phone and TV need to be on the same Wi-Fi.",
                color = Palette.TextSecondary,
                fontSize = 16.sp,
            )
            if (url != null) {
                Text(url, color = Palette.Gold, fontSize = 14.sp)
            } else {
                Text("Connect your TV to Wi-Fi to show the code.", color = Palette.TextSecondary, fontSize = 14.sp)
            }
            message?.let { Text(it, color = Palette.Gold, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        }
    }
}
