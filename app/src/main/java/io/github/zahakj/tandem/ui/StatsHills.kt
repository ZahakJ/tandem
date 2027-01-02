package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.StatsStories
import kotlinx.coroutines.delay
import kotlin.math.min

/*
 * The hills: a hill for each of the most played, the tallest in the middle and the others by turns to either side.
 * All are equally wide and as high as their amount, so none looks like more than it is. Each has its name over it.
 */

/** Where a hill's middle is and how high it stands, both 0 to 1, from the leading edge and the ground. */
internal class HillSpot(val middle: Float, val high: Float)

internal object HillSpots {
    /** Half a hill's width in shares of the room each has. */
    const val HALF = 1.02f

    fun slots(n: Int) = n.coerceAtLeast(3)

    fun of(amounts: List<Long>): List<HillSpot> {
        val n = amounts.size
        if (n == 0) return emptyList()
        val most = amounts.max().coerceAtLeast(1)
        val place = IntArray(n).also { p -> val at = StatsStories.places(n); amounts.indices.sortedByDescending { amounts[it] }.forEachIndexed { rank, i -> p[i] = at[rank] } }
        val side = HALF - 0.5f
        val shift = (slots(n) - n) / 2f
        return amounts.indices.map { HillSpot((side + place[it] + shift + 0.5f) / (slots(n) + side * 2), high(amounts[it], most)) }
    }

    fun high(amount: Long, most: Long): Float = amount.coerceAtLeast(0).toFloat() / most.coerceAtLeast(1)

    fun half(n: Int): Float = HALF / (slots(n) + (HALF - 0.5f) * 2)
}

/** A set of hills where it stands: all its drawing needs, worked out once, so a turn only moves what is there. */
internal class HillSet(
    val hills: List<Hill>, val peaks: List<Peak> = emptyList(),
    /** Where each stands across the picture. */
    val middles: FloatArray = FloatArray(0),
    val names: List<TextLayoutResult> = emptyList(), val values: List<TextLayoutResult> = emptyList(), val inks: List<Color> = emptyList(),
    /** Where the time over each hill begins; its name ends there. */
    val tops: FloatArray = FloatArray(0),
    /** How much room there is beside a word. */
    beside: Float = 0f,
) {
    /** The tallest first, so the lower ones stand before it. */
    val order: IntArray = hills.indices.sortedByDescending { hills[it].amount }.toIntArray()
    /** One or two have hills far off behind them. */
    val few: Float = if (hills.size in 1..2) 1f else 0f
    /** The room the words take: the line round a hill leaves it free. */
    val room = Path().apply {
        for ((i, x) in middles.withIndex()) {
            val n = names[i].size; val v = values[i].size
            addRect(Rect(x - n.width / 2f - beside, tops[i] - n.height, x + n.width / 2f + beside, tops[i]))
            addRect(Rect(x - v.width / 2f - beside, tops[i], x + v.width / 2f + beside, tops[i] + v.height))
        }
    }

    fun same(o: HillSet) = hills.size == o.hills.size && hills.indices.all { hills[it].key == o.hills[it].key && hills[it].amount == o.hills[it].amount }
}

/** [said] is how far its words were there. */
internal class Leaving(val set: HillSet, val from: Float, val lit: String?, val said: Float)

internal class HillTurn {
    var now: HillSet = HillSet(emptyList())
        private set
    /** On their way out, each from as high as it stood when its turn was over or cut short. */
    var out: List<Leaving> = emptyList()
        private set
    /** How high these stood when their turn began: some of the way when they had only just been on their way out. */
    private var start = 0f
    /** The same of their words. */
    private var saidFrom = 0f
    /** How far the far hills were there. */
    private var fewFrom = 0f
    var count by mutableIntStateOf(0)
        private set
    var t by mutableFloatStateOf(1f)
    /** The same hills as they stood before their pictures, and how far those are in over them. */
    var plain: HillSet? = null
        private set
    var dress by mutableStateOf<Wave?>(null)
        private set
    /** The hill the line was round when these were last shown: they keep it on their way out. */
    var lit: String? = null

