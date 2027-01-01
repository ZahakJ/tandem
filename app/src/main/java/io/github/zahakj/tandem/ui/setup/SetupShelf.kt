package io.github.zahakj.tandem.ui.setup

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.ScanWatch
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.ui.Ambient
import io.github.zahakj.tandem.ui.LibraryScan
import io.github.zahakj.tandem.ui.Pip
import io.github.zahakj.tandem.ui.PlainSystemIcon
import io.github.zahakj.tandem.ui.TickMark
import io.github.zahakj.tandem.ui.rememberAmbient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import kotlin.math.ceil
import kotlin.math.min

internal val Arrive = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
internal val Travel = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
internal val Go = CubicBezierEasing(0.5f, 0f, 0.75f, 0f)

/*
 * What the home's screen shows while the setup asks about the games: the systems Tandem plays on a shelf over a dark
 * floor, asleep, lit only by the hinge. A system wakes when the scan has really found a game for it, never before,
 * and its count stands on the floor under it. Once all is read, the found ones step to the front.
 */

/** Where a tile stands: its middle, its size and its row (0 the front one). */
internal data class ShelfSpot(val x: Float, val y: Float, val size: Float, val front: Boolean)

internal object ShelfPlan {
    /** No more than three rows of twelve awake; the fullest stay, and a line says how many more there are. */
    const val MOST = 36
    private const val GAP = 0.24f
    /** The room under a tile for its count, in its size. */
    const val COUNT = 0.36f

    /** How many rows [n] tiles stand in, and the most in one, on a place [ratio] times as wide as high. */
    fun rows(n: Int, ratio: Float): List<Int> {
        if (n <= 0) return emptyList()
        // Each row holds as many as keep the tiles largest.
        var best = 1
        var most = 0f
        for (r in 1..3) {
            val per = ceil(n / r.toFloat())
            if (per > 12 && r < 3) continue
            val s = min(ratio / (per * (1 + GAP)), 0.8f / (r * (1 + COUNT)))
            if (s > most * 1.08f) { most = s; best = r }
        }
        // From the front: a row at the back never has fewer than one, and the front is not the longest.
        val out = ArrayList<Int>()
        var left = n
        for (r in best downTo 1) { val k = left / r; out += k; left -= k }
        return out
    }

    /**
     * The places on a screen [w] by [h] px: [awake] of them in front, large, in up to three rows, and [asleep] ones in one row
     * behind, smaller. Awake first, front row first, each row from the left.
     */
    fun of(awake: Int, asleep: Int, w: Float, h: Float): List<ShelfSpot> {
        val front = if (awake > 0) rows(awake, w / h) else rows(asleep, w / h)
        val back = if (awake > 0 && asleep > 0) asleep else 0
        val backSize = if (back == 0) 0f else min(h * 0.16f, w * 0.94f / (back * (1 + GAP)))
        val room = h - (if (back > 0) backSize * 1.3f else 0f)
        val per = front.maxOrNull() ?: return emptyList()
        // Under the front row its reflection needs a little room as well.
        var s = min(w * 0.94f / (per * (1 + GAP)), room / (front.size * (1 + COUNT) + 0.16f))
        s = min(s, h * 0.38f)
        // Rows further back are a little smaller.
        fun sizeOf(r: Int) = s * (1f - 0.1f * r)
        val high = front.indices.sumOf { (sizeOf(it) * (1 + COUNT)).toDouble() }.toFloat() + s * 0.16f + (if (back > 0) backSize * 1.3f else 0f)
        var y = h / 2 + high / 2 - s * 0.16f
        val out = ArrayList<ShelfSpot>()
        fun row(n: Int, size: Float, middle: Float, first: Boolean) {
            val gap = min(size * 0.5f, (w * 0.94f - n * size) / n.coerceAtLeast(1)).coerceAtLeast(size * 0.12f)
            val x0 = w / 2 - (n * size + (n - 1) * gap) / 2 + size / 2
            for (i in 0 until n) out += ShelfSpot(x0 + i * (size + gap), middle, size, first)
        }
        front.forEachIndexed { r, n ->
            val k = sizeOf(r)
            y -= k * (1 + COUNT)
            row(n, k, y + k / 2, r == 0)
        }
        if (back > 0) row(back, backSize, y - backSize * 0.8f, false)
        return out
    }
}

