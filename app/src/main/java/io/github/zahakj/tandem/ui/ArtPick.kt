package io.github.zahakj.tandem.ui

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Which picture fills a screen behind a game, and where to crop it.
 *
 * Every game's art covers the whole screen, whatever it has: 16:9 key art, a 3:1 banner, title screens, gameplay
 * shots or only a box. Each candidate is scored by its kind (key art beats a title screen, which beats a gameplay
 * shot, which beats the box), by how much of it survives the crop to the screen's shape, and by how far it has to be
 * enlarged. The winner is cropped on its busiest stretch, so a banner with its characters on one side shows them
 * rather than the plain side. Everything is read from file headers and a ~96 px thumbnail, off the main thread, and
 * remembered, so passing over a game a second time finds its answer at once.
 *
 * On the bottom screen ([strict]) a picture that would be enlarged more than [ArtFit.SOFT] times to cover it loses
 * ground quickly, so a sharp screenshot beats a small banner stretched soft; when the best one is still that small, it
 * is shown whole over a blurred copy of itself (ContainedArt) rather than cropped and blown up.
 */
object ArtPick {
    /** The picture to show, how to crop it to the screen, and its size in pixels. */
    class Choice(val file: File, val kind: Backdrop.Kind, val align: Alignment, val width: Int, val height: Int) {
        /** True when covering a [w] x [h] px space with it would blow it up past [ArtFit.SOFT]. */
        fun soft(w: Int, h: Int): Boolean = ArtFit.coverZoom(width, height, w, h) > ArtFit.SOFT
    }

    private class Size(val w: Int, val h: Int) { val aspect get() = w.toFloat() / h }

    private val sizes = ConcurrentHashMap<String, Size>()
    private val aligns = ConcurrentHashMap<String, Alignment>()
    private val choices = ConcurrentHashMap<String, Choice>()

    private fun fileKey(f: File) = f.path + ":" + f.lastModified()

    /** The screen's shape and size, rounded so nearby sizes share their answers. */
    private fun roomKey(w: Int, h: Int) = "${(w / 32) * 32}x${(h / 32) * 32}"

    private fun choiceKey(cands: List<Backdrop>, w: Int, h: Int, strict: Boolean) =
        roomKey(w, h) + (if (strict) "s" else "") + "|" + cands.joinToString("|") { it.file.path }

    /** The answer for these pictures at this size, if it was worked out before (no file access). */
    fun cached(cands: List<Backdrop>, w: Int, h: Int, strict: Boolean = false): Choice? =
        if (cands.isEmpty()) null else choices[choiceKey(cands, w, h, strict)]

    /** The answer last given for these pictures at any size: what stands in while another size is worked out. */
    fun recent(cands: List<Backdrop>, strict: Boolean): Choice? = if (cands.isEmpty()) null else latest[latestKey(cands, strict)]

    private val latest = ConcurrentHashMap<String, Choice>()

    private fun latestKey(cands: List<Backdrop>, strict: Boolean) = (if (strict) "s" else "") + "|" + cands.joinToString("|") { it.file.path }

    /** Forgets what was worked out for the picture at [path] (a new one was saved there). */
    fun forget(path: String) {
        val tail = "|$path"
        for (kept in listOf(choices, latest)) kept.keys.removeAll { k -> k.endsWith(tail) || k.contains("$tail|") }
        sizes.keys.removeAll { it.startsWith("$path:") }
        aligns.keys.removeAll { it.startsWith("$path:") }
        details.keys.removeAll { it.startsWith("$path:") }
    }

    /** What was worked out for the pictures at the old paths of [to] holds at their new ones: they are the same files. */
    fun moved(to: Map<String, String>) {
        for (kept in listOf(choices, latest)) for ((k, c) in kept.entries.toList()) {
            val parts = k.split('|')
            if (parts.any(to::containsKey)) kept[parts.joinToString("|") { to[it] ?: it }] = to[c.file.path]?.let { Choice(File(it), c.kind, c.align, c.width, c.height) } ?: c
        }
        fun <T : Any> again(kept: ConcurrentHashMap<String, T>) {
            for ((k, v) in kept.entries.toList()) { val path = k.substringBeforeLast(':'); to[path]?.let { kept[it + k.substring(path.length)] = v } }
        }
        again(sizes); again(aligns); again(details)
    }

