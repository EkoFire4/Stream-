package com.streamplus.tv.data

/** The measurements of one poster card, in dp and sp, worked out from the person's card settings. */
data class CardSpec(
    val widthDp: Int,
    val heightDp: Int,
    val cornerDp: Int,
    val showTitle: Boolean,
    val titleSp: Int,
    /** Landscape cards show the wide backdrop picture when there is one. */
    val landscape: Boolean,
)

/** Card size, corner shape and titles for catalogue posters. Pure logic, no Android classes. */
object CardStyles {
    val sizes = listOf("compact", "standard", "large", "landscape")
    val shapes = listOf("rounded", "sharp", "pill")

    fun sizeLabel(size: String) = when (size) {
        "compact" -> "Compact"
        "large" -> "Large"
        "landscape" -> "Landscape"
        else -> "Standard"
    }

    fun shapeLabel(shape: String) = when (shape) {
        "sharp" -> "Sharp"
        "pill" -> "Pill"
        else -> "Rounded"
    }

    /** Unknown values fall back to the standard look, so an old or damaged setting never breaks the screen. */
    fun spec(size: String, shape: String, showTitles: Boolean): CardSpec {
        val (w, h) = when (size) {
            "compact" -> 110 to 165
            "large" -> 180 to 270
            "landscape" -> 240 to 135
            else -> 140 to 210
        }
        val corner = when (shape) {
            "sharp" -> 0
            "pill" -> minOf(w, h) / 2
            else -> 12
        }
        return CardSpec(
            widthDp = w,
            heightDp = h,
            cornerDp = corner,
            showTitle = showTitles,
            titleSp = if (size == "compact") 12 else 13,
            landscape = size == "landscape",
        )
    }
}
