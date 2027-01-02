package io.github.zahakj.tandem.data

/** How the tiles stand, as far as "Pocket" changes them. */
@kotlinx.serialization.Serializable
data class TilesAs(val order: List<String> = emptyList(), val lanes: Int = 0, val added: List<String> = emptyList(), val spans: Map<String, GridSpan> = emptyMap(), val styles: Map<String, FolderStyle> = emptyMap()) {
    companion object {
        fun of(c: IconGridConfig) = TilesAs(c.order, c.lanes, c.added, c.spans, c.styles)
    }
}

/**
 * What "Pocket" found and what it left, so that another setup can take off what is its own and nothing else: where the
 * home still is as Pocket [left] it, it is again as it [was]; what the player changed since stays.
 */
@kotlinx.serialization.Serializable
data class Dressed(
    val was: TilesAs, val left: TilesAs,
    /** The tile whose place the wide one is; null: none, or the player made it their own. [guest]: it is on the home only as the game played last. */
    val lead: String? = null, val guest: Boolean = false,
    /** The game played last since, shown in [lead]'s place for now ([PocketTiles.follow]); null: [lead] is there itself. */
    val front: Front? = null,
    /** In a file, where every tile is in its own place ([PocketTiles.saved]): the game to show in front. */
    val next: String? = null,
    /** The folder it made. */
    val folder: HomeFolder? = null,
    val lookWas: Look? = null, val lookLeft: Look? = null, val continueCard: Boolean = true,
)

/** [key] stands in the wide place for now. [guest]: it has no place on the home otherwise. [span]: its own size. [leadSpan]: the lead's meanwhile; [leadOff]: the lead, a guest itself, is off the home. */
@kotlinx.serialization.Serializable
data class Front(val key: String, val guest: Boolean = false, val span: GridSpan? = null, val leadSpan: GridSpan? = null, val leadOff: Boolean = false)

/**
 * The tiles the ready-made setup "Pocket" (ui/Presets.kt) gives a size or a shape: the last played game wide, one game
 * tall, one game's box cut out. Only a tile the player never sized or designed, and only where nothing has to make way
 * for it: on a home arranged by hand every tile, folder and widget stays in its place. Pure data, so it is unit tested.
 */
object PocketTiles {
    val WIDE = GridSpan(2, 1)
    val TALL = GridSpan(1, 2)

    /** How far into a home arranged by hand something new may come: what Pocket shows of it at once. */
    const val ACROSS = 5

    /** So many games on a home are enough; and so many come onto one that has fewer. */
    const val ENOUGH = 5
    const val GAMES = 14

    /** What there is to dress. [played]: the game played last, unless the home says it already. [games]: those to come first, with [folder] among them, in [rows] rows. */
    class Parts(val played: String?, val tall: List<String>, val free: List<String>, val games: List<String> = emptyList(), val folder: String? = null, val rows: Int = 3)

    /** [c] dressed, and what that changed kept with it. [shown]: the home as it stands on the screen. Dressed already, it stays as it is. */
    fun dress(c: IconGridConfig, shown: GridShown, parts: Parts, made: HomeFolder? = null): IconGridConfig {
        if (c.dressed != null) return c
        val out = put(if (made == null) c else c.copy(folders = c.folders + made), shown, parts)
        val lead = parts.played?.takeIf { out.spans[it] == WIDE && it !in c.spans && it in out.order }
        return out.copy(dressed = Dressed(TilesAs.of(c), TilesAs.of(out), lead, guest = lead != null && lead !in c.added && parts.games.isEmpty(), folder = made))
    }

