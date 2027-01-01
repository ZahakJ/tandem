package io.github.zahakj.tandem.bottom

/*
 * Pages without boxes: the game's art along the top, words, figures and lines on the ground under it. All of it is
 * ordinary data: styles a piece can have, a theme made from the art, a background, and a measure for the page's rows.
 * Tandem's game page and Monitor are made of nothing else, so anybody can build the same (ui/OpenPieces.kt draws).
 *
 * A Tandem from before these reads the measure as squares and each style as the kind's usual one.
 */

/** The ways a piece looks without a box. */
object OpenStyle {
    /** Words, figures and lines on the page's ground. */
    const val OPEN = "open"
    /** The frame rate, as large as its place. */
    const val LARGE = "large"
    /** Buttons under each other, a line each. */
    const val ROWS = "rows"
    /** Buttons side by side, each on a little ground of its own. */
    const val WIDE = "wide"
    /** Brightness and volume as lines. */
    const val LINES = "lines"

    private val all = setOf(OPEN, LARGE, ROWS, WIDE, LINES)

    /** The music's own "open" is another thing: the same piece without its card, on every page (ui/MusicPiece.kt). */
    fun has(p: Piece): Boolean = p.kind != Kinds.MUSIC && p.style in all

    /** The open styles [p] can have; none for a kind that has no such drawing. */
    fun of(kind: String, set: String?): List<String> = when (kind) {
        Kinds.TITLE, Kinds.GRAPH, Kinds.READINGS, Kinds.PICTURE, Kinds.TROPHIES, Kinds.PIP -> listOf(OPEN)
        Kinds.FRAMES -> listOf(LARGE)
        Kinds.BUTTONS -> if (set == "levels") listOf(LINES) else listOf(ROWS, WIDE)
        else -> emptyList()
    }
}

/**
 * How tall the rows of a page measured to fit are: each as tall as what is in it, and the title's (which carries the
 * art) has what is left. In dp. Pure.
 */
object FitRows {
    /** What a piece asks for: [units] lines of buttons, which come closer on a low screen, and [fixed] dp that don't. [grows]: it has use for more. */
    data class Need(val units: Int = 0, val fixed: Float = 0f, val grows: Boolean = false)

    /** The rows' tops and heights, five of each; a row nothing is in has no height. [unit]: a line of buttons. */
    class Laid(val tops: FloatArray, val heights: FloatArray, val unit: Float) {
        fun top(p: Piece): Float = tops[p.y]
        fun height(p: Piece): Float = tops[p.y + p.h - 1] + heights[p.y + p.h - 1] - tops[p.y]
        /** The row at [y] dp down; under the last that has something in it, the free one after it. */
        fun row(y: Float): Int {
            val used = heights.indices.filter { heights[it] > 0f }
            val last = used.lastOrNull() ?: return 0
            if (y > tops[last] + heights[last]) return (last + 1).coerceAtMost(heights.size - 1)
            return used.lastOrNull { y >= tops[it] } ?: used.first()
        }
    }

    /** The levels without a box whose place among [rows] is the page's foot, [top] dp down and [high] dp tall, give or take a pixel; null when they lie anywhere else. */
    fun onFoot(pieces: List<Piece>, rows: Laid, top: Float, high: Float): Piece? = pieces.firstOrNull {
        it.kind == Kinds.BUTTONS && it.style == OpenStyle.LINES && kotlin.math.abs(rows.top(it) - top) < 1f && kotlin.math.abs(rows.height(it) - high) < 1f
    }

    const val GAP = 12f
    /** Over the levels, which have room of their own round their line. */
    const val GAP_LEVELS = 8f
    const val FOOT = 14f
    /** The most of the page the title's rows take while something else can have the rest. */
    const val MOST_TITLE = 0.56f

