package io.github.zahakj.tandem

/**
 * How long ago something happened, in the unit it is said in ([Dates.relative] puts the words to it): plain Kotlin,
 * so the tests can check every language's words on the JVM (AgoTest). Counted in elapsed time, not calendar days:
 * "yesterday" is 24 to 48 hours ago.
 */
data class Ago(val unit: Unit, val n: Int = 0) {
    enum class Unit { JustNow, Minutes, Hours, Yesterday, Days, Date }

    companion object {
        /** [time] seen from [now]: the date itself from [days] days back. A time ahead of [now] (a clock put back) is just now. */
        fun of(time: Long, now: Long, days: Int = 7): Ago {
            val min = (now - time).coerceAtLeast(0) / 60_000
            val d = min / (24 * 60)
            return when {
                min < 1 -> Ago(Unit.JustNow)
                min < 60 -> Ago(Unit.Minutes, min.toInt())
                min < 24 * 60 -> Ago(Unit.Hours, (min / 60).toInt())
                d < 2 -> Ago(Unit.Yesterday, 1)
                d < days -> Ago(Unit.Days, d.toInt())
                else -> Ago(Unit.Date)
            }
        }
    }
}