    /** How far this turn is, 0 to 1. */
    fun along(): Float = if (t >= 1f) 1f else FastOutSlowInEasing.transform(t)
    /** How high these stand now, 0 to 1. */
    fun high(): Float = start + (1f - start) * along()
    fun few(): Float = fewFrom + (now.few - fewFrom) * along()
    /** How far their words are there: once the ones before are gone, or at once where they had not gone yet. */
    fun said(): Float = if (t >= 1f) 1f else if (saidFrom > 0f) saidFrom + (1f - saidFrom) * (t / 0.4f).coerceAtMost(1f) else ((t - 0.45f) / 0.4f).coerceIn(0f, 1f)
    /** How far the words of [l] are still there: they go first, out of the way of the next. */
    fun said(l: Leaving): Float = l.said * (1f - t / 0.3f).coerceAtLeast(0f)
    fun rest() { out = emptyList() }

    fun to(next: HillSet, still: Boolean) {
        if (next === now) return
        if (next.same(now)) {
            // The same hills with their pictures, or their covers' colors: over what stood there, never from one frame to the next.
            if (!still && next.peaks != now.peaks && next.middles.contentEquals(now.middles) && (dress?.come ?: 1f) > 0.5f) { plain = now; dress = Wave() }
            now = next
            return
        }
        plain = null; dress = null
        val k = along()
        fewFrom = if (now.hills.isEmpty()) next.few else few()
        val going = (out.map { Leaving(it.set, it.from * (1f - k), it.lit, said(it)) } + Leaving(now, high(), lit, said())).filter { it.from > 0.02f && it.set.hills.isNotEmpty() }
        // Turned back to what is still going: it rises again from where it is.
        val back = going.lastOrNull { it.set.same(next) }
        start = if (still) 0f else back?.from ?: 0f
        saidFrom = if (still) 0f else back?.said ?: 0f
        out = if (still) emptyList() else going - setOfNotNull(back)
        now = next
        t = if (still) 1f else 0.04f
        count++
    }
}

/** The space between a number and its unit. */
private val UNIT = Regex("(\\p{Nd}) (?=\\p{L})")

/** What a set of hills is made for: the picture's size and the look. */
private class HillFrame(val wide: Int, val high: Int, val small: Boolean, val rtl: Boolean, val land: Land, val name: TextStyle, val value: TextStyle, val deep: Color, val rest: Color, val sky: Color)

private fun Density.hillSet(all: List<Hill>, inks: Map<String, Color>, arts: Map<String, Bitmap>, f: HillFrame, measurer: TextMeasurer): HillSet {
    // As many as have room for a name; the list has them all.
    val shown = all.filter { it.amount > 0 }.take((f.wide / 54.dp.toPx()).toInt().coerceIn(3, StatsStories.NAMED))
    // On two screens they run on a little under the figures and toward the edge.
    val from = hillsFrom(f.small, all.size)
    val by = if (f.small) 1f else 1.045f - from
    // One hill has no neighbour whose words are near: its own may be wider.
    val room = ((f.wide * by / (HillSpots.slots(shown.size) + (HillSpots.HALF - 0.5f) * 2)) * (if (shown.size == 1) 1.8f else 1f) - 6.dp.toPx()).toInt().coerceAtLeast(1)
    val c = Constraints(maxWidth = room)
    val names = shown.map { h ->
        // A word is never broken: the name is set smaller first.
        val word = h.name.split(' ').maxOf { measurer.measure(it, f.name, maxLines = 1, softWrap = false).size.width }
        val k = (room.toFloat() / word.coerceAtLeast(1)).coerceIn(0.7f, 1f)
        measurer.measure(h.name, if (k < 1f) f.name.copy(fontSize = f.name.fontSize * (k * 0.97f), letterSpacing = f.name.letterSpacing.let { if (it.isSp) it * k else it }) else f.name, overflow = TextOverflow.Ellipsis, maxLines = 3, constraints = c)
    }
    // On one line, all a little smaller if that is enough; else the hours over the minutes, never a number without its unit.
    val longest = shown.maxOfOrNull { measurer.measure(it.short, f.value, maxLines = 1, softWrap = false).size.width } ?: 0
    val less = (room.toFloat() / longest.coerceAtLeast(1)).takeIf { it in 0.8f..1f }
    val value = if (less != null && less < 1f) f.value.copy(fontSize = f.value.fontSize * (less * 0.98f)) else f.value
    val values = shown.map { h -> measurer.measure(h.short.replace(UNIT, "$1\u00A0"), value, overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = c) }
    val head = (shown.indices.maxOfOrNull { names[it].size.height + values[it].size.height } ?: 0) + 8.dp.toPx()
    val base = f.high - f.land.deep.toPx()
    val whole = min(base - head, (f.high + f.land.below.toPx()) * 0.55f).coerceAtLeast(1f)
    val half = HillSpots.half(shown.size) * by * f.wide
    val spots = HillSpots.of(shown.map { it.amount })
    return HillSet(
        shown, shown.mapIndexed { i, h -> Peak(h.key.hashCode(), whole * spots[i].high, half, whole, listOf(Stretch(1f, inks[h.key] ?: h.color ?: f.rest, arts[h.key])), f.deep, f.deep, SNOW) },
        FloatArray(shown.size) { i -> f.wide * (from + spots[i].middle * by).let { if (f.rtl) 1f - it else it } },
        names, values, shown.map { StatsInks.words(inks[it.key] ?: it.color ?: f.rest, f.sky) },
        FloatArray(shown.size) { base - whole * spots[it].high - 5.dp.toPx() - values[it].size.height }, 4.dp.toPx(),
    )
}

