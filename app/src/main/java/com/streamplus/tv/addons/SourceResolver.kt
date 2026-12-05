package com.streamplus.tv.addons

import com.streamplus.tv.iptv.ChannelLanguage

/** What this device can decode and show. Detected at run time; tests pass their own. */
data class DeviceCaps(
    val hevc: Boolean = true,
    val av1: Boolean = false,
    val hdr: Boolean = false,
    val dolbyVision: Boolean = false,
    val uhd: Boolean = true,
)

/** What a stream's text says about it. */
data class SourceInfo(
    val resolution: Int,
    val codec: String?,
    val hdr: Boolean,
    val dolbyVision: Boolean,
    val sizeGb: Double?,
    val seeders: Int?,
    val cam: Boolean,
    val remux: Boolean,
) {
    /** A short line for the card, such as "4K · HEVC · HDR · 12.4 GB". */
    fun badges(): String = listOfNotNull(
        when {
            cam -> "CAM"
            resolution >= 2160 -> "4K"
            resolution >= 1080 -> "1080p"
            resolution >= 720 -> "720p"
            else -> null
        },
        codec,
        if (dolbyVision) "Dolby Vision" else if (hdr) "HDR" else null,
        if (remux) "Remux" else null,
        sizeGb?.let { "%.1f GB".format(it) },
    ).joinToString(" · ")
}

/**
 * Reads quality, codec, HDR, size and language from addon stream text and ranks the streams
 * for one device, so "play the best" can be a single button. Pure logic, no Android classes.
 */
object SourceResolver {
    private val sizeRegex = Regex("""(\d+(?:[.,]\d+)?)\s?(gb|gib|mb|mib)\b""", RegexOption.IGNORE_CASE)
    private val seedRegex = Regex("""(?:👤|seeders?:?|seeds?:?|\bS:)\s?(\d+)""", RegexOption.IGNORE_CASE)
    private val camRegex = Regex("""\b(cam|camrip|hdcam|ts|telesync|tc|hdts)\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String): SourceInfo {
        val t = text.lowercase()
        val resolution = when {
            "2160" in t || "4k" in t || "uhd" in t -> 2160
            "1080" in t -> 1080
            "720" in t -> 720
            "480" in t || "576" in t -> 480
            else -> 0
        }
        val codec = when {
            "av1" in t -> "AV1"
            Regex("""\b(hevc|h\.?265|x265)\b""").containsMatchIn(t) -> "HEVC"
            Regex("""\b(avc|h\.?264|x264)\b""").containsMatchIn(t) -> "H.264"
            else -> null
        }
        val dv = "dolby vision" in t || Regex("""\b(dv|dovi)\b""").containsMatchIn(t)
        val hdr = dv || "hdr" in t
        val size = sizeRegex.find(text)?.let {
            val n = it.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let null
            if (it.groupValues[2].lowercase().startsWith("m")) n / 1024.0 else n
        }
        val seeders = seedRegex.find(text)?.groupValues?.get(1)?.toIntOrNull()
        return SourceInfo(
            resolution = resolution,
            codec = codec,
            hdr = hdr,
            dolbyVision = dv,
            sizeGb = size,
            seeders = seeders,
            cam = camRegex.containsMatchIn(t),
            remux = "remux" in t,
        )
    }

    /** Higher is better. Streams that can't work on this device score far below ones that can. */
    fun score(stream: AddonStream, caps: DeviceCaps): Int {
        val info = parse(stream.detail.ifBlank { stream.label })
        var s = when {
            info.resolution >= 2160 -> if (caps.uhd) 40 else 12
            info.resolution >= 1080 -> 30
            info.resolution >= 720 -> 18
            info.resolution > 0 -> 8
            else -> 10
        }
        if (info.cam) s -= 100
        if (info.codec == "HEVC" && !caps.hevc) s -= 60
        if (info.codec == "AV1" && !caps.av1) s -= 60
        if (info.hdr) s += if (caps.hdr) 6 else -8
        if (info.dolbyVision && !caps.dolbyVision) s -= 2
        info.sizeGb?.let { if (it > 40) s -= 10 else if (it > 25) s -= 4 }
        if (info.remux) s -= 4
        info.seeders?.let { s += minOf(it, 100) / 20 }
        when (ChannelLanguage.rank(stream.detail.ifBlank { stream.label }, null)) {
            ChannelLanguage.ENGLISH -> s += 4
            ChannelLanguage.OTHER -> s -= 8
        }
        s += when (stream.health) {
            0 -> 15
            2 -> -30
            else -> 0
        }
        return s
    }

    /** Best first. Equal scores keep the order the addons gave. */
    fun rank(streams: List<AddonStream>, caps: DeviceCaps): List<AddonStream> =
        streams.sortedByDescending { score(it, caps) }
}