/** A system on the shelf and how many games it has: 0, it sleeps. */
internal data class ShelfItem(val system: Platform, val count: Int, /** Under it in place of its count. */ val caption: String? = null)

/** What the shelf knows now. */
internal class ShelfNow(val items: List<ShelfItem>, val found: Int, val reading: Boolean, val done: Boolean, val path: String?, val more: Int, /** The consoles and what plays them. */ val consoles: Boolean = false)

/** Looked at eight times a second while games are read; the scan itself never waits for the screen. */
@Composable
internal fun rememberShelf(): ShelfNow? {
    val ctx = LocalContext.current
    val all by produceState<Pair<List<Platform>, List<String>>?>(ShelfLike.systems) {
        if (value == null) value = withContext(Dispatchers.IO) { Platforms.all(ctx).filter { it.source == null } to EmulatorPicks.load(ctx).popular }
    }
    val state by produceState(ShelfTick(ShelfLike.counts, ShelfLike.last)) {
        if (ShelfLike.systems != null) return@produceState
        while (true) { value = ShelfTick(ScanWatch.now(), ScanWatch.last); delay(125) }
    }
    val (platforms, popular) = all ?: return null
    val libs = Libraries.all
    val reading = ShelfLike.reading ?: (LibraryScan.scanning || Setup.step == Setup.Step.Folder && libs == null)
    val may = Setup.step != Setup.Step.Files
    // The library itself once it is there: copies of one game count once.
    val counts = if (!may) emptyMap() else if (libs != null && ShelfLike.systems == null) libs.associate { it.platform.id to it.games.size } else state.counts
    return remember(platforms, counts, reading, may, state.last) {
        val byId = platforms.associateBy { it.id }
        val first = popular.mapNotNull(byId::get).take(SHOWN)
        val found = counts.entries.filter { it.value > 0 }.mapNotNull { e -> byId[e.key]?.let { ShelfItem(it, e.value) } }
        val done = may && !reading
        val items = if (!done) {
            // In their places while games come: only what wasn't on the shelf joins it.
            first.map { ShelfItem(it, counts[it.id] ?: 0) } + found.filter { it.system !in first }
        } else {
            val front = found.sortedByDescending { it.count }.take(ShelfPlan.MOST).map { it.system.id }.toSet()
            val order = popular + platforms.map { it.id }
            found.filter { it.system.id in front }.sortedBy { order.indexOf(it.system.id) } +
                first.filter { counts[it.id] == null }.take(if (found.size > 12) 4 else 7).map { ShelfItem(it, 0) }
        }
        ShelfNow(items, found.sumOf { it.count }, may && reading, done, state.last?.let(::pathWords), (found.size - ShelfPlan.MOST).coerceAtLeast(0))
    }
}

private data class ShelfTick(val counts: Map<String, Int>, val last: File?)

/** The player's consoles while their emulators are asked about: asleep until what plays them is here. */
@Composable
private fun consoles(): ShelfNow {
    val all = Setup.withGames()
    val none = Setup.systems().map { it.id }.toSet()
    // Those that need one first, then the rest, as many as stand well.
    val items = (all.filter { it.id in none } + all.filter { it.id !in none }).take(18).map { ShelfItem(it, if (it.id in none) 0 else 1, if (it.id in none) Setup.captionOf(it.id) else "") }
    return ShelfNow(items, 0, LibraryScan.scanning, !LibraryScan.scanning, null, 0, consoles = true)
}

/** What the shelf shows in the pictures and tests, instead of the storage. */
internal object ShelfLike {
    var systems: Pair<List<Platform>, List<String>>? = null
    var counts: Map<String, Int> = emptyMap()
    var last: File? = null
    var reading: Boolean? = null
}

private const val SHOWN = 11

/** A file's place in words: Internal storage › ROMs › gb › Paper Lantern.gb. */
private fun pathWords(f: File): String {
    val inside = android.os.Environment.getExternalStorageDirectory().path
    val rest = f.path.removePrefix(inside).trim('/').split('/')
    val parts = if (f.path.startsWith(inside)) listOf(Tx.s(R.string.start_storage)) + rest else rest
    // The file's own name matters most: a long way there is cut in its middle.
    return Tx.isolate((if (parts.size > 4) parts.take(1) + "…" + parts.takeLast(2) else parts).joinToString(" › "))
}

