package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.ui.setup.Opening
import io.github.zahakj.tandem.ui.setup.HomeTravel
import io.github.zahakj.tandem.ui.setup.OpeningRest
import io.github.zahakj.tandem.ui.setup.OpeningStage
import io.github.zahakj.tandem.ui.setup.homeSlot
import io.github.zahakj.tandem.ui.setup.SetupStage
import io.github.zahakj.tandem.ui.setup.BesideSetup
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The X swap's choreography. On each screen things flow towards the hinge:
 * down on the top screen, up on the bottom one.
 *
 * - The screen losing the grid: a picture of the grid taken just before the swap is cut into its tiles, which drift
 *   away from the highlighted one (and with the flow), shrink, blur and fade, nearest first; the highlighted tile
 *   swells into the hand-off. Under them the Spotlight sweeps in: its colour band diagonally, the big icon with a
 *   little overshoot, the name card sliding up, the status pill and hints last.
 * - The screen gaining the grid: the old Spotlight slides with the flow and fades; the tiles fly in from scattered
 *   places against the flow and settle on a spring, staggered by distance from the highlighted tile; then the dock
 *   rises and the corner bits fade in.
 * That is the Scatter style (Look.swapStyle); Push, Flip, Depth and Fade move each screen whole instead, and Instant
 * skips the motion.
 * Swapping back plays the same choreography the other way round. Everything moves in graphics layers that read one
 * clock per screen in the draw phase: nothing recomposes per frame, and tile offsets are worked out once. Reduce
 * motion (or animations Off) swaps at once.
 */

/** Which physical screen this composition is on. Provided by [SwapStage]. */
val LocalScreenSlot = staticCompositionLocalOf { ScreenSlot.Top }

/** A piece of the old grid picture: a tile, the highlighted tile or the dock. */
internal class SwapPiece(val src: Rect, val path: Path, val kind: Int, val delay: Float, val dir: Offset, val dist: Float)

/** The picture a screen showed just before the swap, and (for the grid) its pieces. */
internal class SwapShot(val image: ImageBitmap, val pieces: List<SwapPiece>)

object SwapFx {
    /** The clock reads this when no swap runs. */
    const val IDLE = 1e9f
    /** How long the whole choreography runs, in ms. */
    const val LENGTH = 950f

    private val top = mutableFloatStateOf(IDLE)
    private val bottom = mutableFloatStateOf(IDLE)

    /** Milliseconds into the running swap on [slot] (read it in graphics layers only), or [IDLE]. */
    fun clock(slot: ScreenSlot) = if (slot == ScreenSlot.Top) top else bottom

    /** Which way things move on [slot]: down (1) on the top screen, up (-1) on the bottom one. */
    fun flow(slot: ScreenSlot): Float = if (slot == ScreenSlot.Top) 1f else -1f

    /** True while a swap or the startup arrival runs (a second X waits; things composed now skip their own entrance). */
    val busy: Boolean get() = swapping || intro[0] || intro[1]

    @Volatile private var swapping = false
    /** A screen held for, or playing, the startup arrival ([introHold], [introPlay]). */
    private val intro = BooleanArray(2)
    private val introJobs = arrayOfNulls<kotlinx.coroutines.Job>(2)

    private val custom = BooleanArray(2)

    /** The look of the running swap (Look.swapStyle); the startup arrival always rises in as Scatter does. */
    var style = "scatter"
        private set

    /** What arrives on [slot] animates its own pieces (grid tiles, Spotlight); otherwise the screen arrives whole. */
    fun custom(slot: ScreenSlot): Boolean = custom[slot.ordinal]

    internal val shots = arrayOfNulls<SwapShot>(2)
    internal var shotVersion by mutableIntStateOf(0)
    internal val capturers = HashMap<ScreenSlot, suspend () -> ImageBitmap>()

    /**
     * Where each home-grid tile on show is ([swapTile]; read only when a swap starts). Never one that is gone: its place holds
     * on to all of it, its picture too, and going through a big library kept every icon that had been on the screen.
     */
    internal val tiles = HashMap<String, LayoutCoordinates>()
    /** The same tiles as they are drawn: grown and risen while highlighted ([drawnTile]). */
    internal val drawn = HashMap<String, LayoutCoordinates>()
    internal var dock: LayoutCoordinates? by Loosely()
    /** The grid's bar where it is part of the screen's edge (EdgeBar.kt), by whether it is the foot's. */
    internal val edges = HashMap<Boolean, EdgeCut>()
    /** The grid's icon corner radius in px. */
    internal var tileCorner = 0f

