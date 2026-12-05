package com.streamplus.tv.epg

import android.util.Xml
import com.streamplus.tv.iptv.Channel
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.xmlpull.v1.XmlPullParser

data class Programme(
    val channelId: String,
    val title: String,
    val desc: String,
    val start: Long,
    val stop: Long,
) {
    val text: String = "$title $desc".lowercase()
}

class EpgIndex(
    val byChannel: Map<String, List<Programme>>,
    private val nameToId: Map<String, String>,
) {
    /** Matches the person made by hand, keyed by a hash of the channel link. */
    @Volatile
    var manual: Map<String, String> = emptyMap()

    /** Guide channel names (normalised) with their ids, for suggesting matches. */
    val guideNames: Map<String, String> get() = nameToId

    fun idFor(channel: Channel): String? {
        if (manual.isNotEmpty()) {
            val chosen = manual[com.streamplus.tv.iptv.ChannelKey.of(channel.url)]
            if (chosen != null && byChannel.containsKey(chosen)) return chosen
        }
        return if (byChannel.containsKey(channel.id)) channel.id else nameToId[normalize(channel.name)]
    }

    fun nowNext(channel: Channel, now: Long): Pair<Programme?, Programme?> {
        val list = idFor(channel)?.let { byChannel[it] } ?: return null to null
        val current = list.firstOrNull { it.start <= now && now < it.stop }
        val after = current?.stop ?: now
        val next = list.firstOrNull { it.start >= after }
        return current to next
    }

    companion object {
        // Provider prefixes such as "UK┃ " or "FR | " at the start of a channel name.
        private val countryPrefix = Regex("^\\s*[A-Za-z0-9]{2,5}\\s*[\\u2503\\u2502\\uFF5C|]\\s*")

        // Two or three letter tags such as "[UK]" or "(US)". Longer brackets can be part of the name.
        private val countryTag = Regex("[\\[(][A-Za-z]{2,3}[\\])]")

        private val qualityTags = Regex("\\b(hd|fhd|uhd|sd|4k|8k|hevc|h264|h265|1080p|1080i|720p|50fps|60fps|dolby)\\b")
        private val nonAlphanumeric = Regex("[^a-z0-9]")

        /**
         * Reduces a channel name to letters and digits so names from a playlist and
         * a guide can be compared. A plus sign is kept as "plus", so "Sky Sports+"
         * and "Sky Sports" stay different channels. With [keepPrefix] the provider
         * prefix (such as "UK" or "DE") stays part of the key, so channels with the
         * same generic name in different countries are not mixed up.
         */
        fun normalize(name: String, keepPrefix: Boolean = false): String =
            (if (keepPrefix) name else name.replace(countryPrefix, ""))
                .replace(countryTag, " ")
                .lowercase()
                .replace("+", "plus")
                .replace(qualityTags, "")
                .replace(nonAlphanumeric, "")
    }
}

object XmltvParser {
    private const val HOUR = 3_600_000L

    fun parse(input: InputStream, now: Long): EpgIndex {
        val parser = Xml.newPullParser()
        parser.setInput(input, null)

        val from = now - 3 * HOUR
        val to = now + 36 * HOUR
        val programmes = HashMap<String, MutableList<Programme>>()
        val names = HashMap<String, String>()
        var currentChannel: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> currentChannel = parser.getAttributeValue(null, "id")
                    "display-name" -> {
                        val id = currentChannel
                        val text = parser.nextText()
                        if (id != null) names.putIfAbsent(EpgIndex.normalize(text), id)
                    }
                    "programme" -> readProgramme(parser, from, to)?.let {
                        programmes.getOrPut(it.channelId) { ArrayList() } += it
                    }
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "channel") {
                currentChannel = null
            }
            event = parser.next()
        }

        val sorted = programmes.mapValues { (_, list) -> list.sortedBy { it.start } }
        return EpgIndex(sorted, names)
    }

    private fun readProgramme(p: XmlPullParser, from: Long, to: Long): Programme? {
        val channel = p.getAttributeValue(null, "channel").orEmpty()
        val start = parseTime(p.getAttributeValue(null, "start"))
        val stop = parseTime(p.getAttributeValue(null, "stop"))
        var title = ""
        var desc = ""
        while (true) {
            val e = p.next()
            if (e == XmlPullParser.END_DOCUMENT) break
            if (e == XmlPullParser.END_TAG && p.name == "programme") break
            if (e == XmlPullParser.START_TAG) {
                when (p.name) {
                    "title" -> {
                        val t = p.nextText()
                        if (title.isEmpty()) title = t
                    }
                    "desc" -> desc = p.nextText()
                }
            }
        }
        if (start == null || stop == null || stop < from || start > to) return null
        return Programme(channel, title, desc, start, stop)
    }

    private fun parseTime(raw: String?): Long? {
        val value = raw?.trim() ?: return null
        return runCatching {
            if (value.contains(' ')) {
                zonedFormat.get()!!.parse(value)!!.time
            } else {
                plainFormat.get()!!.parse(value.take(14))!!.time
            }
        }.getOrNull()
    }

    private val zonedFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US) }
    private val plainFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }
}