    /** [head]: the page's header. Only the title without a box, which stands low on the art, goes up behind it; any other first row begins under it. */
    fun of(pieces: List<Piece>, high: Float, line: Float, most: Float = MOST_TITLE, head: Float = 0f, need: (Piece) -> Need): Laid {
        val rows = BottomGrid.ROWS
        val all = pieces.filter { it.kind != Kinds.STICKER }
        val used = (0 until rows).filter { y -> all.any { y >= it.y && y < it.y + it.h } }
        val tops = FloatArray(rows); val heights = FloatArray(rows)
        if (used.isEmpty()) return Laid(tops, heights, line)
        val needs = all.associateWith(need)
        // In a box the title is a card like any other.
        fun isTitle(y: Int) = all.any { it.kind == Kinds.TITLE && OpenStyle.has(it) && y >= it.y && y < it.y + it.h }
        val over = if (isTitle(used[0])) 0f else head
        fun isLevels(y: Int) = all.filter { y >= it.y && y < it.y + it.h }.let { r -> r.isNotEmpty() && r.all { it.kind == Kinds.BUTTONS && it.dial("set") == "levels" } }
        // The title ends in air of its own, so nothing lies between it and what comes under it; the levels keep theirs.
        val gap = FloatArray(rows) { y -> val i = used.indexOf(y); if (i <= 0) 0f else if (isLevels(y)) GAP_LEVELS else if (isTitle(used[i - 1])) 0f else GAP }
        val room = (high - over - FOOT - gap.sum()).coerceAtLeast(0f)

        /** The least of every row with a line of buttons [unit] tall: small pieces first, a tall one adds only what its rows still lack. */
        fun least(unit: Float): FloatArray {
            val h = FloatArray(rows)
            for (p in all.sortedBy { it.h }) {
                val mine = (p.y until p.y + p.h).filter { it in used }
                val between = mine.drop(1).sumOf { gap[it].toDouble() }.toFloat()
                val lacks = needs.getValue(p).let { it.units * unit + it.fixed } - between - mine.sumOf { h[it].toDouble() }.toFloat()
                if (lacks <= 0f) continue
                // To the rows that nothing has asked for yet, else to all of its own alike.
                val to = mine.filter { h[it] == 0f }.ifEmpty { mine }
                for (y in to) h[y] += lacks / to.size
            }
            return h
        }

        var unit = line
        var h = least(unit)
        if (h.sum() > room) {
            val none = least(0f).sum()
            val per = (h.sum() - none) / line
            unit = if (per > 0f) ((room - none) / per).coerceIn(line * 0.5f, line) else line
            h = least(unit)
            // Still too much for this screen: everything a little less, and nothing over the edge.
            if (h.sum() > room && h.sum() > 0f) { val by = room / h.sum(); for (y in used) h[y] *= by }
        }
        var spare = room - h.sum()
        fun give(to: List<Int>, most: Float) {
            if (to.isEmpty() || spare <= 0.01f) return
            val more = minOf(spare, (most - to.sumOf { h[it].toDouble() }.toFloat()).coerceAtLeast(0f))
            for (y in to) h[y] += more / to.size
            spare -= more
        }
        val titles = used.filter(::isTitle)
        val others = used.filter { y -> y !in titles && all.any { p -> needs.getValue(p).grows && y >= p.y && y < p.y + p.h } }
        give(titles, if (titles.size == used.size) room else maxOf(high * most, titles.sumOf { h[it].toDouble() }.toFloat()))
        give(others, Float.MAX_VALUE)
        if (titles.isEmpty()) give(used.filterNot(::isLevels).ifEmpty { used }, Float.MAX_VALUE)
        // What nobody has use for lies over the levels, which stay at the foot.
        var at = over
        for ((i, y) in used.withIndex()) {
            at += gap[y]
            if (i == used.size - 1 && used.size > 1 && isLevels(y)) at += spare.coerceAtLeast(0f)
            tops[y] = at; heights[y] = h[y]; at += h[y]
        }
        for (y in 0 until rows) if (y !in used) tops[y] = used.lastOrNull { it < y }?.let { tops[it] + heights[it] } ?: over
        return Laid(tops, heights, unit)
    }
}

