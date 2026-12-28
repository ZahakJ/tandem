package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Band
import io.github.zahakj.tandem.data.Mount
import io.github.zahakj.tandem.data.MountOf
import io.github.zahakj.tandem.data.Mounts
import io.github.zahakj.tandem.data.StatPage
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/*
 * The range: a mountain for each day of the week, each week of the month and each month of the year. Every mountain
 * of a view is as wide as the others and as high as its time, so twice the time is twice the height and twice the
 * ground; one too short to rise still has its light on the ground. A day is banded by game; a week or a month is the
 * game it was played most, and shows how much of it is the chosen one. Week, month and year are one stretch of calendar
 * seen from nearer or further: the days sink into their weeks, and the weeks into their month, as the wider mountains
 * rise. A press on the way goes on from what is drawn at that moment.
 */

/** How the calendar lies across the picture: days from [from] to [to], and how many days a [day]'s, [week]'s and [month]'s mountain reaches to either side. */
internal class Ground(val from: Float, val to: Float, val day: Float, val week: Float, val month: Float) {
    fun half(of: MountOf): Float = when (of) { MountOf.Day -> day; MountOf.Week -> week; MountOf.Month -> month }

    /** On the way from this to [b]: from near to far in even steps, so neither end rushes. */
    fun toward(b: Ground, t: Float): Ground {
        val w0 = to - from
        val w1 = b.to - b.from
        val w = exp(ln(w0) + (ln(w1) - ln(w0)) * t)
        val u = if (kotlin.math.abs(w1 - w0) < 0.01f) t else (w - w0) / (w1 - w0)
        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
        return Ground(mix(from, b.from, u), mix(to, b.to, u), mix(day, b.day, t), mix(week, b.week, t), mix(month, b.month, t))
    }

    /** Where [day] of the calendar is, 0 to 1 from the leading edge. */
    fun at(day: Float): Float = (day - from) / (to - from)
    fun part(days: Float): Float = days / (to - from)
}

/** A mountain of the time before, standing where its day or month stands now. */
internal class Shade(val middle: Float, val high: Float, val seed: Int)

/** What the range shows of one week, month or year: how high each mountain stands (1 is the whole height). */
internal class RangeScene(val page: StatPage, all: Mounts, val withBefore: Boolean, val first: DayOfWeek, small: Boolean) {
    val time: StatTime = page.time
    val year = time.span == StatSpan.Year
    val mounts: List<Mount> = all.of(time, first)
    private val earlier: List<Mount> = if (withBefore && time.span != StatSpan.Month) all.of(time.before, first) else emptyList()

    /** The time that reaches the top: the most of any mountain here, but never so little that a few minutes fill the picture. */
    val top: Float = max(max(mounts.maxOfOrNull { it.seconds } ?: 0, earlier.maxOfOrNull { it.seconds } ?: 0).toFloat(), when (time.span) { StatSpan.Week -> 3600f; StatSpan.Month -> 10800f; StatSpan.Year -> 18000f })
    /** One or two alone stand a little lower and broader: a hill in a wide land, not a spike. */
    val few = mounts.size + earlier.size <= 2
    private val reach = if (few) 0.8f else 1f

    fun high(m: Mount): Float = m.seconds / top * reach
    val highs: Map<Long, Float> = mounts.associate { id(it) to high(it) }
    val shades: List<Shade> = earlier.map { m ->
        val at = if (year) m.from.plusYears(1).let { it.toEpochDay() + it.lengthOfMonth() / 2f } else middle(m) + time.length
        Shade(at, m.seconds / top * reach, at.toInt())
    }

    val ground: Ground = run {
        val a = time.from.toEpochDay().toFloat()
        val half = when (time.span) { StatSpan.Week -> if (few) 2f else 1.75f; StatSpan.Month -> if (few) 10f else 8.4f; StatSpan.Year -> if (mounts.size + earlier.size <= 4) 74f else 60f }
        val own = when (time.span) { StatSpan.Week -> 0.5f; StatSpan.Month -> 3.5f; StatSpan.Year -> 15f }
        // On two screens the feet run on under the figures and toward the edge; beside a list they stay in the picture.
        // A long list of games comes down nearly to the ground, and nothing may stand on it.
        val out = if (small) 0f else if (page.games.size > 4) 0.03f else 0.13f
        val on = if (small) 0f else 0.045f
        val w = (time.length + 2 * (half - own)) / (1f + out + on)
        val from = a - (half - own) + out * w
        when (time.span) {
            StatSpan.Week -> Ground(from, from + w, half, WEEK, MONTH)
            StatSpan.Month -> Ground(from, from + w, 2f, half, MONTH)
            StatSpan.Year -> Ground(from, from + w, 5f, 14f, half)
        }
    }

