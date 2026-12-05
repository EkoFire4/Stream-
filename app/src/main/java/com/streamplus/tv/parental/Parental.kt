package com.streamplus.tv.parental

import com.streamplus.tv.iptv.Channel
import com.streamplus.tv.iptv.ChannelKey
import com.streamplus.tv.iptv.SmartGroups
import java.security.MessageDigest
import java.security.SecureRandom

/** PIN checking and what is locked. Pure logic, no Android classes. */
object Parental {
    const val SESSION_MS = 30 * 60_000L
    const val MIN_DIGITS = 4
    const val MAX_DIGITS = 6

    fun validPin(pin: String) = pin.length in MIN_DIGITS..MAX_DIGITS && pin.all { it in '0'..'9' }

    fun newSalt(): String = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    fun hash(pin: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun verify(pin: String, salt: String, hash: String): Boolean = hash.isNotEmpty() && hash(pin, salt) == hash

    /** The category name the guide shows for this channel, which is what locks are saved against. */
    fun groupOf(channel: Channel, themes: Boolean): String =
        if (themes) SmartGroups.themeOf(channel) else channel.group?.takeIf { it.isNotBlank() } ?: "Channels"

    fun isLocked(channel: Channel, themes: Boolean, lockedGroups: List<String>, lockedChannels: List<String>): Boolean =
        ChannelKey.of(channel.url) in lockedChannels || groupOf(channel, themes) in lockedGroups

    fun toggle(list: List<String>, value: String): List<String> =
        if (value in list) list.filterNot { it == value } else list + value

    /** A PIN stays accepted for half an hour after it was typed, so zapping between locked channels isn't a chore. */
    fun sessionActive(unlockedAt: Long, now: Long): Boolean = unlockedAt != 0L && now - unlockedAt < SESSION_MS
}