    /**
     * The game [played] last has the wide tile, for now: the tile whose place that is takes the game's place meanwhile, and
     * the next game played finds both where they were ([rest]). A game that isn't on the home is only a guest there: the
     * tile it stands for steps aside to an empty place.
     */
    fun follow(c: IconGridConfig, played: String): IconGridConfig {
        val now = c.dressed ?: return c
        if (now.lead == null || (now.front?.key ?: now.lead) == played) return c
        val r = rest(c)
        val d = r.dressed ?: return r
        val lead = d.lead ?: return r
        if (lead == played) return r
        val at = r.order.indexOf(lead)
        // Given another size or taken off: that is the player's tile now.
        if (at < 0 || r.spans[lead] != WIDE) return r.copy(dressed = d.copy(lead = null, guest = false))
        val from = r.order.indexOf(played)
        val here = from >= 0 || played in r.added
        val own = r.spans[played]
        // Off the home its key keeps the game's place for it: one that isn't showing is a gap.
        val spans = r.spans - lead - played + (played to WIDE) + own?.takeIf { from >= 0 }?.let { mapOf(lead to it) }.orEmpty()
        var order = r.order.toMutableList().also { it[at] = played; if (from >= 0) it[from] = lead }.toList()
        if (!here && !d.guest) aside(order, r.lanes, spans, at)?.let { order = GridSlots.putAt(order, lead, it) }
        return r.copy(
            order = order, spans = spans, added = (if (d.guest) r.added - lead else r.added).let { if (here) it else it + played },
            dressed = d.copy(front = Front(played, !here, own, own?.takeIf { from >= 0 }, d.guest)),
        )
    }

    /** The empty place nearest after [at], else the first; null: none, and the tile goes after the last. */
    private fun aside(order: List<String>, lanes: Int, spans: Map<String, GridSpan>, at: Int): Int? {
        if (lanes <= 0) return null
        val owners = GridSlots.owners(order, lanes, ext(spans))
        val empty = order.indices.filter { owners[it] < 0 }
        return empty.firstOrNull { it > at } ?: empty.firstOrNull()
    }

    /** [c] with every tile in its own place: the game shown in front is back where it was, or off the home again. */
    fun rest(c: IconGridConfig): IconGridConfig {
        val d = c.dressed ?: return c
        val f = d.front ?: return c
        val lead = d.lead ?: return c.copy(dressed = d.copy(front = null))
        val at = c.order.indexOf(f.key)
        // Given another size or taken off: the player arranged it so, and so it stays.
        if (at < 0 || c.spans[f.key] != WIDE || f.key !in c.added)
            return c.copy(order = if (f.leadOff) GridSlots.clear(c.order, lead) else c.order, dressed = d.copy(lead = null, guest = false, front = null))
        // The other one was taken off meanwhile: the place is this one's.
        if (!f.leadOff && lead !in c.added) {
            val left = d.left.copy(spans = d.left.spans - lead + (f.key to WIDE), added = if (f.guest) d.left.added + f.key else d.left.added)
            return c.copy(dressed = d.copy(left = left, lead = f.key, guest = f.guest, front = null))
        }
        val from = c.order.indexOf(lead)
        val order = c.order.toMutableList()
        order[at] = lead
        if (from >= 0) order[from] = if (f.guest) "" else f.key
        // A size the player gave it meanwhile is its own.
        val size = c.spans[lead].let { if (it == f.leadSpan) WIDE else it }
        return c.copy(
            order = GridSlots.trim(order), added = (if (f.guest) c.added - f.key else c.added).let { if (f.leadOff) it + lead else it },
            spans = c.spans - lead - f.key + listOfNotNull(size?.let { lead to it }, f.span?.let { f.key to it }), dressed = d.copy(front = null),
        )
    }

    /** As it is written: the player's own order, with the game to show in front beside it. */
    fun saved(c: IconGridConfig): IconGridConfig {
        val key = c.dressed?.front?.key ?: return c
        val r = rest(c)
        return if (r.dressed?.lead == null || r.dressed.lead == key) r else r.copy(dressed = r.dressed.copy(next = key))
    }

    /** A file as it was [saved], with the game played last in front again. */
    fun read(c: IconGridConfig): IconGridConfig {
        val key = c.dressed?.next ?: return c
        return follow(c.copy(dressed = c.dressed.copy(next = null)), key)
    }

