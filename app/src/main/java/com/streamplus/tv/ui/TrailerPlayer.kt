package com.streamplus.tv.ui

import android.annotation.SuppressLint
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
fun TrailerPlayer(
    videoKey: String,
    muted: Boolean,
    modifier: Modifier = Modifier,
    onFailed: () -> Unit = {},
) {
    // YouTube refuses embeds that have no real web origin (error 153), which is what
    // happens when the page is loaded from an inline string. Loading the embed address
    // directly with a Referer gives it one.
    val url = remember(videoKey, muted) { TrailerUrls.embed(videoKey, muted) }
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
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) onFailed()
                            }

                            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) onFailed()
                            }
                        }
                        loadUrl(url, mapOf("Referer" to TrailerUrls.REFERER))
                    } as View
                }.getOrElse { onFailed(); View(context) }
            },
            onRelease = { view -> (view as? WebView)?.destroy() },
        )
    }
}

/** Builds the embed address for a trailer. Pure, so it can be tested. */
object TrailerUrls {
    const val REFERER = "https://www.youtube.com/"

    fun embed(videoKey: String, muted: Boolean): String {
        val mute = if (muted) 1 else 0
        return "https://www.youtube.com/embed/$videoKey?autoplay=1&mute=$mute&controls=0&loop=1&playlist=$videoKey" +
            "&modestbranding=1&rel=0&playsinline=1&iv_load_policy=3&fs=0&disablekb=1&origin=https%3A%2F%2Fwww.youtube.com"
    }
}