/** Where the hills begin, before the picture's edge on two screens. */
private fun hillsFrom(small: Boolean, all: Int): Float = if (small) 0f else if (all > 4) -0.03f else -0.115f

/** The hills of [hills], coloured by [inks]; [focus] is outlined. A tap picks one. With [paged] the ones a press can lead to are made while it rests. */
@Composable
internal fun HillsView(hills: List<Hill>, inks: Map<String, Color>, arts: Map<String, Bitmap>, focus: String?, small: Boolean, land: Land, modifier: Modifier = Modifier, still: Boolean = Motion.still, paged: Boolean = false, light: State<Color> = groundLight(land.lead), tap: (Int) -> Unit = {}) {
    val turn = remember { HillTurn() }
    val ctx = LocalContext.current
    val rtl = isRtl
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val text = Palette.Text
    val rest = StatsInks.rest
    val earth by light
    // The hills far behind take the sky's color as slowly as it does.
    val behind by animateColorAsState(land.lead, if (still) snap() else tween(420), label = "stats-behind")
    val shade = Shadow(deep, Offset.Zero, 10f)
    val name = balanced().forNames().copy(fontSize = if (small) 10.5.sp else 13.sp, lineHeight = if (small) 13.sp else 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, shadow = shade)
    val value = LocalTextStyle.current.copy(fontSize = if (small) 10.5.sp else 13.sp, lineHeight = if (small) 14.sp else 17.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, shadow = shade)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lang = Lang.revision.intValue
    val look = Themes.live
    val onTap by rememberUpdatedState(tap)
    val gone = LocalGone.current
    BoxWithConstraints(modifier) {
        val wide = constraints.maxWidth
        val high = constraints.maxHeight
        val drawn = arts.toMap()
        fun made(l: List<Hill>, i: Map<String, Color>, a: Map<String, Bitmap>, sky: Color) = StatsAhead.hills(listOf(l, i, a, sky, wide, high, small, rtl, land.deep, land.below, name, value, lang, look, density)) {
            density.hillSet(l, i, a, HillFrame(wide, high, small, rtl, land, name, value, deep, rest, sky), measurer)
        }
        val sky = skyColor(land.lead)
        val set = remember(hills, inks, drawn, sky, wide, high, small, rtl, lang, look, density, name, value) { made(hills, inks, drawn, sky) }
        turn.to(set, still)
        turn.lit = focus
        LaunchedEffect(turn.count) {
            if (turn.t >= 1f) return@LaunchedEffect
            animate(turn.t, 1f, animationSpec = tween(420, easing = LinearEasing)) { v, _ -> turn.t = v }
            turn.rest()
        }
        LaunchedEffect(turn.dress) { turn.dress?.run() }
        LaunchedEffect(set) {
            if (still) return@LaunchedEffect
            delay(460)
            Peaks.make(set.peaks, density)
            Peaks.whole++
        }
        LaunchedEffect(set) {
            if (still) return@LaunchedEffect
            Peaks.make(set.peaks, density, Peaks.MOVING)
            val near = set.peaks.toHashSet()
            if (paged) StatsAhead.pages { v, _ ->
                val (i, a) = dressed(ctx, v)
                val l = made(v.hills, i, a, skyColor(leadOf(v, i), look.dark)).peaks
                near += l
                // One that is also on the page in view stays whole.
                Peaks.make(l.filter { it !in set.peaks }, density, Peaks.MOVING, exact = true)
            } else delay(520)
            Peaks.keep(near)
        }
        val say = remember(set) { set.hills.joinToString { it.name + " " + it.value } }
        val paints = remember { LandPaints() }
        Canvas(
            Modifier.fillMaxSize().testTag("stats-hills").semantics { contentDescription = say }.pointerInput(set) {
                detectTapGestures { p -> set.middles.indices.minByOrNull { kotlin.math.abs(set.middles[it] - p.x) }?.let { onTap(hills.indexOf(set.hills[it])) } }
            },
        ) {
            Peaks.whole
            val base = size.height - land.deep.toPx()
            val k = turn.along()
            // For a list they go down into the ground, their words first.
            val away = gone()
            val up = 1f - FastOutSlowInEasing.transform((away / 0.8f).coerceAtMost(1f))
            val said = (1f - away / 0.3f).coerceAtLeast(0f)
            fun line(clear: HillSet, a: Float) = clipPath(clear.room, ClipOp.Difference) { drawPath(paints.body, text, alpha = 0.95f * a, style = Stroke(2.2.dp.toPx())) }
            /** [said]: its own words are still there. */
            fun draw(s: HillSet, by: Float, lit: String?, said: Boolean) {
                for (i in s.order) {
                    val p = s.peaks[i]
                    val tall = p.high * by
                    if (tall < 1f) continue
                    // It comes out of the ground softly: its snow and its outline in a few dots would be a white line there.
                    val soft = (tall / 24.dp.toPx()).coerceAtMost(1f)
                    peak(paints, p, s.middles[i], base, tall, p.half, soft)
                    if (s.hills[i].key != lit) continue
                    paints.body.reset(); paints.body.crag(s.middles[i], base, tall, p.half, 10.dp.toPx(), p.seed)
                    // The line leaves room for the words.
                    if (said && s !== set) clipPath(s.room, ClipOp.Difference) { line(set, soft * soft) } else line(set, soft * soft)
                }
            }
            fun words(s: HillSet, a: Float) {
                if (a > 0f) for (i in s.middles.indices) {
                    val n = s.names[i]; val v = s.values[i]
                    fading(n, text, Offset(s.middles[i] - n.size.width / 2f, s.tops[i] - n.size.height), a)
                    fading(v, s.inks[i], Offset(s.middles[i] - v.size.width / 2f, s.tops[i]), a)
                }
            }
            farHills(land, base, behind, deep, paints.body, rtl, 0.62f, turn.few())
            if (k < 1f) for (i in turn.out.indices) turn.out[i].let { draw(it.set, it.from * (1f - k) * up, it.lit, turn.said(it) > 0f) }
            val come = turn.dress?.come ?: 1f
            val plain = turn.plain
            if (come < 1f && plain != null) {
                draw(plain, turn.high() * up, null, false)
                // The outer ones reach past the picture's sides.
                drawContext.canvas.saveLayer(Rect(Offset.Zero, size).inflate(size.width), Paint().apply { alpha = come })
                draw(set, turn.high() * up, focus, true)
                drawContext.canvas.restore()
            } else draw(set, turn.high() * up, focus, true)
            ground(land, base, earth, deep, paints.other, rtl)
            for (i in set.middles.indices) if (set.hills[i].key == focus) lamp(set.middles[i], HillSpots.half(set.hills.size) * size.width * 0.9f, base, text, k * up)
            for (i in turn.out.indices) turn.out[i].let { words(it.set, turn.said(it) * said) }
            words(set, turn.said() * said)
        }
    }
}
