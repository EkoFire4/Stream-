package com.streamplus.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.parental.Parental

/**
 * Full-screen PIN entry with an on-screen keypad. The remote's number keys work too.
 * [onSubmit] gets the digits; it returns an error to show, or null when the PIN was accepted.
 */
@Composable
fun PinDialog(title: String, onSubmit: (String) -> String?, onCancel: () -> Unit, hint: String = "Enter 4 to 6 digits") {
    var digits by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    fun add(d: Char) {
        if (digits.length < Parental.MAX_DIGITS) { digits += d; error = null }
    }
    fun submit() {
        if (!Parental.validPin(digits)) { error = hint; return }
        val result = onSubmit(digits)
        if (result != null) { error = result; digits = "" }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = event.key.nativeKeyCode
                when (code) {
                    in 7..16 -> { add('0' + (code - 7)); true }
                    in 144..153 -> { add('0' + (code - 144)); true }
                    67 -> { digits = digits.dropLast(1); true }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, color = Palette.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(
                if (digits.isEmpty()) "••••" else "•".repeat(digits.length),
                color = Palette.Gold, fontSize = 34.sp, letterSpacing = 8.sp,
            )
            Text(error ?: hint, color = if (error != null) Palette.Live else Palette.TextSecondary, fontSize = 15.sp)
            val rows = listOf("123", "456", "789")
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { c, ch ->
                        Pill(
                            ch.toString(), onClick = { add(ch) },
                            modifier = Modifier.width(96.dp).let { if (r == 0 && c == 0) it.focusRequester(first) else it },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("Clear", onClick = { digits = ""; error = null }, modifier = Modifier.width(96.dp))
                Pill("0", onClick = { add('0') }, modifier = Modifier.width(96.dp))
                Pill("OK", onClick = { submit() }, primary = true, modifier = Modifier.width(96.dp))
            }
            Pill("Cancel", onClick = onCancel)
        }
    }
}
