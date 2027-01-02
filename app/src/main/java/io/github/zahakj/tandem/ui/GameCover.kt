package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.ui.setup.HomeTravel
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.CoverCache
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.CoverCandidate
import io.github.zahakj.tandem.data.CoverRule
import io.github.zahakj.tandem.data.CoverShape
import io.github.zahakj.tandem.data.CoverSource
import io.github.zahakj.tandem.data.Packaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * A game's cover filling its block edge to edge, in every view and for every system: the best of its real pictures
 * for the block's shape and size, cropped to it ([CoverRule], the rule and why). No case, band or title is drawn
 * round it. [size] is the block's size when it can't be measured (an unbounded parent). [only]: a picture the block
 * was already shaped to (Keep cover proportions), drawn as it is instead of choosing one. [least]: how much of a box a
 * crop must keep, else it is shown whole ([CoverRule.choose]). [onShown] runs once the
 * picture is drawn (or there is none). [still]: read before it is in view, so it stands there whole at once: a fade
 * starts with the first drawing of the picture, however long it has been in. A new game is wrapped wherever its cover shows
 * (NewWrap.kt); [wraps]: a press on it opens it here, which it does not in a widget, a reel or a picture of a page. [told]: shown as it is,
 * where the player works on this very game (its editor, its files) or it is starting.
 */
@Composable
fun GameCover(game: Game, size: Dp = 120.dp, fill: Boolean = false, only: CoverArts.Art? = null, least: Float = 0f, still: Boolean = false, wraps: Boolean = false, told: Boolean = false, onShown: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val held = remember(game.key) { HeldCover() }
    val name = if (told) game.title else nameOf(game)
    // The picture that is in, and how it was drawn. Another one chosen later comes in over it, and it goes only once that
    // is whole: a cover once shown never dims, and never gives way to a name.
    var inPlace by remember(game.key) { mutableStateOf<Drawn?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().then(if (wraps) Modifier.risesOpen(game) else Modifier)) {
        val fallback = with(density) { size.roundToPx() }
        val w = if (constraints.hasBoundedWidth && constraints.maxWidth > 0) constraints.maxWidth else fallback
        val h = if (constraints.hasBoundedHeight && constraints.maxHeight > 0) constraints.maxHeight else fallback
        val arts = CoverArts.of(ctx, game)
        // Rounded so a block that grows a few px (a highlight's scale is a layer, not a size) keeps its answer.
        val bw = bucket(w); val bh = bucket(h)
        val asked = CoverShape.forSystem(game.platform.id)
        val fit = remember(arts, bw, bh, fill, least, asked) { arts?.let { a -> CoverRule.choose(a.map { CoverCandidate(it.source, it.width, it.height) }, w, h, if (fill) Float.MAX_VALUE else CoverRule.MAX_FILL, least, asked) } }
        val next: Drawn? = when {
            only != null -> Drawn(only.file, Alignment.Center)
            arts != null && fit == null -> { LaunchedEffect(game.key) { onShown?.invoke() }; null }
            arts != null && fit != null -> {
                val art = arts[fit.index]
                if (fit.whole) Drawn(art.file, Alignment.Center, art)
                else if (!fit.detect) Drawn(art.file, BiasAlignment(fit.biasX, fit.biasY))
                else {
                    // Key art's crop is found in the picture: until it is (a moment, once per picture), the picture waits
                    // rather than showing centred and then sliding over inside its card.
                    val aspect = w.toFloat() / h
                    val known = remember(art.file, (aspect * 20).toInt()) { ArtPick.knownAlignment(art.file, aspect) }
                    produceState(known, art.file, (aspect * 20).toInt()) {
                        if (value == null) value = withContext(Dispatchers.IO) { ArtPick.cropAlignment(art.file, aspect) }
                    }.value?.let { Drawn(art.file, it) }
                }
            }
            // Never read before (a game just added, or the first start with the covers kept): its pictures come first in
            // the queue, so they are a moment away. Its box art if they take longer than that, cropped where the rule
            // will crop it ([BoxCrop]).
            else -> {
                val box = remember(game.key, game.meta.box, io.github.zahakj.tandem.inside.GamePictures.revision) { Libraries.of(game)?.box(game) }
                val slow by produceState(false, game.key) { kotlinx.coroutines.delay(READ_GRACE_MS); value = true }
                box?.takeIf { slow }?.let { Drawn(it, BoxCrop) }
            }
        }
        // An opaque ground in the system's colour ([coverWaiting]) lies under the picture, so a cover with see-through parts (a cut-out
        // PNG, a faded scan) never shows the wallpaper through it, and the title on it only while nothing has been drawn
        // yet, so it never shows through a see-through cover either.
        val none = only == null && arts != null && fit == null
        val covered = Modifier.fillMaxSize().underPaper(game.takeUnless { told })
        // The same picture cropped and shown whole are two: the one in place stays until the other is there.
        val under = inPlace?.takeIf { it.look != next?.look && !none }
        if (none) PlainGameArt(game, covered, name)
        else {
            val here = remember(game.key) { next != null && HeldCover.here(ctx, next.file.path) }
            Box(covered.coverWaiting(game, here || inPlace != null))
            // A picture is on its way: its name only if it takes long, never for the moment it takes to be read.
            val late by produceState(false, game.key) { value = false; kotlinx.coroutines.delay(NAME_GRACE_MS); value = true }
            if (late && arts != null && only == null && inPlace == null) PlainGameArt(game, covered, name)
        }
        // The home travels to another layout with its covers in, never with one half there.
        if (HomeTravel.watching && !none && inPlace == null) HomeTravel.Awaited()
        // One call for both, so the picture in place is the same one while the next comes in over it.
        for (d in listOfNotNull(under, next)) key(d.look) {
            val current = d.look == next?.look
            var loaded by remember { mutableStateOf(false) }
            LaunchedEffect(loaded, current, d) {
                if (!loaded || !current) return@LaunchedEffect
                // Over the one before it until it has faded in.
                if (inPlace.let { it != null && it.look != d.look }) kotlinx.coroutines.delay(SWAP_MS)
                inPlace = d
            }
            CoverPicture(d, w, h, bw, bh, game, name, held, still, covered) { loaded = true; if (current) onShown?.invoke() }
        }
        // New in the library: wrapped until it is opened. Smaller than 20 dp a present is a smudge; below 30 it has its bow, but no press.
        if (!told) { val least = minOf(maxWidth, maxHeight); WrapOver(game, stands = wraps && least >= 30.dp, small = least < 20.dp) }
    }
}

