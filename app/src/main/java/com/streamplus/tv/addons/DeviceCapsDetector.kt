package com.streamplus.tv.addons

import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import android.view.WindowManager

/** Asks Android what this TV can decode and display. Anything it can't find out counts as unsupported. */
object DeviceCapsDetector {
    @Suppress("DEPRECATION")
    fun detect(context: Context): DeviceCaps = runCatching {
        val codecs = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.filter { !it.isEncoder }
        fun has(mime: String) = codecs.any { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
        val hdrTypes = if (Build.VERSION.SDK_INT >= 24) {
            val display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
            display.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty()
        } else {
            emptyList()
        }
        DeviceCaps(
            hevc = has("video/hevc"),
            av1 = has("video/av01"),
            hdr = hdrTypes.any { it == Display.HdrCapabilities.HDR_TYPE_HDR10 || it == Display.HdrCapabilities.HDR_TYPE_HLG },
            dolbyVision = hdrTypes.any { it == Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION },
            uhd = has("video/hevc") || has("video/avc"),
        )
    }.getOrDefault(DeviceCaps())
}