/** The shelf over this place: [seam], the question stands beside it on the same screen; [band], above it on a small one. */
@Composable
internal fun SetupShelf(seam: Boolean, band: Boolean, consoles: Boolean, modifier: Modifier = Modifier) {
    val now = if (consoles) consoles() else rememberShelf()
    val lift = animateFloatAsState(if (now?.reading == true) 0.42f else 0.14f, tween(if (Opening.still) 0 else 300, easing = Travel), label = "hinge")
    val painter = remember { LightPainter.make() }
    val moves = !Opening.still
    if (moves) LaunchedEffect(Unit) { Opening.driftOn() }
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val u = if (band) h / 330f else min(h / 1080f, w / (if (seam) 1000f else 1700f))
        fun d(px: Float): Dp = with(density) { (px * u).toDp() }
        // The night of the opening, as it settled; beside a question its hinge is the seam, drawn by the panel.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color(0xFF05040B))
            with(painter) { light(Spark.END, LightPlace(if (seam) size.height * 1.12f else size.height, 1f, 1f), stars = !moves, lift = lift.value) }
        }
        // Its stars go on from where they were in the opening.
        if (moves) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            with(painter) { stars(LightPlace(if (seam) size.height * 1.12f else size.height, 1f, 1f), Opening.sky.doubleValue, lift.value) }
        }
        val top = if (band) 70f * u else 130f * u
        val foot = if (band) 0f else 110f * u
        if (now != null) Tiles(now, w, h - top - foot, top, counts = !band)
        TopLine(now, u, seam || band, Modifier.align(Alignment.TopCenter).padding(horizontal = d(if (band) 30f else 60f)).padding(top = d(if (band) 12f else 40f)).fillMaxWidth().height(d(if (band) 44f else 76f)))
        if (now != null && !band) {
            val line = when {
                now.consoles -> null
                now.done && now.found == 0 -> Tx.s(R.string.start_no_games)
                now.done && now.more > 0 -> Tx.p(R.plurals.start_more_systems, now.more)
                now.reading -> now.path
                else -> null
            }
            if (line != null) Text(
                line, Modifier.align(Alignment.BottomCenter).padding(horizontal = d(80f)).padding(bottom = d(40f)),
                style = words(u, if (seam) 30f else 34f, FontWeight.Bold), color = Color(0xFFCFC9EA), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun words(u: Float, px: Float, weight: FontWeight): TextStyle = with(LocalDensity.current) {
    androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(fontSize = (px * u).toSp(), lineHeight = (px * 1.2f * u).toSp(), fontWeight = weight)
}

/** Tandem's name, what the scan is at, and the time; without a screen of its own only the middle one. */
@Composable
private fun TopLine(now: ShelfNow?, u: Float, alone: Boolean, modifier: Modifier) {
    val density = LocalDensity.current
    fun d(px: Float): Dp = with(density) { (px * u).toDp() }
    val ink = Color(0xFFF6F3FF)
    val said = when {
        now == null -> null
        now.reading -> Tx.s(R.string.start_looking) + if (now.found > 0) " · " + Tx.p(R.plurals.start_found, now.found) else ""
        now.done && now.found > 0 -> Tx.p(R.plurals.start_games_found, now.found)
        else -> null
    }
    Box(modifier) {
        if (!alone) Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(22f))) {
            Pip(d(58f), bounce = false, alive = false)
            Text("Tandem", style = words(u, 40f, FontWeight.ExtraBold), color = ink) // tx-ok: the app's name
        }
        if (said != null) Row(Modifier.align(if (alone) Alignment.CenterStart else Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(18f))) {
            Turning(now?.reading == true, d(36f))
            Text(said, style = words(u, if (alone) 34f else 38f, FontWeight.ExtraBold), color = ink, maxLines = 1)
        }
        if (!alone) {
            val time by produceState(clock()) { while (true) { delay(1000L * 60 - System.currentTimeMillis() % 60_000); value = clock() } }
            Text(time, Modifier.align(Alignment.CenterEnd), style = words(u, 40f, FontWeight.ExtraBold), color = ink, maxLines = 1)
        }
    }
}

private fun clock(): String = Tx.time(Date())

