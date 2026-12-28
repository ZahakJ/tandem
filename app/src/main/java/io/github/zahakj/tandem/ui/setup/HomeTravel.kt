package io.github.zahakj.tandem.ui.setup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.zahakj.tandem.ui.LocalSlotAsleep
import io.github.zahakj.tandem.ui.SwapFx
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min

/*
 * Another layout tried on the home: what is on both (the systems, the games) travels to its new place and size, and
 * only the rest fades. The old and the new home are both finished pictures by then, cut into their tiles, so nothing
 * is composed while they move. A change on the way turns every tile from where it is.
 */

/** One tile's way. [lead]: its x runs ahead (1), its y does (-1), or both together (0). */
internal class Leg(val key: String, val from: Rect, val to: Rect, val game: Boolean, var after: Float = 0f, var lead: Int = 0) {
    /** Where it is at [t] ms. */
    fun at(t: Float): Rect {
        val p = ((t - after) / TravelPlan.MOVE).coerceIn(0f, 1f)
        val early = Travel.transform((p / 0.66f).coerceIn(0f, 1f))
        val late = Travel.transform(((p - 0.34f) / 0.66f).coerceIn(0f, 1f))
        val e = Travel.transform(p)
        val x = if (lead > 0) early else if (lead < 0) late else e
        val y = if (lead < 0) early else if (lead > 0) late else e
        val w = mix(from.width, to.width, e)
        val h = mix(from.height, to.height, e)
        val cx = mix(from.center.x, to.center.x, x)
        val cy = mix(from.center.y, to.center.y, y)
        return Rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
    }
    private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
}

/** Gives every tile a start and a way on which they pass over each other, and over the games, as little as can be. */
internal object TravelPlan {
    const val MOVE = 360f
    /** Games that get smaller go first, so there is room where they were; where they grow, the tiles make room first. */
    const val FIRST = 80f

    fun plan(legs: List<Leg>) {
        val order = legs.filter { !it.game }.sortedWith(compareBy({ (it.to.top / it.to.height.coerceAtLeast(1f)).toInt() }, { it.to.left }))
        var best = Float.MAX_VALUE
        var pick = Triple(0, 0f, false)
        var tilesFirst = false
        for (first in booleanArrayOf(false, true)) for (lead in intArrayOf(0, 1, -1)) for (step in floatArrayOf(20f, 0f, 8f)) for (back in booleanArrayOf(false, true)) {
            set(legs, order, lead, step, back, first)
            val c = crossing(legs)
            if (c < best - 0.02f) { best = c; pick = Triple(lead, step, back); tilesFirst = first }
        }
        set(legs, order, pick.first, pick.second, pick.third, tilesFirst)
    }

    private fun set(legs: List<Leg>, order: List<Leg>, lead: Int, step: Float, back: Boolean, tilesFirst: Boolean) {
        for (l in legs) if (l.game) l.after = if (tilesFirst) FIRST + min((order.size - 1) * step, 160f) / 2 else 0f
        order.forEachIndexed { i, l -> l.lead = lead; l.after = (if (tilesFirst) 0f else FIRST) + min((if (back) order.size - 1 - i else i) * step, 160f) }
    }

    /** How much of a tile lies over another, summed over the way. What overlaps at rest already is no crossing. */
    fun crossing(legs: List<Leg>): Float {
        val end = legs.maxOfOrNull { it.after + MOVE } ?: return 0f
        var sum = 0f
        val now = arrayOfNulls<Rect>(legs.size)
        for (s in 1..11) {
            val t = end * s / 12
            legs.forEachIndexed { i, l -> now[i] = l.at(t) }
            for (i in legs.indices) for (j in i + 1 until legs.size) {
                val a = now[i]!!; val b = now[j]!!
                val w = min(a.right, b.right) - max(a.left, b.left)
                val h = min(a.bottom, b.bottom) - max(a.top, b.top)
                if (w > 0 && h > 0) sum += w * h / min(a.width * a.height, b.width * b.height).coerceAtLeast(1f)
            }
        }
        return sum / 11
    }
}

internal object HomeTravel {
    /** The home's tiles are asked where they are. */
    var watching by mutableStateOf(false)

    class Spot(val coords: LayoutCoordinates, val asleep: () -> Boolean, val game: Boolean)
    val spots = HashMap<Any, Pair<String, Spot>>()

    /** A home as it was: its picture and where its tiles lie in it. */
    private class Home(val picture: ImageBitmap, val tiles: Map<String, Pair<Rect, Boolean>>) {
        val holes = Path().apply { for ((r, _) in tiles.values) addRect(r) }
    }
    private class Piece(val leg: Leg, /** What it looked like, and what it will. */ val old: Pair<ImageBitmap, Rect>?, val new: Pair<ImageBitmap, Rect>?)

