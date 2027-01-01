package io.github.zahakj.tandem.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp

/*
 * One game's play as its own story (the play page): the facts, and the land its time makes under the game's picture.
 * Plain Kotlin that reads no store, so all of it is tested on the JVM (PlayStoryTest). A sitting counts on the day it
 * began, as in Stats and the Journal.
 */

/** A light on the land: [day] counted from the story's first day, and the seconds played there. */
data class PlayLight(val day: Float, val seconds: Long)

class PlayStory(
    /** All the time, with what was brought from elsewhere or stands without its sittings. */
    val seconds: Long,
    val times: Int,
    /** Of [seconds], what no sitting tells of: when it was played isn't known. */
    val untold: Long,
    /** Seconds by the day, only days with play. */
    val days: Map<LocalDate, Long>,
    /** The mean and the longest of the sittings known; 0 without one. */
    val average: Long,
    val longest: Long,
    val first: LocalDate?,
    val last: LocalDate?,
    /** The most days in a row, and the days in a row up to today or yesterday. */
    val bestRun: Int,
    val run: Int,
    /** The last day the land reaches. */
    val until: LocalDate?,
) {
    /** The first time is only known when every sitting is. */
    val since: LocalDate? get() = first.takeIf { untold == 0L }
    val once: Boolean get() = times == 1 && days.size == 1
    /** How many days the land spans, the first one counted as 0. */
    val span: Int get() = if (first == null || until == null) 0 else ChronoUnit.DAYS.between(first, until).toInt()

    /** The days as lights; more than [most] of them go together by weeks, then by ever longer stretches. */
    fun lights(most: Int = 38): List<PlayLight> {
        val from = first ?: return emptyList()
        val all = days.entries.sortedBy { it.key }.map { ChronoUnit.DAYS.between(from, it.key) to it.value }
        var step = 1L
        while (all.distinctBy { it.first / step }.size > most) step = if (step == 1L) 7 else step * 2
        return all.groupBy { it.first / step }.values.map { near ->
            val sum = near.sumOf { it.second }
            // Where most of it was played, so a light never stands where nothing happened around it.
            PlayLight(if (sum <= 0) near.first().first.toFloat() else (near.sumOf { it.first.toDouble() * it.second } / sum).toFloat(), sum)
        }
    }

    /** The seconds played on each of the [weeks] weeks up to today's, a list of seven from [begins] on; null for days to come. */
    fun weeks(today: LocalDate, begins: java.time.DayOfWeek, weeks: Int = 12): List<List<Long?>> {
        val start = today.minusDays(((today.dayOfWeek.value - begins.value + 7) % 7).toLong()).minusWeeks(weeks - 1L)
        return List(weeks) { w -> List(7) { d -> start.plusDays(w * 7L + d).let { if (it > today) null else days[it] ?: 0L } } }
    }

    companion object {
        fun of(sittings: List<PlaySession>, seconds: Long, times: Int, today: LocalDate, zone: ZoneId): PlayStory {
            val own = sittings.filter { it.d > 0 }
            val told = own.sumOf { it.d }
            val days = own.groupBy { Instant.ofEpochMilli(it.s).atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.sumOf { it.d } }
            val order = days.keys.sorted()
            var best = 0
            var row = 0
            var before: LocalDate? = null
            for (d in order) {
                row = if (before?.plusDays(1) == d) row + 1 else 1
                best = maxOf(best, row)
                before = d
            }
            val last = order.lastOrNull()
            val first = order.firstOrNull()
            // A game left long ago keeps its land: the quiet after it is shown, but never takes most of the picture.
            val until = if (first == null || last == null) null else {
                val quiet = maxOf(14L, ChronoUnit.DAYS.between(first, last) / 2)
                minOf(maxOf(today, last), last.plusDays(quiet))
            }
            return PlayStory(
                seconds = maxOf(seconds, told), times = maxOf(times, own.size), untold = (seconds - told).coerceAtLeast(0), days = days,
                average = if (own.isEmpty()) 0 else told / own.size, longest = own.maxOfOrNull { it.d } ?: 0,
                first = first, last = last, bestRun = best,
                run = if (last != null && last >= today.minusDays(1)) row else 0, until = until,
            )
        }
    }
}