/**
 * What lies under a cover's picture. Until that is [there] a card's plain tone: the system's colour is not the
 * picture's, and a page of covers flashed in it first. Then [coverGround], which shows only through a see-through one.
 */
@Composable
private fun Modifier.coverWaiting(game: Game, there: Boolean): Modifier {
    val tint = androidx.compose.animation.core.animateFloatAsState(if (there) 1f else 0f, Motion.timed(160, 160), label = "cover-ground")
    val wait = Palette.CardHigh.copy(alpha = 1f)
    val ground = coverGround(game)
    return drawBehind {
        val t = tint.value
        if (t < 1f) drawRect(wait)
        if (t > 0f) drawRect(ground, alpha = t)
    }
}

/** How long a cover waits for its pictures' sizes before the box art shows instead. */
private const val READ_GRACE_MS = 100L

/** How long a cover's picture may take before the game's name shows in its place. */
private const val NAME_GRACE_MS = 500L

/** A new picture's fade (160 ms, [coverRequest]) and a frame or two. */
private const val SWAP_MS = 200L

/** A picture as a cover draws it: cropped at [align], or whole ([WholeCover]) when it is [whole]. */
private data class Drawn(val file: File, val align: Alignment, val whole: CoverArts.Art? = null) {
    /** Two that differ in this are drawn one over the other, never one in place of the other. */
    val look: Pair<File, Boolean> get() = file to (whole != null)
}

