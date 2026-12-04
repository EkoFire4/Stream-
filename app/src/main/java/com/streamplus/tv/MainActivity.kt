package com.streamplus.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.ui.HomeScreen
import com.streamplus.tv.ui.PlayerScreen

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                var playing by remember { mutableStateOf<Channel?>(null) }

                val channel = playing
                if (channel != null) {
                    PlayerScreen(channel = channel, onBack = { playing = null })
                } else {
                    HomeScreen(
                        state = state,
                        onSavePlaylist = viewModel::setPlaylistUrl,
                        onRefresh = viewModel::refresh,
                        onPlay = { playing = it },
                    )
                }
            }
        }
    }
}