/** How high the land stands, 0..1, at any point of the way from the first day (0) to the last (1). */
class PlayLand(private val story: PlayStory) {
    val lights: List<PlayLight> = story.lights()
    private val span = story.span.coerceAtLeast(1).toFloat()
    /** One time played is a hill of its own in the first third, higher the longer it was. */
    private val hill = story.days.size == 1 && story.untold == 0L
    /** One day known, and more played that isn't told of. */
    private val lone = story.days.size == 1 && story.untold > 0L
    private val peak = (0.34f + story.seconds / (15f * 3600)).coerceAtMost(1f)
    /** How far a day reaches around itself: land, not stairs. */
    private val reach = span * 0.0147f
    private val low = raw(0f)
    private val high = raw(span)
    /** What isn't told of lies under all of it from the start. */
    private val floor = if (story.seconds > 0) story.untold.toFloat() / story.seconds else 0f

    private fun raw(day: Float): Float = lights.sumOf { it.seconds / (1.0 + exp(-((day - it.day) / reach).toDouble().coerceIn(-40.0, 40.0))) }.toFloat()

    /** Where [light] stands on the way, 0..1. */
    fun at(light: PlayLight): Float = at(light.day)
    fun at(day: Float): Float = if (hill) HILL else if (lone) LONE else (day / span).coerceIn(0f, 1f)

    fun height(way: Float): Float = when {
        story.seconds <= 0L -> 0f
        hill -> peak * exp(-((way - HILL) / 0.17f).let { it * it })
        // Most of it nobody can place in time: level land, and a rise where the one day is.
        lone -> 0.3f + 0.05f * kotlin.math.sin(way * 7f) + 0.3f * exp(-((way - LONE) / 0.15f).let { it * it })
        lights.isEmpty() || high <= low -> floor
        else -> floor + (1 - floor) * (raw(way.coerceIn(0f, 1f) * span) - low) / (high - low)
    }

    companion object { const val HILL = 0.36f; const val LONE = 0.72f }
}

/** Something that stands on the land: a trophy or a picture of the player's own, on the [day] it came. */
data class PlayMark(val id: String, val picture: Boolean, val day: Float)

/** A mark with its place: [x] is its middle. */
data class PlayMarkPlace(val mark: PlayMark, val x: Float)

object PlayMarks {
    const val PICTURES = 2
    const val TROPHIES = 3

    /**
     * The few of [marks] that stand on land [width] wide, the newest first and a trophy and a picture by turns. Each is
     * [half] wide to either side and keeps [gap] from the next and [edge] from the ends; [free] keeps a place clear, as
     * under the clock or before a cover. [x] says where a day lies.
     */
    fun choose(
        marks: List<PlayMark>, width: Float, gap: Float, edge: Float,
        half: (PlayMark) -> Float, x: (PlayMark) -> Float, mostPictures: Int = PICTURES, mostTrophies: Int = TROPHIES,
        free: (PlayMark, Float) -> Boolean = { _, _ -> true },
    ): List<PlayMarkPlace> {
        val (pictures, trophies) = marks.sortedByDescending { it.day }.partition { it.picture }
        val out = ArrayList<PlayMarkPlace>()
        for (i in 0 until maxOf(pictures.size, trophies.size)) for (m in listOfNotNull(trophies.getOrNull(i), pictures.getOrNull(i))) {
            if (out.count { it.mark.picture == m.picture } >= if (m.picture) mostPictures else mostTrophies) continue
            val h = half(m)
            if (width < 2 * (h + edge)) continue
            val at = x(m).coerceIn(h + edge, width - h - edge)
            if (out.any { abs(it.x - at) < half(it.mark) + h + gap } || !free(m, at)) continue
            out += PlayMarkPlace(m, at)
        }
        return out.sortedBy { it.x }
    }
}