    /** What is drawn in the home's place; null: the home itself. */
    private class Show(val pieces: List<Piece>, val old: Home, val new: Home?, val restFrom: Float) {
        /** They have nothing to travel. */
        val plain = new != null && pieces.none { it.old != null && it.new != null }
        val end = max(400f, pieces.maxOfOrNull { it.leg.after + TravelPlan.MOVE } ?: 0f)
    }
    private var show by mutableStateOf<Show?>(null)
    private val clock = mutableFloatStateOf(0f)

    val on: Boolean get() = show != null

    /** Covers of the home on that are not there yet: its picture is taken a moment later for them. */
    private var coming = 0

    @Composable
    fun Awaited() {
        val asleep = LocalSlotAsleep.current()
        DisposableEffect(asleep) { if (!asleep) coming++; onDispose { if (!asleep) coming-- } }
    }

    private fun tiles(screen: Rect): Map<String, Pair<Rect, Boolean>> =
        apart(spots.values.filter { (_, s) -> s.coords.isAttached && !s.asleep() }.map { (key, s) -> Triple(key, s.coords.boundsInRoot(), s.game) }.filter { it.second.overlaps(screen) })

    /**
     * What can travel by itself. Tiles that stand partly over each other (a fan of covers) have no whole picture, and
     * would leave a hole among the others: they go with the rest, and so does one inside a larger one.
     */
    internal fun apart(all: List<Triple<String, Rect, Boolean>>): Map<String, Pair<Rect, Boolean>> {
        val out = LinkedHashMap<String, Pair<Rect, Boolean>>()
        val seen = all.filter { (_, r, _) -> r.width >= 12f && r.height >= 12f }
        for ((i, one) in seen.withIndex()) {
            val (key, r, game) = one
            val alone = seen.withIndex().none { (j, o) ->
                if (j == i) return@none false
                val under = covered(r, o.second); val over = covered(o.second, r)
                if (o.first == key && under > 0.9f && over > 0.9f) false else if (over > 0.9f && under < 0.9f) false else under > 0.1f || over > 0.1f
            }
            // A game or system that is there more than once goes by its largest tile.
            if (alone && (out[key]?.first?.let { it.width * it.height } ?: 0f) < r.width * r.height) out[key] = r to game
        }
        return out
    }

    /** A game's cover in sight on the home, and the larger ones that stand before it. */
    data class Cover(val rect: Rect, val before: List<Rect>)

    /** The covers in sight on the home, as they are read. */
    fun covers(screen: Rect, rtl: Boolean): List<Cover> =
        inOrder(spots.values.map { it.second }.filter { it.game && it.coords.isAttached && !it.asleep() }.map { it.coords.boundsInRoot() }.filter { it.overlaps(screen) }, rtl)

    internal fun inOrder(all: List<Rect>, rtl: Boolean): List<Cover> {
        // Not the tiny ones an app or a list has beside the covers.
        val least = (all.maxOfOrNull { it.width } ?: 0f) * 0.3f
        val seen = all.filter { it.width >= least && it.height >= least && it.width >= 24f }.distinct()
        return seen.map { r -> Cover(r, seen.filter { it.width * it.height > r.width * r.height && it.overlaps(r) }) }
            .sortedWith(compareBy({ (it.rect.top / 80f).toInt() }, { if (rtl) -it.rect.right else it.rect.left }))
    }

    /** How much of [a] lies under [b]. */
    private fun covered(a: Rect, b: Rect): Float {
        val c = a.intersect(b)
        return if (c.width <= 0f || c.height <= 0f) 0f else c.width * c.height / (a.width * a.height)
    }

    private suspend fun picture(): ImageBitmap? = SwapFx.capturers[homeSlot]?.let { c -> withTimeoutOrNull(200) { runCatching { c() }.getOrNull() } }