    companion object {
        const val WEEK = 9f
        const val MONTH = 60f
        fun id(m: Mount): Long = m.from.toEpochDay() * 4 + m.of.ordinal
        fun middle(m: Mount): Float = (m.from.toEpochDay() + m.to.toEpochDay() + 1) / 2f
    }
}

/** A word on the picture: over a mountain ([over] its height) or under the ground, at [middle] of the calendar. */
internal class Word(val middle: Float, val over: Float?, val text: TextLayoutResult, val color: Color)

/** A mountain on the picture: how high it was when this turn began and how high it goes. */
internal class Standing(val mount: Mount, val from: Float, val to: Float, along: Float) {
    /** Kept as an object: looked up by in every frame. */
    val id: Long? = RangeScene.id(mount)
    val middle = RangeScene.middle(mount)
    /** Where across the picture it ends up, 0 to 1: the leading ones start first. */
    val along = along.coerceIn(0f, 1f)
    var peak: Peak? = null
    var high = 0f
}

/** What is drawn between one scene and the next. Read while drawing only. */
internal class RangeTurn {
    var scene: RangeScene? = null
        private set
    /** Counts the turns: each runs its own animation. */
    var count by mutableIntStateOf(0)
        private set
    /** 0 at the press, 1 at rest. */
    var t by mutableFloatStateOf(1f)
    var opening = false
        private set
    private var ground: Ground? = null
    /** All there is to draw, in the order of [ordered]. */
    private var standing: Array<Standing> = emptyArray()
    private var wasFew = 0f
    private var wasGoing = 0f