/** A turning ring while something runs, a tick when it is done. */
@Composable
internal fun Turning(on: Boolean, size: Dp) {
    val mint = Color(0xFF8EECC8)
    if (!on) {
        Box(Modifier.size(size).drawBehind { drawCircle(mint) }, contentAlignment = Alignment.Center) { TickMark(Color(0xFF13121C), Modifier.size(size * 0.54f)) }
        return
    }
    val alive = rememberAmbient(!Opening.still)
    Canvas(Modifier.size(size)) {
        val s = Stroke(this.size.width * 0.15f, cap = StrokeCap.Round)
        val o = Offset(s.width / 2, s.width / 2)
        val a = Size(this.size.width - s.width, this.size.height - s.width)
        drawArc(Color(0xFF2F2B45), 0f, 360f, false, o, a, style = s)
        val from = if (alive) (Ambient.ms % 1100L) / 1100f * 360f else 0f
        drawArc(mint, from - 90f, 95f, false, o, a, style = s)
    }
}

@Composable
private fun Tiles(now: ShelfNow, w: Float, h: Float, top: Float, counts: Boolean) {
    val awake = if (now.done && !now.consoles) now.items.count { it.count > 0 } else 0
    val spots = remember(now.items.size, awake, w, h) { ShelfPlan.of(awake, now.items.size - awake, w, h) }
    val began = remember { Animatable(if (Opening.still) 1f else 0f) }
    // One tile a frame, from the middle outwards as they come up, then their reflections: all in one frame, a press waited for them.
    var stand by remember { mutableStateOf(if (Opening.still) Int.MAX_VALUE else 0) }
    LaunchedEffect(Unit) { Opening.uncovers(began, afterLight = true) { withTimeoutOrNull(500) { snapshotFlow { stand }.first { it == Int.MAX_VALUE } } }; if (began.value < 1f) began.animateTo(1f, tween(760, easing = androidx.compose.animation.core.LinearEasing)) }
    LaunchedEffect(Unit) {
        if (stand == Int.MAX_VALUE) return@LaunchedEffect
        Opening.lightOver()
        while (stand < now.items.size * 2) { withFrameNanos { }; stand++ }
        stand = Int.MAX_VALUE
    }
    val turn = remember(spots, w) { IntArray(spots.size).also { t -> spots.indices.sortedBy { kotlin.math.abs(spots[it].x - w / 2) }.forEachIndexed { n, i -> t[i] = n } } }
    // The icons read left to right in every language, as the consoles' names do.
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize()) { now.items.forEachIndexed { i, item -> if (turn[i] < stand) key(item.system.id) { Tile(item, spots[i], w, top, counts, mirrored = turn[i] + turn.size < stand) { began.value } } } }
    }
}

/** Grey and dark, as a screen that is off. [k] 0: asleep, 1: awake. */
internal fun sleeping(k: Float): ColorFilter {
    val sat = 0.1f + 0.9f * k
    val light = 0.34f + 0.66f * k
    return ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(sat); for (r in 0..2) for (c in 0..2) this[r, c] *= light })
}

/** Draws what is under it asleep by [k], in one layer. */
internal fun Modifier.asleep(k: () -> Float): Modifier = drawWithContent {
    val v = k()
    if (v > 0.999f) { drawContent(); return@drawWithContent }
    drawIntoCanvas { c ->
        c.saveLayer(Rect(Offset.Zero, size), Paint().apply { colorFilter = sleeping(v) })
        drawContent()
        c.restore()
    }
}

/** 1 for what was there before the shelf came up ([began]); what is put together later comes up by itself, from nothing. */
@Composable
private fun late(began: () -> Float): () -> Float {
    val a = remember { Animatable(if (Opening.still || androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { began() } == 0f) 1f else 0f) }
    LaunchedEffect(Unit) { if (a.value < 1f) a.animateTo(1f, tween(220, easing = Arrive)) }
    return { a.value }
}