    /** Works out the best picture for a [w] x [h] px screen. Reads files: call it off the main thread. */
    fun choose(cands: List<Backdrop>, w: Int, h: Int, strict: Boolean = false): Choice? {
        if (cands.isEmpty() || w <= 0 || h <= 0) return null
        val key = choiceKey(cands, w, h, strict)
        choices[key]?.let { latest[latestKey(cands, strict)] = it; return it }
        val read = cands.map { size(it.file) }
        val i = ArtFit.best(cands.indices.map { j -> Triple(cands[j].kind.weight, read[j]?.w ?: 0, read[j]?.h ?: 0) }, w, h, strict)
        if (i < 0) return null
        val pick = cands[i]
        val s = read[i] ?: return null
        val choice = Choice(pick.file, pick.kind, cropAlignment(pick.file, w.toFloat() / h), s.w, s.h)
        choices[key] = choice
        latest[latestKey(cands, strict)] = choice
        return choice
    }

    private fun size(f: File): Size? {
        val k = fileKey(f)
        sizes[k]?.let { return it }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(f.path, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        return Size(o.outWidth, o.outHeight).also { sizes[k] = it }
    }

    /** Width and height, in px, of the picture at [f] the way it is shown: a phone's photo lying on its side is turned. Reads the file. */
    fun shownSize(f: File): Pair<Int, Int>? {
        val s = size(f) ?: return null
        val turned = f.extension.lowercase() in setOf("jpg", "jpeg", "webp", "heic") && runCatching {
            android.media.ExifInterface(f.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) in 5..8
        }.getOrDefault(false)
        return if (turned) s.h to s.w else s.w to s.h
    }

    /** Width over height of the picture at [f], from its header (remembered); null if it can't be read. */
    fun aspect(f: File): Float? = size(f)?.aspect

    /** The aspect if it was read before (no file access). */
    fun cachedAspect(f: File): Float? = sizes[fileKey(f)]?.aspect

    /**
     * Where to crop [f] to the shape [aspect] (width over height): on its busiest stretch, gently pulled towards the
     * middle. Wide banners often keep their characters to one side over a plain colour; a centred crop would
     * show mostly the plain part. Reads a thumbnail of about 96 pixels.
     */
    /** [cropAlignment] when it is already known, without reading anything. */
    fun knownAlignment(f: File, aspect: Float): Alignment? = aligns[fileKey(f) + "@" + (aspect * 20).roundToInt()]

    fun cropAlignment(f: File, aspect: Float): Alignment {
        val k = fileKey(f) + "@" + (aspect * 20).roundToInt()
        aligns[k]?.let { return it }
        val a = runCatching { computeAlignment(f, aspect) }.getOrDefault(Alignment.Center)
        aligns[k] = a
        return a
    }

    /**
     * Where a picture drawn in the shape [aspect] has to go for a window [part] as wide to show its busiest stretch:
     * -1 all the way left, 1 all the way right, 0 where it is. Reads what [cropAlignment] reads.
     */
    fun slide(f: File, aspect: Float, part: Float): Float = runCatching {
        ArtFit.slide(size(f)?.aspect ?: return 0f, aspect, part, across(cropAlignment(f, aspect)), across(cropAlignment(f, aspect * part)))
    }.getOrDefault(0f)

    /** [slide] when it is already known, without reading anything. */
    fun knownSlide(f: File, aspect: Float, part: Float): Float? {
        val own = cachedAspect(f) ?: return null
        return ArtFit.slide(own, aspect, part, across(knownAlignment(f, aspect) ?: return null), across(knownAlignment(f, aspect * part) ?: return null))
    }

    /** An alignment's place across, -1 left to 1 right. */
    private fun across(a: Alignment): Float =
        a.align(androidx.compose.ui.unit.IntSize.Zero, androidx.compose.ui.unit.IntSize(2000, 0), androidx.compose.ui.unit.LayoutDirection.Ltr).x / 1000f - 1f

    /** How much there is to see in each column and row of a picture's thumbnail: enough to crop it to any shape without reading it again. */
    private class Detail(val cols: FloatArray, val rows: FloatArray)

    private val details = ConcurrentHashMap<String, Detail>()

    private fun computeAlignment(f: File, aspect: Float): Alignment {
        val imageAspect = size(f)?.aspect ?: return Alignment.Center
        // Already the screen's shape (give or take): nothing to choose.
        if (abs(imageAspect / aspect - 1f) < 0.04f) return Alignment.Center
        val k = fileKey(f)
        val d = details[k] ?: (detail(f) ?: return Alignment.Center).also { details[k] = it }
        // Absolute: the busy side is found in the picture itself, which a right-to-left layout must not mirror.
        return if (imageAspect > aspect) BiasAbsoluteAlignment(busiest(d.cols, aspect / imageAspect), 0f)
        else BiasAbsoluteAlignment(0f, busiest(d.rows, imageAspect / aspect))
    }

    /** Reads the thumbnail of [f]; null when there is nothing to choose by. */
    private fun detail(f: File): Detail? {
        val s = size(f) ?: return null
        val opts = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(s.w, s.h) / 96) }
        val b = BitmapFactory.decodeFile(f.path, opts) ?: return null
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        b.recycle()
        if (w < 3 || h < 3) return null
        val lum = FloatArray(px.size) { i -> val c = px[i]; ((c shr 16 and 0xff) * 0.3f + (c shr 8 and 0xff) * 0.59f + (c and 0xff) * 0.11f) }
        // Detail: how much each pixel differs from its right and lower neighbours, summed per column and per row.
        val cols = FloatArray(w)
        val rows = FloatArray(h)
        for (y in 0 until h - 1) for (x in 0 until w - 1) {
            val i = y * w + x
            val d = abs(lum[i] - lum[i + 1]) + abs(lum[i] - lum[i + w])
            cols[x] += d; rows[y] += d
        }
        return Detail(cols, rows)
    }

    /** The bias (-1..1) of the window [frac] of [energy]'s length long holding the most detail, preferring the middle. */
    private fun busiest(energy: FloatArray, frac: Float): Float {
        val n = energy.size
        val k = (n * frac).roundToInt().coerceIn(1, n)
        if (k >= n) return 0f
        val prefix = FloatArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + energy[i]
        var best = 0f
        var bestScore = -1f
        for (start in 0..n - k) {
            val bias = start.toFloat() / (n - k) * 2f - 1f
            val score = (prefix[start + k] - prefix[start]) * (1f - 0.2f * abs(bias))
            if (score > bestScore) { bestScore = score; best = bias }
        }
        return best
    }

    // One thread for all of it, behind everything that draws: a pass reads every game's picture.
    private val passes by lazy {
        CoroutineScope(SupervisorJob() + Executors.newSingleThreadExecutor { r ->
            Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-art-pick").apply { isDaemon = true }
        }.asCoroutineDispatcher())
    }

    private class Pass(val room: String, val job: Job)

    /** The pass under way for the top screen and for the bottom one ([strict]); and the sizes that are through. */
    private val underWay = arrayOfNulls<Pass>(2)
    private val warmed = HashSet<String>()

    /** A size that is still changing (the icons being zoomed) gets no pass until it has stood this long. */
    private const val STANDS_MS = 500L

    /**
     * Works out every game's choice for a [w] x [h] screen in the background, once per size, so moving onto a game
     * for the first time finds its picture ready instead of waiting a beat for it. A new size for the same screen takes
     * the place of the one under way: with a large library, passes left to run side by side took every core for a minute.
     */
    fun warmAll(w: Int, h: Int, strict: Boolean = false): Job? = synchronized(warmed) {
        val room = roomKey(w, h) + if (strict) "s" else ""
        val at = if (strict) 1 else 0
        val now = underWay[at]
        if (now != null && now.room == room && now.job.isActive) return now.job
        now?.job?.cancel()
        if (room in warmed) return null
        val job = passes.launch {
            delay(STANDS_MS)
            val games = Libraries.games
            for (g in games) {
                yield()
                val lib = Libraries.of(g) ?: continue
                runCatching { choose(lib.screenBackdrops(g, bottom = strict), w, h, strict) }
            }
            if (games.isNotEmpty()) synchronized(warmed) { warmed += room }
        }
        underWay[at] = Pass(room, job)
        job
    }
}

