package com.streamplus.tv.iptv

import com.streamplus.tv.epg.EpgIndex

/**
 * Tidies the names playlists ship with: "UK| BBC ONE FHD HEVC" becomes "BBC ONE FHD".
 * One quality tag is kept (the best one found) so the quality badge and duplicate merging still work.
 * A country prefix is dropped unless two different countries share a channel name, in which case it
 * moves to the end as "(UK)", a form the guide matcher already ignores. Pure logic.
 */
object ChannelNames {
    private val countries = setOf(
        "UK", "GB", "US", "USA", "CA", "AU", "NZ", "IE", "DE", "AT", "CH", "FR", "BE", "NL", "ES", "PT", "IT",
        "SE", "NO", "DK", "FI", "PL", "CZ", "SK", "HU", "RO", "BG", "GR", "TR", "RU", "UA", "IN", "PK", "BD",
        "AE", "SA", "QA", "EG", "MA", "DZ", "NG", "ZA", "KE", "BR", "AR", "MX", "CL", "CO", "PE", "AL", "RS", "HR",
    )

    // A bracketed or piped tag at the very start: "[UK] ", "(US) ", "UK| ", "FR ┃ ".
    private val bracketPrefix = Regex("""^\s*[\[(]\s*([A-Za-z]{2,4})\s*[\])]\s*""")
    private val pipePrefix = Regex("""^\s*([A-Za-z0-9]{2,5})\s*[┃│｜|]+\s*""")

    // "UK: " and "UK - " only count for real country codes, so "TV - Guide" or "Movie: X" are left alone.
    private val softPrefix = Regex("""^\s*([A-Za-z]{2,3})\s*(?::|\s-\s)\s*""")
    private val decoration = Regex("""^[\s★☆●•◆▶►▪■□#*~|._-]+|[\s★☆●•◆▶►▪■□#*~|._-]+$""")
    private val noiseWords = Regex(
        """(?i)(?<![A-Za-z0-9])(fhd|uhd|hd|sd|lq|hq|4k|8k|hevc|h\.?26[45]|raw|1080[pi]?|720p?|576p?|480p?|50fps|60fps|backup)(?![A-Za-z0-9])""",
    )
    private val emptyBrackets = Regex("""[\[(]\s*[\])]""")
    private val spaces = Regex("""\s+""")

    class Parts(val base: String, val prefix: String?, val quality: Int)

    fun split(raw: String): Parts {
        var text = raw.trim()
        var prefix: String? = null
        for (rule in listOf(bracketPrefix, pipePrefix, softPrefix)) {
            val m = rule.find(text) ?: continue
            val tag = m.groupValues[1].uppercase()
            val accept = rule !== softPrefix || tag in countries
            if (accept && text.length > m.value.length) {
                prefix = tag
                text = text.removeRange(m.range)
                break
            }
        }
        val quality = ChannelIntel.quality(raw)
        text = noiseWords.replace(text, " ")
        text = emptyBrackets.replace(text, " ")
        text = decoration.replace(text, "")
        text = spaces.replace(text, " ").trim()
        return Parts(text, prefix, quality)
    }

    /** The name with its noise removed and the best quality tag put back at the end. */
    fun tidyName(raw: String): String {
        val parts = split(raw)
        if (parts.base.isEmpty()) return raw.trim()
        return parts.base + (ChannelIntel.qualityLabel(parts.quality)?.let { " $it" } ?: "")
    }

    /**
     * Tidies a whole list: names, and logos borrowed from another link of the same channel.
     * Only live channels are touched; movies and episodes keep their titles.
     */
    fun tidy(channels: List<Channel>): List<Channel> {
        val parts = channels.map { if (it.live) split(it.name) else null }
        // Which countries use each base name, to know when a prefix has to stay.
        val countriesByBase = HashMap<String, MutableSet<String>>()
        parts.forEach { p ->
            if (p != null && p.base.isNotEmpty()) {
                countriesByBase.getOrPut(p.base.lowercase()) { HashSet() }.add(p.prefix.orEmpty())
            }
        }
        val renamed = channels.mapIndexed { i, c ->
            val p = parts[i] ?: return@mapIndexed c
            if (p.base.isEmpty()) return@mapIndexed c
            val clash = (countriesByBase[p.base.lowercase()]?.size ?: 0) > 1
            val label = ChannelIntel.qualityLabel(p.quality)?.let { " $it" }.orEmpty()
            val name = p.base + label + if (clash && p.prefix != null) " (${p.prefix})" else ""
            c.copy(name = name)
        }
        val logoFor = HashMap<String, String>()
        renamed.forEach { c ->
            if (c.live && !c.logo.isNullOrBlank()) {
                logoFor.getOrPut(EpgIndex.normalize(c.name, keepPrefix = true)) { c.logo }
            }
        }
        return renamed.map { c ->
            if (!c.live || !c.logo.isNullOrBlank()) c
            else logoFor[EpgIndex.normalize(c.name, keepPrefix = true)]?.let { c.copy(logo = it) } ?: c
        }
    }
}
