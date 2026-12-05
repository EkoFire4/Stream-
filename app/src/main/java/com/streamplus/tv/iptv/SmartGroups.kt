package com.streamplus.tv.iptv

/**
 * Sorts channels into a handful of themes (Sports, News, Movies...) from their names and the
 * playlist's own category, so the guide isn't split into hundreds of provider categories.
 * Pure logic, no Android classes.
 */
object SmartGroups {
    const val SPORTS = "Sports"
    const val NEWS = "News"
    const val MOVIES = "Movies"
    const val KIDS = "Kids"
    const val ENTERTAINMENT = "Entertainment"
    const val DOCUMENTARY = "Documentary"
    const val MUSIC = "Music"
    const val LIFESTYLE = "Lifestyle"
    const val FAITH = "Faith"
    const val OTHER = "Other"

    val ORDER = listOf(SPORTS, NEWS, MOVIES, KIDS, ENTERTAINMENT, DOCUMENTARY, MUSIC, LIFESTYLE, FAITH, OTHER)

    private fun words(vararg w: String) = Regex("""\b(${w.joinToString("|")})""", RegexOption.IGNORE_CASE)

    // Checked in this order, so "Sky Sports News" is Sports and "Disney Movies" is Kids.
    private val rules: List<Pair<String, Regex>> = listOf(
        SPORTS to words(
            "sports?", "football", "soccer", "espn", "dazn", "eurosport", "bein", "supersport", "nba", "nfl", "nhl", "mlb",
            "f1", "formula", "ufc", "wwe", "boxing", "fight", "golf", "tennis", "cricket", "rugby", "racing", "motogp",
            "premier league", "laliga", "bundesliga", "serie a", "ligue", "tnt sports", "bt sport", "arena",
        ),
        KIDS to words(
            "kids?", "cartoon", "disney", "nick", "nickelodeon", "junior", "boomerang", "baby", "cbeebies", "cbbc",
            "toon", "children", "pbs kids", "kika",
        ),
        NEWS to words(
            "news", "cnn", "al jazeera", "euronews", "cnbc", "bloomberg", "france 24", "dw", "sky news", "gb news",
            "newsmax", "weather",
        ),
        MOVIES to words(
            "movies?", "cinema", "cine", "films?", "hbo", "cinemax", "starz", "showtime", "premiere", "action",
            "thriller", "horror", "comedy", "24/7", "vod",
        ),
        DOCUMENTARY to words(
            "documentar", "discovery", "nat geo", "national geographic", "history", "animal", "science", "crime",
            "smithsonian", "investigation",
        ),
        MUSIC to words("music", "mtv", "vh1", "radio", "hits", "vevo", "mix", "kiss", "clubbing"),
        LIFESTYLE to words("food", "travel", "lifestyle", "home", "fashion", "cooking", "fitness", "shopping", "hgtv", "tlc"),
        FAITH to words("islam", "quran", "church", "gospel", "christian", "faith", "bible", "god", "peace tv", "ewtn"),
        ENTERTAINMENT to words(
            "entertainment", "general", "bbc", "itv", "channel 4", "channel 5", "e4", "film4", "fox", "nbc", "cbs", "abc",
            "sky", "series", "drama", "reality", "comedy central", "tv",
        ),
    )

    /** The theme for one channel. The playlist category is read first, because it is usually more careful than the name. */
    fun themeOf(channel: Channel): String {
        val group = channel.group.orEmpty()
        val name = channel.name
        for ((theme, rx) in rules) if (rx.containsMatchIn(group) && theme != ENTERTAINMENT) return theme
        for ((theme, rx) in rules) if (rx.containsMatchIn(name)) return theme
        for ((theme, rx) in rules) if (rx.containsMatchIn(group)) return theme
        return OTHER
    }

    /** The same channels with their category replaced by the theme. Links and names are untouched. */
    fun regroup(channels: List<Channel>): List<Channel> = channels.map { it.copy(group = themeOf(it)) }
}
