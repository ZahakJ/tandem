package io.github.zahakj.tandem.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.data.Store
import kotlin.math.abs

/*
 * The parts of an edit screen (L1 / R1) as one strip: the part that goes and the one that comes are side by side on it and
 * move by one number, so they can't drift apart, lie over each other or leap, however quickly it is pressed.
 */

/** One panel on the strip, [at] its place: what it shows, which stays its own while it leaves. */
private class Pane<T>(val at: Int, val key: Any?, value: T, /** It was there from the start, so its rows make their entrance. */ val first: Boolean) {
    var value by mutableStateOf(value)
}

/** True in a panel that came by a press: it comes whole, its rows and its highlight make no entrance of their own. */
internal val LocalComesWhole = staticCompositionLocalOf { false }

/** True while the panel around it is on its way out: the highlight doesn't go into it. Read it as focus moves, not while composing. */
internal val LocalPaneLeaving = staticCompositionLocalOf<() -> Boolean> { { false } }

/** How far each panel of a strip was scrolled, by its key, for as long as the screen is open. */
private class PaneScrolls(val key: Any?, val all: HashMap<Any?, Pair<Int, Int>>)
private val LocalPaneScrolls = staticCompositionLocalOf<PaneScrolls?> { null }

/** The way from one part to the next: on at the end is the first again, and comes from the same side as any other. */
internal fun glideWay(from: Int, to: Int, count: Int): Int {
    val by = if (to >= from) 1 else -1
    return if (count > 2 && abs(to - from) == count - 1) -by else by
}

/**
 * Shows [target], and glides to it when its [contentKey] changes, from the side [way] says (1: the end side). The one that
 * leaves keeps showing what it was last given.
 */
@Composable
internal fun <T> PaneGlide(target: T, contentKey: (T) -> Any?, way: (from: T, to: T) -> Int, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val k = contentKey(target)
    val panes = remember { mutableStateListOf<Pane<T>>() }
    var now by remember { mutableStateOf<Pane<T>?>(null) }
    val scrolls = remember { HashMap<Any?, Pair<Int, Int>>() }
    val here = now
    val shown = if (here != null && here.key == k) here.also { it.value = target } else {
        val side = if (here == null) 0 else way(here.value, target)
        // Turned round halfway, the one beside is the one that just left; anything else goes past whatever still shows.
        val beside = here?.let { h -> panes.firstOrNull { it.at == h.at + side && it.key == k } }
        beside?.also { it.value = target } ?: Pane(
            if (here == null) 0 else if (side > 0) panes.maxOf { it.at } + 1 else panes.minOf { it.at } - 1, k, target, here == null,
        ).also { panes.add(it) }
    }
    if (shown !== here) now = shown
    val at = remember { Animatable(0f) }
    val still = Motion.still
    LaunchedEffect(shown) {
        val spec = glideSpec()
        if (spec == null) at.snapTo(shown.at.toFloat()) else at.animateTo(shown.at.toFloat(), spec)
        panes.removeAll { it !== now }
    }
    // One that is quite gone is let go while the rest still moves (held down, they would all stay).
    LaunchedEffect(panes) { snapshotFlow { panes.filter { it !== now && abs(it.at - at.value) > 1.02f && !between(it.at, at.value, now?.at) } }.collect { if (it.isNotEmpty()) panes.removeAll(it) } }
    val turned = if (isRtl) -1 else 1
    val moving = panes.size > 1
    val reach = with(LocalDensity.current) { 10.dp.toPx() }
    val soft = with(LocalDensity.current) { 28.dp.toPx() }
    // While they pass: nothing beyond the strip, but for the little a highlight reaches past its panel, and no hard cut
    // where they go: the sides fade, the more so the further the strip is from resting.
    Box(if (moving) modifier.stripEdges(reach, soft) { if (still) 0f else at.value - (now?.at ?: 0) } else modifier) {
        for (p in panes.toList()) key(p.at) {
            val leaving = remember(p) { { now !== p } }
            CompositionLocalProvider(
                LocalScreenLeaving provides leaving, LocalPaneLeaving provides leaving, LocalComesWhole provides !p.first,
                LocalPaneScrolls provides remember(p) { PaneScrolls(p.key, scrolls) },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val off = p.at - at.value
                        if (still) {
                            // Nothing moves: one goes, then the other is there.
                            fadeWhole((1f - abs(off) * 2f).coerceIn(0f, 1f))
                        } else {
                            translationX = off * size.width * turned
                            fadeWhole((1f - abs(off) * 0.7f).coerceIn(0f, 1f))
                        }
                    },
                ) { content(p.value) }
            }
        }
    }
}