@Composable
private fun CoverPicture(d: Drawn, w: Int, h: Int, bw: Int, bh: Int, game: Game, name: String, held: HeldCover, calm: Boolean, modifier: Modifier, onShown: () -> Unit) {
    // Composed ahead on a layout not seen yet (LayoutWarm), a fade would wait for the first time it is drawn: the layout
    // came on with its covers half there.
    val asleep = LocalSlotAsleep.current
    val still = calm || remember { asleep() }
    if (d.whole != null) {
        // Its own ground is opaque: it comes in as one, once its picture is there. One already on the screen (the same
        // tile, lifted into Y's card) is there from the first frame: a tile in hand is never without its picture.
        val ctx = LocalContext.current
        var there by remember { mutableStateOf(HeldCover.here(ctx, d.whole.file.path)) }
        val a = androidx.compose.animation.core.animateFloatAsState(if (there) 1f else 0f, if (HomeTravel.on) androidx.compose.animation.core.snap() else Motion.fade(160), label = "cover-whole")
        Box(modifier.graphicsLayer { alpha = a.value }) { WholeCover(d.whole, w, h, game, name, held, still) { there = true; onShown() } }
    } else AsyncImage(
        coverRequest(LocalContext.current, d.file, bw, bh, held, still), name, modifier, alignment = d.align, contentScale = ContentScale.Crop,
        onSuccess = { onShown() }, onError = { onShown() },
    )
}

/** A picture too small to fill its block sharply: shown whole, enlarged at most [CoverRule.SOFT], over a blur of itself. */
@Composable
private fun WholeCover(art: CoverArts.Art, w: Int, h: Int, game: Game, name: String, held: HeldCover, still: Boolean, onShown: (() -> Unit)?) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val (dw, dh) = remember(art, w, h) { CoverRule.containSize(art.width, art.height, w, h) }
    val stamp = Images.stampOf(art.file.path)
    val small = remember(art.file, stamp) { ImageRequest.Builder(ctx).data(art.file).size(96).apply { if (still) crossfade(0) }.build() }
    // Opaque under the blur: a small picture never lets the wallpaper through round it.
    Box(Modifier.fillMaxSize().background(coverGround(game))) {
        AsyncImage(small, null, Modifier.fillMaxSize().blur(24.dp, BlurredEdgeTreatment.Rectangle).graphicsLayer { alpha = 0.8f }, contentScale = ContentScale.Crop)
        AsyncImage(
            coverRequest(ctx, art.file, bucket(dw), bucket(dh), held, still), name,
            Modifier.align(Alignment.Center).size(with(density) { dw.toDp() }, with(density) { dh.toDp() }).softEdges(0.05f),
            contentScale = ContentScale.Fit, onSuccess = onShown?.let { f -> { _ -> f() } }, onError = onShown?.let { f -> { _ -> f() } },
        )
    }
}

/**
 * What lies under every cover: an opaque wash of the system's colour deepened into the theme's night, so a see-through
 * cover (a cut-out icon, a faded scan, the blur round a small picture) reads as one solid card on any wallpaper.
 */
internal fun coverGround(game: Game): Brush {
    val c = SystemColors.of(game.platform.id).copy(alpha = 1f)
    val night = Palette.Night.copy(alpha = 1f)
    return Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(c, night, 0.45f), androidx.compose.ui.graphics.lerp(c, night, 0.78f)))
}

/**
 * A box picture's crop worked out from the picture as drawn ([CoverRule.boxBiasY]): the same place the rule puts it
 * once the pictures' sizes are read, for the first frames before they are.
 */
internal object BoxCrop : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset =
        BiasAlignment(0f, CoverRule.boxBiasY(size.width, size.height, space.width, space.height, slack = 0.01f)).align(size, space, layoutDirection)
}

/** A cover fades in once its picture is there; on a page still coming in, or on its way to another layout, it comes with that. */
private val CoverFade = object : coil.transition.Transition.Factory {
    private val fade = coil.transition.CrossfadeTransition.Factory(160)
    override fun create(target: coil.transition.TransitionTarget, result: coil.request.ImageResult): coil.transition.Transition =
        (if (PageAlong.turning || HomeTravel.on) coil.transition.Transition.Factory.NONE else fade).create(target, result)
}

private fun bucket(px: Int) = ((px + 31) / 32) * 32

/**
 * A request decoding [file] to cover a [w] x [h] px block (FILL: a wide picture cropped into a tall block is decoded
 * at the block's height, not shrunk to fit its width and then blown up).
 */
