package io.github.zahakj.tandem.ui

import android.os.SystemClock
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import java.io.File
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Tandem's screensavers, by the id they are kept under. Each has a scene for the top screen and one for the bottom (SaverScenes.kt).
 * [fps] is what its speed needs and no more: all but the wall move less than a pixel from one picture to the next. */
enum class Saver(val id: String, val fps: Int = 20) {
    /** Covers drifting over the sky, each its own way, coming and going, while Pip naps ([CoverDrift]). */
    Covers("covers"),
    /** One game's art at a time, filling the screen, with its name. */
    Art("art"),
    /** A lake under the sky of the hour, covers going up from it on paper lanterns. */
    Lake("lake", 14),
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

    private var ways: Pair<String, LakeWays>? = null
    /** The lake's lanterns, one plan for both screens. */
    internal fun lake(key: String, make: () -> LakeWays): LakeWays = ways?.takeIf { it.first == key }?.second ?: make().also { ways = key to it }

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

        /** Up to [n] of the games [from] with something to show, no presents, in a new order each time when [mixed]. Looks files up: a handful, not the library. */
        internal fun pick(from: List<Game> = Collections.visibleGames(), n: Int = 48, mixed: Boolean = true): List<SaverGame> = NewWrap.told(from).let { if (mixed) it.shuffled() else it }.asSequence().take(n * 6).mapNotNull(::shown).take(n).toList()

        private fun shown(g: Game): SaverGame? {
            val lib = Libraries.of(g) ?: return null
            val cover = lib.box(g)
            val art = lib.hero(g) ?: lib.screenshot(g)
            if (cover == null && art == null) return null
            return SaverGame(g.title, listOfNotNull(g.platform.name, g.meta.year?.toString()).joinToString(" · "), cover, art, lib.logo(g), SystemColors.of(g.platform.id))
        }
    }
}

/** The sky at an hour of the day: its five [colors] from the top down to the hills, how much of a night it is, and where the sun or moon stands. */
class SkyAt(val colors: List<Color>, val night: Float, val sun: Float, val moon: Float) {
    companion object {
        private class Key(val hour: Float, val night: Float, vararg val colors: Long)

        private val keys = listOf(
            Key(0f, 1f, 0xFF04060F, 0xFF081029, 0xFF0E1B40, 0xFF1B2F5C, 0xFF3A5580),
            Key(4.5f, 1f, 0xFF060A1C, 0xFF101A44, 0xFF22305F, 0xFF46477E, 0xFF7A6690),
            Key(6f, 0.4f, 0xFF1E2C62, 0xFF4A4E8E, 0xFF9A6FA0, 0xFFE79A96, 0xFFFFD0A0),
            Key(7.5f, 0.05f, 0xFF3E72B4, 0xFF6C9CCF, 0xFFA5C3DC, 0xFFE3D3C4, 0xFFFFE3B8),
            Key(12f, 0f, 0xFF2A6ABF, 0xFF4E8FD6, 0xFF7FB6E6, 0xFFB2D8F0, 0xFFDDF0F5),
            Key(16.5f, 0f, 0xFF2F68B0, 0xFF5C92C8, 0xFF96B8D2, 0xFFDCCFB6, 0xFFFFDDA0),
            Key(18.5f, 0.3f, 0xFF1F2560, 0xFF5A3A80, 0xFFB04F80, 0xFFF0785E, 0xFFFFC070),
            Key(20f, 0.75f, 0xFF0C1238, 0xFF23235E, 0xFF53357A, 0xFF9C4C78, 0xFFE08060),
            Key(21.5f, 1f, 0xFF060919, 0xFF0C1538, 0xFF182450, 0xFF2E3A6C, 0xFF55608C),
            Key(24f, 1f, 0xFF04060F, 0xFF081029, 0xFF0E1B40, 0xFF1B2F5C, 0xFF3A5580),
        )

        /** [hour] 0..24. The sun crosses from 6 to 19 and the moon from 18 to 7 (0..1 of their way; -1 while down). */
        fun at(hour: Float): SkyAt {
            val h = ((hour % 24f) + 24f) % 24f
            val i = keys.indexOfLast { it.hour <= h }.coerceIn(0, keys.size - 2)
            val a = keys[i]; val b = keys[i + 1]
            val p = (h - a.hour) / (b.hour - a.hour)
            fun mix(x: Long, y: Long) = lerp(Color(x), Color(y), p)
            return SkyAt(
                a.colors.indices.map { mix(a.colors[it], b.colors[it]) }, a.night + (b.night - a.night) * p,
                sun(h), moon(h),
            )
        }

        private fun sun(h: Float): Float = if (h in 6f..19f) (h - 6f) / 13f else -1f
        private fun moon(h: Float): Float = (if (h >= 18f) h - 18f else h + 6f).let { if (it <= 13f) it / 13f else -1f }

        /** How far the one that shows at [hour] is on its way, the sun before the moon; -1 while neither does. */
        fun light(hour: Float): Float {
            val h = ((hour % 24f) + 24f) % 24f
            if (sun(h) >= 0) return sun(h)
            val i = keys.indexOfLast { it.hour <= h }.coerceIn(0, keys.size - 2)
            val a = keys[i]; val b = keys[i + 1]
            return if (a.night + (b.night - a.night) * (h - a.hour) / (b.hour - a.hour) > DARK) moon(h) else -1f
        }

        /** The night has to be darker than this for the moon to show. */
        const val DARK = 0.4f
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
    fun lightY(p: Float, ms: Long): Float = 0.8f - 0.66f * sin(p * PI.toFloat()).coerceAtLeast(0f).pow(0.8f) + 0.08f * part(ms, 350_000, 0.25f)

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
