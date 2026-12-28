package io.github.zahakj.tandem.ui

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.github.zahakj.tandem.BuildConfig
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.SizeNotes
import io.github.zahakj.tandem.data.SizeSteps
import io.github.zahakj.tandem.data.Store
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/*
 * A widget once stayed drawn larger than its place after an app was opened (issue #99), and nothing told why. So Tandem looks
 * by itself: a moment after something happened to the home, with everything at rest, each tile, widget and dock icon is
 * measured once as it is drawn, through every layer, against the size it was laid out at. One that is off, and still is a
 * second later, is written down for the bug report ([SizeNotes]) with what the layers held. It only notes: nothing is put
 * right here.
 *
 * Nothing runs at rest: no clock, nothing in a frame, a look or two after each event.
 */
internal object SizeWatch {
    /** One thing on the home. What it can tell is asked for only by a look. */
    class Seen(val key: String, val kind: String) {
        var span: GridSpan = GridSpan.ONE
        var grid: Grid? = null
        /** The size it is meant to be drawn at, of the one it is laid out at, where the grid doesn't say. */
        var meant: () -> Float = { 1f }
        /** It has the highlight. */
        var lit = false
        /** What the layer of its highlight holds. */
        var layers: (() -> String)? = null
        /** How far it is raised, being moved. */
        var raised: () -> Float = { 0f }
        /** In its cell, and inside the highlight's layer. */
        var cell: Node? = null
        var card: Node? = null
        val node: Node? get() = card ?: cell
    }

    /** What a grid's tiles share. */
    class Grid {
        var zoom: TileZoom? = null
        var row: RowGlide? = null
        var form: RowForm? = null
        var keys: List<String> = emptyList()
        var lanes = 0
        var mode = ""
        var slot = ScreenSlot.Top
        var scrolling: () -> Boolean = { false }

        /** One row draws its tiles smaller the farther they are from the highlight. */
        fun meant(key: String): Float {
            val s = form ?: return 1f
            val g = row ?: return 1f
            val i = keys.indexOf(key).takeIf { it >= 0 } ?: return 1f
            val w = g.width(i).toFloat()
            return g.sizeOf(i + (w - 1f) / 2f, w, s) * s.slot / s.chosen
        }
    }

    /** One measured: [scale] of what it should be; the sizes are in px. */
    private class Size(val seen: Seen, val node: Node, val scale: Float, val w: Int, val h: Int, val drawnW: Float, val drawnH: Float)

    private val nodes = LinkedHashSet<Node>()
    private val grids = ArrayList<Grid>()
    private val steps = SizeSteps(SystemClock::uptimeMillis)
    private val hand by lazy { Handler(Looper.getMainLooper()) }
    private var notes: SizeNotes? = null

    /** Off at the look before. */
    private var before: Set<String> = emptySet()
    private var tries = 0
    /** Looks taken again since the event because something was off: other things each time must not make it go on for good. */
    private var again = 0
    /** Written down already, and it stayed: not written again and again. */
    private val left = HashSet<String>()
    /** The sizes at the last look, for a report made when the home isn't there to be measured. */
    private var last: List<String> = emptyList()
    private var lastAt = 0L

    /** What is on show and can be asked, for the tests. */
    internal val there: List<Seen> get() = nodes.map { it.of }.distinct()
    /** Looks taken, for the tests. */
    internal var looks = 0
        private set

    fun init(ctx: Context) { if (notes == null) notes = SizeNotes(File(ctx.noBackupFilesDir, "sizes.txt")) }

    /** [step] (Tandem's own words, never a name) happened: noted, and with [look] a look is taken once everything rests. */
    fun after(step: String, look: Boolean = true) {
        if (Looper.myLooper() != Looper.getMainLooper()) { hand.post { after(step, look) }; return }
        steps.add(step)
        if (!look) return
        before = emptySet()
        tries = 0
        again = 0
        soon()
    }

    private fun soon() { hand.removeCallbacks(look); hand.postDelayed(look, WAIT) }

    /** Something is open over the home, or a tile is in hand: its closing is looked at instead. */
    private fun busy(): Boolean =
        Nav.route != Route.Home || Nav.overlayOpen || Layers.count > 0 || StartMenu.open || Places.open || IconGrid.menu != null || IconGrid.moving != null ||
            IconGrid.selecting != null || IconGrid.openFolder != null || FolderPopup.route != null || GridDrag.drag != null

    /** Something is on its way; it ends by itself. */
    private fun moving(): Boolean = SwapFx.busy || IconGrid.zooming || ThemeFade.through || GridDrag.landing != null ||
        grids.any { it.scrolling() || it.zoom?.let { z -> z.gliding || z.landing } == true }

    private val look = Runnable { Snapshot.withoutReadObservation { take() } }

