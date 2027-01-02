package io.github.zahakj.tandem.data

/**
 * The colours the player gave Tandem's own apps ([Look.barColors], by app id): each is one of [ALL], by name, so a
 * colour can be tuned later and a shared look can hold nothing else. An app that isn't in there has its original one.
 * What the names look like is ui/SystemBar.kt's.
 */
object BarColors {
    /** Goes with the theme: its accent. */
    const val THEME = "theme"

    /** In the picker's order, after the original: round the colours, the quiet two last. */
    val ALL = listOf(THEME, "rose", "red", "amber", "gold", "moss", "green", "teal", "sky", "blue", "indigo", "violet", "orchid", "sand", "slate")

    /** Only Tandem's own apps and only these colours, for a look from elsewhere. */
    fun clean(m: Map<String, String>): Map<String, String> =
        m.entries.mapNotNull { (id, c) -> (OwnIds.now(id) to c).takeIf { it.first in OwnPlaces.ALL && c in ALL } }.toMap()

    /** [m] with [id] in [color]; null: its original one again. */
    fun with(m: Map<String, String>, id: String, color: String?): Map<String, String> = if (color == null) m - id else m + (id to color)
}