    private val scope = CoroutineScope(AndroidUiDispatcher.Main)

    /** Runs [flip] (which swaps the screens) inside the choreography, or straight away with reduce motion. */
    fun swap(flip: () -> Unit) {
        if (busy) return
        val look = Store.settings.look.swapStyle
        if (!Flair.entering || look == "instant") { flip(); return }
        style = look
        // Only Scatter cuts the grid into tiles and lets the Spotlight build itself; the others move whole screens.
        val scatter = look == "scatter"
        swapping = true
        scope.launch {
            try {
                val libSlot = if (ScreenRoles.libraryOnBottom) ScreenSlot.Bottom else ScreenSlot.Top
                val detSlot = if (libSlot == ScreenSlot.Top) ScreenSlot.Bottom else ScreenSlot.Top
                val gridShown = IconGrid.enabled && Nav.route == Route.Home && Layers.top == null && !Nav.overlayOpen
                val libImage = capture(libSlot)
                val detImage = capture(detSlot)
                shots[libSlot.ordinal] = libImage?.let { SwapShot(it, if (gridShown && scatter) pieces(it.width, it.height) else emptyList()) }
                shots[detSlot.ordinal] = detImage?.let { SwapShot(it, emptyList()) }
                // After the flip the library's old screen shows the details and the other one the library.
                custom[libSlot.ordinal] = scatter && Store.settings.bottomMode != "clock" && Spotlight.wanted(Selection.current)
                custom[detSlot.ordinal] = scatter && gridShown
                top.floatValue = 0f
                bottom.floatValue = 0f
                shotVersion++
                flip()
                // Hold the first pose until both screens have drawn their new content, so nothing starts half-way.
                withFrameNanos { }
                withFrameNanos { }
                val start = withFrameNanos { it }
                while (true) {
                    val t = (withFrameNanos { it } - start) / 1_000_000f
                    top.floatValue = t
                    bottom.floatValue = t
                    if (t >= LENGTH) break
                }
            } finally {
                top.floatValue = IDLE
                bottom.floatValue = IDLE
                shots.fill(null)
                shotVersion++
                swapping = false
                style = "scatter"
            }
        }
    }

    /**
     * Startup ([StartFlow]): [slot]'s content waits out of sight (its clock holds at 0, so the stage layer and every
     * [swapArrive] piece are invisible) until [introPlay]. Nothing with reduce motion or animations off.
     */
    fun introHold(slot: ScreenSlot) {
        if (swapping || !Flair.entering) return
        intro[slot.ordinal] = true
        custom[slot.ordinal] = false
        clock(slot).floatValue = 0f
    }

    /**
     * Plays the arrival half of the swap on a held [slot], with no old picture leaving: the grid's tiles fly in
     * ([pieces]) or the whole content rises in. Starts two frames on, once the screen has drawn its content.
     */
    fun introPlay(slot: ScreenSlot, pieces: Boolean) {
        val i = slot.ordinal
        if (!intro[i] || introJobs[i] != null) return
        custom[i] = pieces
        val clock = clock(slot)
        introJobs[i] = scope.launch {
            try {
                withFrameNanos { }
                withFrameNanos { }
                val start = withFrameNanos { it }
                while (true) {
                    val t = (withFrameNanos { it } - start) / 1_000_000f
                    clock.floatValue = t
                    if (t >= LENGTH) break
                }
            } finally {
                clock.floatValue = IDLE
                custom[i] = false
                intro[i] = false
                introJobs[i] = null
            }
        }
    }

    private val arrivals = IntArray(2)