    private fun take() {
        looks++
        if (busy()) return
        if (moving()) { if (++tries < TRIES) soon(); return }
        val all = measured()
        if (all.isNotEmpty()) { last = sizes(all); lastAt = SystemClock.uptimeMillis() }
        val off = all.filter { off(it) && it.seen.key !in left }
        val still = off.filter { it.seen.key in before }
        before = if (still.isEmpty()) off.mapTo(HashSet()) { it.seen.key } else emptySet()
        if (still.isNotEmpty()) found(still) else if (off.isNotEmpty() && ++again < TRIES) soon()
    }

    private fun off(s: Size) = abs(s.scale - 1f) > OFF && !s.seen.lit

    /** Written down, with what a last look a moment later says. */
    private fun found(off: List<Size>) {
        val head = head()
        val said = off.take(MOST).map { describe(it) }
        hand.postDelayed({
            val now = Snapshot.withoutReadObservation { measured() }.groupBy { it.seen.key }
            fun word(o: Size): String {
                val a = now[o.seen.key] ?: return "not there any more"
                val bad = a.firstOrNull { off(it) } ?: return "its own size"
                left += o.seen.key
                return "still ${n(bad.scale)}"
            }
            val ends = off.map { "a second later: " + word(it) }
            write(head + said.indices.joinToString("") { "\n${said[it]}\n  ${ends[it]}" } + if (off.size > MOST) "\nand ${off.size - MOST} more" else "")
        }, WAIT)
    }

    private fun write(text: String) {
        val to = notes ?: return
        Thread({ runCatching { to.add(text) } }, "tandem-sizes").start()
    }

    /** Everything on show; a widget by its card, where it has one. */
    private fun measured(): List<Size> = nodes.filter { it.of.node === it }.mapNotNull { measure(it) }

    private fun measure(node: Node): Size? {
        val c = node.at?.takeIf { it.isAttached && it.size.width > 3 && it.size.height > 3 } ?: return null
        // A window behind an app draws nothing: what stopped halfway there is not wrong.
        if (node.view().windowVisibility != View.VISIBLE) return null
        val (w, h) = across(c)
        val s = node.of
        return Size(s, node, w / c.size.width / (s.grid?.meant(s.key) ?: s.meant()), c.size.width, c.size.height, w, h)
    }

    /** How wide and high [c] is drawn, in px of its window. */
    private fun across(c: LayoutCoordinates): Pair<Float, Float> {
        val o = c.localToRoot(Offset.Zero)
        val x = c.localToRoot(Offset(c.size.width.toFloat(), 0f)) - o
        val y = c.localToRoot(Offset(0f, c.size.height.toFloat())) - o
        return hypot(x.x, x.y) to hypot(y.x, y.y)
    }

    // ---- The words. Numbers, and Tandem's own names for things: never one of the player's. ----

    private fun n(v: Float): String = String.format(Locale.ROOT, "%.2f", v)

    private fun head(): String {
        val s = Store.settings
        val l = s.look
        val t = Themes.live
        return "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())}, Tandem ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "  layout ${l.homeLayout}, rows ${l.gridRows}, ${l.gridRowsBelow} below, one row ${l.oneRow != null}, swapped ${l.swapScreens}, one screen ${ScreenRoles.oneScreen}\n" +
            "  growth ${n(t.focusScale)}, highlight ${t.highlight.name}, travelling ${l.highlightTravel}, animation ${t.animation.name}, reduce motion ${s.reduceMotion}\n" +
            "  before it: ${steps.text()}"
    }

    /** A widget's kind comes from a file, which may be somebody else's: only Tandem's own kinds are written, any other is "widget". */
    private fun name(s: Seen) = (if (s.kind.startsWith(WIDGET) && WidgetKinds.byId(s.kind.removePrefix(WIDGET)) == null) "widget" else s.kind) + " ${s.span.w}x${s.span.h}"

    private fun describe(s: Size): String {
        val it = s.seen
        val v = s.node.view()
        val g = it.grid
        return "${name(it)}: drawn ${n(s.scale)} of its size, ${s.drawnW.toInt()}x${s.drawnH.toInt()} for ${s.w}x${s.h} px\n" +
            "  layers from the inside: ${s.node.at?.let(::way)}\n" +
            "  card: ${it.layers?.invoke() ?: "none"}; raised ${n(it.raised())}\n" +
            "  grid: ${if (g == null) "none" else "${g.mode}, ${g.lanes} lanes, ${g.slot.name}; ${g.zoom?.words(it.key)}; ${g.row?.words(it.key)}; meant ${n(g.meant(it.key))}"}\n" +
            "  swap clock ${clock(ScreenSlot.Top)} and ${clock(ScreenSlot.Bottom)}; window focus ${v.hasWindowFocus()}, ${v.findViewTreeLifecycleOwner()?.lifecycle?.currentState?.name}, display ${v.display?.displayId}"
    }

