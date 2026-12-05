package com.streamplus.tv.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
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
 *
 * It uses YouTube's player script so it can tell when the video is really playing
 * ([onPlaying]) and when YouTube refuses it, for example because the owner turned
 * embedding off ([onFailed]). The page is loaded with youtube.com as its address,
 * which gives the player the web origin it insists on.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayer(
    videoKey: String,
    muted: Boolean,
    modifier: Modifier = Modifier,
    onPlaying: () -> Unit = {},
    onFailed: () -> Unit = {},
) {
    val page = remember(videoKey, muted) { TrailerUrls.page(videoKey, muted) }
    key(videoKey, muted) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                runCatching {
                    val main = Handler(Looper.getMainLooper())
                    WebView(context).apply {
                        setBackgroundColor(0)
                        isFocusable = false
                        isFocusableInTouchMode = false
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun playing() {
                                    main.post { onPlaying() }
                                }

                                @JavascriptInterface
                                fun failed(code: Int) {
                                    main.post { onFailed() }
                                }
                            },
                            "Bridge",
                        )
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) onFailed()
                            }

                            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) onFailed()
                            }
                        }
                        loadDataWithBaseURL(TrailerUrls.REFERER, page, "text/html", "utf-8", null)
                    } as View
                }.getOrElse { onFailed(); View(context) }
            },
            onRelease = { view -> (view as? WebView)?.destroy() },
        )
    }
}

/** Builds the pages and addresses for a trailer. Pure, so it can be tested. */
object TrailerUrls {
    const val REFERER = "https://www.youtube.com/"

    fun embed(videoKey: String, muted: Boolean): String {
        val mute = if (muted) 1 else 0
        return "https://www.youtube.com/embed/$videoKey?autoplay=1&mute=$mute&controls=0&loop=1&playlist=$videoKey" +
            "&modestbranding=1&rel=0&playsinline=1&iv_load_policy=3&fs=0&disablekb=1&origin=https%3A%2F%2Fwww.youtube.com"
    }

    /** A page that fills the screen with YouTube's player and reports playing and failed to the app. */
    fun page(videoKey: String, muted: Boolean): String {
        val safeKey = videoKey.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        val mute = if (muted) 1 else 0
        return """
            <!doctype html><html><head><meta charset="utf-8">
            <style>html,body,#p,iframe{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}</style>
            </head><body><div id="p"></div>
            <script src="https://www.youtube.com/iframe_api"></script>
            <script>
            function onYouTubeIframeAPIReady() {
              new YT.Player('p', {
                width: '100%', height: '100%', videoId: '$safeKey',
                playerVars: {autoplay: 1, mute: $mute, controls: 0, loop: 1, playlist: '$safeKey', modestbranding: 1,
                             rel: 0, playsinline: 1, iv_load_policy: 3, fs: 0, disablekb: 1,
                             origin: 'https://www.youtube.com'},
                events: {
                  onReady: function (e) { if ($mute === 1) e.target.mute(); e.target.playVideo(); },
                  onStateChange: function (e) {
                    if (e.data === 1) Bridge.playing();
                    if (e.data === 0) e.target.playVideo();
                  },
                  onError: function (e) { Bridge.failed(e.data); }
                }
              });
            }
            </script></body></html>
        """.trimIndent()
    }
}