@Composable
private fun Tile(item: ShelfItem, to: ShelfSpot, w: Float, top: Float, counts: Boolean, mirrored: Boolean, began: () -> Float) {
    val density = LocalDensity.current
    val still = Opening.still
    val on = item.count > 0
    // Awake, it glides to its new place. Asleep, it goes out where it was and comes up where it belongs: a dozen of
    // them on their way would lie over the others and over each other.
    var spot by remember { mutableStateOf(to) }
    val there = remember { Animatable(1f) }
    // Those already in their row make room first, then the others come into it.
    var wait by remember { mutableStateOf(0) }
    LaunchedEffect(to, on) {
        if (!on && !still && spot != to) { there.animateTo(0f, tween(130)); spot = to; repeat(2) { withFrameNanos { } }; there.animateTo(1f, tween(260, 120, Arrive)) }
        else { wait = if (kotlin.math.abs(to.y - spot.y) > to.size * 0.4f) 200 else 0; spot = to; if (there.value < 1f) there.animateTo(1f, tween(160)) }
    }
    val move = if (on) tween<Float>(if (still) 0 else 420, if (still) 0 else wait, Travel) else snap()
    val x = animateFloatAsState(spot.x, move, label = "shelf-x")
    val y = animateFloatAsState(spot.y + top, move, label = "shelf-y")
    // Drawn at one size and scaled, so nothing is measured while it moves; never larger than it was drawn.
    var drawn by remember { mutableStateOf(spot.size) }
    if (spot.size > drawn) drawn = spot.size
    val size = animateFloatAsState(spot.size, move, label = "shelf-size")
    val lit = animateFloatAsState(if (on) 1f else 0f, tween(if (still) 0 else 260, easing = Arrive), label = "awake")
    val floor = animateFloatAsState(if (spot.front) 1f else 0f, tween(if (still) 0 else 260), label = "floor")
    val side = with(density) { drawn.toDp() }
    val color = io.github.zahakj.tandem.ui.Palette.forName(item.system.id)
    // From the middle of the shelf outwards, the back row first.
    val after = (kotlin.math.abs(spot.x - w / 2) / w * 0.42f + (if (spot.front) 0.1f else 0f))
    val own = late(began)
    fun up(): Float = Arrive.transform(((began() - after) / 0.48f).coerceIn(0f, 1f)).coerceAtMost(own())
    Box(
        Modifier.zIndex(if (on) 1f else 0f).size(side).graphicsLayer {
            val s = size.value / drawn
            val e = up()
            scaleX = s; scaleY = s
            alpha = e * there.value
            translationX = x.value - drawn / 2
            translationY = y.value - drawn / 2 - lit.value * size.value * 0.06f + (1f - e) * size.value * 0.4f
        },
    ) {
        // The light a waking console throws on the floor.
        Box(
            Modifier.matchParentSize().graphicsLayer { alpha = lit.value * 0.55f; scaleX = 1.5f; scaleY = 0.5f; translationY = drawn * 0.52f }
                .drawBehind { drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent)), blendMode = BlendMode.Screen) },
        )
        Box(Modifier.matchParentSize().asleep { lit.value }) { PlainSystemIcon(item.system, side) }
        // Asleep, only the hinge's light on its lower edge.
        Canvas(Modifier.matchParentSize()) {
            val k = 1f - lit.value
            if (k < 0.01f) return@Canvas
            val r = androidx.compose.ui.geometry.CornerRadius(this.size.width * 0.215f)
            drawRoundRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xFF8EECC8).copy(alpha = 0.20f * k)), cornerRadius = r)
            drawRoundRect(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0xFFBFF5E2).copy(alpha = 0.6f * k)), cornerRadius = r, style = Stroke(this.size.width * 0.012f))
        }
        // On the floor: its count, and the front row's reflection.
        if (counts && (on || item.caption != null)) Text(
            item.caption ?: item.count.toString(),
            Modifier.align(Alignment.BottomCenter).wrapContentWidth(unbounded = true).widthIn(max = side * 1.2f).graphicsLayer { translationY = drawn * 0.29f; val v = if (item.caption != null) 0.86f else lit.value; alpha = v; val p = 0.6f + 0.4f * v; scaleX = p; scaleY = p }.wrapContentHeight(unbounded = true),
            style = words(1f, drawn * (if (item.caption != null) 0.135f else 0.17f), FontWeight.Black), color = Color(0xFFF6F3FF), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        )
        val glass = if (mirrored) late(began) else null
        if (spot.front && glass != null) Box(
            Modifier.matchParentSize().graphicsLayer {
                translationY = drawn * (if (counts) 1.02f + 0.30f * lit.value else 1.04f)
                scaleY = -1f
                transformOrigin = TransformOrigin.Center
                alpha = floor.value * (0.10f + 0.16f * lit.value) * glass()
                compositingStrategy = CompositingStrategy.Offscreen
            }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0.62f to Color.Transparent, 1f to Color.Black), blendMode = BlendMode.DstIn)
            },
        ) { Box(Modifier.matchParentSize().asleep { lit.value }) { PlainSystemIcon(item.system, side) } }
    }
}