    /** [now] without what Pocket put on. */
    fun undress(now: IconGridConfig): IconGridConfig {
        val c = rest(now)
        val d = c.dressed ?: return c
        val brought = (d.left.added - d.was.added.toSet()).toSet()
        val folder = d.folder?.takeIf { f -> c.folders.any { it == f } }
        val gone = brought + listOfNotNull(folder?.let { "folder:" + it.id })
        val same = GridSlots.trim(c.order) == GridSlots.trim(d.left.order) && c.lanes == d.left.lanes
        return c.copy(
            order = if (same) d.was.order else closed(c.order.map { if (it in gone) "" else it }, c.lanes, d, gone),
            lanes = if (same) d.was.lanes else c.lanes,
            added = c.added.filter { it !in brought }, folders = if (folder == null) c.folders else c.folders - folder,
            spans = back(c.spans, d.left.spans, d.was.spans), styles = back(c.styles, d.left.styles, d.was.styles), dressed = null,
        )
    }

    /** [order] without the columns Pocket put before it for its games, as far as nothing stands in them now. */
    private fun closed(order: List<String>, lanes: Int, d: Dressed, gone: Set<String>): List<String> {
        val l = lanes.coerceAtLeast(1)
        fun before(o: List<String>, first: (String) -> Boolean) = o.indexOfFirst(first).let { if (it < 0) o.size else it } / l
        val put = before(d.left.order) { it.isNotEmpty() && it !in gone } - if (d.was.order.any { it.isNotEmpty() }) before(d.was.order) { it.isNotEmpty() } else 0
        return GridSlots.trim(order.drop(minOf(put, before(order) { it.isNotEmpty() }).coerceAtLeast(0) * l))
    }

    /** [now], with what is still as it was [left] as it [was]. */
    private fun <T> back(now: Map<String, T>, left: Map<String, T>, was: Map<String, T>): Map<String, T> = buildMap {
        for ((k, v) in now) if (left[k] != v) put(k, v) else was[k]?.let { put(k, it) }
        for ((k, v) in was) if (k !in now && k !in left) put(k, v)
    }

    private fun put(c: IconGridConfig, shown: GridShown, parts: Parts): IconGridConfig {
        // Never arranged: Tandem places the tiles, and what grows is given its room as always.
        val loose = c.order.all { it.isEmpty() }
        fun plain(key: String) = key !in c.spans && c.styles[key]?.let { it.shape == FolderStyle.SHAPE_THEME && it.corners == null } != false
        if (parts.games.isNotEmpty()) return first(c, shown, parts, loose)
        var out = c
        val wide = parts.played?.takeIf { it in shown.present && plain(it) && (loose || room(out, shown, it, WIDE)) }
        if (wide != null) out = out.copy(
            spans = out.spans + (wide to WIDE),
            order = if (loose) listOf(wide) else if (wide in out.order) out.order else shown.slots, lanes = if (loose || wide in out.order) out.lanes else shown.lanes,
        )
        else if (parts.played != null && parts.played !in shown.present && plain(parts.played)) {
            val at = if (loose) 0 else spot(out, shown, WIDE)
            if (at != null) out = out.copy(
                added = out.added + parts.played, spans = out.spans + (parts.played to WIDE),
                order = if (loose) listOf(parts.played) else GridSlots.putAt(shown.slots, parts.played, at), lanes = if (loose) 0 else shown.lanes,
            )
        }
        val tall = parts.tall.firstOrNull { it in shown.present && it != parts.played && plain(it) && (loose || room(out, shown, it, TALL)) }
        if (tall != null) out = out.copy(spans = out.spans + (tall to TALL))
        val free = parts.free.firstOrNull { it in shown.present && it != parts.played && it != tall && plain(it) }
        if (free != null) out = out.copy(styles = out.styles + (free to (out.styles[free] ?: FolderStyle()).copy(shape = FolderStyle.SHAPE_FREE)))
        return out
    }