    /** Puts [change] on with everything travelling; false (nothing changed) when no picture can be had. Cancelled on its way, the next one goes on from there. */
    suspend fun run(change: () -> Unit): Boolean {
        val was = show
        val t = clock.floatValue
        val before = if (was?.new != null) null else (was?.old ?: picture()?.let { Home(it, tiles(it.area())) } ?: return false)
        // Up in the old home's place before the new one is composed.
        if (before != null) { clock.floatValue = 0f; show = Show(before.tiles.map { (k, v) -> Piece(Leg(k, v.first, v.first, v.second), before.picture to v.first, null) }, before, null, 1f) }
        change()
        // Composed, its first card highlighted and in sight.
        repeat(5) { withFrameNanos { } }
        for (i in 0 until 12) { if (coming == 0) break; withFrameNanos { } }
        val pic = picture()
        if (pic == null) { stop(); return true }
        val to = Home(pic, tiles(pic.area()))
        val pieces = ArrayList<Piece>()
        // Where each stands now, and the picture it has there.
        val here: Map<String, Triple<Rect, Boolean, Pair<ImageBitmap, Rect>>> =
            if (before != null) before.tiles.mapValues { (_, v) -> Triple(v.first, v.second, before.picture to v.first) }
            else was!!.pieces.mapNotNull { p -> (p.new ?: p.old)?.let { p.leg.key to Triple(p.leg.at(t), p.leg.game, it) } }.toMap()
        var late = 120f
        for ((k, v) in to.tiles) {
            val h = here[k]
            if (h != null) pieces += Piece(Leg(k, h.first, v.first, v.second), h.third, pic to v.first)
            else {
                // New on this home: it grows out of its place once the others are on their way.
                pieces += Piece(Leg(k, v.first.deflate(min(v.first.width, v.first.height) * 0.08f), v.first, true, after = late), null, pic to v.first)
                late = min(late + 20f, 220f)
            }
        }
        TravelPlan.plan(pieces.filter { it.old != null }.map { it.leg })
        // What isn't on the new one fades where it is, with the rest of the old picture.
        val left = here.filterKeys { it !in to.tiles }.map { (k, h) -> Piece(Leg(k, h.first, h.first, h.second), h.third, null) }
        clock.floatValue = 0f
        val s = Show(left + pieces.sortedBy { it.leg.game }, before ?: was!!.new!!, to, if (before != null) 1f else restNew(t))
        show = s
        var from = 0L
        while (clock.floatValue < s.end) withFrameNanos { now -> if (from == 0L) from = now; clock.floatValue = (now - from) / 1_000_000f }
        show = null
        return true
    }

    fun stop() { show = null; clock.floatValue = 0f }

    private fun ImageBitmap.area() = Rect(0f, 0f, width.toFloat(), height.toFloat())
    private fun restNew(t: Float) = ((t - 60f) / 180f).coerceIn(0f, 1f)

    @Composable
    fun Overlay() {
        val s = show ?: return
        Canvas(Modifier.fillMaxSize()) {
            val t = clock.floatValue
            val out = if (s.new == null) 1f else s.restFrom * (1f - (t / 280f).coerceIn(0f, 1f))
            if (s.plain) {
                // Nothing is on both: one picture goes as the other comes, over the home's own background.
                drawImage(s.old.picture, alpha = 1f - Travel.transform(((t - 60f) / 260f).coerceIn(0f, 1f)))
                drawImage(s.new!!.picture, alpha = Travel.transform((t / 260f).coerceIn(0f, 1f)))
                return@Canvas
            }
            rest(s.old, out)
            s.new?.let { rest(it, restNew(t)) }
            for (p in s.pieces) {
                val r = p.leg.at(t)
                val k = ((t - p.leg.after) / TravelPlan.MOVE).coerceIn(0f, 1f)
                val shape = Path().apply { addRoundRect(RoundRect(r, CornerRadius(min(r.width, r.height) * 0.14f))) }
                clipPath(shape) {
                    p.old?.let { cut(it, r, if (p.new == null && s.new != null) out else 1f) }
                    p.new?.let { cut(it, r, k) }
                }
            }
        }
    }

    private fun DrawScope.rest(h: Home, a: Float) { if (a > 0.004f) clipPath(h.holes, ClipOp.Difference) { drawImage(h.picture, alpha = a) } }

    private fun DrawScope.cut(of: Pair<ImageBitmap, Rect>, to: Rect, a: Float) {
        if (a <= 0f) return
        val (img, r) = of
        // Part of it may have been off the screen: then what there is of it, in its place.
        val c = r.intersect(Rect(0f, 0f, img.width.toFloat(), img.height.toFloat()))
        if (c.width < 1f || c.height < 1f) return
        val kx = to.width / r.width; val ky = to.height / r.height
        val at = Offset(to.left + (c.left - r.left) * kx, to.top + (c.top - r.top) * ky)
        drawImage(
            img, IntOffset(c.left.toInt(), c.top.toInt()), IntSize(c.width.toInt().coerceAtLeast(1), c.height.toInt().coerceAtLeast(1)),
            IntOffset(at.x.toInt(), at.y.toInt()), IntSize((c.width * kx + 0.99f).toInt().coerceAtLeast(1), (c.height * ky + 0.99f).toInt().coerceAtLeast(1)), alpha = a,
        )
    }
}

/** This is [key]'s tile on the home, for its way to another layout ([HomeTravel]). */
internal fun Modifier.travels(key: String, game: Boolean = false): Modifier = if (!HomeTravel.watching) this else composed {
    val asleep = LocalSlotAsleep.current
    val id = remember { Any() }
    DisposableEffect(key) { onDispose { HomeTravel.spots.remove(id) } }
    onGloballyPositioned { HomeTravel.spots[id] = key to HomeTravel.Spot(it, asleep, game) }
}