private fun coverRequest(ctx: Context, file: File, w: Int, h: Int, held: HeldCover? = null, still: Boolean = false): ImageRequest {
    // The save count (Images.stampOf) in the key: a new box saved over this path is a new request, so it shows at once.
    val own = "cover:${file.path}:${w}x$h#" + Images.stampOf(file.path)
    // A block that got a little smaller (the grid's zoom) draws the picture it has: nothing is read again for it.
    held?.roomy(ctx, file.path, own, w, h)?.let { (k, kw, kh) ->
        return ImageRequest.Builder(ctx).data(file).size(kw, kh).scale(coil.size.Scale.FILL).precision(coil.size.Precision.INEXACT)
            .memoryCacheKey(k).placeholderMemoryCacheKey(k).crossfade(0).build()
    }
    val key = own
    // A block that changes size asks for the picture again: the one it showed stays until the new one is in.
    val before = held?.before(ctx, file.path, key)
    return ImageRequest.Builder(ctx).data(file).size(w.coerceAtLeast(1), h.coerceAtLeast(1)).scale(coil.size.Scale.FILL)
        .precision(coil.size.Precision.INEXACT).memoryCacheKey(key).placeholderMemoryCacheKey(before).apply { if (before != null || still) crossfade(0) else transitionFactory(CoverFade) }.build()
}

/**
 * Reads the covers of the rows the highlight is coming to into the image memory cache, as the tiles of a grid ([lanes] a
 * line, [tile] wide) will ask for them, so that a held D-pad meets covers rather than their bare grounds. What it has gone
 * past before it was read is let go.
 */
@Composable
internal fun WarmCovers(cells: List<GridItem?>, nav: SlotFocus, lanes: Int, tile: Dp, zoom: TileZoom) {
    val px = with(LocalDensity.current) { tile.roundToPx() }
    val ctx = LocalContext.current
    LaunchedEffect(cells, lanes, px) {
        zoom.atRest()
        val asked = HashMap<Int, coil.request.Disposable?>()
        var last = nav.want
        var way = 1
        try {
            androidx.compose.runtime.snapshotFlow { nav.want }.collectLatest { want ->
                if (want < 0) return@collectLatest
                val l = lanes.coerceAtLeast(1)
                if (want / l != last / l) way = if (want > last) 1 else -1
                last = want
                val row = want / l
                val rows = (if (way > 0) row - 1..row + WARM_ROWS else row - WARM_ROWS..row + 1)
                asked.keys.filter { it / l !in rows }.forEach { asked.remove(it)?.dispose() }
                for (r in if (way > 0) rows else rows.reversed()) {
                    var some = false
                    for (i in r * l until (r + 1) * l) {
                        if (i in asked) continue
                        val game = (cells.getOrNull(i)?.art?.bare as? TileArt.GameBox)?.game ?: continue
                        asked[i] = warmCover(ctx, CoverArts.of(ctx, game) ?: continue, px, CoverShape.forSystem(game.platform.id))
                        some = true
                    }
                    // A row a frame.
                    if (some) kotlinx.coroutines.delay(GridFollow.FRAME_NANOS / 1_000_000)
                }
            }
        } finally { asked.values.forEach { it?.dispose() } }
    }
}

/** How many rows ahead of the highlight covers are read: half a second of a held D-pad. */
private const val WARM_ROWS = 10

/** Asks for the picture [GameCover] will draw out of [arts] in a square block of [px]; null when it is in memory, or there is none to crop. */
private fun warmCover(ctx: Context, arts: List<CoverArts.Art>, px: Int, asked: CoverShape): coil.request.Disposable? {
    val fit = CoverRule.choose(arts.map { CoverCandidate(it.source, it.width, it.height) }, px, px, CoverRule.MAX_FILL, 0f, asked) ?: return null
    if (fit.whole) return null
    val request = coverRequest(ctx, arts[fit.index].file, bucket(px), bucket(px))
    val loader = coil.Coil.imageLoader(ctx)
    if (request.memoryCacheKey?.let { loader.memoryCache?.get(it) } != null) return null
    return loader.enqueue(request)
}

/** The request a cover showed last for each picture, and the one before it: what stands in while a new size loads. */
private class HeldCover {
    private val keys = HashMap<String, Pair<String?, String>>()

    /**
     * The key [path] was shown by before [key], here or by another cover (a list on the other screen); null when there
     * was none. The same answer for as long as [key] stays.
     */
    fun before(ctx: Context, path: String, key: String): String? {
        val had = keys[path]
        if (had == null || had.second != key) keys[path] = (had?.second ?: elsewhere(ctx, path, key)) to key
        shown[path] = key
        return keys[path]?.first
    }

    private var roomy: Pair<String, Triple<String, Int, Int>?>? = null

