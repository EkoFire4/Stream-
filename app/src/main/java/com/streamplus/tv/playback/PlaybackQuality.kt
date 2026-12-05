package com.streamplus.tv.playback

/** Picture and sound choices for the player. Pure logic so the rules can be tested. */
object PlaybackQuality {
    val audioOutputs = listOf("auto", "pcm")
    val frameModes = listOf("off", "movies", "always")
    val subtitleSizes = listOf("small", "normal", "large", "huge")
    val subtitleStyles = listOf("classic", "yellow", "box", "light")

    fun audioLabel(id: String) = when (id) {
        "pcm" -> "Always decode (no passthrough)"
        else -> "Automatic (passthrough when your TV or receiver supports it)"
    }

    fun frameLabel(id: String) = when (id) {
        "off" -> "Off"
        "always" -> "Movies and live TV"
        else -> "Movies and series only"
    }

    fun sizeLabel(id: String) = when (id) {
        "small" -> "Small"
        "large" -> "Large"
        "huge" -> "Extra large"
        else -> "Normal"
    }

    fun styleLabel(id: String) = when (id) {
        "yellow" -> "Yellow with outline"
        "box" -> "White on a dark box"
        "light" -> "Black on white"
        else -> "White with shadow"
    }

    /** Share of the picture height one line of subtitles takes. */
    fun textFraction(size: String): Float = when (size) {
        "small" -> 0.04f
        "large" -> 0.07f
        "huge" -> 0.09f
        else -> 0.0533f
    }

    /** Whether the player may ask the TV to switch to the video's own frame rate. Live TV only in "always". */
    fun matchFrameRate(mode: String, live: Boolean): Boolean = when (mode) {
        "off" -> false
        "always" -> true
        else -> !live
    }

    /** Colours as ARGB ints, edge as 0 none, 1 outline, 2 shadow, matching the player's caption styles. */
    data class SubtitleLook(val text: Int, val background: Int, val window: Int, val edge: Int, val edgeColor: Int)

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private const val CLEAR = 0

    fun look(style: String): SubtitleLook = when (style) {
        "yellow" -> SubtitleLook(0xFFFFE066.toInt(), CLEAR, CLEAR, 1, BLACK)
        "box" -> SubtitleLook(WHITE, 0xCC000000.toInt(), CLEAR, 0, BLACK)
        "light" -> SubtitleLook(BLACK, 0xE6FFFFFF.toInt(), CLEAR, 0, WHITE)
        else -> SubtitleLook(WHITE, CLEAR, CLEAR, 2, BLACK)
    }
}
