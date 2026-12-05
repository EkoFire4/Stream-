package com.streamplus.tv.iptv

import java.io.File

/**
 * Keeps the last playlist that loaded properly, so the channel list survives a provider that stops
 * answering, which is common when a VPN is switched on. Files are named by a hash, never by the link.
 */
class PlaylistCache(private val dir: File) {
    private fun fileFor(url: String) = File(dir, ChannelKey.of(url) + ".m3u")

    fun save(url: String, text: String) {
        runCatching {
            if (text.isBlank()) return
            dir.mkdirs()
            val target = fileFor(url)
            val temp = File(dir, target.name + ".tmp")
            temp.writeText(text)
            target.delete()
            temp.renameTo(target)
        }
    }

    fun load(url: String): String? = runCatching {
        fileFor(url).takeIf { it.exists() }?.readText()
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
