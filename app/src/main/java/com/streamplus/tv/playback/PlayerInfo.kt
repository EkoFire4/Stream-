package com.streamplus.tv.playback

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Small helpers for the guide line over the picture. Pure logic. */
object PlayerInfo {
    /** How far through a programme it is, from 0 to 1. A programme with no length counts as not started. */
    fun progress(start: Long, stop: Long, now: Long): Float {
        if (stop <= start) return 0f
        return ((now - start).toFloat() / (stop - start).toFloat()).coerceIn(0f, 1f)
    }

    /** 24-hour clock text such as "19:30". */
    fun clock(millis: Long, zone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("HH:mm", Locale.UK).apply { timeZone = zone }.format(Date(millis))

    /** Minutes left in a programme, never below zero. */
    fun minutesLeft(stop: Long, now: Long): Int = ((stop - now) / 60_000L).toInt().coerceAtLeast(0)
}
