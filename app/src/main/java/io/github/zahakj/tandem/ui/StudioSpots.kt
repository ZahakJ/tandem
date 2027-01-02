package io.github.zahakj.tandem.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/*
 * The Studio over the home (Studio.kt): composed in the app root over the screens. The home under it is the real
 * one, so this only draws what points at it.
 *
 * While a part is being picked the home steps back a little ([studioShrink]: one layer scaled from its top, nothing
 * laid out again), and the room that frees along the bottom holds the parts rail: every part in one opaque strip, in
 * one order, in the same place on every layout, so it covers nothing of any of them. The part in focus says its name
 * there. On the home itself the part stays as bright as it is and the rest dims round it with a soft edge
 * ([StudioLight]), from the bounds of what is really drawn (its buttons, its tiles, the dock) once the home has come
 * to rest. A part that is most of the screen, or that has no place on this home, dims nothing: the rail names it. On
 * a board, or with an option held, the home is back at all but full size with nothing drawn on it, so what is tried
 * on is seen as it will be.
 *
 * The home's elements say where they are placed ([studioAnchor]: a reference kept, nothing worked out); the Studio
 * reads their bounds a few times a second while it is open, through the layer that scales them. Nothing is blurred
 * and nothing is allocated while drawing.
 */

/** A rectangle on the screen, in px. */
internal data class StudioArea(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w: Float get() = r - l
    val h: Float get() = b - t

    fun has(x: Float, y: Float) = x >= l && x <= r && y >= t && y <= b
    fun union(o: StudioArea) = StudioArea(minOf(l, o.l), minOf(t, o.t), maxOf(r, o.r), maxOf(b, o.b))
    fun grown(by: Float) = StudioArea(l - by, t - by, r + by, b + by)
}

/** Whether the home dims round a part while it is chosen, and where it stays bright: plain numbers, for a test. */
internal object StudioLight {
    /** A part that covers more of the screen than this dims nothing: it is the home. */
    const val MOST = 0.5f

    /** How dark the rest of the home is, of 1. */
    const val DIM = 0.5f

    /**
     * What stays at full brightness for [part] on a screen [w] by [h] px: the part with [air] px round it. Null for
     * no dimming at all: nothing was measured for the part, or it is most of the screen.
     */
    fun of(part: StudioArea?, w: Float, h: Float, air: Float): StudioArea? {
        if (part == null || part.w <= 0f || part.h <= 0f || w <= 0f || h <= 0f) return null
        if (part.w * part.h > MOST * w * h) return null
        return part.grown(air)
    }

    /** How dark the home is [far] px outside the bright area, of [DIM] at most: none at its edge, rising smoothly over [feather] px. */
    fun dim(far: Float, feather: Float): Float {
        if (feather <= 0f) return if (far > 0f) DIM else 0f
        val k = (far / feather).coerceIn(0f, 1f)
        return DIM * k * k * (3f - 2f * k)
    }

    /** Whether a strip [strip] px tall along the bottom of a screen [h] px tall would lie over [dock]. */
    fun covered(dock: StudioArea?, h: Float, strip: Float): Boolean = dock != null && h > 0f && strip > 0f && dock.b > h - strip && dock.t < h
}

internal object StudioAnchors {
    /** Held loosely: a home layout that was put away is let go with all its pictures, not kept for what stood in it. */
    private val at = HashMap<String, ArrayList<java.lang.ref.WeakReference<LayoutCoordinates>>>()

    /** The top bar is on show (not stepped aside, as on the icon grid). */
    var barShown = false

    fun put(id: String, c: LayoutCoordinates) {
        val list = at.getOrPut(id) { ArrayList(2) }
        for (i in list.indices) if (list[i].get() === c) return
        list.removeAll { it.get()?.isAttached != true }
        if (list.size < 12) list += java.lang.ref.WeakReference(c)
    }

    /** The element of part [id] on the screen whose root is [root] (each screen has its own). */
    fun find(id: String, root: LayoutCoordinates): LayoutCoordinates? {
        val list = at[id] ?: return null
        for (i in list.indices) { val c = list[i].get() ?: continue; if (c.isAttached && c.findRootCoordinates() === root) return c }
        return null
    }

    /** Every element of part [id] on that screen: a part can be several things side by side (the top bar's two ends). */
    fun all(id: String, root: LayoutCoordinates): List<LayoutCoordinates> =
        at[id]?.mapNotNull { r -> r.get()?.takeIf { it.isAttached && it.findRootCoordinates() === root } }.orEmpty()
}

/** The home's own layer while the Studio is open: what is under the Studio's lines, at full size ([studioShrink] keeps it). */
internal object StudioShots {
    var take: (suspend () -> androidx.compose.ui.graphics.ImageBitmap)? = null
    var slot = ScreenSlot.Top
}

private fun soft(b: androidx.compose.ui.graphics.ImageBitmap): android.graphics.Bitmap = b.asAndroidBitmap().let {
    if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it
}

/**
 * The home as a picture, for the leave question: its own layer alone (no outline, no rail, at full size) over its
 * wallpaper as it is drawn now, at half size. A video wallpaper isn't in it (the question draws a still under it).
 */
