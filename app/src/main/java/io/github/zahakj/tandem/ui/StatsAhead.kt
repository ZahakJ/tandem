package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Mounts
import io.github.zahakj.tandem.data.StatPage
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTime
import io.github.zahakj.tandem.data.StatTimes
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Week, month and year, made before they are asked for: once a page of Stats rests, the pages a press can lead to are
 * worked out and their words measured, one at a time, so the press itself has only the moving left to do.
 */
internal object StatsAhead {
    private val scenes = LruCache<List<Any?>, StatView>(16)
    private val ranges = LruCache<List<Any?>, RangeScene>(16)
    private val words = LruCache<List<Any?>, List<Word>>(16)
    private val hills = LruCache<List<Any?>, HillSet>(12)
    private val inks = LruCache<List<Any?>, Map<String, Color>>(16)
    private val stood = LruCache<List<Any?>, Any>(24)

    fun scene(time: StatTime, step: StatsUi.Step?): StatView {
        val key = listOf(time, step, StatsData.version, StatsData.mounts, Lang.revision.intValue, Dates.choice, StatsLook.before)
        return scenes.get(key) ?: StatsText.scene(time, step).also { scenes.put(key, it) }
    }

    fun range(page: StatPage, all: Mounts, before: Boolean, first: DayOfWeek, small: Boolean): RangeScene =
        listOf<Any?>(page, all, before, first, small).let { k -> ranges.get(k) ?: RangeScene(page, all, before, first, small).also { ranges.put(k, it) } }

    fun words(key: List<Any?>, make: () -> List<Word>): List<Word> = words.get(key) ?: make().also { words.put(key, it) }

    /** The colors of the games [keys] with [covers], in the look [look]. */
    fun inks(keys: List<String>, covers: List<Color?>, look: Any): Map<String, Color> =
        listOf(keys, covers, look).let { k -> inks.get(k) ?: keys.zip(StatsInks.of(covers, !Themes.live.dark) { StatsInks.shape(it) }).toMap().also { inks.put(k, it) } }

    /** What stands on a range: its mountains, the outlines, the words over those. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> stood(key: List<Any?>, make: () -> T): T = stood.get(key) as T? ?: make().also { stood.put(key, it) }

    fun hills(key: List<Any?>, make: () -> HillSet): HillSet = hills.get(key) ?: make().also { hills.put(key, it) }

    /** Where one press leads: the other lengths, and the time before and after. */
    private fun near(): List<StatTime> = StatSpan.entries.filter { it != StatsUi.span }.map { StatTimes.back(it, 0, StatsData.today, JournalData.first) } +
        listOf(StatsUi.back + 1, StatsUi.back - 1).filter { it >= 0 }.map { StatTimes.back(StatsUi.span, it, StatsData.today, JournalData.first) }

    /** What is quickly made again. */
    fun clear() { ranges.evictAll(); words.evictAll(); hills.evictAll(); stood.evictAll() }

    /** Makes the pages near the one in view and hands each to [then], no two in one frame. */
    suspend fun pages(then: suspend (StatView, StatPage) -> Unit) {
        delay(520)
        for (t in near()) {
            val v = withContext(Dispatchers.Default) { scene(t, null) }
            val p = v.page ?: continue
            withFrameNanos { }
            then(v, p)
        }
    }

    /** Their games' pictures too, as [of] tells them; those of pages further off than [now]'s neighbours are let go. */
    suspend fun arts(ctx: Context, now: StatView, of: (StatView) -> List<String>) {
        delay(520)
        val keys = of(now).toHashSet()
        for (t in near()) for (k in of(withContext(Dispatchers.Default) { scene(t, null) })) { keys += k; StatsArt.load(ctx, k) }
        StatsArt.keep(keys)
        // What was made with a picture that is gone would only hold on to it.
        val held = StatsArt.held()
        fun gone(key: List<Any?>) = key.any { m -> m is Map<*, *> && m.values.any { it is Bitmap && it !in held } }
        for (k in stood.snapshot().keys) if (gone(k)) stood.remove(k)
        for (k in hills.snapshot().keys) if (gone(k)) hills.remove(k)
    }
}
