package io.github.zahakj.tandem.data

import kotlin.math.abs
import kotlin.math.ceil

/**
 * Bar icons in the Studio, as a board: the bar on top, and under it a shelf with a well for each other place (home,
 * dock, Start). The highlight is on one icon; picked up ([held]) that one goes where the pad or the finger takes it.
 * Nothing is kept until it is put down (ui/BarPicker.kt). Plain Kotlin, with [BarBoardFit] for where all of it stands.
 */
data class BarBoard(
    val bar: List<String>, val wells: List<Pair<OwnPlace, List<String>>>, val at: String?, val held: Boolean = false,
    /** How many icons each well has room for: one more than it holds. An icon in the hand keeps this as it was, so nothing around it moves, however many apps there are. */
    val rooms: List<Int> = wells.map { it.second.size + 1 },
) {
    val shelf: List<String> get() = wells.flatMap { it.second }
    val all: List<String> get() = bar + shelf

    fun place(id: String): OwnPlace? = if (id in bar) OwnPlace.Bar else wells.firstOrNull { id in it.second }?.first

    private fun without(id: String) = copy(bar = bar - id, wells = wells.map { (p, l) -> p to l - id })

    /** [id] in [place], in the bar as number [index]; null where the bar has no room for it. */
    fun put(id: String, place: OwnPlace, index: Int = Int.MAX_VALUE): BarBoard? {
        val off = without(id)
        if (place == OwnPlace.Bar) {
            if (off.bar.size >= OwnPlaces.BAR_MOST) return null
            return off.copy(bar = off.bar.toMutableList().apply { add(index.coerceIn(0, size), id) })
        }
        if (place(id) == place) return this
        if (wells.none { it.first == place }) return null
        return off.copy(wells = off.wells.map { (p, l) -> p to if (p == place) l + id else l })
    }

    /** Left or right: the highlight along its line, or what is held along the bar or on to the next well. Null at the end. */
    fun side(by: Int): BarBoard? {
        val id = at ?: return all.firstOrNull()?.let { copy(at = it) }
        val here = place(id) ?: return null
        if (!held) {
            val line = if (here == OwnPlace.Bar) bar else shelf
            return line.getOrNull(line.indexOf(id) + by)?.let { copy(at = it) }
        }
        if (here == OwnPlace.Bar) return (bar.indexOf(id) + by).takeIf { it in bar.indices }?.let { put(id, OwnPlace.Bar, it) }
        return wells.getOrNull(wells.indexOfFirst { it.first == here } + by)?.let { put(id, it.first) }
    }

    /** Up (-1) or down: [fit] says what stands over or under. Null where there is nothing, or the bar is full. */
    fun line(by: Int, fit: BarBoardFit): BarBoard? {
        val id = at ?: return null
        if (held) {
            val inBar = place(id) == OwnPlace.Bar
            return if (by < 0) if (inBar) null else put(id, OwnPlace.Bar, fit.barIndex(fit.spots[id]?.x ?: 0f, 0f))
            else if (inBar) put(id, OwnPlace.Start) else null
        }
        return fit.next(id, by)?.let { copy(at = it) }
    }

    companion object {
        fun of(s: OwnPlaces.State, spots: Boolean, at: String?): BarBoard {
            val bar = OwnPlaces.bar(s, spots)
            val left = OwnPlaces.ALL.filter { it !in bar && s.there(it) }
            // One that stands twice by hand is listed once, where it is first found.
            val home = if (spots) OwnPlaces.home(s).filter { it in left } else emptyList()
            val dock = if (s.dockOn) s.dock.mapNotNull(OwnPlaces::idOf).filter { it in left && it !in home } else emptyList()
            val wells = listOfNotNull(
                (OwnPlace.Home to home).takeIf { spots }, (OwnPlace.Dock to dock).takeIf { s.dockOn }, OwnPlace.Start to left - home.toSet() - dock.toSet(),
            )
            val b = BarBoard(bar, wells, null)
            return b.copy(at = at?.takeIf { it in b.all } ?: b.all.firstOrNull())
        }
    }
}

