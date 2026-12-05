package com.streamplus.tv.sports

import com.streamplus.tv.epg.EpgIndex

/** A broadcaster that shows sport, with the names its channels usually carry in playlists. */
data class KnownNetwork(val name: String, val region: String, val aliases: List<String> = emptyList()) {
    val searchNames: List<String> get() = listOf(name) + aliases
}

/**
 * UK and European sports broadcasters. ESPN mostly lists US networks, so this catalogue
 * lets the Networks tab show the broadcasters a UK or European viewer actually uses,
 * matched against the channel names in the user's own playlists.
 */
object NetworkCatalog {
    val known: List<KnownNetwork> = listOf(
        // United Kingdom and Ireland
        KnownNetwork("Sky Sports", "UK", listOf("Sky Sports Main Event", "Sky Sports Premier League", "Sky Sports Football", "Sky Sports Cricket", "Sky Sports Golf", "Sky Sports F1", "Sky Sports Racing", "Sky Sports Arena", "Sky Sports Action", "Sky Sports Mix", "Sky Sports News")),
        KnownNetwork("TNT Sports", "UK", listOf("BT Sport", "TNT Sports 1", "TNT Sports 2", "TNT Sports 3", "TNT Sports 4")),
        KnownNetwork("Premier Sports", "UK", listOf("Premier Sports 1", "Premier Sports 2")),
        KnownNetwork("BBC Sport", "UK", listOf("BBC One", "BBC Two", "BBC Three", "BBC Four", "BBC Scotland", "BBC iPlayer")),
        KnownNetwork("ITV Sport", "UK", listOf("ITV1", "ITV2", "ITV3", "ITV4", "ITVX")),
        KnownNetwork("Channel 4", "UK", listOf("More4", "Film4")),
        KnownNetwork("Channel 5", "UK", listOf("5 USA", "5STAR")),
        KnownNetwork("S4C", "UK"),
        KnownNetwork("Amazon Prime Video Sport", "UK", listOf("Prime Video", "Prime Video Sport")),
        KnownNetwork("Viaplay Sports", "UK", listOf("Viaplay")),
        KnownNetwork("Racing TV", "UK", listOf("Racing TV")),
        KnownNetwork("TG4", "Ireland"),
        KnownNetwork("RTE", "Ireland", listOf("RTE One", "RTE2")),
        KnownNetwork("Virgin Media Sport", "Ireland", listOf("Virgin Media One", "Virgin Media Two", "TV3")),
        // Pan-European
        KnownNetwork("Eurosport", "Europe", listOf("Eurosport 1", "Eurosport 2")),
        KnownNetwork("DAZN", "Europe", listOf("DAZN 1", "DAZN 2", "DAZN Spain", "DAZN Italy", "DAZN Germany", "DAZN LaLiga")),
        KnownNetwork("discovery+", "Europe", listOf("Discovery Plus")),
        KnownNetwork("beIN Sports", "Europe", listOf("beIN Sports 1", "beIN Sports 2", "beIN Sports 3", "beIN Sports Max")),
        KnownNetwork("Eleven Sports", "Europe", listOf("Eleven Sports 1", "Eleven Sports 2", "Eleven Sports 3")),
        KnownNetwork("Viaplay", "Europe", listOf("Viaplay Sports 1", "Viaplay Sports 2")),
        // France
        KnownNetwork("Canal+ Sport", "France", listOf("Canal Plus Sport", "Canal+ Foot", "Canal+")),
        KnownNetwork("Ligue 1+", "France", listOf("Ligue 1 Plus")),
        KnownNetwork("RMC Sport", "France", listOf("RMC Sport 1", "RMC Sport 2")),
        KnownNetwork("L'Equipe", "France", listOf("LEquipe", "L'Equipe Live")),
        KnownNetwork("TF1", "France", listOf("TF1 Series Films")),
        // Spain and Portugal
        KnownNetwork("Movistar Plus+", "Spain", listOf("Movistar Liga de Campeones", "Movistar LaLiga", "Movistar Deportes", "M+ LaLiga")),
        KnownNetwork("LaLiga TV", "Spain", listOf("LaLiga TV Hypermotion", "LaLiga Plus")),
        KnownNetwork("Teledeporte", "Spain", listOf("TVE La 1", "La 1")),
        KnownNetwork("Sport TV", "Portugal", listOf("Sport TV 1", "Sport TV 2", "Sport TV 3")),
        KnownNetwork("Benfica TV", "Portugal"),
        // Italy
        KnownNetwork("Sky Sport Italia", "Italy", listOf("Sky Sport Calcio", "Sky Sport Uno", "Sky Sport 24", "Sky Sport Serie A", "Sky Sport Max")),
        KnownNetwork("Rai Sport", "Italy", listOf("Rai 1", "Rai 2")),
        // Germany, Austria, Switzerland
        KnownNetwork("Sky Sport Deutschland", "Germany", listOf("Sky Sport Bundesliga", "Sky Sport Top Event", "Sky Sport News")),
        KnownNetwork("ARD", "Germany", listOf("Das Erste", "Sportschau")),
        KnownNetwork("ZDF", "Germany", listOf("ZDFneo")),
        KnownNetwork("Sport1", "Germany", listOf("Sport 1")),
        KnownNetwork("RTL", "Germany", listOf("RTL Plus", "RTL+")),
        KnownNetwork("ServusTV", "Austria"),
        KnownNetwork("SRF", "Switzerland", listOf("SRF zwei", "SRF info")),
        // Netherlands and Belgium
        KnownNetwork("Ziggo Sport", "Netherlands", listOf("Ziggo Sport Select", "Ziggo Sport Docu", "Ziggo Sport Racing")),
        KnownNetwork("ESPN Netherlands", "Netherlands", listOf("ESPN 1 NL", "ESPN 2 NL", "ESPN 3 NL")),
        KnownNetwork("NOS", "Netherlands", listOf("NPO 1", "NPO 2")),
        KnownNetwork("Play Sports", "Belgium", listOf("Play Sports 1", "Play Sports 2", "Play Sports Golf")),
        KnownNetwork("Proximus Pickx Sports", "Belgium", listOf("Pickx Sports", "Pickx+ Sports")),
        // Nordics
        KnownNetwork("C More", "Nordics", listOf("C More Sport", "C More Fotboll", "C More Hockey")),
        KnownNetwork("TV 2 Sport", "Nordics", listOf("TV2 Sport", "TV 2 Sport 1", "TV 2 Sport 2")),
        KnownNetwork("Viasat Sport", "Nordics", listOf("V Sport", "V Sport 1", "V Sport Football")),
        // Turkey, Poland, Eastern Europe
        KnownNetwork("TRT Spor", "Turkey", listOf("TRT Spor Yildiz", "S Sport", "S Sport 2", "Bein Sports Turkiye")),
        KnownNetwork("Canal+ Sport Polska", "Poland", listOf("Canal Plus Sport Polska", "Canal+ Sport 2")),
        KnownNetwork("Polsat Sport", "Poland", listOf("Polsat Sport Premium", "Polsat Sport Extra")),
        KnownNetwork("Digi Sport", "Romania", listOf("Digi Sport 1", "Digi Sport 2", "Digi Sport 3", "Digi Sport 4")),
        KnownNetwork("Arena Sport", "Balkans", listOf("Arena Sport 1", "Arena Sport 2", "Arena Sport 3")),
        KnownNetwork("Nova Sport", "Czechia", listOf("Nova Sport 1", "Nova Sport 2")),
        // Global rights holders often seen on UK playlists
        KnownNetwork("ESPN", "Global", listOf("ESPN 2", "ESPN+", "ESPNU")),
        KnownNetwork("Fox Sports", "Global", listOf("Fox Sports 1", "FS1", "FS2")),
        KnownNetwork("NBC Sports", "Global", listOf("NBC Sports Network", "Peacock", "USA Network")),
        KnownNetwork("CBS Sports", "Global", listOf("CBS Sports Network", "Paramount+")),
        KnownNetwork("TSN", "Canada", listOf("TSN1", "TSN2", "Sportsnet")),
    )

    private fun key(text: String): String = EpgIndex.normalize(text, keepPrefix = true)

    private val byAlias: List<Pair<String, KnownNetwork>> by lazy {
        known.flatMap { n -> n.searchNames.map { key(it) to n } }
            .filter { it.first.length >= 3 }
            // Longest alias first so "Sky Sports Main Event" wins over "Sky Sports".
            .sortedByDescending { it.first.length }
    }

    /** The catalogue entry for a broadcaster name from ESPN or an EPG, or null if unknown. */
    fun identify(raw: String): KnownNetwork? {
        val k = key(raw)
        if (k.length < 3) return null
        return byAlias.firstOrNull { (alias, _) -> k == alias }?.second
            ?: byAlias.firstOrNull { (alias, _) -> alias.length >= 5 && k.contains(alias) }?.second
    }

    /** Distinct regions in catalogue order, for grouping in the UI. */
    val regions: List<String> get() = known.map { it.region }.distinct()
}