    /** What is written and outlined now, and what still was when this turn began: it goes first, each from as far as it was there. */
    var words: List<Word> = emptyList()
    var shades: List<Pair<Shade, Peak>> = emptyList()
    class Fading(val words: List<Word>, val shades: List<Pair<Shade, Peak>>, val said: Float, val back: Float)
    var fading: List<Fading> = emptyList()
        private set
    fun said(f: Fading): Float = f.said * (1f - t / 0.3f).coerceAtLeast(0f)
    fun back(f: Fading): Float = f.back * (1f - t / 0.25f).coerceAtLeast(0f)
    fun said(): Float = if (t >= 1f) 1f else ((t - 0.5f) / 0.4f).coerceIn(0f, 1f)
    fun back(): Float = if (t >= 1f) 1f else ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)

    /** How far the mountains are on their way, 0 at rest to 1: turned again, it goes on from where it was. */
    fun going(): Float = if (t >= 1f || opening) 0f else min(wasGoing + (1f - wasGoing) * t / 0.15f, (1f - t) / 0.35f).coerceIn(0f, 1f)

    /** How far the far hills are there: behind one or two mountains, which would stand in an empty land. */
    fun few(): Float { val to = if (scene?.few == true) 1f else 0f; return if (opening) to else wasFew + (to - wasFew) * t }
    var left: List<Mount> = emptyList()
        private set
    internal var inks: Map<String, Color> = emptyMap()
        private set
    internal var lastInks: Map<String, Color> = emptyMap()

    /** The pictures of what stands now, and of what is on its way out. */
    var peaks: Map<Long, Peak> = emptyMap()
        private set
    private var lastPeaks: Map<Long, Peak> = emptyMap()
    private var peaksFor = -1

    fun peaks(now: Map<Long, Peak>) {
        if (peaksFor != count) { val out = left.mapTo(HashSet()) { RangeScene.id(it) }; lastPeaks = (lastPeaks + peaks).filterKeys { it in out }; peaksFor = count }
        peaks = now
        for (s in standing) s.peak = peaks[s.id] ?: lastPeaks[s.id]
    }

    /** All that stands now, the tallest first: put in order where it is, as nearly all of it is from the frame before. */
    fun ordered(): Array<Standing> {
        val l = standing
        for (s in l) s.high = high(s)
        for (i in 1 until l.size) {
            val s = l[i]
            var j = i - 1
            while (j >= 0 && (l[j].high < s.high || l[j].high == s.high && l[j].middle > s.middle)) { l[j + 1] = l[j]; j-- }
            l[j + 1] = s
        }
        return l
    }

    private fun bend(t: Float) = FastOutSlowInEasing.transform(t.coerceIn(0f, 1f))

    fun ground(): Ground { val s = scene!!.ground; val g = ground; return if (g == null || t >= 1f) s else g.toward(s, bend(t)) }

    /** How high [m] stands now. */
    fun high(m: Mount): Float = RangeScene.id(m).let { id -> standing.firstOrNull { it.id == id } }?.let { high(it) } ?: 0f

    /** The leading ones start first; the first time each comes up a touch too far and settles. */
    private fun high(s: Standing): Float {
        if (t >= 1f) return s.to
        val late = if (opening) 0.5f else 0.18f
        val own = ((t - late * s.along) / (1f - late)).coerceIn(0f, 1f)
        val k = if (opening) settle(own) else bend(own)
        return max(0f, s.from + (s.to - s.from) * k)
    }

    private fun settle(x: Float): Float { val y = x - 1f; return 1f + 1.9f * y * y * y + 0.9f * y * y }

    /** [next] from now on, starting from what is drawn at this moment. */
    fun to(next: RangeScene, now: Map<String, Color>, still: Boolean) {
        val was = scene
        if (was === next) { inks = now; return }
        val at = standing.associate { RangeScene.id(it.mount) to high(it) }.filterValues { it > 0f }
        val had = standing.filter { it.id in at }.map { it.mount }
        val g = if (was == null) null else ground()
        wasFew = few()
        wasGoing = if (still || was == null) 0f else going()
        fading = if (still || was == null) emptyList() else (fading.map { Fading(it.words, it.shades, said(it), back(it)) } + Fading(words, shades, said(), back())).filter { it.said > 0.01f || it.back > 0.01f }
        lastInks = now.mapValues { (k, v) -> inks[k] ?: v } + inks.filterKeys { it !in now }
        inks = now
        opening = was == null
        left = had.filter { next.highs[RangeScene.id(it)] == null }
        ground = g
        scene = next
        t = if (still) 1f else 0.03f
        if (still) left = emptyList()
        standing = (next.mounts + left).map { m -> RangeScene.id(m).let { Standing(m, at[it] ?: 0f, next.highs[it] ?: 0f, next.ground.at(RangeScene.middle(m))) } }.toTypedArray()
        count++
    }

    fun rest() {
        t = 1f
        fading = emptyList()
        if (left.isNotEmpty()) { left = emptyList(); val s = scene; standing = standing.filter { s?.highs?.containsKey(it.id) == true }.toTypedArray() }
    }
}

private const val OPEN_MS = 680
private const val TURN_MS = 430

/** A word that has to be readable over a mountain as over the night. */
@Composable
private fun wordStyle(size: Float, weight: FontWeight, over: Color? = null): TextStyle =
    LocalTextStyle.current.copy(fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = weight, shadow = over?.let { Shadow(it, Offset.Zero, 9f) })

/**
 * The range of [page]. [focus] is the game the player is on in the list: its bands stay lit while the others step
 * back; null shows them all alike. [small] is one screen shared with the list. A tap gives its day.
 */