private suspend fun homeShot(): Studio.Shot? {
    val take = StudioShots.take ?: return null
    val home = kotlinx.coroutines.withTimeoutOrNull(250) { runCatching { take() }.getOrNull() } ?: return null
    val slot = StudioShots.slot
    val key = wallpaperKey(slot, Store.settings.look.wallTop, Store.settings.look.wallBottom, Themes.live)
    val wall = if (key.startsWith("file:") && isVideoKey(key)) null
    else ActionMenu.wallpapers[slot]?.let { l -> kotlinx.coroutines.withTimeoutOrNull(250) { runCatching { l.picture() }.getOrNull() } }
    return withContext(Dispatchers.Default) {
        runCatching {
            val w = (home.width / 2).coerceAtLeast(1)
            val h = (home.height / 2).coerceAtLeast(1)
            val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            val all = android.graphics.Rect(0, 0, w, h)
            wall?.let { canvas.drawBitmap(soft(it), null, all, paint) }
            canvas.drawBitmap(soft(home), null, all, paint)
            Studio.Shot(out.asImageBitmap(), wall != null)
        }.getOrNull()
    }
}

/** Marks this element as part [id] of the home for the Studio: "dock", "topbar", "sysbar", "hero" or "widgets". */
fun Modifier.studioAnchor(id: String): Modifier = onPlaced { StudioAnchors.put(id, it) }

/** How far the home steps back while a part is picked: the rail takes the room under it. */
/**
 * How the home is drawn while the Studio is open, one for each screen: what [studioShrink] does to the home's own
 * parts, for what stays still behind them ([studioStill]) and for tests.
 */
internal object StudioStep {
    const val SHRINK = 0.86f

    /** Tags: the stepped-back home, and each thing the Studio draws beside it (the strip of parts, the tab). */
    const val HOME = "studio-home"
    const val BESIDE = "studio-beside"

    /** The home is at its own size again: nothing of the step back is left ([pick] and [word], 0 to 1). */
    fun rested(pick: Float, word: Float): Boolean = pick <= 0.0005f && word <= 0.0005f

    /**
     * Where a point of the light, measured with the home stepped back all the way ([restScale], [restShift]), lies
     * while the home is at [scale] and [shift]: the light stays on its part as the home moves. [middle]: the screen's.
     */
    fun lightX(x: Float, middle: Float, scale: Float, restScale: Float): Float = middle + (x - middle) * (scale / restScale)
    fun lightY(y: Float, scale: Float, shift: Float, restScale: Float, restShift: Float): Float = (y - restShift) * (scale / restScale) + shift

    class Now {
        /** The home's scale and how far down it stands, read while drawing. */
        var scale by mutableStateOf<() -> Float>({ 1f })
        var shift by mutableStateOf<() -> Float>({ 0f })
        /** Where across its width the home is held as it steps back: the middle, or near the edge it keeps to beside a panel. */
        var pivot by mutableStateOf<() -> Float>({ 0.5f })
        var width by androidx.compose.runtime.mutableFloatStateOf(0f)
        var height by androidx.compose.runtime.mutableFloatStateOf(0f)
        /** The home's box, inside its scale. */
        var root by mutableStateOf<LayoutCoordinates?>(null)

        /** How far the home has stepped back for picking a part, 0 to 1: the strip and the light go by it too. */
        var pick by mutableStateOf<() -> Float>({ 0f })

        /** The home's scale and place once it has stepped back all the way: where the light was measured. */
        var restScale = 1f
        var restShift = 0f

        /** The home is not at its own size yet (the Studio is open, or it has closed and the home is coming forward). */
        var moving by mutableStateOf(false)

        /** With movement off, closing is one fade of the screen's picture: the home keeps its size until that is taken. */
        var faded by mutableStateOf(false)

        /** Where the home's lower edge is now, and where it is once stepped back. */
        fun bottom(): Float = shift() + scale() * height
        fun restBottom(): Float = restShift + restScale * height
    }

    val of = arrayOf(Now(), Now())
}

/** A layout that changes nothing: what is written before it is measured outside the layer written after it. */
private fun Modifier.own(): Modifier = layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { p.place(0, 0) } }

/**
 * On what lies behind the home's own parts (a game's art across the screen, its fades, a ground): it stays the whole
 * screen and still while the home steps back, by undoing [studioShrink] for itself. Only a layer's scale and place,
 * read while drawing; with the Studio closed there is nothing.
 */
@Composable
fun Modifier.studioStill(): Modifier {
    val now = StudioStep.of[LocalScreenSlot.current.ordinal]
    if (!now.moving) return this
    val at = remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { at.value = it }.own().graphicsLayer {
        val v = now.scale()
        if (v > 0.9995f) return@graphicsLayer
        val root = now.root?.takeIf { it.isAttached } ?: return@graphicsLayer
        val c = at.value?.takeIf { it.isAttached } ?: return@graphicsLayer
        val p = root.localPositionOf(c, Offset.Zero)
        val k = 1f - 1f / v
        scaleX = 1f / v; scaleY = 1f / v
        transformOrigin = TransformOrigin(0f, 0f)
        translationX = (now.width * now.pivot() - p.x) * k
        translationY = -p.y * k - now.shift() / v
    }
}

/** A box for what lies behind the home ([studioStill]). */
@Composable
fun StudioStill(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier.fillMaxSize().studioStill(), content = content)

private const val SHRINK = StudioStep.SHRINK

/** How far down the home stands while a part is picked: what is at its top edge has air above it for an outline. */
private val PickGap = 8.dp

/** How tall the tab that names what is tried is: the home is drawn that much shorter while the Studio is open. */
private val WordTab = 20.dp

/** How big the home is drawn in a screen [h] px tall, with the tab [tab] px tall ([word]: 0 to 1, how much of its room is made). */
private fun homeScale(pick: Float, word: Float, tab: Float, h: Float): Float =
    minOf(pick, if (h > 0f) 1f - word * tab / h else 1f)

/** With movement off: how long the picture of the open Studio takes to fade from over the home. */
internal const val STUDIO_FADE_MS = 180

/** How long the home takes to step back or come forward; the strip and the light go with it. */
internal const val STUDIO_STEP_MS = 220

