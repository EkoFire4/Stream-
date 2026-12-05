package com.streamplus.tv.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text

enum class Screen(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Search("Search", Icons.Filled.Search),
    LiveTv("Live TV", Icons.Filled.PlayArrow),
    Sports("Sports", Icons.Filled.Star),
    Media("Media", Icons.Filled.Favorite),
    Recordings("Recordings", Icons.Filled.Notifications),
    Diagnostics("Diagnostics", Icons.Filled.Settings),
    GuideFix("Guide matches", Icons.Filled.Settings),
    Addons("Addons", Icons.Filled.Add),
    Settings("Settings", Icons.Filled.Settings),
}

val SidebarCollapsedWidth = 84.dp

@Composable
fun Sidebar(
    selected: Screen,
    onSelect: (Screen) -> Unit,
    selectedRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (expanded) 248.dp else SidebarCollapsedWidth, tween(200), label = "sidebarWidth")

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(width)
            .background(Color(0xF5090C11))
            .onFocusChanged {
                expanded = it.hasFocus
                onFocusChange(it.hasFocus)
            }
            .padding(vertical = 28.dp, horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LogoMark(44.dp)
            if (expanded) {
                Row {
                    Text("Sportiva", color = Palette.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(".", color = Palette.Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        // Recordings is reached from Settings, so it has no entry of its own here.
        Screen.values().filter { it != Screen.Recordings && it != Screen.Diagnostics && it != Screen.GuideFix }.forEach { screen ->
            NavItem(
                screen = screen,
                selected = screen == selected,
                expanded = expanded,
                onClick = { onSelect(screen) },
                modifier = if (screen == selected) Modifier.focusRequester(selectedRequester) else Modifier,
            )
        }
        Spacer(Modifier.height(1.dp))
    }
}

@Composable
private fun NavItem(
    screen: Screen,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val tint = when {
        selected -> Palette.Gold
        focused -> Palette.TextPrimary
        else -> Palette.TextSecondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    focused -> Palette.SurfaceHigh
                    selected -> Palette.Gold.copy(alpha = 0.10f)
                    else -> Color.Transparent
                }
            )
            .then(if (focused) Modifier.border(2.dp, Palette.TextPrimary, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = screen.icon,
            contentDescription = screen.label,
            tint = tint,
            modifier = Modifier.size(26.dp),
        )
        if (expanded) {
            Text(
                screen.label,
                color = tint,
                fontSize = 17.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}