    private fun clock(slot: ScreenSlot): String = SwapFx.clock(slot).floatValue.let { if (it >= SwapFx.IDLE / 2f) "idle" else "${it.toInt()} ms" }

    /** The scale wherever it changes on the way out, with the size there and how far its middle is from the inner one's: which layer it is. */
    private fun way(from: LayoutCoordinates): String = buildString {
        fun middle(c: LayoutCoordinates) = c.localToRoot(Offset(c.size.width / 2f, c.size.height / 2f))
        val at = middle(from)
        var c: LayoutCoordinates? = from
        var had = Float.NaN
        var n = 0
        while (c != null && n < 80) {
            if (c.size.width > 0) {
                val s = across(c).first / c.size.width
                if (had.isNaN() || abs(s - had) > 0.004f) {
                    val d = middle(c) - at
                    append("${if (had.isNaN()) "" else ", "}${n(s)} at $n (${c.size.width}x${c.size.height}, ${d.x.toInt()} ${d.y.toInt()})")
                    had = s
                }
            }
            c = c.parentCoordinates
            n++
        }
    }

    /** Widgets one by one, and of the rest only the ones that are off. */
    private fun sizes(all: List<Size>): List<String> = listOf("  ${all.size} things on the home") +
        all.filter { it.seen.kind.startsWith(WIDGET) || abs(it.scale - 1f) > OFF }.take(24).map {
            "  ${name(it.seen)}: ${n(it.scale)}, ${it.drawnW.toInt()}x${it.drawnH.toInt()} for ${it.w}x${it.h} px${if (it.seen.lit) ", highlighted" else ""}"
        }

    /** What the home looks like now, or did when it was last looked at; on the main thread. */
    fun now(): String = Snapshot.withoutReadObservation {
        val all = measured()
        val (title, lines) = when {
            all.isNotEmpty() -> "Sizes now:" to sizes(all)
            lastAt > 0 -> "Sizes ${(SystemClock.uptimeMillis() - lastAt) / 1000} s before:" to last
            else -> "Sizes: the home has not been looked at" to emptyList()
        }
        (listOf(title) + lines + head()).joinToString("\n")
    }

    /** The report's sizes.txt, with what [now] said; blocking. */
    fun report(now: String): String = "$now\n\nDrawn at another size than it has, the last times (only the grid home is watched):\n\n" +
        (runCatching { notes?.read() }.getOrNull().orEmpty().asReversed().joinToString("\n\n").ifEmpty { "  never" }) + "\n"

    // ---- Where things say they are there ----

    /** Follows what happens to a grid while it is composed; asked again only when something it reads changes. */
    @Composable
    fun Follow(grid: Grid) {
        LaunchedEffect(grid) {
            grids += grid
            after("home there")
            try {
                var had = now3()
                snapshotFlow { now3() }.collect { s ->
                    if (s.first != had.first) after(if (s.first) "something opens over it" else "nothing over it", look = !s.first)
                    if (s.second != had.second) after("screens swapped")
                    if (s.third != had.third) after("rows changed")
                    had = s
                }
            } finally { grids -= grid }
        }
    }

    private fun now3() = Triple(busy(), ScreenRoles.libraryOnBottom, Store.settings.look.let { listOf(it.gridRows, it.gridRowsBelow, it.gridAcross) })

    data class Element(val of: Seen, val inner: Boolean) : ModifierNodeElement<Node>() {
        override fun create() = Node(of, inner)
        override fun update(node: Node) { if (node.of !== of) { node.drop(); node.of = of; node.keep() } }
    }

    class Node(var of: Seen, private val inner: Boolean) : Modifier.Node(), LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
        var at: LayoutCoordinates? = null
        fun view(): View = currentValueOf(LocalView)
        fun keep() { if (inner) of.card = this else of.cell = this; nodes += this }
        fun drop() { if (of.card === this) of.card = null; if (of.cell === this) of.cell = null; nodes -= this }
        override fun onAttach() = keep()
        override fun onDetach() { drop(); at = null }
        override fun onPlaced(coordinates: LayoutCoordinates) { at = coordinates }
    }

    const val WIDGET = "widget "
    /** How long after an event, and between two looks, in ms. */
    const val WAIT = 1000L
    /** Looks put off while something is on its way. */
    private const val TRIES = 5
    /** More than this off; a pressed card is a twentieth smaller. */
    private const val OFF = 0.052f
    /** Described in one note. */
    private const val MOST = 3
}

/** The thing on the home that what is composed here belongs to ([SizeWatch]). */
internal val LocalSeen = staticCompositionLocalOf<SizeWatch.Seen?> { null }

/** [of] is drawn here; [inner]: inside its highlight's layer. Changes nothing about how. */
internal fun Modifier.sized(of: SizeWatch.Seen?, inner: Boolean = false): Modifier = if (of == null) this else this then SizeWatch.Element(of, inner)
