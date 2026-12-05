package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

/** Shown first after a crash, so the cause can be read off the TV and sent for fixing. */
@Composable
fun CrashNotice(text: String, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        modifier = Modifier.fillMaxSize().background(Palette.Background).padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Sportiva stopped last time", color = Palette.TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Take a photo of this screen and send it, so the cause can be fixed.", color = Palette.TextSecondary, fontSize = 16.sp)
        Text(text, color = Palette.TextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 18)
        Pill("Continue", onClick = onClose, primary = true, modifier = Modifier.focusRequester(focus))
    }
}