    /**
     * [slot]'s content changed whole (a home layout or games view tried from Start, LayoutSwitch): it rises in again
     * the way the startup arrival brings a screen in, whole. A new arrival before one ends starts over. Nothing while a
     * swap or the startup arrival runs, or with reduce motion.
     */
    fun arrive(slot: ScreenSlot) {
        val i = slot.ordinal
        if (swapping || intro[i] || !Flair.entering) return
        val gen = ++arrivals[i]
        val clock = clock(slot)
        clock.floatValue = 0f
        scope.launch {
            try {
                // The frame the layout changes in composes it, and the next one settles what that started (its first
                // pictures from the memory cache, the focus handed to it): both are long, so the rise starts after
                // them, held out of sight meanwhile, and every frame of it moves.
                withFrameNanos { }
                withFrameNanos { }
                val start = withFrameNanos { it }
                while (arrivals[i] == gen) {
                    val t = (withFrameNanos { it } - start) / 1_000_000f
                    if (arrivals[i] != gen) break
                    clock.floatValue = t
                    if (t >= ARRIVE_MS) break
                }
            } finally {
                if (arrivals[i] == gen) clock.floatValue = IDLE
            }
        }
    }

    /** How long a whole screen's arrival runs (it is still by about half a second). */
    private const val ARRIVE_MS = 700f

    /** A held [slot] that never showed: from now on it shows normally, with no arrival. */
    fun introDrop(slot: ScreenSlot) {
        val i = slot.ordinal
        if (!intro[i] || introJobs[i] != null) return
        intro[i] = false
        custom[i] = false
        clock(slot).floatValue = IDLE
    }

    private suspend fun capture(slot: ScreenSlot): ImageBitmap? {
        val c = capturers[slot] ?: return null
        return withTimeoutOrNull(160) { runCatching { c() }.getOrNull() }
    }

    /** The grid's tiles and dock as pieces of the picture, with their delays and directions worked out once. */
    private fun pieces(w: Int, h: Int): List<SwapPiece> {
        val screen = Rect(0f, 0f, w.toFloat(), h.toFloat())
        val focusKey = FocusMemory.get(Route.Home.key)
        val placed = tiles.mapNotNull { (k, c) ->
            if (!c.isAttached) return@mapNotNull null
            val r = c.boundsInRoot()
            if (r.width < 4f || r.height < 4f || !r.overlaps(screen)) null else k to r
        }
        if (placed.isEmpty()) return emptyList()
        val size = placed.maxOf { it.second.width }.coerceAtLeast(1f)
        val focus = placed.firstOrNull { it.first == focusKey }?.second?.center ?: screen.center
        val out = ArrayList<SwapPiece>()
        for ((k, r0) in placed) {
            val isFocus = k == focusKey
            // The highlighted tile has grown and wears its ring a few px outside its bounds: take those too.
            val grow = if (isFocus) size * 0.14f else size * 0.03f
            val r = r0.inflate(grow).intersect(screen)
            val v = r.center - focus
            val len = hypot(v.x, v.y)
            val dist = len / size
            val dir = if (len < 1f) Offset.Zero else v / len
            val path = Path().apply { addRoundRect(RoundRect(r, CornerRadius(tileCorner + grow))) }
            out += SwapPiece(r, path, if (isFocus) 1 else 0, if (isFocus) 0f else min(dist, 6f) * 22f, dir, dist)
        }
        // In the edge the dock, its ground and the corners are one: a pill cut out of it tore it.
        val whole = edges.values.mapNotNull { e -> e.take()?.let { (path, r) -> SwapPiece(r.intersect(screen), path, 3, 30f, Offset(0f, if (e.foot) 1f else -1f), 0f) } }
        out += whole
        if (whole.none { it.dir.y > 0f }) dock?.takeIf { it.isAttached }?.boundsInRoot()?.takeIf { it.width > 4f && it.overlaps(screen) }?.let { r0 ->
            val r = r0.inflate(size * 0.12f).intersect(screen)
            out += SwapPiece(r, Path().apply { addRoundRect(RoundRect(r, CornerRadius(r.height / 2f))) }, 2, 30f, Offset.Zero, 0f)
        }
        return out
    }
}

// ---- Curves ----

/** A spring from 0 to 1 (with a little overshoot for damping under 1), [ms] after it starts. */
fun springAt(ms: Float, damping: Float = 0.62f, hz: Float = 2.2f): Float {
    if (ms <= 0f) return 0f
    val t = ms / 1000f
    val w = 2f * PI.toFloat() * hz
    val z = damping.coerceIn(0.05f, 0.99f)
    val wd = w * sqrt(1f - z * z)
    return 1f - exp(-z * w * t) * (cos(wd * t) + z * w / wd * sin(wd * t))
}