/** Nothing beyond a strip that moves, and its sides fading the further it is from resting ([away]). */
private fun Modifier.stripEdges(reach: Float, soft: Float, away: () -> Float): Modifier = drawWithContent {
    clipRect(-reach, -reach, size.width + reach, size.height + reach) {
        val gone = (abs(away()) * 8f).coerceAtMost(1f)
        if (gone == 0f) { this@drawWithContent.drawContent(); return@clipRect }
        val all = Rect(-reach, -reach, size.width + reach, size.height + reach)
        drawContext.canvas.saveLayer(all, Paint())
        this@drawWithContent.drawContent()
        val edge = Color.Black.copy(alpha = 1f - gone)
        val in1 = (reach + soft) / all.width
        drawRect(Brush.horizontalGradient(0f to edge, in1 to Color.Black, 1f - in1 to Color.Black, 1f to edge, startX = all.left, endX = all.right), all.topLeft, all.size, blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
    }
}

/** The panels of a [KeptGlide]: [made] are composed, and those in sight have their [places] on the strip. */
private class KeptStrip<T>(var now: T, var stamp: Any?) {
    val made = mutableStateListOf(now)
    val places = mutableStateMapOf(now to 0)

    /** Brings [to] beside the one shown, on [side]; one that is still there just comes back. */
    fun turn(to: T, side: Int) {
        val beside = places.getValue(now) + side
        if (places[to] != beside) { places.remove(to); places[to] = if (side > 0) places.values.max() + 1 else places.values.min() - 1 }
        if (to !in made) made.add(to)
        now = to
    }

    fun letGo() { made.removeAll { it !in places } }
}

/**
 * [PaneGlide] for the same few panels again and again: each stays made once it was, out of sight and not placed, so a turn
 * only moves them. The others are made one by one while nothing is pressed. All out of sight are let go when [stamp]
 * changes, what they are drawn from, or while not [keep]: they would be made again on every change, for nobody.
 */
@Composable
internal fun <T> KeptGlide(all: List<T>, target: T, stamp: Any?, keep: Boolean, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val strip = remember { KeptStrip(target, stamp) }
    if (strip.now != target) strip.turn(target, glideWay(all.indexOf(strip.now), all.indexOf(target), all.size))
    if (strip.stamp != stamp || !keep) { strip.stamp = stamp; strip.letGo() }
    val at = remember { Animatable(0f) }
    val still = Motion.still
    fun place() = strip.places[strip.now] ?: 0
    LaunchedEffect(target) {
        val to = place().toFloat()
        val spec = glideSpec()
        if (spec == null) at.snapTo(to) else at.animateTo(to, spec)
        strip.places.keys.toList().forEach { if (it != strip.now) strip.places.remove(it) }
    }
    // One that is quite gone is out of sight while the rest still moves.
    LaunchedEffect(strip) {
        snapshotFlow { strip.places.filter { (k, p) -> k != strip.now && abs(p - at.value) > 1.02f && !between(p, at.value, place()) }.keys.toList() }.collect { gone -> gone.forEach { strip.places.remove(it) } }
    }
    LaunchedEffect(target, stamp, keep) {
        if (!keep) return@LaunchedEffect
        val here = all.indexOf(target)
        for (k in all.sortedBy { abs(all.indexOf(it) - here).let { d -> minOf(d, all.size - d) } }) {
            if (k in strip.made) continue
            do kotlinx.coroutines.delay(PREPARE_MS) while (android.os.SystemClock.elapsedRealtime() - io.github.zahakj.tandem.Idle.last < PREPARE_MS)
            strip.made.add(k)
        }
    }
    val turned = if (isRtl) -1 else 1
    val reach = with(LocalDensity.current) { 10.dp.toPx() }
    val soft = with(LocalDensity.current) { 28.dp.toPx() }
    val moving = strip.places.size > 1
    Box(if (moving) modifier.stripEdges(reach, soft) { if (still) 0f else at.value - place() } else modifier) {
        for (k in strip.made.toList()) key(k) {
            Box(
                // Only the one shown is read aloud and found.
                (if (k == target) Modifier else Modifier.clearAndSetSemantics { testTag = "kept-pane" }).fillMaxSize()
                    // One on its way out takes no finger any more: a tap on it would press what has come in its place.
                    .pointerInput(k == target) { if (k != target) awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }
                    .layout { m, c ->
                    val p = m.measure(c)
                    layout(p.width, p.height) {
                        if (k in strip.places) p.placeWithLayer(0, 0) {
                            val off = (strip.places[k] ?: 0) - at.value
                            if (still) fadeWhole((1f - abs(off) * 2f).coerceIn(0f, 1f))
                            else { translationX = off * size.width * turned; fadeWhole((1f - abs(off) * 0.7f).coerceIn(0f, 1f)) }
                        }
                    }
                },
            ) { content(k) }
        }
    }
}

/** How long nothing is pressed before the next panel is made ahead. */
private const val PREPARE_MS = 350L

/** True when the strip, at [now], still has to pass [at] on its way to [end]. */
private fun between(at: Int, now: Float, end: Int?): Boolean = end != null && (at - now) * (end - now) > 0f && abs(at - now) < abs(end - now)

/** How the strip moves: on its way in the first frame, there in a quarter of a second, never past its end. Null: at once. */
internal fun glideSpec(least: Float = 0.0005f): FiniteAnimationSpec<Float>? = when {
    Motion.style == AnimationStyle.Off || !android.animation.ValueAnimator.areAnimatorsEnabled() -> null
    Store.settings.reduceMotion -> tween(200, easing = LinearEasing)
    Motion.style == AnimationStyle.Minimal -> Ahead(tween(160))
    else -> Ahead(spring(1f, 800f, least))
}

/** The usual scrolling to a highlighted row, but at once until the page is [open]. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private class OpensInPlace(pad: Float) : PaddedBringIntoView(pad) {
    var open = false
    @Suppress("DEPRECATION")
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float>
        get() = if (open) super.scrollAnimationSpec else androidx.compose.animation.core.snap()
}

/**
 * What a panel of the strip scrolls. It opens where it was left, at the highlighted row: only moves made after that
 * glide, so nothing goes up or down while the panel itself goes sideways.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.PaneScroll(content: @Composable () -> Unit) {
    val kept = LocalPaneScrolls.current
    val state = remember { ScrollState(kept?.all?.get(kept.key)?.first ?: 0) }
    DisposableEffect(state) { onDispose { kept?.all?.put(kept.key, state.value to 0) } }
    val pad = with(LocalDensity.current) { 40.dp.toPx() }
    val spec = remember(pad) { OpensInPlace(pad) }
    LaunchedEffect(spec) { kotlinx.coroutines.delay(400); spec.open = true }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        Box(Modifier.fillMaxWidth().weight(1f).fadingEdges(state).verticalScroll(state)) { content() }
    }
}

/** The place of a panel's own grid: where it was left ([PaneScroll]). */
@Composable
internal fun rememberPaneGrid(): LazyGridState {
    val kept = LocalPaneScrolls.current
    val state = remember { kept?.all?.get(kept.key).let { LazyGridState(it?.first ?: 0, it?.second ?: 0) } }
    DisposableEffect(state) { onDispose { kept?.all?.put(kept.key, state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset) } }
    return state
}

/**
 * The names of the parts between L1 and R1, the one shown on a soft pane of its color. The pane glides to the next name
 * with the parts themselves.
 */
@Composable
internal fun <T> GlideTabs(parts: List<T>, shown: T, label: (T) -> String, color: (T) -> Color, side: Dp, onPick: (T) -> Unit) {
    val spans = remember { mutableStateMapOf<Any?, Pair<Float, Float>>() }
    val start = remember { Animatable(0f) }
    val wide = remember { Animatable(0f) }
    val span = spans[shown]
    LaunchedEffect(shown, span) {
        val (x, w) = span ?: return@LaunchedEffect
        val spec = glideSpec(0.5f).takeIf { wide.value > 0f && !Motion.still }
        if (spec == null) { start.snapTo(x); wide.snapTo(w) } else { launch { start.animateTo(x, spec) }; wide.animateTo(w, spec) }
    }
    val fill = animateColorAsState(color(shown).copy(alpha = 0.32f), Motion.fade(160), label = "tab")
    Row(
        Modifier.background(Palette.CardHigh, BarShape).padding(3.dp).drawBehind {
            if (wide.value > 0f) translate(start.value) { drawOutline(ButtonShape.createOutline(Size(wide.value, size.height), layoutDirection, this), fill.value) }
        },
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        for (p in parts) {
            val ink by animateColorAsState(if (p == shown) Palette.Text else Palette.Muted, Motion.fade(160), label = "tab-ink")
            Box(
                Modifier.onPlaced { spans[p] = it.positionInParent().x to it.size.width.toFloat() }.clip(ButtonShape)
                    .swallowTaps { onPick(p) }.padding(horizontal = side, vertical = 4.dp),
            ) {
                // All in one size: where they are too wide together, the header makes the whole line smaller.
                Text(label(p), style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, softWrap = false)
            }
        }
    }
}
