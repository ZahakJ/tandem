package io.github.zahakj.tandem.ui

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Tandem's screensavers, by the id they are kept under. Each has a scene for the top screen and one for the bottom (SaverScenes.kt).
 * [fps] is what its speed needs and no more: all but the wall move less than a pixel from one picture to the next. */
enum class Saver(val id: String, val fps: Int = 20) {
    /** Covers drifting past a clock while Pip naps. */
    Covers("covers"),
    /** One game's art at a time, filling the screen, with its name. */
    Art("art"),
    /** A lake under the sky of the hour, covers floating up as lanterns. */
    Lake("lake"),
    /** Columns of covers gliding from one screen to the other, a light wandering over them. */
    Wall("wall", 30),
    /** Large digits on black. */
    Clock("clock", 10);

    companion object {
        /** Another one each time. */
        const val SHUFFLE = "shuffle"

        fun of(id: String?): Saver? = entries.firstOrNull { it.id == id }

        /**
         * The one to show for the choice [id]: a shuffle never repeats [last], and one the library has too few pictures
         * for ([covers], [arts]) gives way to the lake, which is a picture without any.
         */
        fun toShow(id: String?, covers: Int, arts: Int, last: Saver?, random: Random): Saver {
            fun has(s: Saver) = when (s) { Art -> arts >= 1; Wall -> covers >= 6; Covers -> covers >= 1; else -> true }
            if (id == SHUFFLE) return entries.filter { has(it) && it != last }.random(random)
            return (of(id) ?: Covers).let { if (has(it)) it else Lake }
        }
    }
}

/** A game as the screensavers show it. */
class SaverGame(val title: String, val line: String, val cover: File?, val art: File?, val logo: File?, val color: Color) {
    /** How tall its cover is for its width, so it shows whole; a very long one is cut to 1.7. */
    val tall: Float = cover?.let { f ->
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { android.graphics.BitmapFactory.decodeFile(f.path, o) }
        if (o.outWidth > 0 && o.outHeight > 0) (o.outHeight.toFloat() / o.outWidth).coerceIn(0.6f, 1.7f) else null
    } ?: 1f
}

/** One run of the screensaver, the same on both screens: which one, its games in their order, and since when. */
class SaverRun(val saver: Saver, val games: List<SaverGame>, private val since: Long = SystemClock.elapsedRealtime(), private val head: Long = 0L) {
    val covers = games.filter { it.cover != null }
    val arts = games.filter { it.art != null }

    /** Milliseconds it has been showing. */
    fun ms(): Long = SystemClock.elapsedRealtime() - since + head

    companion object {
        /** The run both screens show now; null while none does. */
        var now by mutableStateOf<SaverRun?>(null)
        private var last: Saver? = null

        /** Begins a run of [id] for both screens; they are black for the moment it takes to look its pictures up. */
        fun start(id: String?) {
            now = null
            val games = Collections.visibleGames()
            Thread({
                val run = begin(id, games)
                android.os.Handler(android.os.Looper.getMainLooper()).post { now = run }
            }, "tandem-saver").start()
        }

        /** A run of the choice [id], from [from]: the games that may be shown (hidden ones never are). */
        private fun begin(id: String?, from: List<Game>): SaverRun {
            val games = pick(from)
            val saver = Saver.toShow(id, games.count { it.cover != null }, games.count { it.art != null }, last, Random.Default)
            last = saver
            return SaverRun(saver, games)
        }

        /** Up to [n] of the games [from] with something to show, in a new order each time when [mixed]. Looks files up: a handful, not the library. */
        internal fun pick(from: List<Game> = Collections.visibleGames(), n: Int = 48, mixed: Boolean = true): List<SaverGame> = (if (mixed) from.shuffled() else from).asSequence().take(n * 6).mapNotNull(::shown).take(n).toList()

        private fun shown(g: Game): SaverGame? {
            val lib = Libraries.of(g) ?: return null
            val cover = lib.box(g)
            val art = lib.hero(g) ?: lib.screenshot(g)
            if (cover == null && art == null) return null
            return SaverGame(g.title, listOfNotNull(g.platform.name, g.meta.year?.toString()).joinToString(" · "), cover, art, lib.logo(g), SystemColors.of(g.platform.id))
        }
    }
}