/**
 * On what holds the home's screens: while a part is being picked it is drawn a little smaller, from the top middle.
 * Only a layer's scale, read while drawing. Closing is opening run backwards: the layer stays while the home comes
 * forward again ([StudioStep.Now.moving]) and is gone once it is at its own size; with the Studio closed and the home
 * at rest there is no layer, no animation and nothing remembered. What is under it is kept as a layer of its own, so
 * the home can be had as a picture without the Studio's strip or the step back.
 */
@Composable
fun Modifier.studioShrink(): Modifier {
    val slot = LocalScreenSlot.current
    val now = StudioStep.of[slot.ordinal]
    if (!Studio.open && !now.moving) return this
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    val single = ScreenRoles.alone
    val goal = remember { FloatArray(2) }
    // With movement off, a closing home stays as it is until the screen's picture is taken; then it is at its own size
    // at once, under that picture as it fades.
    if (Studio.open || !still || now.faded) {
        goal[0] = if (Studio.stepsBack) 1f else 0f
        goal[1] = if (Studio.wordRoom) 1f else 0f
    }
    // Opened with its goal already set (from Settings the home is the page before the Studio counts as open): it
    // starts at the home's own size and steps back from there, not at the small size in its first frame.
    var begun by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { begun = true }
    val pick = animateFloatAsState(if (begun) goal[0] else 0f, tween(if (still) 0 else STUDIO_STEP_MS), label = "studio-shrink")
    val word = animateFloatAsState(if (begun) goal[1] else 0f, tween(if (still) 0 else STUDIO_STEP_MS), label = "studio-word-room")
    val tab = with(LocalDensity.current) { WordTab.toPx() }
    val gap = with(LocalDensity.current) { PickGap.toPx() }
    val own = rememberGraphicsLayer()
    val density = LocalDensity.current
    // On one screen the whole home stands over the deck, however small that makes it.
    val rtl = isRtl
    // A wide screen: the options stand beside the home, which keeps to the other side at the size that leaves them room.
    fun panel(w: Float, h: Float): Float? = if (single && w > 0f && h > 0f) with(density) { StudioFit.side(w.toDp(), h.toDp(), fontScale)?.toPx() } else null
    fun back(w: Float, h: Float): Float {
        val p = panel(w, h)
        return when {
            p != null -> ((w - p - gap * 2f) / w).coerceIn(0.2f, 1f)
            single && h > 0f -> ((h - with(density) { StudioFit.deck(h.toDp(), fontScale).toPx() } - gap - tab) / h).coerceIn(0.2f, 1f)
            else -> SHRINK
        }
    }
    // Held so that, stepped back all the way, a gap is left at its own edge.
    fun pivot(w: Float, h: Float): Float {
        if (panel(w, h) == null) return 0.5f
        val f = (gap / (w * (1f - back(w, h))).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return if (rtl) 1f - f else f
    }
    // Beside a panel the home stands in the middle of the height; over a deck, a gap under the top edge.
    fun down(w: Float, h: Float, v: Float, p: Float): Float = if (panel(w, h) != null) (1f - v) * h / 2f else gap * p
    DisposableEffect(now, pick, word, tab, gap, single, density, rtl) {
        now.scale = { homeScale(1f - (1f - back(now.width, now.height)) * pick.value, word.value, tab, now.height) }
        now.shift = { down(now.width, now.height, now.scale(), pick.value) }
        now.pivot = { pivot(now.width, now.height) }
        now.pick = { pick.value }
        onDispose { now.scale = { 1f }; now.shift = { 0f }; now.pivot = { 0.5f }; now.pick = { 0f }; now.root = null }
    }
    // Open: the home may move. Closed: it comes forward, and only then is all of this taken away.
    LaunchedEffect(Studio.open) {
        if (Studio.open) { now.moving = true; now.faded = false }
        else {
            if (still && !StudioStep.rested(pick.value, word.value)) ThemeFade.run({ now.faded = true }, STUDIO_FADE_MS, art = true)
            now.faded = true
            androidx.compose.runtime.snapshotFlow { StudioStep.rested(pick.value, word.value) }.first { it }
            now.moving = false
        }
    }
    // Left the screen while it moved (a route change takes the home away): nothing is kept.
    DisposableEffect(now) { onDispose { now.moving = false; now.faded = false } }
    DisposableEffect(own, slot) {
        val take: suspend () -> androidx.compose.ui.graphics.ImageBitmap = { own.picture() }
        StudioShots.take = take
        StudioShots.slot = slot
        onDispose { if (StudioShots.take === take) StudioShots.take = null }
    }
    return onSizeChanged { now.width = it.width.toFloat(); now.height = it.height.toFloat(); now.restScale = homeScale(back(it.width.toFloat(), it.height.toFloat()), 1f, tab, it.height.toFloat()); now.restShift = down(it.width.toFloat(), it.height.toFloat(), now.restScale, 1f) }.graphicsLayer {
        val v = homeScale(1f - (1f - back(size.width, size.height)) * pick.value, word.value, tab, size.height)
        scaleX = v; scaleY = v
        translationY = down(size.width, size.height, v, pick.value)
        transformOrigin = TransformOrigin(pivot(size.width, size.height), 0f)
        // Never cut to its own shape: what lies behind the home's parts stays the whole screen ([studioStill]).
    }.drawWithContent {
        own.record { this@drawWithContent.drawContent() }
        drawLayer(own)
    }.onPlaced { now.root = it }.own().testTag(StudioStep.HOME)
}

/**
 * The home's parts as they are drawn now, in [own]'s space: only what an element itself measures (the bar's buttons
 * and readouts, the grid's tiles, the dock, a card), never a container's room or a guess.
 */
private fun measureHome(own: LayoutCoordinates): Map<String, StudioArea> {
    if (!own.isAttached) return emptyMap()
    val root = own.findRootCoordinates()
    val o = own.positionInRoot()
    val w = own.size.width.toFloat()
    val h = own.size.height.toFloat()
    fun area(c: LayoutCoordinates?): StudioArea? {
        val b = c?.takeIf { it.isAttached && it.findRootCoordinates() === root }?.boundsInRoot() ?: return null
        // What is on the screen of it: a row scrolled half away is as wide as what shows.
        return StudioArea(maxOf(b.left - o.x, 0f), maxOf(b.top - o.y, 0f), minOf(b.right - o.x, w), minOf(b.bottom - o.y, h)).takeIf { it.w > 8f && it.h > 8f }
    }
    fun union(list: Iterable<LayoutCoordinates>): StudioArea? {
        var all: StudioArea? = null
        for (c in list) area(c)?.let { a -> all = all?.union(a) ?: a }
        return all
    }
    val out = HashMap<String, StudioArea>()
    area(StudioAnchors.find("dock", root))?.let { out["dock"] = it }
    // The bar is its buttons in the middle and, where the layout has the top bar, the two ends of that.
    union((if (StudioAnchors.barShown) StudioAnchors.all("topbar", root) else emptyList()) + StudioAnchors.all("sysbar", root))?.let { out["topbar"] = it }
    val grid = IconGrid.enabled
    (area(StudioAnchors.find("hero", root)) ?: if (grid) area(SwapFx.tiles["now"]) else null)?.let { out["hero"] = it }
    union(StudioAnchors.all("widgets", root))?.let { out["widgets"] = it }
    // The tiles themselves, as the grid placed them.
    if (grid) union(SwapFx.tiles.values)?.let { out[StudioPlan.START] = it }
    return out
}

/** Builds the Studio's rows while it is open, in a scope of its own (hidden Settings sits out meanwhile, so they are built once). */
@Composable
private fun StudioRowsSource() {
    settingsCatalog()
}

/**
 * Runs [go] each time the highlight has rested [ms] on something the home has yet to show ([due], 0 for nothing) with the
 * D-pad let go ([held]). One at a time, each to its end: a press while one is still fading in never cuts that fade
 * short, it is answered after it, once, with whatever the highlight is on by then.
 */
private suspend fun atRest(ms: Long, due: () -> Int, held: () -> Boolean, go: suspend () -> Unit) {
    while (true) {
        val at = androidx.compose.runtime.snapshotFlow { if (held()) 0 else due() }.first { it != 0 }
        val moved = withTimeoutOrNull(ms) { androidx.compose.runtime.snapshotFlow { held() || due() != at }.first { it } } != null
        if (moved) continue
        while (ThemeFade.busy) withFrameNanos { }
        if (!held() && due() == at) go()
    }
}

@Composable
fun StudioHost() {
    val open = Studio.showing
    val ctx = LocalContext.current
    Studio.hosts.Here()
    BackHandler(open && !Nav.overlayOpen) { Studio.tapB() }
    // Every button is the Studio's while it is open, ahead of the layouts' own handlers (as the layout try-on's are);
    // the D-pad, A and B are caught in the activity (Studio.onKey).
    InterceptButtons(open, front = true) { b: Button -> Studio.onButton(b) }
    if (Studio.open) {
        StudioRowsSource()
        // Icon packs and theme packs as they are on the card now.
        IconPacksDriver()
        LaunchedEffect(Unit) { ThemePacks.refresh() }
    }
    // An option shown in the Console's world: in for as long as it is, and out again.
    val world = StudioPlace.world()
    LaunchedEffect(world) {
        if (world != null) { StudioPlace.stoodIn = world; ConsoleWorld.standIn(world) }
        else if (StudioPlace.stoodIn != null) { if (ConsoleWorld.system == StudioPlace.stoodIn) ConsoleWorld.standIn(null); StudioPlace.stoodIn = null }
    }
    // A row that opened a screen: the Studio waits under it, with nothing half tried.
    LaunchedEffect(Studio.open, Nav.route) { if (Studio.open) { if (Nav.route != Route.Home) Studio.leave() else Studio.cameBack() } }
    LaunchedEffect(open, Studio.tab) {
        Studio.toolsRest = false
        if (open && Studio.tab == Studio.Tab.Tools) { delay(Studio.TOOLS_REST_MS); Studio.toolsRest = true }
    }
    // What changed, told again whenever the rows are built again or something lands.
    val rowsNow = StudioCatalog.parts
    val gridNow = io.github.zahakj.tandem.data.IconGridStore.config
    val widgetsNow = io.github.zahakj.tandem.data.WidgetStore.config
    LaunchedEffect(Studio.open, rowsNow, gridNow, widgetsNow, Studio.level, Studio.trying, Studio.comparing) { Studio.noteRows() }
    // A part with nothing left on this home leaves the rail; the highlight never stays on it.
    val homeNow = if (Studio.open) Studio.state() else null
    LaunchedEffect(rowsNow, homeNow) { Studio.keepSpot() }
    // Closed: the home's highlight is back on the item it was on, asked for as the home settles (its tiles may be
    // built again by what was put back, and whatever takes the highlight meanwhile is not where it was).
    LaunchedEffect(Studio.open) {
        if (!Studio.open) {
            withFrameNanos { }; withFrameNanos { }
            Studio.refocus()
            delay(160)
            Studio.refocus()
            Studio.refocused()
        }
    }
    // An option or a look goes on once the D-pad has rested on it, so holding the D-pad only moves the highlight.
    // As one crossfade between two finished pictures: the old one stays whole while the new art loads under it.
    LaunchedEffect(Unit) {
        atRest(140, { Studio.optionDue }, { false }) {
            val plain = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion || !Studio.pendingChanges()
            if (plain || !ThemeFade.run({ Studio.commitPending() }, 240, art = true)) Studio.commitPending()
        }
    }
    // An option put back with B leaves as it came: in one fade.
    val back = Studio.backTick
    DisposableEffect(Unit) { Studio.fades++; onDispose { Studio.fades--; Studio.putBack() } }
    LaunchedEffect(back) {
        if (back > 0) {
            val plain = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
            if (plain || !ThemeFade.run({ Studio.putBack() }, 240, art = true)) Studio.putBack()
        }
    }
    // A look, only once the D-pad is let go as well: held against the end of a rail it must not start a whole theme
    // going on under the hold.
    LaunchedEffect(Unit) {
        atRest(280, { Studio.lookDue }, { Studio.padHeld }) {
            // One fade between two finished pictures, as an option's: the old home stays whole until the new art is in.
            val plain = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
            if (plain || !ThemeFade.run({ Studio.tryFocused() }, 320, art = true)) Studio.tryFocused()
        }
    }
    // Another layout on the home (tried, kept, put back or compared): the highlight goes to the same thing there.
    val layout = Store.settings.look.homeLayout
    LaunchedEffect(layout) {
        // The layout aimed itself as it composed (HomeLayout); the highlight is asked for now it is there, and once
        // more when it has been laid out (its first frame can hand the highlight elsewhere).
        Studio.layoutShown(layout)
        Studio.aimAgain(layout)
        delay(120)
        Studio.aimAgain(layout)
        // Put back on leaving (a draft not saved): the layout that returns takes the highlight once it is there.
        if (!Studio.open) { Nav.focusTick++; Studio.refocus() }
    }
    // The home's own picture for the leave question: as it is saved (a moment after opening or saving, once its art is
    // in), and as it is when the question is asked.
    val saved = Studio.savedTick
    LaunchedEffect(Studio.open, saved) {
        if (!Studio.open) { Studio.beforeShot = null; Studio.afterShot = null; return@LaunchedEffect }
        delay(300)
        while (ThemeFade.busy) delay(60)
        if (!Studio.dirty) Studio.beforeShot = homeShot()
    }
    LaunchedEffect(Studio.leaving) {
        if (!Studio.leaving) { Studio.shotTried = false; return@LaunchedEffect }
        Studio.afterShot = homeShot()
        Studio.shotTried = true
    }
    // Another way of scrolling builds the grid again, and the highlight would fall to the dock: back to its tile.
    val scroll = Store.settings.look.gridScroll
    LaunchedEffect(scroll) {
        if (Studio.open) { withFrameNanos { }; withFrameNanos { }; Nav.focusTick++; delay(120); Nav.focusTick++ }
    }
    // The gallery's looks as Get a look last fetched them: read from its cache, never asked for here.
    LaunchedEffect(open) {
        if (open) StudioLooks.gallery = withContext(Dispatchers.IO) { runCatching { LookShare.galleryIndex(ctx, cached = true) }.getOrDefault(emptyList()) }
    }
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    // Up while the Studio is open and, after it, for as long as the home is coming forward: the strip and the light
    // leave with the home's own movement and are gone when it ends, never before and never at their old place.
    val step = StudioStep.of[LocalScreenSlot.current.ordinal]
    val out by remember(step) { androidx.compose.runtime.derivedStateOf { step.pick() > 0.001f } }
    if (open || out) {
        val single = ScreenRoles.alone
        val picking = Studio.picking
        val own = remember { arrayOfNulls<LayoutCoordinates>(1) }
        // Where the parts are now (a tap finds its part there), and where they are at rest: the light falls only
        // by the second, so it never follows the home stepping back or a layout coming on.
        var areas by remember { mutableStateOf<Map<String, StudioArea>>(emptyMap()) }
        var rested by remember { mutableStateOf<Map<String, StudioArea>>(emptyMap()) }
        // Measured afresh when picking starts, once the home has stepped back. From then on the light follows a part that
        // grows or moves (the dock coming out) as it does so, and one missing for a moment keeps its last place.
        var steadyDock by remember { mutableStateOf<StudioArea?>(null) }
        LaunchedEffect(picking, single) { rested = emptyMap(); steadyDock = null }
        // Often while the home is stepping back or coming forward, then a few times a second. Measured afresh at once
        // when the look changes: a dock that just changed its style has its new size.
        LaunchedEffect(picking, single, Store.settings.look, Studio.spot) {
            var n = 0
            var last: Map<String, StudioArea>? = null
            var same = 0
            while (true) {
                val now = own[0]?.let { measureHome(it) }.orEmpty()
                if (now != areas) areas = now
                // Where the dock stands once it has stood there for three readings: what moves the strip.
                same = if (now["dock"] != null && now["dock"] == last?.get("dock")) same + 1 else 0
                if (same >= 2 && steadyDock != now["dock"]) steadyDock = now["dock"]
                val next = if (now == last) now else if (rested.isNotEmpty()) rested + now else rested
                if (picking && next != rested) rested = next
                last = now
                delay(if (n++ < 10) 60 else 200)
            }
        }
        // Taps never reach the home underneath. While a part is picked, a tap on one of its elements picks that part.
        Box(Modifier.fillMaxSize().then(if (!open) Modifier else Modifier.pointerInput(picking) {
            detectTapGestures { p ->
                if (!picking) return@detectTapGestures
                val o = own[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                // The smallest element under the finger: the dock before the tiles' whole area, a tile before both.
                areas.entries.filter { it.value.has(p.x - o.x, p.y - o.y) }.minByOrNull { it.value.w * it.value.h }?.let { Studio.tapSpot(it.key) }
            }
        })) {
            // The strip stands under the stepped-back home. A dock that reaches down into it has the strip move to
            // the top instead: the dock is shown whole while it is the part chosen.
            var room by remember { mutableStateOf(0) }
            var span by remember { mutableStateOf(0) }
            var strip by remember { mutableStateOf(0) }
            val gap = with(LocalDensity.current) { RailGap.toPx() }
            // Decided only from a dock at rest: one gliding past (a list scrolling to it, the dock growing) moves nothing.
            // Where it stood stays where it leaves from: it never changes sides on its way out.
            val side = remember { booleanArrayOf(false) }
            if (picking) side[0] = Studio.spot == "dock" && StudioLight.covered(steadyDock, room.toFloat(), strip + gap)
            val up = side[0]
            Box(Modifier.fillMaxSize().onSizeChanged { room = it.height; span = it.width }.onPlaced { own[0] = it }) {
                StudioLightLayer(rested, picking, still, step, Studio.open)
                // The strip goes by the home's own step: it fades with it and keeps under the home's lower edge as that
                // comes down (or leaves upwards, when it stands at the top), so the two never meet.
                val there by remember(step) { androidx.compose.runtime.derivedStateOf { step.pick() > 0.001f } }
                if (!single && (picking || there)) Box(
                    Modifier.align(if (up) Alignment.TopCenter else Alignment.BottomCenter).padding(vertical = RailGap).onSizeChanged { strip = it.height }
                        .graphicsLayer {
                            val p = step.pick()
                            alpha = p
                            translationY = if (up) -(1f - p) * (size.height + gap) else (step.bottom() - step.restBottom()).coerceAtLeast(0f)
                        }.testTag(StudioStep.BESIDE),
                ) { StudioRail() }
                if (open && !single) StudioWord()
                // Bar icons, held: the app under its highlight.
                if (open && !single && Studio.holdsBar) BarAppCard(Modifier.align(Alignment.Center))
            }
            // On a wide screen the options stand in a panel at the end side, as tall as the screen; the home keeps the rest.
            val panel = with(LocalDensity.current) { if (single && span > 0) StudioFit.side(span.toDp(), room.toDp(), fontScale) else null }
            androidx.compose.runtime.SideEffect { Studio.side = panel != null }
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Studio.side = false } }
            // What the home is showing stands right under it, not at the foot of the screen.
            if (open && single && panel != null) Box(Modifier.align(Alignment.TopStart).width(with(LocalDensity.current) { span.toDp() } - panel).offset { androidx.compose.ui.unit.IntOffset(0, step.bottom().toInt() + 8.dp.roundToPx()) }.height(WordTab)) { StudioWord(round = true) }
            AnimatedVisibility(open && single && panel != null, Modifier.align(Alignment.CenterEnd), enter = fadeIn(tween(if (still) 0 else 180)), exit = fadeOut(tween(if (still) 0 else 140))) {
                StudioDeck(Modifier.width(panel ?: 0.dp).fillMaxHeight().testTag("studio-panel"), slim = true, side = true)
            }
            AnimatedVisibility(open && single && panel == null && span > 0, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(if (still) 0 else 180)), exit = fadeOut(tween(if (still) 0 else 140))) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(WordTab)) { StudioWord() }
                    StudioDeck(Modifier.fillMaxWidth().height(with(LocalDensity.current) { StudioFit.deck(step.height.toDp(), fontScale) }), slim = true)
                }
            }
        }
    }
}