    /**
     * The picture this cover shows [path] by, with its size, when it is of the same save, still in memory, and at most
     * [ROOMY] times as large as the [w] x [h] asked for with [own]. The same answer for as long as [own] stays.
     */
    fun roomy(ctx: Context, path: String, own: String, w: Int, h: Int): Triple<String, Int, Int>? {
        roomy?.takeIf { it.first == own }?.let { return it.second }
        val k = keys[path]?.second
        val size = k?.substringBeforeLast('#')?.substringAfterLast(':')?.split('x')?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 2 }
        val fits = size != null && k != own && k.substringAfterLast('#') == own.substringAfterLast('#') &&
            size[0] >= w && size[1] >= h && size[0] <= w * ROOMY && size[1] <= h * ROOMY &&
            coil.Coil.imageLoader(ctx).memoryCache?.get(coil.memory.MemoryCache.Key(k)) != null
        return (if (fits) Triple(k!!, size!![0], size[1]) else null).also { roomy = own to it }
    }

    companion object {
        /** A picture drawn this much smaller than it was read still looks as sharp and as smooth. */
        private const val ROOMY = 1.5f

        /** Whether a copy of the picture as it is now can be drawn at once: kept in memory, or on the screen elsewhere. */
        fun here(ctx: Context, path: String): Boolean = shown[path]?.let { k ->
            k.substringAfterLast('#') == Images.stampOf(path).toString() && coil.Coil.imageLoader(ctx).memoryCache?.get(coil.memory.MemoryCache.Key(k)) != null
        } == true

        /** The key each picture was last asked for by any cover. Main thread only. */
        private val shown = HashMap<String, String>()

        /** Another cover's copy of the same save of the picture, at any size, while it is still in memory. */
        private fun elsewhere(ctx: Context, path: String, key: String): String? = shown[path]?.takeIf { k ->
            k != key && k.substringAfterLast('#') == key.substringAfterLast('#') &&
                coil.Coil.imageLoader(ctx).memoryCache?.get(coil.memory.MemoryCache.Key(k)) != null
        }
    }
}

/**
 * Every game's cover pictures with their sizes ([io.github.zahakj.tandem.PlatformLibrary.coverPictures]), read from
 * the pictures' headers in the background. The first game asked for reads the whole library in one pass (a header is
 * a few hundred bytes), so a grid or carousel finds its covers ready. A game's list is read again when its details
 * pick other art or the library is scanned again, and [forget] drops one game's list when a picture of it is saved.
 *
 * One reader works at a time ([ReadQueue]). A scrape saves several pictures a second; each used to drop every game's
 * list, and the next cover drawn started another pass over the whole library. With a big system those passes took
 * longer than the saves between them: they filled every Dispatchers.IO thread (Coil's too, so covers stopped
 * loading) and piled up until the app ran out of memory (#47).
 */
object CoverArts {
    data class Art(val file: File, val source: CoverSource, val width: Int, val height: Int) {
        /** Width over height, held between [MIN_RATIO] and [MAX_RATIO] so a banner or a strip never makes a card absurd. */
        val ratio: Float get() = (width.toFloat() / height).coerceIn(MIN_RATIO, MAX_RATIO)

        /** The largest block of this picture's [ratio] that fits inside [maxW] x [maxH]. */
        fun fit(maxW: Dp, maxH: Dp): DpSize =
            if (ratio > maxW / maxH) DpSize(maxW, maxW / ratio) else DpSize(maxH * ratio, maxH)

        /** [fit], or all of the block when it is this picture's shape but for a sliver. */
        fun within(maxW: Dp, maxH: Dp): DpSize = if (CoverRule.near(ratio, maxW / maxH)) DpSize(maxW, maxH) else fit(maxW, maxH)
    }

    private const val MIN_RATIO = 0.5f
    private const val MAX_RATIO = 1.8f

    private class Size(val modified: Long, val length: Long, val width: Int, val height: Int)

    /**
     * What a game's list was read for: the pictures its details name and the library it was found in. One a game: they
     * were kept by all of this as one text, and as every scan made new ones for the whole library beside the old, a
     * large library ran out of memory after a few pictures of a scrape.
     */
    private class Known(m: GameMeta, val library: Int, val state: MutableState<List<Art>?>) {
        val box = m.box; val hero = m.hero; val title = m.titleScreen; val shot = m.screenshot
        val chosen = io.github.zahakj.tandem.data.MediaKind.Box.field in m.lockedFields
        fun fits(m: GameMeta, library: Int): Boolean = library == this.library && box == m.box && hero == m.hero && title == m.titleScreen && shot == m.screenshot &&
            chosen == io.github.zahakj.tandem.data.MediaKind.Box.field in m.lockedFields
    }

