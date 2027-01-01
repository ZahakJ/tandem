package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatPage
import io.github.zahakj.tandem.data.StatTime
import io.github.zahakj.tandem.data.StatTimes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Week, month and year, made before they are asked for: once a page of Stats rests, the pages a press can lead to are
 * worked out and their words measured, one at a time, so the press itself has only the moving left to do.
 */
internal object StatsAhead {
    private val scenes = LruCache<List<Any?>, StatView>(16)
    private val hills = LruCache<List<Any?>, HillSet>(12)
    private val inks = LruCache<List<Any?>, Map<String, Color>>(16)

    fun scene(time: StatTime, step: StatStep?): StatView {
        val key = listOf(time, step, StatsData.version, JournalUi.only, if (JournalUi.only != null) JournalData.days else null, Lang.revision.intValue, Dates.choice, StatsLook.before)
        return scenes.get(key) ?: StatsText.scene(time, step).also { scenes.put(key, it) }
    }

    /** The colors of the games [keys] with [covers], in the look [look]. */
    fun inks(keys: List<String>, covers: List<Color?>, look: Any): Map<String, Color> =
        listOf(keys, covers, look).let { k -> inks.get(k) ?: keys.zip(StatsInks.of(covers, !Themes.live.dark) { StatsInks.shape(it) }).toMap().also { inks.put(k, it) } }

    fun hills(key: List<Any?>, make: () -> HillSet): HillSet = hills.get(key) ?: make().also { hills.put(key, it) }

    /** Where one press leads: the other lengths, and the time before and after. */
    private fun near(): List<StatTime> = JournalUi.time.let { now ->
        StatSpan.entries.filter { it != now.span }.map { StatTimes.around(it, JournalUi.day, JournalData.first) } +
            listOf(now.before, StatTimes.around(now.span, now.to.plusDays(1), JournalData.first)).filter { it.to >= JournalData.earliest && it.from <= JournalData.today }
    }

    /** What is quickly made again. */
    fun clear() { hills.evictAll() }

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
        val keys = of(now).toMutableSet()
        for (t in near()) keys += of(withContext(Dispatchers.Default) { scene(t, null) })
        StatsArt.keep(keys)
        // The page in view first; what is ahead never takes its place.
        for (k in keys) { if (StatsArt.full) break; StatsArt.load(ctx, k) }
        // What was made with a picture that is gone would only hold on to it.
        val held = StatsArt.held()
        fun gone(key: List<Any?>) = key.any { m -> m is Map<*, *> && m.values.any { it is Bitmap && it !in held } }
        for (k in hills.snapshot().keys) if (gone(k)) hills.remove(k)
    }
}
