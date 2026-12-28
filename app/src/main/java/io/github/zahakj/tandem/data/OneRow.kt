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
    /** The name and its line of facts stand "below" the icons or "above" them. */
    val nameAt: String = "below",
    /** The line of facts under the name. */
    val facts: Boolean = true,
    /** Above the icons, a place of its own: any of [PARTS]. Each part is in one place only, "none" aside. */
    val above: String = "none",
    /** Below the icons: what is "inside" (covers, screenshots, notes), its "facts" in large, a game's "banner", or "none". */
    val under: String = "inside",
    /** The covers of what is inside: "s", "m" or "l". */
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

    /** What stands above the icons ([above]) or below them. */
    fun part(above: Boolean): String = if (above) this.above else under

    /** Whether [part] stands in one of the two places. */
    fun shows(part: String): Boolean = above == part || under == part

    /** With [part] above the icons ([above]) or below them. If it stood in the other place, the two trade places. */
    fun with(above: Boolean, part: String): OneRow {
        val here = part(above)
        val there = part(!above).let { if (it == part && part != "none") here else it }
        return if (above) copy(above = part, under = there) else copy(above = there, under = part)
    }

    /** Every value one Tandem knows; the default in place of any other. */
    fun known(): OneRow {
        val d = OneRow()
        fun String.or(ids: List<String>, other: String) = if (this in ids) this else other
        val below = under.or(PARTS, d.under)
        return if (classic) CLASSIC else copy(
            place = place.or(PLACES, d.place), size = size.or(SIZES, d.size), neighbours = neighbours.or(NEIGHBOURS, d.neighbours),
            gap = gap.or(GAPS, d.gap), name = name.or(NAMES, d.name), nameAt = nameAt.or(NAME_AT, d.nameAt),
            above = above.or(PARTS, d.above).let { if (it == below) "none" else it }, under = below, covers = covers.or(SIZES, d.covers),
            glowTop = glowTop.or(GLOWS, d.glowTop), glowBottom = glowBottom.or(GLOWS, d.glowBottom), bottom = bottom.or(BOTTOMS, d.bottom),
        )
    }

    companion object {
        val PLACES = listOf("middle", "start")
        val SIZES = listOf("s", "m", "l")
        val NEIGHBOURS = listOf("same", "smaller", "dimmed")
        val GAPS = listOf("close", "normal", "wide")
        val NAMES = listOf("large", "small", "logo", "none")
        val NAME_AT = listOf("below", "above")
        val PARTS = listOf("inside", "facts", "banner", "none")
        val GLOWS = listOf("off", "soft", "full")
        val BOTTOMS = listOf("continue", "banner", "details")

        val SHOWCASE = OneRow()
        val LINEUP = OneRow(place = "start", neighbours = "same", name = "small", covers = "l", glowTop = "soft", glowBottom = "off")
        /** A game's banner over the icons, as over a cinema's doors. */
        val MARQUEE = OneRow(above = "banner", under = "none")
        /** The games inside over the icons, large, and the name under them. */
        val PANORAMA = OneRow(above = "inside", under = "none", covers = "l")
        val CLASSIC = OneRow(classic = true)

        /** The presets by id, in the order they are offered. */
        val PRESETS: Map<String, OneRow> = linkedMapOf("showcase" to SHOWCASE, "lineup" to LINEUP, "marquee" to MARQUEE, "panorama" to PANORAMA, "classic" to CLASSIC)
    }
}