/** Flip: when the old picture is edge-on and the new one starts turning in, in ms. */
private const val FLIP_HALF = 260f

private fun easeOutCubic(x: Float): Float { val c = 1f - x.coerceIn(0f, 1f); return 1f - c * c * c }

private fun smooth(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

// ---- Arrivals (things that come in with a swap) ----

/**
 * Comes in with a swap on this screen: from ([fromX], [fromY]) px and [fromScale], [delayMs] after it starts, on a
 * spring, fading in over [fadeMs]. Only while what arrives here animates its own pieces ([SwapFx.custom]).
 */
fun Modifier.swapArrive(
    slot: ScreenSlot, delayMs: Float, fromX: Float, fromY: Float, fromScale: Float = 1f, fadeMs: Float = 160f,
    damping: Float = 0.62f,
): Modifier = graphicsLayer(Arrival(slot, delayMs, fromX, fromY, fromScale, fadeMs, damping))

/** The same for the same numbers: a layer made of a new function each time had everything with one composed again with its page. */
internal data class Arrival(
    val slot: ScreenSlot, val delayMs: Float, val fromX: Float, val fromY: Float, val fromScale: Float, val fadeMs: Float, val damping: Float,
) : (androidx.compose.ui.graphics.GraphicsLayerScope) -> Unit {
    override fun invoke(layer: androidx.compose.ui.graphics.GraphicsLayerScope) = with(layer) {
        val t = SwapFx.clock(slot).floatValue
        if (t >= SwapFx.IDLE / 2f || !SwapFx.custom(slot)) return@with
        val ms = t - delayMs
        val p = springAt(ms, damping)
        translationX = fromX * (1f - p)
        translationY = fromY * (1f - p)
        val s = fromScale + (1f - fromScale) * p
        scaleX = s; scaleY = s
        fadeWhole((ms / fadeMs).coerceIn(0f, 1f))
    }
}

/** The Spotlight's colour band or hero sweeping in diagonally, from the top right (bottom right on the bottom screen). */
fun Modifier.swapSweep(slot: ScreenSlot): Modifier = graphicsLayer {
    val t = SwapFx.clock(slot).floatValue
    if (t >= SwapFx.IDLE / 2f || !SwapFx.custom(slot)) return@graphicsLayer
    val e = easeOutCubic(t / 440f)
    translationX = size.width * 0.32f * (1f - e)
    translationY = -SwapFx.flow(slot) * size.height * 0.24f * (1f - e)
    alpha = (t / 180f).coerceIn(0f, 1f)
}

/**
 * The tint the wallpaper takes from what is highlighted on the page (a system bar button over it leaves it be). On the
 * details screen it changes with the details ([skimSettled]): by itself it had that screen drawn in the frame the
 * highlight's own screen needs, which then waited for it.
 */
@Composable
private fun selectionTint(slot: ScreenSlot): Color = when (val s = if (slot == StartFlow.librarySlot()) Selection.page else skimSettled { Selection.page }) {
    is Selected.GameItem -> Palette.forName(s.game.platform.id)
    is Selected.System -> Palette.forName(s.library.platform.id)
    is Selected.Group -> s.color
    is Selected.Setting -> s.color
    is Selected.App -> appTint(s.pkg)
    is Selected.Bar -> SystemBar.item(s.id)?.color ?: Palette.Lavender
    Selected.Home -> Palette.Lavender
}

/**
 * One screen's stage: its wallpaper (which stays put through a swap, so a video never restarts behind the motion),
 * the content (recorded into a layer, so a swap can take its picture), and the old picture on top while a swap runs.
 */
@Composable
fun SwapStage(slot: ScreenSlot, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    DisposableEffect(slot, layer) {
        val c: suspend () -> ImageBitmap = { layer.picture() }
        SwapFx.capturers[slot] = c
        onDispose { if (SwapFx.capturers[slot] === c) SwapFx.capturers.remove(slot) }
    }
    // A cold start holds both screens out of sight until the library is ready, then plays their arrival (StartFlow).
    DisposableEffect(slot) {
        StartFlow.stageShown(slot)
        onDispose { StartFlow.stageGone(slot) }
    }
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalScreenSlot provides slot) {
        Box(Modifier.fillMaxSize()) {
            // A new Tandem's opening: until its light has settled, nothing under it is composed.
            if (Opening.wall(slot)) {
            TandemTheme { Wallpaper(slot, selectionTint(slot), Modifier.recordWallpaper(slot)); OneRowGlow(slot) }
            androidx.compose.runtime.CompositionLocalProvider(LocalOnStage provides true) { Box(
                Modifier.fillMaxSize()
                    // Content without its own choreography arrives whole, the way the chosen style moves (Look.swapStyle).
                    .graphicsLayer {
                        if (ThemeFade.through) { alpha = ThemeFade.come(); return@graphicsLayer }
                        val t = SwapFx.clock(slot).floatValue
                        if (t >= SwapFx.IDLE / 2f || SwapFx.custom(slot)) return@graphicsLayer
                        val f = SwapFx.flow(slot)
                        when (SwapFx.style) {
                            // In from the hinge side, pushing the old picture out the far edge.
                            "push" -> translationY = f * size.height * (1f - easeOutCubic((t - 20f) / 520f))
                            // The back of the card: turns in once the old picture has turned edge-on.
                            "flip" -> {
                                cameraDistance = 14f * density
                                rotationX = -f * 90f * (1f - easeOutCubic((t - FLIP_HALF) / 380f))
                                alpha = if (t < FLIP_HALF) 0f else 1f
                            }
                            // From a little in front of the glass, settling back as it fades in.
                            "depth" -> {
                                val e = easeOutCubic((t - 90f) / 460f)
                                val s = 1.08f - 0.08f * e
                                scaleX = s; scaleY = s
                                alpha = e
                            }
                            "fade" -> alpha = ((t - 60f) / 300f).coerceIn(0f, 1f)
                            // Scatter: against the flow, on a soft spring.
                            else -> {
                                val p = springAt(t - 60f, 0.8f, 1.9f)
                                translationY = -f * 46f * density * (1f - p)
                                alpha = ((t - 60f) / 200f).coerceIn(0f, 1f)
                            }
                        }
                    }
                    .drawWithContent {
                        // Under a new Tandem's opening the home is composed in one frame and drawn in another.
                        if (!Opening.paints(slot)) return@drawWithContent
                        layer.record { this@drawWithContent.drawContent() }
                        if (!HomeTravel.on || slot != homeSlot) drawLayer(layer)
                        // Its tiles are travelling instead. A dot of it stays on: a page not drawn at all lets go of what it holds, and its picture would be empty.
                        else clipRect(0f, 0f, 1f, 1f) { this@drawWithContent.drawLayer(layer) }
                    },
            ) { BesideSetup(slot) { if (Opening.page(slot)) { content(); if (slot == ScreenSlot.Top) androidx.compose.runtime.SideEffect(Opening::homeComposed) } } } }
            if (slot == homeSlot) HomeTravel.Overlay()
            // Adjusting a screen's picture takes both screens whole (ArtFraming.kt).
            ArtFramingStage(slot)
            // Above the arriving layer, so the splash fades on its own while the content comes in under it.
            StartSplash(slot)
            SwapOverlay(slot)
            ThemeFadeOverlay(slot)
            }
            if (Opening.asks(slot)) Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (Opening.veiled) 0f else 1f }) { SetupStage(slot) }
            OpeningStage(slot)
            if (slot == ScreenSlot.Top) OpeningRest()
        }
    }
}