/** The sky at an hour of the day: three colors from the top down, how much of a night it is, and where the sun or moon stands. */
class SkyAt(val top: Color, val middle: Color, val low: Color, val night: Float, val sun: Float, val moon: Float) {
    companion object {
        private class Key(val hour: Float, val top: Long, val middle: Long, val low: Long, val night: Float)

        private val keys = listOf(
            Key(0f, 0xFF05060F, 0xFF0B1030, 0xFF1B2250, 1f),
            Key(4.5f, 0xFF070A1C, 0xFF141A44, 0xFF33305F, 1f),
            Key(6f, 0xFF23285E, 0xFF8A5A8C, 0xFFF0A27C, 0.45f),
            Key(7.5f, 0xFF3F6FB0, 0xFF8DB2D6, 0xFFF6D2A8, 0.05f),
            Key(12f, 0xFF2C6CB4, 0xFF69A6DC, 0xFFBFE0F0, 0f),
            Key(16.5f, 0xFF3167A8, 0xFF82A6CC, 0xFFF0D8AE, 0f),
            Key(18.5f, 0xFF2A2F6A, 0xFFB0587C, 0xFFF89A5E, 0.3f),
            Key(20f, 0xFF10143A, 0xFF3B2B66, 0xFF9A4C70, 0.8f),
            Key(21.5f, 0xFF070918, 0xFF10163E, 0xFF2B2A5C, 1f),
            Key(24f, 0xFF05060F, 0xFF0B1030, 0xFF1B2250, 1f),
        )

        /** [hour] 0..24. The sun crosses from 6 to 19 and the moon from 18 to 7 (0..1 of their way; -1 while down). */
        fun at(hour: Float): SkyAt {
            val h = ((hour % 24f) + 24f) % 24f
            val i = keys.indexOfLast { it.hour <= h }.coerceIn(0, keys.size - 2)
            val a = keys[i]; val b = keys[i + 1]
            val p = (h - a.hour) / (b.hour - a.hour)
            fun mix(x: Long, y: Long) = lerp(Color(x), Color(y), p)
            val moonFor = if (h >= 18f) h - 18f else h + 6f
            return SkyAt(
                mix(a.top, b.top), mix(a.middle, b.middle), mix(a.low, b.low), a.night + (b.night - a.night) * p,
                if (h in 6f..19f) (h - 6f) / 13f else -1f, if (moonFor <= 13f) moonFor / 13f else -1f,
            )
        }
    }
}

/**
 * The way the drifting covers take round the clock on a screen of [w] x [h] dp: one ring, evenly spaced, so they never
 * pass behind the clock or Pip, nor over each other. Everything is counted from the middle of the screen.
 */
class CoverRing(w: Float, h: Float) {
    /** The scale of the scene: 1 on the top screen it was drawn for. */
    val u = minOf(w / 832f, h / 468f)
    val clockW = 282f * u
    val clockH = 103f * u
    val pip = 64f * u
    private val right = w / 2
    private val foot = h / 2
    private val a = w / 2 - 92f * u
    private val b = h / 2 - 66f * u
    /** Points around it, and how far along the ring each one is (0..1). */
    private val points = (0..STEPS).map { k -> val t = 2 * PI * k / STEPS; (a * cos(t)).toFloat() to (b * sin(t)).toFloat() }
    private val along = FloatArray(STEPS + 1).also { l ->
        for (k in 1..STEPS) l[k] = l[k - 1] + hypot(points[k].first - points[k - 1].first, points[k].second - points[k - 1].second)
        for (k in 0..STEPS) l[k] = l[k] / l[STEPS]
    }

    /** The side of cover [i], as if it were square. */
    fun side(i: Int): Float = (72 + (i * 37) % 21) * u

    /** How far from its middle cover [i] can reach, however tall it is and however it is turned. */
    fun reach(i: Int): Float = side(i) * 0.76f

