package io.github.zahakj.tandem.data

/**
 * Tandem's own apps by the ids they had: Stats is part of the Journal now. What a home, a bar, a dock, a look file or a
 * backup keeps under an old id stands for the app of today. Where the Journal has a place already, that place wins and the
 * other one goes; only an own tile on the home stays beside an icon in the bar, where both were put by hand.
 */
object OwnIds {
    private const val OLD = "stats"
    private const val NEW = "journal"

    fun now(id: String): String = if (id == OLD) NEW else id

    /** The same for a tile's key, whichever way it was put on the home. */
    fun tile(key: String): String = when (key) {
        OwnPlaces.key(OLD) -> OwnPlaces.key(NEW)
        "app:" + OwnPlaces.key(OLD) -> "app:" + OwnPlaces.key(NEW)
        else -> key
    }

    /** Ids in their order, each once. */
    fun list(ids: List<String>): List<String> = (if (NEW in ids) ids - OLD else ids.map(::now)).distinct()

    /** Tiles in their order; with [gap] the place of one that goes is kept, so the others stay where they are. */
    fun tiles(keys: List<String>, gap: Boolean = false): List<String> {
        if (keys.none { tile(it) != it }) return keys
        var has = keys.any { OwnPlaces.idOf(it) == NEW }
        return keys.mapNotNull {
            if (OwnPlaces.idOf(it) != OLD) return@mapNotNull it
            if (has) GridSlots.EMPTY.takeIf { gap } else tile(it).also { has = true }
        }
    }

    /** What was taken off a bar or a home: the Journal is, only where both were. */
    fun hidden(ids: List<String>, key: (String) -> String = { it }): List<String> = if (key(OLD) in ids) ids else ids - key(NEW)

    /** Everything a home keeps about its apps, from before Stats was part of the Journal. [first]: never brought over yet. */
    fun state(s: OwnPlaces.State, first: Boolean): OwnPlaces.State {
        fun has(tiles: List<String>, id: String) = tiles.any { OwnPlaces.idOf(it) == id }
        // By hand on the home or in the dock: there it stays, and the bar gives up the other one.
        val elsewhere = has(s.added, NEW) || has(s.dock, NEW)
        val icons = s.icons?.let { if (elsewhere && NEW !in it) it - OLD else list(it) }
        val away = if (first) hidden(s.hidden, OwnPlaces::key) else s.hidden
        return s.copy(
            icons = icons, barHidden = if (elsewhere) s.barHidden else hidden(s.barHidden), dock = tiles(s.dock), added = tiles(s.added),
            hidden = away - OwnPlaces.key(OLD), order = GridSlots.trim(tiles(s.order, gap = true)),
        )
    }

    /** A design made for a tile goes with it, unless the Journal's has one. */
    fun <T> styles(all: Map<String, T>): Map<String, T> = all.filterKeys { tile(it) == it }.let { own -> all.filterKeys { tile(it) != it }.mapKeys { tile(it.key) } + own }

    /** The folders' own tiles; in one the Journal is in already, the other one goes. */
    fun folders(all: List<HomeFolder>): List<HomeFolder> = all.map { f -> tiles(f.items, gap = true).let { if (it == f.items) f else f.copy(items = it) } }
}