@Composable
internal fun RangeView(
    page: StatPage, all: Mounts, withBefore: Boolean, inks: Map<String, Color>, arts: Map<String, Bitmap>, focus: String?, small: Boolean,
    land: Land, modifier: Modifier = Modifier, still: Boolean = Motion.still, light: State<Color> = groundLight(land.lead), tap: (LocalDate) -> Unit = {},
) {
    val first = JournalData.first
    val scene = remember(page, all, withBefore, first, small) { StatsAhead.range(page, all, withBefore, first, small) }
    val turn = remember { RangeTurn() }
    turn.to(scene, inks, still)
    LaunchedEffect(turn.count) {
        if (turn.t >= 1f) return@LaunchedEffect
        animate(turn.t, 1f, animationSpec = tween(if (turn.opening) OPEN_MS else TURN_MS, easing = LinearEasing)) { v, _ -> turn.t = v }
        turn.rest()
    }
    // The game in focus, and the one before it while the light goes over.
    val lit = remember { Animatable(0f) }
    LaunchedEffect(focus != null) { if (Motion.still) lit.snapTo(if (focus != null) 1f else 0f) else lit.animateTo(if (focus != null) 1f else 0f, tween(180)) }
    val lastFocus = rememberLatest(focus)

    val ctx = LocalContext.current
    val rtl = isRtl
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lang = Lang.revision.intValue
    val look = Themes.live
    val strong = wordStyle(if (small) 12f else 14f, FontWeight.Black, Palette.NightDeep.copy(alpha = 1f))
    val plain = wordStyle(if (small) 11f else 13f, FontWeight.Bold)
    val faint = wordStyle(if (small) 9.5f else 11f, FontWeight.Bold)
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val text = Palette.Text
    val muted = Palette.Muted
    val rest = StatsInks.rest
    val earth by light
    BoxWithConstraints(modifier) {
        val wide = constraints.maxWidth.toFloat()
        val ahead = remember { arrayOfNulls<(RangeScene) -> Unit>(1) }
        val whole = with(density) { (constraints.maxHeight - land.deep.toPx()).let { min(it - (if (small) 26.dp else 48.dp).toPx(), (constraints.maxHeight + land.below.toPx()) * 0.57f) }.coerceAtLeast(1f) }
        fun over(s: RangeScene) = StatsAhead.stood(listOf("over", s, lang, look, density, small)) { measurer.measure(StatsText.before(s.time), faint, maxLines = 1, softWrap = false) }
        fun peaksFor(s: RangeScene, i: Map<String, Color>, a: Map<String, Bitmap>) = StatsAhead.stood(listOf("peaks", s, i, a, whole, wide, look)) { peaksOf(s, i, a, null, whole, wide, deep, rest) }
        fun shadesFor(s: RangeScene) = StatsAhead.stood(listOf("shades", s, whole, wide, look)) { shadesOf(s, whole, wide, lerp(deep, muted, 0.24f), lerp(deep, muted, 0.72f)) }
        val words = remember(scene, wide, lang, look, density, strong, plain, faint, small) {
            val made = StatsAhead.words(listOf(scene, wide, lang, look, density, small)) { with(density) { rangeWords(scene, wide, measurer, strong, plain, faint, text, muted, small) } }
            // The other lengths' words, once nothing moves.
            ahead[0] = { next ->
                StatsAhead.words(listOf(next, wide, lang, look, density, small)) { with(density) { rangeWords(next, wide, measurer, strong, plain, faint, text, muted, small) } }
                over(next)
            }
            made
        }
        val before = remember(scene, wide, lang, look, density, words) {
            scene.shades.maxByOrNull { it.high }?.takeIf { it.high > 0.12f }?.let { it to over(scene) }?.takeIf { (s, l) ->
                // Said only where nothing else is.
                val room = with(density) { 4.dp.toPx() }
                words.none { w -> w.over != null && kotlin.math.abs(scene.ground.part(w.middle - s.middle) * wide) < (w.text.size.width + l.size.width) / 2f + room }
            }
        }
        turn.words = words
        // The mountains' pictures: these, and once nothing moves those a press can lead to.
        val drawn = arts.toMap()
        val peaks = remember(scene, inks, drawn, whole, wide, look) { peaksFor(scene, inks, drawn) }
        val shades = remember(scene, whole, wide, look) { shadesFor(scene) }
        // A picture or a color that comes while the page stands goes on softly, over what was there.
        val worn = remember { arrayOfNulls<Any>(2) }
        val wore = (worn[1] as? Map<*, *>)?.takeIf { worn[0] === scene && it !== peaks }
        val dress = remember(peaks) { Animatable(if (wore == null || still) 1f else 0f) }
        val bare = remember(peaks) { turn.peaks.takeIf { wore != null } }
        worn[0] = scene; worn[1] = peaks
        LaunchedEffect(peaks) { dress.animateTo(1f, tween(220)) }
        turn.peaks(peaks)
        turn.shades = remember(scene, shades) { scene.shades.zip(shades) }
        val chosen = focus ?: lastFocus
        val chosenPeaks = remember(peaks, chosen) { if (chosen == null) emptyMap() else peaksOf(scene, inks, drawn, chosen, whole, wide, deep, rest) }
        LaunchedEffect(peaks, shades) {
            if (still) return@LaunchedEffect
            Peaks.make(peaks.values, density, Peaks.MOVING); Peaks.make(shades, density, Peaks.MOVING)
            delay(if (turn.opening) OPEN_MS + 30L else TURN_MS + 30L)
            Peaks.make(peaks.values, density); Peaks.make(shades, density)
            Peaks.whole++
        }
        // What stays once nothing moves: these, the ones with the game in focus lit, and the pages a press can lead to.
        val near = remember { arrayOf<Collection<Peak>>(emptyList(), emptyList(), emptyList()) }
        near[0] = peaks.values + shades
        fun tidy() = Peaks.keep(near.flatMapTo(HashSet()) { it })
        LaunchedEffect(chosenPeaks) {
            if (still || focus == null) return@LaunchedEffect
            Peaks.make(chosenPeaks.values, density)
            delay(520)
            near[1] = chosenPeaks.values
            tidy()
        }
        LaunchedEffect(scene, wide, whole, lang, look, density) {
            if (still) return@LaunchedEffect
            val made = ArrayList<Peak>()
            near[2] = made
            StatsAhead.pages { v, p ->
                val next = StatsAhead.range(p, all, withBefore, first, small)
                ahead[0]?.invoke(next)
                val (i, a) = dressed(ctx, v)
                // The time before comes last and is only an outline: it is painted on the way.
                val l = peaksFor(next, i, a).values
                shadesFor(next)
                made += l
                // One that is also on the page in view stays whole.
                Peaks.make(l.filter { it !in near[0] }, density, Peaks.MOVING, exact = true)
            }
            tidy()
        }
        val paints = remember { LandPaints() }
        val say = remember(scene, lang) { scene.mounts.joinToString { (when (it.of) { MountOf.Day -> Dates.main(it.from, DateKind.RowDay); MountOf.Week -> StatsText.dates(StatTime(StatSpan.Week, it.from, it.to)); MountOf.Month -> Dates.main(it.from, DateKind.MonthYear) }) + " " + formatPlayLong(it.seconds) } }
        val onTap by rememberUpdatedState(tap)
        Canvas(
            Modifier.fillMaxSize().graphicsLayer { }.testTag("stats-range").semantics { contentDescription = say }
                .pointerInput(scene, rtl) {
                    detectTapGestures { p ->
                        val x = if (rtl) size.width - p.x else p.x
                        val day = scene.ground.from + x / size.width * (scene.ground.to - scene.ground.from)
                        LocalDate.ofEpochDay(day.toLong()).takeIf { it in scene.time }?.let { onTap(it) }
                    }
                },
        ) {
            Peaks.whole
            val t = turn.t
            val g = turn.ground()
            val base = size.height - land.deep.toPx()
            fun x(day: Float) = (g.at(day) * size.width).let { if (rtl) size.width - it else it }
            fun ink(key: String): Color {
                val to = turn.inks[key] ?: if (key == focus) text else rest
                return if (t >= 1f) to else lerp(turn.lastInks[key] ?: rest, to, t)
            }

            val back = turn.back()
            // On the way they come from beyond the picture and leave past it: there they fade, and never stand among the words beside it.
            val going = turn.going()
            fun there(cx: Float, half: Float): Float {
                if (going <= 0f) return 1f
                val lead = if (rtl) size.width - cx else cx
                val near = ((lead - half * 0.35f) / (half * 0.35f)).coerceIn(0f, 1f)
                val far = if (small) ((size.width - lead - half * 0.35f) / (half * 0.35f)).coerceIn(0f, 1f) else 1f
                return 1f - going * (1f - near * far)
            }
            val lead = land.start.toPx()
            val trail = land.end.toPx()
            clipRect(-(if (rtl) trail else lead), -size.height, size.width + if (rtl) lead else trail, size.height) {
            farHills(land, base, land.lead, deep, paints.body, rtl, 0.62f, turn.few())
            // The time before, behind: it comes once the mountains stand.
            if (back > 0f) {
                val half = g.part(g.half(if (scene.year) MountOf.Month else MountOf.Day)) * size.width
                for ((i, s) in scene.shades.withIndex()) shades.getOrNull(i)?.let { peak(paints, it, x(s.middle), base, it.high, half, back) }
            }

            for (i in turn.fading.indices) turn.fading[i].let { f -> val a = turn.back(f); if (a > 0f) for ((s, p) in f.shades) peak(paints, p, x(s.middle), base, p.high, p.half, a) }

            // The tallest first, so a lower day stands before its neighbours and is seen.
            for (m in turn.ordered()) {
                val hh = whole * m.high
                val half = g.part(g.half(m.mount.of)) * size.width
                val cx = x(m.middle)
                if (hh < 1f || cx < -half * 2 || cx > size.width + half * 2) continue
                val p = m.peak ?: continue
                val a = lit.value
                val own = if (a > 0f) chosenPeaks[m.id] else null
                val seenBy = there(cx, half)
                if (seenBy <= 0f) continue
                val old = if (dress.value < 1f) bare?.get(m.id) else null
                if (old != null) peak(paints, old, cx, base, hh, half, seenBy)
                if (own == null || a < 1f) peak(paints, p, cx, base, hh, half, if (old != null) seenBy * dress.value else seenBy)
                if (own != null) peak(paints, own, cx, base, hh, half, a * seenBy)
            }
            }

            // The ground, and on it the light of each with play, however short.
            ground(land, base, earth, deep, paints.other, rtl)
            for (m in scene.mounts) {
                val w = g.part(when (m.of) { MountOf.Day -> 0.5f; MountOf.Week -> 2.4f; MountOf.Month -> 12f }) * size.width
                val main = m.bands.firstOrNull() ?: continue
                lamp(x(RangeScene.middle(m)), w, base, ink(main.key), t)
            }

            fun put(l: List<Word>, a: Float) {
                if (a <= 0f) return
                for (word in l) {
                    val cx = x(word.middle)
                    val w = word.text.size
                    val left = (cx - w.width / 2f).coerceIn(0f, max(0f, size.width - w.width))
                    val y = if (word.over != null) base - whole * word.over - w.height - 3.dp.toPx() else base + (if (small) 8.dp else 12.dp).toPx()
                    // On the way a word outside the picture waits: kept in at the edge, two would stand on each other.
                    if (cx < 0f || cx > size.width) continue
                    fading(word.text, word.color, Offset(left, y), a)
                }
            }
            for (i in turn.fading.indices) turn.fading[i].let { put(it.words, turn.said(it)) }
            put(words, turn.said())
            if (before != null && back > 0f) {
                val (s, l) = before
                val left = (x(s.middle) - l.size.width / 2f).coerceIn(0f, max(0f, size.width - l.size.width))
                val y = base - whole * s.high - l.size.height - 4.dp.toPx()
                drawText(l, muted, Offset(left, y), alpha = back)
            }
        }
    }
}