/** The old picture leaving this screen: whole (sliding with the flow) or cut into tiles that scatter. */
@Composable
private fun SwapOverlay(slot: ScreenSlot) {
    @Suppress("UNUSED_VARIABLE") val version = SwapFx.shotVersion
    val shot = SwapFx.shots[slot.ordinal] ?: return
    val clock = SwapFx.clock(slot)
    val flow = SwapFx.flow(slot)
    val d = LocalDensity.current.density
    val scattered = shot.pieces.isNotEmpty()
    Canvas(
        Modifier.fillMaxSize().graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
            val t = clock.floatValue
            // Flip: the old picture turns edge-on over the first half.
            if (!scattered && SwapFx.style == "flip") {
                cameraDistance = 14f * density
                val p = (t / FLIP_HALF).coerceIn(0f, 1f)
                rotationX = flow * 90f * p * p
            }
            renderEffect = if (scattered && Build.VERSION.SDK_INT >= 31 && t < SwapFx.LENGTH) {
                val r = smooth(t / 280f) * 7f * d
                if (r > 0.5f) BlurEffect(r, r, TileMode.Decal) else null
            } else null
        },
    ) {
        val t = clock.floatValue
        if (t >= SwapFx.LENGTH) return@Canvas
        val img = shot.image
        if (!scattered) {
            when (SwapFx.style) {
                // Out the far edge, away from the hinge.
                "push" -> {
                    val e = easeOutCubic(t / 520f)
                    if (e < 1f) translate(0f, -flow * size.height * e) { drawImage(img) }
                }
                "flip" -> if (t < FLIP_HALF) drawImage(img)
                // Sinking back into the screen as it fades.
                "depth" -> {
                    val e = easeOutCubic(t / 360f)
                    if (e < 1f) scale(1f - 0.12f * e, 1f - 0.12f * e, center) { drawImage(img, alpha = 1f - e) }
                }
                "fade" -> {
                    val e = smooth(t / 300f)
                    if (e < 1f) drawImage(img, alpha = 1f - e)
                }
                // Scatter's hero leaving: it slides with the flow, shrinks a touch and fades.
                else -> {
                    val p = easeOutCubic(t / 340f)
                    if (p < 1f) withTransform({ translate(0f, flow * 44f * d * p); scale(1f - 0.05f * p, 1f - 0.05f * p, center) }) {
                        drawImage(img, alpha = 1f - p)
                    }
                }
            }
            return@Canvas
        }
        // What isn't a tile (Pip, the hints) drifts with the flow and fades quickly; the tiles are cut out of it.
        val pb = easeOutCubic(t / 220f)
        if (pb < 1f) {
            translate(0f, flow * 22f * d * pb) {
                drawImage(img, alpha = 1f - pb)
                for (pc in shot.pieces) drawPath(pc.path, Color.Black, blendMode = BlendMode.Clear)
            }
        }
        for (pc in shot.pieces) {
            val length = when (pc.kind) { 1 -> 260f; 2, 3 -> 240f; else -> 320f }
            val local = ((t - pc.delay) / length).coerceIn(0f, 1f)
            if (local >= 1f) continue
            val e = local * local * (3f - 2f * local)
            val reach = (26f + 9f * min(pc.dist, 6f)) * d
            val dx: Float
            val dy: Float
            val s: Float
            when (pc.kind) {
                1 -> { dx = 0f; dy = flow * 18f * d * e; s = 1f + 0.32f * e }
                2 -> { dx = 0f; dy = flow * 56f * d * e; s = 1f - 0.06f * e }
                // Out over the side of the screen it is part of, whichever way the rest goes.
                3 -> { dx = 0f; dy = pc.dir.y * pc.src.height * e; s = 1f }
                else -> { dx = pc.dir.x * reach * e; dy = pc.dir.y * reach * e + flow * 78f * d * e; s = 1f - 0.22f * e }
            }
            val a = 1f - e
            val c = pc.src.center
            withTransform({ translate(dx, dy); scale(s, s, c) }) {
                clipPath(pc.path) {
                    drawImage(
                        img,
                        srcOffset = IntOffset(pc.src.left.roundToInt(), pc.src.top.roundToInt()),
                        srcSize = IntSize(pc.src.width.roundToInt().coerceAtMost(img.width - pc.src.left.roundToInt()), pc.src.height.roundToInt().coerceAtMost(img.height - pc.src.top.roundToInt())),
                        dstOffset = IntOffset(pc.src.left.roundToInt(), pc.src.top.roundToInt()),
                        dstSize = IntSize(pc.src.width.roundToInt().coerceAtMost(img.width - pc.src.left.roundToInt()), pc.src.height.roundToInt().coerceAtMost(img.height - pc.src.top.roundToInt())),
                        alpha = a,
                    )
                }
            }
        }
    }
}