/** Where everything on a [BarBoard] stands in a room of [width] by [height] dp: icons of one size, never on each other. */
class BarBoardFit(
    val icon: Float, val bar: Box, val wells: List<Pair<OwnPlace, Box>>,
    /** The middle of each icon. */
    val spots: Map<String, Spot>,
    private val barLine: List<Spot>, private val order: List<String>,
) {
    data class Spot(val x: Float, val y: Float)
    data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
        fun has(px: Float, py: Float) = px in x..x + w && py in y..y + h
    }

    /** Which number in the bar is nearest to a point; 0 in an empty one. */
    fun barIndex(px: Float, py: Float): Int =
        barLine.indices.minByOrNull { i -> abs(barLine[i].x - px) + if (barLine.map { it.y }.distinct().size > 1) abs(barLine[i].y - py) * 2 else 0f } ?: 0

    /** The icon under a finger. */
    fun hit(px: Float, py: Float): String? =
        spots.entries.minByOrNull { (_, s) -> dist(s, px, py) }?.takeIf { (_, s) -> abs(s.x - px) <= icon * 0.7f && abs(s.y - py) <= icon * 0.7f }?.key

    /** The place under a finger; the nearest one between two. */
    fun placeAt(px: Float, py: Float): OwnPlace {
        if (py <= bar.y + bar.h + GAP / 2) return OwnPlace.Bar
        return wells.minBy { (_, b) -> maxOf(b.x - px, 0f, px - b.x - b.w) + maxOf(b.y - py, 0f, py - b.y - b.h) }.first
    }

    /** The nearest icon on the next line up or down. */
    fun next(id: String, by: Int): String? {
        val me = spots[id] ?: return null
        val on = order.mapNotNull { k -> spots[k]?.let { k to it } }.filter { (_, s) -> if (by < 0) s.y < me.y - icon / 2 else s.y > me.y + icon / 2 }
        val line = (if (by < 0) on.maxOfOrNull { it.second.y } else on.minOfOrNull { it.second.y }) ?: return null
        return on.filter { abs(it.second.y - line) < icon / 2 }.minByOrNull { abs(it.second.x - me.x) }?.first
    }

    private fun dist(s: Spot, px: Float, py: Float) = (s.x - px) * (s.x - px) + (s.y - py) * (s.y - py)

    companion object {
        const val LARGE = 58f
        private const val SMALL = 22f
        private const val EVEN = 32f
        private const val ONE_LINE = 36f
        private const val GAP = 12f
        private const val PAD = 10f
        /** What a well has room for at least, so that putting an icon down seldom changes the others. */
        private const val WELL_ROOM = 6

        /** [label]: the height of a well's word. Sizes are for the whole board however it is filled, so carrying an icon about never resizes the rest. */
        fun of(b: BarBoard, width: Float, height: Float, label: Float, rtl: Boolean): BarBoardFit {
            // Beside each other in one width; only where nearly everything is in one well does that one get more than the
            // others. Under each other where the room is narrow, unless it is too low for that as well.
            val ways = if (width >= 420f) listOf(Wells.Even to EVEN, Wells.Beside to SMALL) else listOf(Wells.Under to SMALL, Wells.Beside to SMALL)
            // The bar in one line as on the home, with smaller icons if need be; in two only where they would get too small.
            for (lines in 1..2) for ((way, least) in ways) {
                var size = LARGE
                while (size >= if (lines == 1) maxOf(least, ONE_LINE) else least) {
                    place(b, width, height, label, rtl, size, way, lines)?.let { return it }
                    size -= 2f
                }
            }
            // Nearly every app in one well of a low board: a little smaller still, sooner than over its edge.
            for (size in listOf(20f, 18f, 16f)) for ((way, _) in ways) place(b, width, height, label, rtl, size, way, 2)?.let { return it }
            return place(b, width, height, label, rtl, SMALL, ways.last().first, 2, force = true)!!
        }

        private enum class Wells { Even, Beside, Under }

        private fun place(b: BarBoard, width: Float, height: Float, label: Float, rtl: Boolean, icon: Float, way: Wells, barLines: Int, force: Boolean = false): BarBoardFit? {
            val step = icon * 1.24f
            val total = b.all.size
            // The bar has room for all it can hold.
            val most = minOf(OwnPlaces.BAR_MOST, total).coerceAtLeast(1)
            val across = ((width - PAD * 2) / step).toInt().coerceAtLeast(1)
            // The first of two lines holds the bar Tandem starts with.
            val perLine = if (barLines == 1) most else across.coerceIn(ceil(most / 2f).toInt(), maxOf(most - 1, 1))
            if (!force && (perLine > across || barLines == 2 && perLine < minOf(OwnPlaces.BAR.size, most - 1))) return null
            val barH = barLines * step + PAD
            val shelfY = barH + GAP
            val shelfH = height - shelfY
            val even = way == Wells.Even
            val n = b.wells.size
            val spots = HashMap<String, Spot>()
            val wells = ArrayList<Pair<OwnPlace, Box>>()
            if (way != Wells.Under) {
                val lines = ((shelfH - label - PAD) / step).toInt()
                if (lines < 1 && !force) return null
                val rows = lines.coerceIn(1, 3)
                val room = width - GAP * (n - 1)
                // All as wide as each other whatever they hold: a well never moves while an icon is carried past it.
                val need = b.rooms.map { r -> if (even) room / n else maxOf(ceil(r / rows.toFloat()) * step + PAD * 2, 84f) }
                if (!force && need.sum() > room + 0.1f) return null
                val spare = (room - need.sum()).coerceAtLeast(0f) / n
                fun across(w: Float) = ((w - PAD * 2) / step + 0.001f).toInt().coerceAtLeast(1)
                if (even && across(room / n) * rows < maxOf(b.rooms.max(), WELL_ROOM)) return null
                val h = label + rows * step + PAD
                var x = 0f
                b.wells.forEachIndexed { i, (p, l) ->
                    val w = need[i] + spare
                    val c = across(w)
                    wells += p to Box(x, shelfY, w, h)
                    l.forEachIndexed { k, id -> spots[id] = Spot(x + PAD + (k % c + 0.5f) * step, shelfY + label + (k / c + 0.5f) * step) }
                    x += w + GAP
                }
            } else {
                val rows = b.rooms.map { r -> ceil(r / across.toFloat()).toInt() }
                val gap = GAP / 2
                val need = rows.sum() * step + n * (label + PAD / 2) + gap * (n - 1)
                if (need > shelfH && !force) return null
                var y = shelfY
                b.wells.forEachIndexed { i, (p, l) ->
                    val h = label + rows[i] * step + PAD / 2
                    wells += p to Box(0f, y, width, h)
                    l.forEachIndexed { k, id -> spots[id] = Spot(PAD + (k % across + 0.5f) * step, y + label + (k / across + 0.5f) * step) }
                    y += h + gap
                }
            }
            // The bar's own icons, in its middle as on the home.
            val barW = (perLine * step + PAD * 2).coerceAtMost(width)
            // One line of them stands in the middle of a bar with room for two.
            val down = (barLines - ((b.bar.size - 1) / perLine + 1).coerceIn(1, barLines)) * step / 2
            val line = b.bar.indices.map { i ->
                val inLine = if (i / perLine < (b.bar.size - 1) / perLine) perLine else b.bar.size - (b.bar.size - 1) / perLine * perLine
                Spot(width / 2 + (i % perLine - (inLine - 1) / 2f) * step, PAD / 2 + down + (i / perLine + 0.5f) * step)
            }
            b.bar.forEachIndexed { i, id -> spots[id] = line[i] }
            fun Spot.turned() = if (rtl) copy(x = width - x) else this
            fun Box.turned() = if (rtl) copy(x = width - x - w) else this
            return BarBoardFit(
                icon, Box((width - barW) / 2, 0f, barW, barH), wells.map { it.first to it.second.turned() },
                spots.mapValues { it.value.turned() }, line.map { it.turned() }, b.all,
            )
        }
    }
}
