package com.streamplus.tv.ui

import android.annotation.SuppressLint
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Plays a YouTube trailer without controls. Muted by default so it can start
 * on its own behind the title, like a streaming app's hero.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayer(videoKey: String, muted: Boolean, modifier: Modifier = Modifier) {
    val html = remember(videoKey, muted) {
        val mute = if (muted) 1 else 0
        """
        <html><head><style>html,body{margin:0;height:100%;background:#000;overflow:hidden}
        iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style></head>
        <body><iframe src="https://www.youtube.com/embed/$videoKey?autoplay=1&mute=$mute&controls=0&loop=1&playlist=$videoKey&modestbranding=1&rel=0&playsinline=1&iv_load_policy=3&fs=0&disablekb=1"
        allow="autoplay; encrypted-media"></iframe></body></html>
        """.trimIndent()
    }
    key(videoKey, muted) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                runCatching {
                    WebView(context).apply {
                        setBackgroundColor(0)
                        isFocusable = false
                        isFocusableInTouchMode = false
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        webViewClient = WebViewClient()
                        loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "utf-8", null)
                    } as View
                }.getOrElse { View(context) }
            },
            onRelease = { view -> (view as? WebView)?.destroy() },
        )
    }
}