/**
 * A theme change as one crossfade: both screens' pictures are taken, the new theme goes on in a single frame under
 * them, and the old pictures fade out ([ThemeFadeOverlay], drawn by each [SwapStage]). Blending the colours instead
 * recomposed everything that reads the theme on every frame of the blend: about 20 ms of main thread per frame on each
 * screen, so a theme change ran at 20-30 fps for half a second.
 */
/**
 * Tile pictures being read or drawn right now (TileArtView), counted from the last [watch]: a fade between two sets
 * of art waits for them (ThemeFade.run), so no tile shows empty in between.
 */
internal object ArtLoads {
    const val LIMIT_MS = 1000L
    /** How long a tile's picture takes to fade in once it is read (Images' crossfade). */
    private const val FADE_MS = 180L
    private val open = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var began = false

    fun watch() { open.set(0); began = false }
    fun begin() { open.incrementAndGet(); began = true }
    fun end() { if (open.decrementAndGet() < 0) open.set(0) }
    val idle: Boolean get() = open.get() <= 0

    /** One picture's own count: once however often it starts over, and not at all once it has left ([rememberArtLoad]). */
    class One {
        private var on = false
        fun begin() { if (!on) { on = true; ArtLoads.begin() } }
        fun end() { if (on) { on = false; ArtLoads.end() } }
    }