    // By game key. Touched on the main thread only.
    private val known = HashMap<String, Known>()
    /**
     * Each game's list as last read, by game key: shown while it is read again. A fresh scan replacing the libraries
     * (a moment after a cold start, over the scan cache) has them read again; with nothing to show meanwhile, a card fell
     * back to its plain box picture for a frame or two and then back to its chosen cover, a flash.
     *
     * Kept on disk ([CoverCache]): after a start there was nothing either, so a folder's covers came up as box art and
     * turned into the chosen ones when the pictures had been read, a third of a second later. [load] fills it.
     */
    private val last = ConcurrentHashMap<String, List<Art>>()
    private val sizes = ConcurrentHashMap<String, Size>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var warmedFor: Any? = null
    private class Todo(val game: Game, val state: MutableState<List<Art>?>)

    /** Read at a time: a cover somebody waits for is never behind more than these. */
    private const val BATCH = 48

    private val queue = ReadQueue<String, Todo>(BATCH) { batch, done ->
        inBackground({
            var news = false
            for (t in batch) {
                val list = runCatching { look(t.game) }.getOrNull()
                val had = last[t.game.key]
                // The same pictures as before stay the same list: nothing that shows them is composed again.
                val now = if (list == null || list == had) had ?: emptyList() else list
                if (now != had) news = true
                main.post { last[t.game.key] = now; t.state.value = now }
            }
            main.post {
                unsaved = unsaved || news
                // Once, when the whole library is through.
                if (unsaved && queueSize() == 0) { unsaved = false; saveLater() }
            }
        }, done)
    }

    private fun queueSize(): Int = queue.size

    @Volatile private var file: File? = null
    private var unsaved = false
    private var saveDue = false

    /**
     * Reads the pictures each game had last time. Off the main thread and before the library shows (LibraryScan), so
     * the first cover drawn is the right one; it looks at no picture, the usual reading afterwards does.
     */
    fun load(ctx: Context) {
        synchronized(this) {
            if (file != null) return
            val f = File(ctx.applicationContext.filesDir, "covers.tsv")
            runCatching {
                if (f.isFile) f.bufferedReader().use { r -> CoverCache.read(r) { key, list ->
                    // The path as the game's details have it: the same text once, not twice.
                    val m = Store.get(key)
                    val theirs = listOf(m.box, m.hero, m.titleScreen, m.screenshot)
                    val files = list.map { e -> File(theirs.firstOrNull { it == e.path } ?: e.path) }
                    last.putIfAbsent(key, list.mapIndexed { i, e -> Art(files[i], e.source, e.width, e.height) })
                    // A picture whose file is as it was isn't opened again either.
                    list.forEachIndexed { i, e -> sizes.putIfAbsent(files[i].path, Size(e.modified, e.size, e.width, e.height)) }
                } }
            }
            file = f
        }
    }

    /** Writes the lists a few seconds after one changed, off the main thread; a game that is gone, with its pictures, is left out. */
    private fun saveLater() {
        val f = file ?: return
        if (saveDue) return
        saveDue = true
        main.postDelayed({
            saveDue = false
            val here = Libraries.games.mapTo(HashSet()) { it.key }
            inBackground({
                runCatching {
                    val games = last.filter { (key, list) -> key in here || list.firstOrNull()?.file?.isFile == true }
                    val tmp = File(f.path + ".tmp")
                    tmp.bufferedWriter().use { w ->
                        CoverCache.write(w, games.keys.sorted().asSequence().map { key ->
                            key to games.getValue(key).mapNotNull { a -> sizes[a.file.path]?.let { CoverCache.Entry(a.file.path, a.source, a.width, a.height, it.length, it.modified) } }
                        })
                    }
                    tmp.renameTo(f)
                }
            })
        }, 3_000)
    }