    /**
     * The games first. On a home arranged by hand they have columns of their own before it: everything there keeps its place
     * beside everything else, only further along.
     */
    private fun first(c: IconGridConfig, shown: GridShown, parts: Parts, loose: Boolean): IconGridConfig {
        val lanes = (if (loose) parts.rows else shown.lanes).coerceAtLeast(1)
        val cells = ArrayList<String>()
        val taken = HashSet<Int>()
        fun put(key: String, span: GridSpan = GridSpan.ONE) {
            val s = GridSpan(span.w, span.h.coerceAtMost(lanes))
            val at = generateSequence(0) { it + 1 }.first { i -> i % lanes + s.h <= lanes && (0 until s.w).all { x -> (0 until s.h).all { y -> i + x * lanes + y !in taken } } }
            for (x in 0 until s.w) for (y in 0 until s.h) taken += at + x * lanes + y
            while (cells.size <= at) cells += ""
            cells[at] = key
        }
        fun plain(key: String) = key !in c.spans && key !in c.styles
        val lead = parts.played?.takeIf { (loose || it !in shown.present) && plain(it) }
        val free = parts.free.firstOrNull { it in parts.games && plain(it) }
        val left = ArrayDeque(parts.games.filter { it != free && it != lead })
        val spans = HashMap<String, GridSpan>()
        fun game(span: GridSpan = GridSpan.ONE) {
            val key = left.removeFirstOrNull() ?: return
            val s = c.spans[key] ?: if (plain(key)) span else GridSpan.ONE
            put(key, s); if (s != GridSpan.ONE) spans[key] = s
        }
        if (lead != null) { put(lead, WIDE); spans[lead] = WIDE }
        game(); game()
        if (lanes > 1 && left.size > 2) game(TALL)
        parts.folder?.let { put(it, c.spans[it] ?: GridSpan.ONE) }
        free?.let { put(it) }
        game()
        if (left.size > 2) game(WIDE)
        while (left.isNotEmpty()) game()
        val here = cells.filter { it.isNotEmpty() }
        val order = if (loose) cells.toList() else {
            val columns = (taken.max() / lanes) + 1
            cells + List(columns * lanes - cells.size) { "" } + shown.slots
        }
        return c.copy(
            order = order, lanes = lanes, added = (c.added + here.filter { it.startsWith("game:") }).distinct(), spans = c.spans + spans,
            styles = if (free == null) c.styles else c.styles + (free to FolderStyle(shape = FolderStyle.SHAPE_FREE)),
        )
    }

    private fun ext(spans: Map<String, GridSpan>) = spans.mapValues { GridSlots.extent(it.value, false) }

    /** [key] can be [span] big where it is, over empty places alone. */
    private fun room(c: IconGridConfig, shown: GridShown, key: String, span: GridSpan): Boolean {
        val slots = if (c.order === shown.slots || c.order.size > shown.slots.size) c.order else shown.slots
        val at = slots.indexOf(key)
        return at >= 0 && empty(c, slots, shown.lanes, at, span, key)
    }

    /** The first place on the first page where [span] fits over empty places. */
    private fun spot(c: IconGridConfig, shown: GridShown, span: GridSpan): Int? =
        (0 until shown.lanes * ACROSS).firstOrNull { empty(c, shown.slots, shown.lanes, it, span, null) }

    private fun empty(c: IconGridConfig, slots: List<String>, lanes: Int, at: Int, span: GridSpan, key: String?): Boolean {
        val l = lanes.coerceAtLeast(1)
        val cells = GridSlots.cells(at, l, GridSlots.extent(span, false), ACROSS)?.takeIf { it.size == span.w * span.h } ?: return false
        val owners = GridSlots.owners(slots, l, ext(c.spans), ACROSS)
        // A key that isn't showing now (a hidden folder) has its place too.
        return cells.all { x -> (slots.getOrElse(x) { "" }.let { it.isEmpty() || it == key }) && owners.getOrElse(x) { -1 }.let { it < 0 || slots[it] == key } }
    }
}