    /** Waits out the pictures' own fade when any were read since the last look; true when there were (look again). */
    suspend fun settle(): Boolean {
        if (!began) return false
        began = false
        kotlinx.coroutines.delay(FADE_MS)
        return true
    }
}

/**
 * For a picture drawn here. One scrolled away while it was still being read never says that it is in: counted for good, it
 * kept Tandem from ever being at rest, and the pictures gone from the screens from being let go (MemoryRest).
 */
@Composable
internal fun rememberArtLoad(): ArtLoads.One {
    val one = androidx.compose.runtime.remember { ArtLoads.One() }
    androidx.compose.runtime.DisposableEffect(one) { onDispose { one.end() } }
    return one
}

object ThemeFade {
    internal val shots = arrayOfNulls<ImageBitmap>(2)
    /** Each screen's wallpaper as it was, under its picture: what the change does to the wallpaper is held back too. */
    internal val walls = arrayOfNulls<ImageBitmap>(2)
    /** How far back each screen's home stood when its picture was taken (its scale and shift): see [ThemeFadeOverlay]. */
    internal val stood = Array(2) { floatArrayOf(1f, 0f) }

    /** The wallpaper keeps its own old picture up for this fade (WallpaperHold): the one taken here is not drawn too. */
    internal fun wallKept(slot: ScreenSlot) { if (walls[slot.ordinal] != null) { walls[slot.ordinal] = null; version++ } }
    internal var version by mutableIntStateOf(0)
    internal val gone = androidx.compose.animation.core.Animatable(1f)
    /** This fade is between two arrangements of one home: the old is nearly gone before the new comes, over the wallpaper they share, so nothing on it is seen twice and it is never bare. */
    internal var through by mutableStateOf(false)
        private set
    internal fun come(): Float = ((gone.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
    internal fun left(): Float = if (through) (1f - gone.value / 0.65f).coerceIn(0f, 1f) else 1f - gone.value

    /** A fade is in flight: whatever changes under it meanwhile needs none of its own. */
    internal var busy = false
        private set

    /**
     * Takes the pictures, calls [apply] and fades them out; false (nothing applied) when a picture can't be had or a
     * fade is already going. [hold]: how long the old pictures stay whole first, for what [apply] puts on to be
     * loaded and drawn under them (new art), so the fade is between two finished pictures. The wallpaper is part of
     * the old picture (a video isn't: it plays on), so one drawn in the theme's colours never shows in the new ones
     * under the old tiles; the new one goes on at once under it (Wallpaper) and its picture is waited for with [art].
     */
    suspend fun run(apply: () -> Unit, millis: Int, hold: Long = 0, art: Boolean = false, through: Boolean = false): Boolean {
        if (busy || SwapFx.shots.any { it != null } || SwapFx.capturers.isEmpty()) return false
        val taken = ScreenSlot.entries.mapNotNull { slot ->
            val c = SwapFx.capturers[slot] ?: return@mapNotNull null
            slot to (withTimeoutOrNull(160) { runCatching { c() }.getOrNull() } ?: return false)
        }
        val look = Store.settings.look
        val behind = taken.map { (slot, _) ->
            val key = wallpaperKey(slot, look.wallTop, look.wallBottom, Themes.live)
            if (key.startsWith("file:") && isVideoKey(key)) null
            else ActionMenu.wallpapers[slot]?.let { l -> withTimeoutOrNull(160) { runCatching { l.picture() }.getOrNull() } }
        }
        busy = true
        try {
            gone.snapTo(0f)
            taken.forEachIndexed { i, (slot, img) ->
                shots[slot.ordinal] = img; walls[slot.ordinal] = behind[i]
                val step = StudioStep.of[slot.ordinal]
                stood[slot.ordinal][0] = step.scale(); stood[slot.ordinal][1] = step.shift()
            }
            this.through = through
            version++
            if (art) ArtLoads.watch()
            apply()
            // The frame that puts the new theme on is a long one; the fade starts after it, not part way through.
            withFrameNanos { }
            if (hold > 0) kotlinx.coroutines.delay(hold)
            // New tile art: the old picture stays whole until every tile has its own in (and its own fade is over),
            // or a second has gone by.
            if (art) withTimeoutOrNull(ArtLoads.LIMIT_MS) {
                do {
                    // The theme goes on in the first of these, what it changes (tiles, the wallpaper) asks for its
                    // pictures in the next, and they are counted by the third.
                    withFrameNanos { }
                    withFrameNanos { }
                    withFrameNanos { }
                    while (!ArtLoads.idle) withFrameNanos { }
                } while (ArtLoads.settle())
            }
            gone.animateTo(1f, androidx.compose.animation.core.tween(millis, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        } finally {
            shots.fill(null)
            walls.fill(null)
            this.through = false
            version++
            busy = false
        }
        return true
    }
}

/** The old theme's picture on this screen while [ThemeFade] runs; only its alpha changes per frame (draw phase). */
@Composable
internal fun ThemeFadeOverlay(slot: ScreenSlot) {
    @Suppress("UNUSED_VARIABLE") val version = ThemeFade.version
    val img = ThemeFade.shots[slot.ordinal] ?: return
    val wall = ThemeFade.walls[slot.ordinal]
    // One layer for both, so the old screen fades as one picture.
    val step = StudioStep.of[slot.ordinal]
    val stood = ThemeFade.stood[slot.ordinal]
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = ThemeFade.left() }) {
        if (wall != null) drawImage(wall)
        // A home that is stepping back or coming forward under the fade (the Studio closing on a look put back): its
        // old picture moves with it, so the two stay one home.
        val k = step.scale() / stood[0]
        if (k in 0.9995f..1.0005f) drawImage(img)
        else withTransform({
            translate(size.width / 2f * (1f - k), step.shift() - stood[1] * k)
            scale(k, k, androidx.compose.ui.geometry.Offset.Zero)
        }) { drawImage(img) }
    }
}

/** This is home-grid tile [key]: [SwapFx.tiles] knows its place for as long as it is there. */
internal fun Modifier.swapTile(key: String): Modifier = this then SwapTileElement(key, drawn = false)

/** The same tile inside the layer it grows in: [SwapFx.drawn] knows it. */
internal fun Modifier.drawnTile(key: String): Modifier = this then SwapTileElement(key, drawn = true)

private data class SwapTileElement(val key: String, val drawn: Boolean) : ModifierNodeElement<SwapTileNode>() {
    override fun create() = SwapTileNode(key, if (drawn) SwapFx.drawn else SwapFx.tiles)
    override fun update(node: SwapTileNode) { if (node.key != key) { node.drop(); node.key = key; node.at?.let { node.tiles[key] = it } } }
}

private class SwapTileNode(var key: String, val tiles: HashMap<String, LayoutCoordinates>) : Modifier.Node(), LayoutAwareModifierNode {
    var at: LayoutCoordinates? = null
    /** Another screen's grid may have this tile by now: then it is that one's. */
    fun drop() { if (at != null && tiles[key] === at) tiles.remove(key) }
    override fun onPlaced(coordinates: LayoutCoordinates) { at = coordinates; tiles[key] = coordinates }
    override fun onDetach() { drop(); at = null }
}
