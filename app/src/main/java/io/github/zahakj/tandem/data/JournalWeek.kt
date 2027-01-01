package io.github.zahakj.tandem.data

/** One sitting on the week's strip: where it begins in its day, and how wide it is. */
class StripSitting(val key: String, val x: Float, val width: Float)

/** One day on the week's strip; without sittings it is a rest. */
class StripDay(val x: Float, val width: Float, val sittings: List<StripSitting>)

/**
 * The week as one strip [days] fill together: every sitting as wide as it was long, a day off a narrow rest. A day is
 * never narrower than can be touched and named, a sitting never narrower than can be seen; the others give the room.
 */
class WeekStripPlan(val days: List<StripDay>) {
    companion object {
        /** [days]: each day's sittings, a game's key and its seconds, in order. All lengths in one unit. */
        fun of(days: List<List<Pair<String, Long>>>, width: Float, gap: Float, between: Float, rest: Float, leastDay: Float, leastSitting: Float): WeekStripPlan {
            val held = days.map { d -> joined(d.filter { it.second > 0 }) }
            val played = held.count { it.isNotEmpty() }
            // A week without play: seven places alike.
            val off = if (played == 0) ((width - gap * (days.size - 1)) / days.size).coerceAtLeast(1f) else rest
            val room = (width - gap * (days.size - 1) - off * (days.size - played)).coerceAtLeast(0f)
            val wide = share(held.filter { it.isNotEmpty() }.map { d -> d.sumOf { it.second }.toFloat() }, room, leastDay).iterator()
            var x = 0f
            return WeekStripPlan(held.map { d ->
                val w = if (d.isEmpty()) off else wide.next()
                val shown = most(d, w, between, leastSitting)
                val parts = share(shown.map { it.second.toFloat() }, w - between * (shown.size - 1).coerceAtLeast(0), leastSitting)
                var at = 0f
                StripDay(x, w, shown.mapIndexed { i, s -> StripSitting(s.first, at, parts[i]).also { at += parts[i] + between } }).also { x += w + gap }
            })
        }

        /** Two sittings of one game with nothing between them are one stretch of its art. */
        private fun joined(d: List<Pair<String, Long>>): List<Pair<String, Long>> = d.fold(ArrayList()) { out, s ->
            val last = out.lastOrNull()
            if (last != null && last.first == s.first) out[out.lastIndex] = last.first to last.second + s.second else out += s
            out
        }

        /** The sittings a day [w] wide has room for: the longest ones, in their order. */
        private fun most(d: List<Pair<String, Long>>, w: Float, between: Float, least: Float): List<Pair<String, Long>> {
            val n = ((w + between) / (least + between)).toInt().coerceAtLeast(1)
            if (d.size <= n) return d
            val keep = d.indices.sortedByDescending { d[it].second }.take(n).toSet()
            return joined(d.filterIndexed { i, _ -> i in keep })
        }

        /** [room] shared out by [parts], none under [least] as far as there is room for that. */
        internal fun share(parts: List<Float>, room: Float, least: Float): List<Float> {
            if (parts.isEmpty()) return emptyList()
            val low = minOf(least, room / parts.size)
            val small = HashSet<Int>()
            while (true) {
                val rest = room - low * small.size
                val sum = parts.indices.filter { it !in small }.sumOf { parts[it].toDouble() }.toFloat()
                val more = parts.indices.filter { it !in small && (sum <= 0f || rest * parts[it] / sum < low) }
                if (more.isEmpty() || small.size + more.size == parts.size) {
                    if (small.size + more.size == parts.size && more.isNotEmpty()) small += more
                    val left = parts.indices.filter { it !in small }
                    val total = left.sumOf { parts[it].toDouble() }.toFloat()
                    val over = room - low * small.size
                    return parts.indices.map { i -> if (i in small) low + (if (left.isEmpty()) over / parts.size else 0f) else over * parts[i] / total }
                }
                small += more
            }
        }
    }
}
