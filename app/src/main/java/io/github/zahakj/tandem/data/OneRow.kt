package io.github.zahakj.tandem.data

import kotlinx.serialization.Serializable

/**
 * How the icon grid looks with one row of icons ([Look.gridRows] 1): [Look.oneRow]. Null there is Classic, the row as
 * it always was, so settings and look files from before read as that. The defaults here are Showcase, what a new setup
 * gets. A preset is not kept: the one whose values these are is the one on ([presetId]).
 */
@Serializable
data class OneRow(
    /** Classic, said out loud (a shared look has to: null there leaves the row as it is). Nothing else here counts then. */
    val classic: Boolean = false,
    /** Where the chosen icon sits while the row slides under it: "middle" or "start". */
    val place: String = "middle",
    /** The chosen icon: "s", "m" or "l". */
    val size: String = "m",
    /** The icons beside it: "same" size, "smaller" with distance, or smaller and "dimmed". */
    val neighbours: String = "dimmed",
    /** The space between the icons: "close", "normal" or "wide". */
    val gap: String = "normal",
    /** The chosen icon's name: "large", "small", its "logo" when it has one, or "none". */
    val name: String = "large",
    /** The line of facts under the name. */
    val facts: Boolean = true,
    /** Under those: what is "inside" (covers, screenshots, notes), its "facts" in large, or "none". */
    val under: String = "inside",
    /** The covers there: "s", "m" or "l". */
    val covers: String = "m",
    /** The chosen icon's colour over the wallpaper, on each screen: "off", "soft" or "full". */
    val glowTop: String = "full",
    val glowBottom: String = "soft",
    /** A game's own art over the whole screen behind the row while it is the chosen one. */
    val art: Boolean = true,
    /** The other screen: a "banner", the banner with the game to go on with ("continue"), or "details" as on more rows. A game has its story and how far you are in place of a banner. */
    val bottom: String = "continue",
) {
    /** The preset these values are, or null for a row of one's own. */
    val presetId: String? get() = PRESETS.entries.firstOrNull { it.value == this || classic && it.value.classic }?.key

    /** Every value one Tandem knows; the default in place of any other. */
    fun known(): OneRow {
        val d = OneRow()
        fun String.or(ids: List<String>, other: String) = if (this in ids) this else other
        return if (classic) CLASSIC else copy(
            place = place.or(PLACES, d.place), size = size.or(SIZES, d.size), neighbours = neighbours.or(NEIGHBOURS, d.neighbours),
            gap = gap.or(GAPS, d.gap), name = name.or(NAMES, d.name), under = under.or(UNDER, d.under), covers = covers.or(SIZES, d.covers),
            glowTop = glowTop.or(GLOWS, d.glowTop), glowBottom = glowBottom.or(GLOWS, d.glowBottom), bottom = bottom.or(BOTTOMS, d.bottom),
        )
    }

    companion object {
        val PLACES = listOf("middle", "start")
        val SIZES = listOf("s", "m", "l")
        val NEIGHBOURS = listOf("same", "smaller", "dimmed")
        val GAPS = listOf("close", "normal", "wide")
        val NAMES = listOf("large", "small", "logo", "none")
        val UNDER = listOf("inside", "facts", "none")
        val GLOWS = listOf("off", "soft", "full")
        val BOTTOMS = listOf("continue", "banner", "details")

        val SHOWCASE = OneRow()
        val LINEUP = OneRow(place = "start", neighbours = "same", name = "small", covers = "l", glowTop = "soft", glowBottom = "off")
        val CLASSIC = OneRow(classic = true)

        /** The presets by id, in the order they are offered. */
        val PRESETS: Map<String, OneRow> = linkedMapOf("showcase" to SHOWCASE, "lineup" to LINEUP, "classic" to CLASSIC)
    }
}