/** How a picture of one size sits in a space of another: the arithmetic behind [ArtPick] and ContainedArt. */
object ArtFit {
    /** Enlarged more than this, a picture looks soft: on the bottom screen it is shown whole instead of cropped. */
    const val SOFT = 1.5f

    /**
     * A picture of shape [own] cropped to [aspect] with its middle at [at] (-1..1 of the room there is), behind a window
     * [part] as wide over its middle: how far it goes, -1..1 of the room it has, for the window to show what a crop to
     * the window's own shape at [seen] would have in its middle.
     */
    fun slide(own: Float, aspect: Float, part: Float, at: Float, seen: Float): Float {
        if (part >= 1f || own <= 0f || aspect <= 0f) return 0f
        val shown = minOf(1f, aspect / own)
        val left = (1f - shown) * (1f + at) / 2f
        val middle = 0.5f + seen * (1f - minOf(1f, aspect * part / own)) / 2f
        return ((0.5f - (middle - left) / shown) / ((1f - part) / 2f)).coerceIn(-1f, 1f)
    }

    /** How far an [sw] x [sh] px picture is enlarged to cover a [w] x [h] px space (under 1: it is shrunk). */
    fun coverZoom(sw: Int, sh: Int, w: Int, h: Int): Float =
        if (sw <= 0 || sh <= 0) Float.MAX_VALUE else maxOf(w.toFloat() / sw, h.toFloat() / sh)

