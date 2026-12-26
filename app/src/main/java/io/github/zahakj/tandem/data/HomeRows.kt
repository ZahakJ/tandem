package io.github.zahakj.tandem.data

import kotlinx.serialization.Serializable

/**
 * One row of the home (Shelves, Console): Continue, the systems and the collections by their own ids ([HomeRows.BUILT_IN]),
 * or a row of the player's own, whose games come from one place ([of]) or a rule ([rule]).
 */
@Serializable
data class RowSpec(
    val id: String,
    /** Whose games an own row holds: a system ("s:gba") or a collection by its id ("backlog", "added", "genre:Puzzle"); empty with [rule]. */
    val of: String = "",
    val rule: SmartRule? = null,
    /** The player's name for it; empty: what it holds says it, in whichever language Tandem is. */
    val name: String = "",
    /** One of [SmartRule.SORTS]; empty: the order of what it holds. A rule has its own ([SmartRule.sort]). */
    val sort: String = "",
    /** How many games it shows ([HomeRows.MOSTS]); See all has the rest. */
    val most: Int = 30,
    val hidden: Boolean = false,
) {
    val own: Boolean get() = id !in HomeRows.BUILT_IN
}

/**
 * The home's rows in a [Look]. With no row of the player's own they are [Look.homeSections] alone, which every version
 * reads; the first own row puts the whole list in [Look.homeRows], and homeSections goes on holding Tandem's own rows
 * among them. Plain Kotlin (HomeRowsTest).
 */
object HomeRows {
    val BUILT_IN = listOf("continue", "systems", "collections")
    const val MAX = 12
    const val NAME_MAX = 24
    val MOSTS = listOf(10, 20, 30, 50, 100)
    private const val PREFIX = "row-"
    /** The id a rule row's games open under as a page (Collections.byId): this, then the row's id. */
    const val PAGE = "row:"

    /** Every row in its order, the hidden ones last, Tandem's own always among them. */
    fun all(look: Look): List<RowSpec> = all(look.homeSections, look.homeRows)

    /** The same of the settings in use; what composes with it follows these two fields alone. */
    fun all(look: LiveLook): List<RowSpec> = all(look.homeSections, look.homeRows)

    private fun all(sections: List<String>, rows: List<RowSpec>): List<RowSpec> {
        val kept = rows.ifEmpty { sections.ifEmpty { listOf("systems") }.map { RowSpec(it) } }.distinctBy { it.id }
        val whole = kept + BUILT_IN.filter { id -> kept.none { it.id == id } }.map { RowSpec(it, hidden = true) }
        return whole.filter { !it.hidden } + whole.filter { it.hidden }
    }

    /** The rows the home shows, in order. */
    fun shown(look: Look): List<RowSpec> = all(look).filter { !it.hidden }
    fun shown(look: LiveLook): List<RowSpec> = all(look).filter { !it.hidden }

    /** [look] with these rows. A list that shows nothing changes nothing. */
    fun put(look: Look, rows: List<RowSpec>): Look {
        val shown = rows.filter { !it.hidden }
        if (shown.isEmpty()) return look
        val sections = shown.filter { !it.own }.map { it.id }.ifEmpty { look.homeSections }
        return look.copy(homeSections = sections, homeRows = if (rows.any { it.own }) rows else emptyList())
    }

    /** A hidden row goes to the end of those shown, a shown one after them. The last one shown stays. */
    fun toggled(rows: List<RowSpec>, id: String): List<RowSpec> {
        val r = rows.firstOrNull { it.id == id } ?: return rows
        val rest = rows - r
        val shown = rest.filter { !it.hidden }
        if (!r.hidden && shown.isEmpty()) return rows
        return shown + r.copy(hidden = !r.hidden) + rest.filter { it.hidden }
    }

    /** One place along the rows shown; the same list at an end, or for a hidden one. */
    fun moved(rows: List<RowSpec>, id: String, by: Int): List<RowSpec> {
        val shown = rows.filter { !it.hidden }
        val i = shown.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in shown.indices) return rows
        return shown.toMutableList().apply { add(j, removeAt(i)) } + rows.filter { it.hidden }
    }

    /** A new row after those shown; the same list when it is full. */
    fun added(rows: List<RowSpec>, row: RowSpec): List<RowSpec> =
        if (rows.size >= MAX || rows.any { it.id == row.id }) rows else rows.filter { !it.hidden } + row.copy(hidden = false) + rows.filter { it.hidden }

    /** Without the own row [id]; the same list when it is the last one shown, or one of Tandem's. */
    fun removed(rows: List<RowSpec>, id: String): List<RowSpec> {
        val left = rows.filterNot { it.id == id && it.own }
        return if (left.any { !it.hidden }) left else rows
    }

    fun changed(rows: List<RowSpec>, id: String, change: (RowSpec) -> RowSpec): List<RowSpec> = rows.map { if (it.id == id) change(it) else it }

    fun newId(rows: List<RowSpec>): String = generateSequence(1) { it + 1 }.map { "$PREFIX$it" }.first { id -> rows.none { it.id == id } }

    /**
     * What of [rows] a shared look may carry: Tandem's own rows, and own rows anyone's library can fill. A smart folder,
     * a status of the player's own and a typed expression stay at home, a row's own name with them.
     */
    fun shared(rows: List<RowSpec>): List<RowSpec> = rows.filter { general(it) }.map { it.copy(name = "") }

    /** [rows] from a look file: only what Tandem knows, or null for a list that leaves nothing to show. */
    fun sanitized(rows: List<RowSpec>): List<RowSpec>? =
        shared(rows.take(MAX)).filter { r -> r.sort.isEmpty() || r.sort in SmartRule.SORTS }.map { r -> r.copy(most = r.most.takeIf { it in MOSTS } ?: 30) }
            .distinctBy { it.id }.takeIf { l -> l.any { it.own } && l.any { !it.hidden } }

    private val OwnId = Regex("row-[0-9]{1,4}")
    private val SystemId = Regex("s:[A-Za-z0-9_.-]{1,40}")
    private val Known = setOf("fav", "most", "added", "unplayed", "playing", "backlog", "beaten")

    private fun general(r: RowSpec): Boolean {
        if (!r.own) return r.of.isEmpty() && r.rule == null
        if (!OwnId.matches(r.id)) return false
        val rule = r.rule ?: return r.of in Known || SystemId.matches(r.of) || (r.of.startsWith("genre:") && Genres.known(r.of.removePrefix("genre:")))
        return r.of.isEmpty() && !rule.regex && rule.statuses.size <= 8 && rule.statuses.none { it.startsWith(OwnStatus.PREFIX) || !short(it) } &&
            rule.systems.size <= 60 && rule.systems.all { SystemId.matches("s:$it") } && rule.genres.size <= 40 && rule.genres.all(Genres::known) &&
            listOf(rule.pattern, rule.developer, rule.publisher, rule.emulator.orEmpty(), rule.lastPlayed).all(::short) &&
            rule.sort in SmartRule.SORTS && rule.match in SmartRule.MATCHES && rule.played in SmartRule.PLAYS && rule.random in SmartRule.RANDOMS
    }

    private fun short(s: String) = s.length <= 60 && s.none { it.isISOControl() }
}