/** How [m] is made up: a day by game, those without a color of their own as one; a week or a month as the game it was played most. With [focus] that game stands out and the rest steps back. */
private fun layersOf(m: Mount, inks: Map<String, Color>, arts: Map<String, Bitmap>, focus: String?, rest: Color): List<Stretch> {
    fun part(key: String, to: Float) = Stretch(to, inks[key] ?: rest, arts[key], if (focus != null && key != focus) 1f else 0f)
    if (m.of == MountOf.Day) {
        val (own, more) = m.bands.partition { it.key in inks || it.key == focus }
        val all = if (more.isEmpty()) own else own + Band("", more.sumOf { it.seconds })
        var up = 0L
        return all.mapIndexed { i, b -> up += b.seconds; part(b.key, if (i == all.lastIndex) 1f else up.toFloat() / m.seconds) }
    }
    val lead = m.bands.first().key
    val share = if (focus == null) 0f else (m.bands.firstOrNull { it.key == focus }?.seconds ?: 0L).toFloat() / m.seconds
    return when {
        share >= 0.999f -> listOf(part(lead, 1f))
        share > 0f -> listOf(part(focus!!, share), Stretch(1f, inks[lead] ?: rest, arts[lead], 1f))
        else -> listOf(part(lead, 1f))
    }
}