    /**
     * How well an [sw] x [sh] picture of a kind weighing [weight] covers a [w] x [h] space: its kind, how much of it
     * survives the crop, and how far it is enlarged.
     *
     * [strict] (the bottom screen) scores what the player really sees there. A picture that covers the screen within
     * [SOFT] is shown cropped and full: its kind leads, the crop counts gently (key art cropped to the near-square
     * screen looks better than a screenshot that fits it) and a sharper copy beats a softer one. A picture that would
     * need more than [SOFT] is shown whole and small over a blur of itself (ContainedArt): it then scores only by how
     * much of the screen its sharp copy fills, its kind counting far less. So a 1920 x 620 banner shown as a thin band
     * loses to a 16:9 screenshot that fills the screen, and a small picture never wins while a big one is there.
     */
    fun score(weight: Float, sw: Int, sh: Int, w: Int, h: Int, strict: Boolean): Float {
        if (sw <= 0 || sh <= 0 || w <= 0 || h <= 0 || weight <= 0f) return 0f
        val aspect = sw.toFloat() / sh
        val room = w.toFloat() / h
        val keep = minOf(aspect, room) / maxOf(aspect, room)
        val enlarge = coverZoom(sw, sh, w, h)
        if (!strict || enlarge <= SOFT) {
            val sharp = minOf(1f, 1f / enlarge).pow(0.4f)
            return weight * keep.pow(0.35f) * sharp
        }
        val (cw, ch) = containSize(sw, sh, w, h)
        val fill = (cw.toFloat() * ch) / (w.toFloat() * h)
        return sqrt(weight) * fill * SHOWN_WHOLE
    }

    /** What a picture shown whole and small (past [SOFT]) is worth next to one that fills the screen. */
    private const val SHOWN_WHOLE = 0.5f

    /**
     * The index of the best of [sizes] (each a kind's weight, then width and height in px) for a [w] x [h] space, or -1
     * when none can be read. Ties go to the first, so the order the pictures come in (the details' own first) decides.
     */
    fun best(sizes: List<Triple<Float, Int, Int>>, w: Int, h: Int, strict: Boolean): Int {
        var at = -1
        var top = 0f
        sizes.forEachIndexed { i, (weight, sw, sh) ->
            val s = score(weight, sw, sh, w, h, strict)
            if (s > top) { top = s; at = i }
        }
        return at
    }

    /** The size, in px, an [sw] x [sh] picture is drawn at whole in a [w] x [h] space: fitted, enlarged at most [SOFT]. */
    fun containSize(sw: Int, sh: Int, w: Int, h: Int): Pair<Int, Int> {
        if (sw <= 0 || sh <= 0) return 0 to 0
        val z = minOf(w.toFloat() / sw, h.toFloat() / sh, SOFT)
        return (sw * z).roundToInt() to (sh * z).roundToInt()
    }
}

/**
 * The pictures that could fill the screen behind [game] on the [bottom] screen or the top one, recomputed when its
 * details change (PlatformLibrary.screenBackdrops).
 */
@Composable
fun rememberBackdrops(game: Game, bottom: Boolean): List<Backdrop> {
    val meta = Store.meta
    return remember(game.key, meta, Libraries.all, bottom) { Libraries.of(game)?.screenBackdrops(game, bottom).orEmpty() }
}

/**
 * The picture to fill a [w] x [h] px screen behind [game]: known at once when it was worked out before, otherwise
 * null for the moment it takes to read the files. When only the size changes, the picture for the old one stays until then, also in a card made anew.
 */
@Composable
fun rememberArtChoice(cands: List<Backdrop>, w: Int, h: Int, strict: Boolean = false): ArtPick.Choice? {
    // Keyed state, not produceState: a new game never shows the last one's answer for a frame.
    // The same paths with a new picture at one of them are chosen from again, its size and crop with it.
    val stamp = cands.sumOf { Images.stampOf(it.file.path) }
    val state = remember(cands, w, h, strict, stamp) { mutableStateOf(ArtPick.cached(cands, w, h, strict)) }
    LaunchedEffect(state) {
        if (state.value == null) state.value = withContext(Dispatchers.IO) { ArtPick.choose(cands, w, h, strict) }
    }
    val last = remember(cands, strict) { arrayOf(ArtPick.recent(cands, strict)) }
    state.value?.let { last[0] = it }
    return last[0]
}