    /** Where the clock's middle is [ms] into the run: it wanders in the room the ring leaves. */
    fun clockX(ms: Long): Float = 32f * u * SaverCare.sway(ms, 470_000)
    fun clockY(ms: Long): Float = 16f * u * SaverCare.sway(ms, 290_000, 0.25f)

    /** Where Pip's is: about its corner, higher the nearer to the edge, where the ring leaves more room. The corner alone is
     * too small for an hour, so every three minutes it dozes in the other one below. */
    fun pipX(ms: Long): Float = (right - (90f - 46f * SaverCare.part(ms, 520_000)) * u) * (if (ms / PIP_STAY % 2 == 0L) 1 else -1)
    fun pipY(ms: Long): Float = foot - (42f + (2f + 36f * SaverCare.part(ms, 520_000)) * SaverCare.part(ms, 330_000, 0.2f)) * u

    /** How much of Pip is seen, 0..1: it fades away and comes back in the other corner. */
    fun pipSeen(ms: Long): Float {
        val near = minOf(ms % PIP_STAY, PIP_STAY - ms % PIP_STAY)
        return if (ms < PIP_STAY / 2) 1f else (near / 2_500f).coerceAtMost(1f)
    }

    /** Where cover [i] of [n] is at [turn] (0..1) of the way round. */
    fun at(i: Int, n: Int, turn: Float): Pair<Float, Float> {
        val s = (i.toFloat() / n + turn) % 1f
        var lo = 0; var hi = STEPS
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (along[m] <= s) lo = m else hi = m }
        val p = ((s - along[lo]) / (along[hi] - along[lo])).coerceIn(0f, 1f)
        return points[lo].first + (points[hi].first - points[lo].first) * p to points[lo].second + (points[hi].second - points[lo].second) * p
    }

    companion object {
        private const val STEPS = 180
        /** How long Pip dozes in one corner. */
        const val PIP_STAY = 180_000L
    }
}

/**
 * What spares the screen while a screensaver runs. Whatever stays for the whole run wanders, further than its own lines
 * are thick, less than a dp a second: nobody sees it move, and no pixel is lit by it for long (SaverRuleTest).
 */
object SaverCare {
    private const val MINUTE = 60_000L

    /** -1..1 and back every [period] ms. */
    fun sway(ms: Long, period: Int, offset: Float = 0f): Float = sin((((ms % period).toFloat() / period + offset) % 1f) * 2 * PI.toFloat())

    /** [sway], from 0 to 1. */
    fun part(ms: Long, period: Int, offset: Float = 0f): Float = 0.5f + 0.5f * sway(ms, period, offset)

    /** The lake's clock, in dp from its corner: more towards the edges, for the lanterns and the moon are on its other sides. */
    fun lakeClockX(ms: Long): Float = -9f + 17f * sway(ms, 390_000)
    fun lakeClockY(ms: Long): Float = -8f + 14f * sway(ms, 270_000, 0.25f)

    /** Where the sun or the moon stands on its way [p] over the sky, in parts of the sky's width and height. It wanders
     * away from the clock only, so it never comes nearer to it than its way does. */
    fun lightX(p: Float, ms: Long): Float = 0.1f + 0.8f * p + 0.08f * part(ms, 540_000)
    fun lightY(p: Float, ms: Long): Float = 0.62f - 0.46f * sin(p * PI.toFloat()) + 0.11f * part(ms, 350_000, 0.25f)

    /** The wall's columns to the side, in dp: the gaps between them would stay dark lines otherwise. */
    fun wallX(ms: Long): Float = WALL_X * sway(ms, 480_000)
    const val WALL_X = 24f

    /** How dark the veil over the scene is [ms] after it began: none for two minutes, a third by four, half from ten. */
    fun veil(ms: Long): Float = when {
        ms < 2 * MINUTE -> 0f
        ms < 4 * MINUTE -> 0.33f * (ms - 2 * MINUTE) / (2 * MINUTE)
        ms < 8 * MINUTE -> 0.33f
        ms < 10 * MINUTE -> 0.33f + 0.17f * (ms - 8 * MINUTE) / (2 * MINUTE)
        else -> 0.5f
    }
}