/**
 * The way back to what Tandem ships. A page and its pieces keep the ids they shipped with in the player's own copy, so
 * where they came from is known without anything more in the file, after a restart too. Nothing here writes: the shipped
 * setups are never changed, and the player's own stays as it is until something new is saved.
 */
object Original {
    /** The page [page] came from, or null when it is the player's from the start. */
    fun page(page: Page): Page? = BuiltIn.page(page.id)

    /** [piece] of [page] as it shipped, or null for one the player added. A page still on squares gets the pieces it had on squares, never one without a box. */
    fun piece(page: Page, piece: Piece): Piece? =
        page(page)?.let { o -> if (page.fits == o.fits) settled(o) else if (page.id == BottomIds.PAGE_PLAY) Squares.of(BuiltIn.oldPlay) else null }?.pieces?.firstOrNull { it.id == piece.id && it.kind == piece.kind }

    private fun settled(p: Page) = if (p.classic) Squares.of(p) else p

    /** Whether [page] is as it shipped (a built-in one on its squares counts: no piece of it was changed; so does one that keeps the art as its ground among others). */
    fun untouched(page: Page): Boolean = page(page)?.let { o -> page.name == o.name && (page.copy(ground = o.ground) == o || (o.classic && page.pieces == settled(o).pieces)) } == true

    /** [page] with only the piece [id] as it shipped, the others making room as for any move; null when it can't be, or already is. */
    fun back(page: Page, id: String): Page? {
        val now = page.pieces.firstOrNull { it.id == id } ?: return null
        val was = piece(page, now) ?: return null
        if (now == was) return null
        val placed = PageEdit.place(page, id, was.x, was.y, was.w, was.h) ?: return null
        return placed.copy(pieces = placed.pieces.map { if (it.id == id) was.copy(group = it.group) else it })
    }

    /** The shipped setup [s] came from: the one that has the most of its pages, itself when it is one of Tandem's. */
    fun setup(s: Setup): Setup? = BuiltIn.setup(s.id) ?: s.pages?.map { it.id }?.toSet().orEmpty().let { mine ->
        fun shares(b: Setup) = b.pages.orEmpty().count { it.id in mine }
        BuiltIn.setups.filter { shares(it) > 0 }.maxWithOrNull(compareBy<Setup> { shares(it) }.thenByDescending { it.pages.orEmpty().size })
    }

    /**
     * [s] with the page [id] as it shipped, on the look and the background it shipped with. When nothing else of the
     * setup differs from Tandem's, that is Tandem's own setup; else a new one of the player's named [as], so the stored
     * one stays in the list. Among pages of another origin the setup's look stays theirs: a page made for the art keeps the
     * art as a ground of its own. Null when the page is the player's own.
     */
    fun back(s: Setup, id: String, `as`: String): Setup? {
        val from = setup(s)?.takeIf { b -> b.pages.orEmpty().any { it.id == id } } ?: BuiltIn.setups.firstOrNull { b -> b.pages.orEmpty().any { it.id == id } } ?: return null
        val page = from.pages!!.first { it.id == id }
        val w = Whole.of(s)
        if (w.pages.any { p -> from.pages.none { it.id == p.id } }) {
            val onArt = page.fits && from.background?.kind == "top" && (w.look.theme != BottomIds.THEME_ART || w.background.kind != "top")
            return Setup(id = `as`, name = s.name, pages = w.pages.map { if (it.id == id) (if (onArt) page.copy(ground = Page.GROUND_ART) else page) else it }, look = w.look, background = w.background, motion = w.motion)
        }
        val next = w.pages.map { if (it.id == id) page else it }
        if (next == from.pages) return from
        return Setup(id = `as`, name = s.name, pages = next, look = from.look, background = from.background, motion = w.motion)
    }
}
