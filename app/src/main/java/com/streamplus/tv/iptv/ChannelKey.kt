package com.streamplus.tv.iptv

import java.security.MessageDigest

/** A short fingerprint of a channel link, so settings can refer to a channel without storing its address (which may hold a login). */
object ChannelKey {
    fun of(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
}