    /**
     * The picture a card keeping its cover's proportions takes its shape from: the best box-like one (a box beats key
     * art, a bigger copy beats a smaller one), or the best of the rest when the game has no box.
     */
    fun shapeOf(arts: List<Art>): Art? = CoverRule.shapeIndex(arts.map { CoverCandidate(it.source, it.width, it.height) })?.let { arts[it] }

    /**
     * [g]'s cover in the shape of cover the player chose (CoverShape), which every home then draws in its own proportions.
     * Null as the box, or when the game has none of that shape: it is drawn as ever.
     */
    fun chosen(ctx: Context, g: Game): Art? {
        val shape = CoverShape.forSystem(g.platform.id)
        if (shape == CoverShape.Box) return null
        val arts = of(ctx, g) ?: return null
        return CoverRule.chosenIndex(arts.map { CoverCandidate(it.source, it.width, it.height) }, shape)?.let { arts[it] }
    }

    /** [g]'s pictures; while they are read again, the ones read last time ([last]); null only before the first read. */
    @Suppress("UNUSED_PARAMETER") fun of(ctx: Context, g: Game): List<Art>? = of(g)

    /** The game's box among [arts], the chosen one first. */
    fun boxOf(arts: List<Art>): Art? = arts.firstOrNull { it.source == CoverSource.Chosen } ?: arts.firstOrNull { it.source == CoverSource.Picked || it.source == CoverSource.Box || it.source == CoverSource.Scan }

    /** Tests: told of each time [of] is asked, on the thread that asks. */
    internal var asked: (() -> Unit)? = null

    /** Main thread only, as [known] is. */
    fun of(g: Game): List<Art>? {
        asked?.invoke()
        val had = known[g.key]
        if (had != null && had.fits(g.meta, Libraries.of(g)?.serial ?: 0)) {
            had.state.value?.let { return it }
            // Waiting for its turn in the whole library's pass: it goes first.
            queue.sooner(g.key)
            return last[g.key]
        }
        val now = read(g, soon = true)
        val libs = Libraries.all
        if (warmedFor !== libs) {
            warmedFor = libs
            for (l in libs.orEmpty()) for (o in l.games) if (o.remote == null && known[o.key]?.fits(o.meta, l.serial) != true) read(o, soon = false)
        }
        return now.value ?: last[g.key]
    }

    /**
     * Forgets the list of the game [gameKey], which just got the picture [path] (its size, or which picture is newest,
     * changed), and of any other game showing that file (two copies of a game share their pictures' names).
     */
    fun forget(gameKey: String, path: String) {
        main.post { known.entries.removeAll { (key, k) -> key == gameKey || k.state.value?.any { it.file.path == path } == true } }
    }

    private fun read(g: Game, soon: Boolean): MutableState<List<Art>?> {
        val state = mutableStateOf<List<Art>?>(null)
        known[g.key] = Known(g.meta, Libraries.of(g)?.serial ?: 0, state)
        queue.add(g.key, Todo(g, state), soon)
        return state
    }

    /** The game a picture was last read for, by its key. */
    fun gameOf(path: String): String? = last.entries.firstOrNull { e -> e.value.any { it.file.path == path } }?.key

    internal fun look(g: Game): List<Art> {
        val lib = Libraries.of(g) ?: return emptyList()
        val spec = Cases.spec(g)
        // The path as the game's details have it: the same text once, not twice ([load]).
        val theirs = g.meta.let { m -> listOf(m.box, m.hero, m.titleScreen, m.screenshot) }
        return lib.coverPictures(g).mapNotNull { (found, source) ->
            val f = theirs.firstOrNull { it != null && it !== found.path && it == found.path }?.let(::File) ?: found
            val s = size(f) ?: return@mapNotNull null
            // A picture in a box-front folder shaped nothing like the system's box (a square store icon saved as a
            // Switch box front) is box art, not a scan.
            val real = if (source == CoverSource.Scan && !Packaging.isScan(s.width.toFloat() / s.height, spec, fromScans = true)) CoverSource.Box else source
            Art(f, real, s.width, s.height)
        }
    }

    private fun size(f: File): Size? {
        // One entry per path, checked against the file: a scrape saving over a picture replaces its entry, never adds one.
        val modified = f.lastModified()
        val length = f.length()
        sizes[f.path]?.takeIf { it.modified == modified && it.length == length }?.let { return it }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(f.path, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        return Size(modified, length, o.outWidth, o.outHeight).also { sizes[f.path] = it }
    }
}
