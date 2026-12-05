package com.streamplus.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.streamplus.tv.UiState
import com.streamplus.tv.recording.RecStatus
import com.streamplus.tv.recording.Recording
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun whenText(r: Recording): String {
    val fmt = SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault())
    val end = SimpleDateFormat("HH:mm", Locale.getDefault())
    return "${fmt.format(Date(r.startMs))} to ${end.format(Date(r.stopMs))}"
}

private fun sizeText(bytes: Long): String =
    if (bytes >= 1_000_000_000L) "%.1f GB".format(bytes / 1e9) else "%d MB".format(bytes / 1_000_000L)

@Composable
fun RecordingsScreen(
    state: UiState,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val items = state.recordings.sortedByDescending { it.startMs }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Recordings", color = Palette.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(
                    "In the Guide, hold OK on a programme to record it. Recordings only run while Sportiva is open on the TV, and are saved in the app's Movies folder on this device.",
                    color = Palette.TextSecondary,
                    fontSize = 15.sp,
                )
            }
        }
        if (items.isEmpty()) {
            item(key = "empty") { Text("Nothing recorded or scheduled yet.", color = Palette.TextSecondary, fontSize = 16.sp) }
        }
        items(items, key = { it.id }) { r ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(r.title, color = Palette.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${r.channelName}   ${whenText(r)}", color = Palette.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val status = when (r.status) {
                        RecStatus.Scheduled -> "Scheduled"
                        RecStatus.Recording -> "Recording, ${sizeText(r.bytes)} so far"
                        RecStatus.Done -> "Saved, ${sizeText(r.bytes)}"
                        RecStatus.Failed -> "Failed: ${r.error ?: "unknown error"}"
                        RecStatus.Cancelled -> "Stopped, ${sizeText(r.bytes)} kept"
                    }
                    Text(
                        status,
                        color = if (r.status == RecStatus.Failed) Palette.Live else if (r.status == RecStatus.Recording) Palette.Gold else Palette.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (r.status == RecStatus.Scheduled || r.status == RecStatus.Recording) {
                    Pill(if (r.status == RecStatus.Recording) "Stop" else "Cancel", onClick = { onCancel(r.id) })
                } else {
                    Pill("Delete", onClick = { onDelete(r.id) })
                }
            }
        }
    }
}