/**
 * What the home is showing, when it isn't simply how it is: how it was before, or a look only tried on. A slim tab on
 * the bottom edge, under every layout's dock and clear of every bar.
 */
@Composable
private fun BoxScope.StudioWord(round: Boolean = false) {
    val word = when {
        Studio.comparing -> Tx.s(R.string.studio_compare_before)
        else -> Studio.tryingName?.let { Tx.s(R.string.studio_trying_name, it) }
    } ?: return
    // A tab that rises from the screen's lower edge; under a home that stands free, a label of its own.
    val shape = if (round) BarShape else RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
    Text(
        word,
        Modifier.align(Alignment.BottomCenter).height(WordTab).testTag(StudioStep.BESIDE)
            // Under a fade of the whole look the old tab is in the old picture: the new one comes with the fade, so a
            // longer name's ends never stand out beside it ahead of the rest.
            .graphicsLayer { val fade = ThemeFade.version; alpha = if (fade >= 0 && ThemeFade.busy) ThemeFade.gone.value else 1f }.clip(shape).background(Palette.Card.copy(alpha = 1f)).padding(horizontal = 14.dp).wrapContentHeight(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = Palette.textOn(Palette.Butter), maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The part in focus on the home itself while a part is being chosen: it keeps its brightness and the rest of the home
 * dims round it, with a soft edge and no line ([StudioLight]). The light glides from one part to the next. A part
 * without a place dims nothing. With a board open or an option held there is none: the home shows the change itself.
 */
@Composable
private fun StudioLightLayer(areas: Map<String, StudioArea>, picking: Boolean, still: Boolean, step: StudioStep.Now, open: Boolean) {
    val density = LocalDensity.current
    val air = with(density) { 8.dp.toPx() }
    val feather = with(density) { 40.dp.toPx() }
    val corner = with(density) { 18.dp.toPx() }
    var screen by remember { mutableStateOf(Size.Zero) }
    val region = if (!picking) null else StudioLight.of(areas[Studio.spot], screen.width, screen.height, air)
    val last = remember { arrayOfNulls<StudioArea>(1) }
    // The first part lit is lit where it is; the light glides only from one part to another.
    val fresh = last[0] == null
    if (region != null) last[0] = region
    val box = region ?: last[0]
    // Four numbers read while drawing.
    val spec: androidx.compose.animation.core.AnimationSpec<Float> = if (still || fresh) androidx.compose.animation.core.snap() else Motion.move()
    val l = animateFloatAsState(box?.l ?: 0f, spec, label = "studio-l")
    val t = animateFloatAsState(box?.t ?: 0f, spec, label = "studio-t")
    val r = animateFloatAsState(box?.r ?: 0f, spec, label = "studio-r")
    val b = animateFloatAsState(box?.b ?: 0f, spec, label = "studio-b")
    // Closing, it leaves by the home's own step alone, from as much as it was: no light (a part without a place, the
    // leave question) stays none, and never comes on for the frames the home takes to come forward.
    val lit = remember { BooleanArray(1) }
    if (open) lit[0] = region != null
    val shown = animateFloatAsState(if (lit[0]) 1f else 0f, if (still) androidx.compose.animation.core.snap() else Motion.fade(180), label = "studio-light")
    // The soft edge is one small picture, made once and stretched round the bright shape in nine parts on whole pixels:
    // no bands and no seams on a light home. Beyond it the dimming is plain.
    val edge = remember(corner, feather) { lightEdge(corner.toInt(), feather.toInt()) }
    val paint = remember { android.graphics.Paint().apply { color = android.graphics.Color.BLACK } }
    val from = remember { android.graphics.Rect() }
    val to = remember { android.graphics.Rect() }
    Canvas(Modifier.fillMaxSize().onSizeChanged { screen = Size(it.width.toFloat(), it.height.toFloat()) }) {
        // As bright as the home has stepped back, and on its part while the home moves: one movement for both.
        val a = minOf(shown.value, step.pick())
        if (a < 0.01f) return@Canvas
        val v = step.scale(); val ty = step.shift()
        val x0 = StudioStep.lightX(l.value, size.width * step.pivot(), v, step.restScale); val y0 = StudioStep.lightY(t.value, v, ty, step.restScale, step.restShift)
        val x1 = StudioStep.lightX(r.value, size.width * step.pivot(), v, step.restScale); val y1 = StudioStep.lightY(b.value, v, ty, step.restScale, step.restShift)
        if (x1 <= x0 || y1 <= y0) return@Canvas
        val canvas = drawContext.canvas.nativeCanvas
        val inner = corner.toInt()
        val reach = (edge.width - 1) / 2
        val out = reach - inner
        // Never narrower than its two round corners.
        val cx = (x0 + x1) / 2f; val cy = (y0 + y1) / 2f
        val hw = maxOf((x1 - x0) / 2f, inner + 1f); val hh = maxOf((y1 - y0) / 2f, inner + 1f)
        val ol = (cx - hw).toInt() - out; val ot = (cy - hh).toInt() - out
        val or = (cx + hw).toInt() + out; val ob = (cy + hh).toInt() + out
        paint.alpha = (a * 255f).toInt()
        for (row in 0..2) for (col in 0..2) {
            if (row == 1 && col == 1) continue
            from.set(lightCut(col, reach), lightCut(row, reach), lightCut(col + 1, reach), lightCut(row + 1, reach))
            to.set(
                if (col == 0) ol else if (col == 1) ol + reach else or - reach, if (row == 0) ot else if (row == 1) ot + reach else ob - reach,
                if (col == 0) ol + reach else if (col == 1) or - reach else or, if (row == 0) ot + reach else if (row == 1) ob - reach else ob,
            )
            canvas.drawBitmap(edge, from, to, paint)
        }
        paint.alpha = (StudioLight.DIM * a * 255f + 0.5f).toInt()
        val w = size.width.toInt() + 1; val h = size.height.toInt() + 1
        fun plain(l: Int, t: Int, r: Int, b: Int) { if (r > l && b > t) { to.set(l, t, r, b); canvas.drawRect(to, paint) } }
        val top = ot.coerceIn(0, h); val bottom = ob.coerceIn(top, h)
        plain(0, 0, w, top); plain(0, bottom, w, h)
        plain(0, top, ol, bottom); plain(or, top, w, bottom)
    }
}

/** Where part [i] of the edge's picture starts: its corners are [reach] px, and one pixel lies between them. */
private fun lightCut(i: Int, reach: Int): Int = when (i) { 0 -> 0; 1 -> reach; 2 -> reach + 1; else -> reach * 2 + 1 }

/** The light's soft edge round a shape with corners of [corner] px, dimming over [feather] px: black, as dark as [StudioLight.dim] says. */
private fun lightEdge(corner: Int, feather: Int): android.graphics.Bitmap {
    val reach = corner + feather
    val side = reach * 2 + 1
    val px = IntArray(side * side)
    for (y in 0 until side) for (x in 0 until side) {
        val far = kotlin.math.hypot((x - reach).toFloat(), (y - reach).toFloat()) - corner
        px[y * side + x] = (StudioLight.dim(far, feather.toFloat()) * 255f + 0.5f).toInt() shl 24
    }
    return android.graphics.Bitmap.createBitmap(px, side, side, android.graphics.Bitmap.Config.ARGB_8888)
}

/**
 * A home that keeps its dock at the end of a list: while the Studio is on the dock's part ([Studio.dockPart]) the list is at
 * the item [index] (the last one for -1), and back where it was after. The same for another part of the list with its
 * own [lit].
 */
@Composable
internal fun StudioDockInView(state: androidx.compose.foundation.lazy.LazyListState, index: Int = -1, lit: Boolean = Studio.dockPart) {
    // For the whole of the dock's part, so its switch and its options are seen without the list going back and forth.
    val was = remember { IntArray(3) { -1 } }
    // Again when the dock's row comes or goes (its switch pressed): the list is at the row's new place.
    LaunchedEffect(state, lit, index) {
        val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
        if (lit) {
            val to = if (index >= 0) index else state.layoutInfo.totalItemsCount - 1
            if (to < 0) return@LaunchedEffect
            if (was[0] < 0) { was[0] = 1; was[1] = state.firstVisibleItemIndex; was[2] = state.firstVisibleItemScrollOffset }
            runCatching { if (still) state.scrollToItem(to) else state.animateScrollToItem(to) }
        } else if (was[0] >= 0) {
            was[0] = -1
            runCatching { if (still) state.scrollToItem(was[1], was[2]) else state.animateScrollToItem(was[1], was[2]) }
        }
    }
}

/**
 * A home that keeps its dock as the last thing in a long list of games: while the Studio shows the dock
 * ([Studio.dockPart]) it stands under the list, which stays where it is and ends above it ([room] is the height the
 * list leaves free, in px). Not while the list's own dock is in sight.
 */
@Composable
internal fun BoxScope.StudioDockAhead(state: androidx.compose.foundation.lazy.LazyListState, room: androidx.compose.runtime.MutableIntState) {
    if (!Studio.open) { if (room.intValue != 0) room.intValue = 0; return }
    val atEnd by remember(state) { androidx.compose.runtime.derivedStateOf { state.layoutInfo.visibleItemsInfo.lastOrNull()?.key == "dock" } }
    val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
    // Once it stands under the list the list's own dock cannot come into sight: it stays for the whole of the part.
    val up = remember { booleanArrayOf(false) }
    val show = Studio.dockPart && (up[0] || !atEnd)
    up[0] = show
    AnimatedVisibility(
        show, Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        enter = fadeIn(tween(if (still) 0 else 160)), exit = fadeOut(tween(if (still) 0 else 120)),
    ) {
        Box(Modifier.fillMaxWidth().onSizeChanged { room.intValue = it.height }.padding(start = FocusRoomSide, end = FocusRoomSide, bottom = 10.dp)) {
            DockBar(inList = true)
        }
        DisposableEffect(Unit) { onDispose { room.intValue = 0 } }
    }
}

/** The deck on a screen it shares with the home. */
internal object StudioFit {
    /** What the deck needs for one line of a board with everything round it, at the usual text size. */
    private const val LEAST = 232f

    /**
     * How tall the deck is on a screen [tall] high at the text size [font]: what it needs, a little more on a tall screen
     * (its tiles grow), and never so much that the home is less than a quarter of it.
     */
    fun deck(tall: Dp, font: Float): Dp = maxOf(LEAST + 60f * (font - 1f).coerceAtLeast(0f), tall.value * 0.46f).coerceAtMost(tall.value * 0.74f).dp

    /** The deck stays under the home on every screen: for pictures of the two forms side by side. */
    internal var under by mutableStateOf(false)

    /** A screen is wide from here on (3:2 and wider; 4:3 and squarer keep the deck under the home). */
    const val WIDE = 1.45f

    /** The least a panel beside the home needs, at the usual text size. */
    private const val PANEL = 280f

    /**
     * On a wide screen the options stand in a panel beside the home instead of under it: its width on a screen [wide]
     * by [tall] at the text size [font], or null where they stay under it. Two fifths of the screen, never less than its
     * words need (more with large text), and never more than a little over half the width: a screen too
     * narrow for both keeps the deck under the home.
     */
    fun side(wide: Dp, tall: Dp, font: Float): Dp? {
        if (under || tall.value <= 0f || wide.value / tall.value < WIDE) return null
        val least = PANEL * (1f + 0.5f * (font - 1f).coerceAtLeast(0f))
        if (least > wide.value * 0.55f) return null
        return maxOf(least, wide.value * 0.4f).dp
    }
}

/** The room between the parts rail and the screen's edge. */
private val RailGap = 8.dp

/**
 * The parts rail: every part's glyph in one opaque strip, the one in focus lit in the accent with its name beside it.
 * It follows the reading direction, as the D-pad along it does. Each can be tapped.
 */
@Composable
internal fun StudioRail(modifier: Modifier = Modifier) {
    val shape = BarShape
    val accent = Palette.Accent
    Row(
        modifier.clip(shape).background(Palette.Card.copy(alpha = 1f)).border(1.dp, accent.copy(alpha = 0.4f), shape).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Studio.spots().forEach { s ->
            val lit = s.id == Studio.spot
            val ink = if (lit) Palette.OnAccent else Palette.Text
            Row(
                Modifier.height(34.dp).clip(shape).background(if (lit) accent else androidx.compose.ui.graphics.Color.Transparent)
                    .swallowTaps { Studio.tapSpot(s.id) }.animateContentSize().padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(16.dp)) { GlyphIcon(s.glyph, ink) }
                if (lit) {
                    // The name comes in once its pill has grown round it: half a word cut by the growing pill read as a fault.
                    val seen = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) {
                        val still = Motion.style == AnimationStyle.Off || Store.settings.reduceMotion
                        if (still) seen.snapTo(1f) else seen.animateTo(1f, tween(140, delayMillis = 120))
                    }
                    Text(
                        Tx.s(s.name), Modifier.padding(start = 7.dp, end = 3.dp).graphicsLayer { alpha = seen.value }, style = MaterialTheme.typography.labelLarge, color = ink,
                        maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}
