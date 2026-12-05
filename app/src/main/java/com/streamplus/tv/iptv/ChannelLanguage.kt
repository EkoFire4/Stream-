package com.streamplus.tv.iptv

/**
 * A best guess at whether a channel is in English, from its name and category.
 * Playlists rarely say, so this reads the usual tags ("UK|", "[FR]") and a few well-known
 * English broadcasters. Pure logic, no Android classes.
 */
object ChannelLanguage {
    const val ENGLISH = 0
    const val UNKNOWN = 1
    const val OTHER = 2

    private val english = setOf("uk", "gb", "us", "usa", "en", "eng", "au", "ie", "ca", "nz")
    private val foreign = setOf(
        "fr", "de", "es", "it", "pt", "br", "ar", "tr", "nl", "pl", "ru", "gr", "se", "no", "dk", "fi",
        "ro", "hu", "cz", "sk", "rs", "hr", "al", "ir", "pk", "mx", "ex", "latino",
    )
    private val foreignWords = listOf(
        "arabic", "french", "german", "spanish", "italian", "portuguese", "turkish", "dutch", "polish",
        "russian", "greek", "latino", "brasil", "deutsch", "espanol", "francais", "canal+", "movistar",
    )
    private val englishBrands = listOf(
        "sky sports", "sky sport news", "tnt sports", "bt sport", "bbc", "itv", "espn", "fox sports",
        "nbc", "cbs", "tsn", "sportsnet", "premier sports", "talksport", "laliga tv uk",
    )
    private val tag = Regex("""^[\[\(\s]*([a-z]{2,6})\s*[\]\):|\-/]""")
    private val englishWord = Regex("""\b(english|british|uk|usa)\b""")

    private fun tagOf(text: String): String? = tag.find(text)?.groupValues?.get(1)

    fun rank(channel: Channel): Int = rank(channel.name, channel.group)

    fun rank(name: String, group: String?): Int {
        val n = name.lowercase()
        val g = group.orEmpty().lowercase()
        val tags = listOfNotNull(tagOf(n), tagOf(g))
        val saysEnglish = englishWord.containsMatchIn(n) || englishWord.containsMatchIn(g)
        val foreignTag = tags.any { it in foreign }
        val foreignWord = foreignWords.any { n.contains(it) || g.contains(it) }
        return when {
            saysEnglish -> ENGLISH
            tags.any { it in english } && !foreignTag -> ENGLISH
            foreignTag || foreignWord -> OTHER
            englishBrands.any { n.contains(it) } -> ENGLISH
            else -> UNKNOWN
        }
    }

    fun label(rank: Int): String? = when (rank) {
        ENGLISH -> "English"
        OTHER -> "Other language"
        else -> null
    }
}
