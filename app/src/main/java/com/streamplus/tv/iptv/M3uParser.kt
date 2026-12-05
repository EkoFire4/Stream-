package com.streamplus.tv.iptv

data class Channel(
    val id: String,
    val name: String,
    val url: String,
    val group: String?,
    val logo: String?,
    val live: Boolean = true,
)

object M3uParser {
    private val attributeRegex = Regex("""([\w-]+)="([^"]*)"""")

    fun parse(text: String): List<Channel> {
        val channels = ArrayList<Channel>()
        var name: String? = null
        var attrs: Map<String, String> = emptyMap()

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF") -> {
                    val comma = line.lastIndexOf(',')
                    name = if (comma >= 0) line.substring(comma + 1).trim() else null
                    attrs = attributeRegex.findAll(line)
                        .associate { it.groupValues[1] to it.groupValues[2] }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val channelName = name
                    if (channelName != null && channelName.isNotEmpty()) {
                        channels += Channel(
                            id = attrs["tvg-id"]?.takeIf { it.isNotEmpty() } ?: channelName,
                            name = channelName,
                            url = line,
                            group = attrs["group-title"]?.takeIf { it.isNotEmpty() },
                            logo = attrs["tvg-logo"]?.takeIf { it.isNotEmpty() },
                        )
                    }
                    name = null
                    attrs = emptyMap()
                }
            }
        }
        return channels
    }
}