private fun peaksOf(s: RangeScene, inks: Map<String, Color>, arts: Map<String, Bitmap>, focus: String?, whole: Float, wide: Float, deep: Color, rest: Color): Map<Long, Peak> =
    s.mounts.associate { m -> RangeScene.id(m).let { id -> id to Peak(id.toInt(), whole * s.high(m), s.ground.part(s.ground.half(m.of)) * wide, whole, layersOf(m, inks, arts, focus, rest), deep, deep, if (m.of == MountOf.Day) 0.11f else SNOW) } }

/** The time before, as outlines. */
private fun shadesOf(s: RangeScene, whole: Float, wide: Float, fill: Color, line: Color): List<Peak> =
    s.shades.map { Peak(it.seed, whole * it.high, s.ground.part(s.ground.half(if (s.year) MountOf.Month else MountOf.Day)) * wide, whole, emptyList(), fill, line, 0f) }

/** The words of [s], as many as [wide] holds without two touching. */
private fun Density.rangeWords(s: RangeScene, wide: Float, m: TextMeasurer, strong: TextStyle, plain: TextStyle, faint: TextStyle, text: Color, muted: Color, small: Boolean): List<Word> {
    val out = ArrayList<Word>()
    val today = StatsData.today
    fun line(t: String, style: TextStyle) = m.measure(t, style, maxLines = 1, softWrap = false)
    /** [texts] in [style], all at the size the widest needs for [room]. */
    fun even(texts: List<String>, style: TextStyle, room: Float, least: Float = 0.72f): List<TextLayoutResult>? {
        val all = texts.map { line(it, style) }
        val k = room / (all.maxOfOrNull { it.size.width } ?: 1).coerceAtLeast(1)
        return if (k >= 1f) all else if (k < least) null else texts.map { line(it, style.copy(fontSize = style.fontSize * k)) }
    }
    val slot = s.ground.part(if (s.year) 30.4f else 1f) * wide
    val gap = 3.dp.toPx()
    when (s.time.span) {
        StatSpan.Week -> {
            val days = (0..6).map { s.time.from.plusDays(it.toLong()) }
            val names = even(days.map { it.dayOfWeek.getDisplayName(DayStyle.SHORT_STANDALONE, Lang.locale) }, plain, slot - gap) ?: days.map { line(it.dayOfWeek.getDisplayName(DayStyle.NARROW_STANDALONE, Lang.locale), plain) }
            for ((i, d) in days.withIndex()) out += Word(d.toEpochDay() + 0.5f, null, names[i], if (d == today) text else if (d > today) StatsInks.later else muted)
        }
        // Where each week begins.
        StatSpan.Month -> for (day in (0 until s.time.length).map { s.time.from.plusDays(it.toLong()) }) if (day.dayOfMonth == 1 || day.dayOfWeek == s.first)
            // A first week of a day or two has only its own number: two would stand together.
            if (day.dayOfMonth == 1 || day.dayOfMonth > 3) out += Word(day.toEpochDay() + 0.5f, null, line(Dates.dayNumber(day), plain), if (day > today) StatsInks.later else muted)
        StatSpan.Year -> {
            val months = (0..11).map { s.time.from.plusMonths(it.toLong()) }
            val short = months.map { it.month.getDisplayName(DayStyle.SHORT_STANDALONE, Lang.locale) }
            // Arabic and others have no one-letter months: their numbers then.
            val names = even(short, plain, slot - gap, 0.8f) ?: even(months.map { it.month.getDisplayName(DayStyle.NARROW_STANDALONE, Lang.locale) }, plain, slot - gap) ?: months.map { line(it.monthValue.toString(), plain) }
            for ((i, d) in months.withIndex()) out += Word(d.toEpochDay() + d.lengthOfMonth() / 2f, null, names[i], if (d.year == today.year && d.month == today.month) text else if (d > today) StatsInks.later else muted)
        }
    }
    // The time over each: whole, or in hours where it does not fit.
    if (s.mounts.isEmpty()) return out
    // Each has the room to its nearest neighbour.
    val apart = s.mounts.zipWithNext { a, b -> s.ground.part(RangeScene.middle(b) - RangeScene.middle(a)) * wide }.minOrNull() ?: wide
    val full = even(s.mounts.map { formatPlayLong(it.seconds) }, strong, apart - gap, if (s.time.span == StatSpan.Week) 0.62f else 0.8f)
    val said = full ?: even(s.mounts.map { StatsText.hours(it.seconds) }, strong, apart - gap, 0.66f)
    if (said != null) for ((i, x) in s.mounts.withIndex()) out += Word(RangeScene.middle(x), s.high(x), said[i], text)
    else {
        // The most first, and every other that has room beside those said.
        val taken = ArrayList<ClosedFloatingPointRange<Float>>()
        for (x in s.mounts.sortedByDescending { it.seconds }) {
            val l = line(formatPlayLong(x.seconds), strong)
            val at = s.ground.at(RangeScene.middle(x)) * wide
            val own = at - l.size.width / 2f - gap..at + l.size.width / 2f + gap
            if (taken.none { it.start < own.endInclusive && own.start < it.endInclusive }) { taken += own; out += Word(RangeScene.middle(x), s.high(x), l, text) }
        }
    }
    return out
}
