package io.github.zahakj.tandem.ui.setup

import android.animation.ValueAnimator
import android.content.Context
import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.Ambient
import io.github.zahakj.tandem.ui.Glyph
import io.github.zahakj.tandem.ui.GlyphIcon
import io.github.zahakj.tandem.ui.InterceptButtons
import io.github.zahakj.tandem.ui.Music
import io.github.zahakj.tandem.ui.Pip
import io.github.zahakj.tandem.ui.Prompts
import io.github.zahakj.tandem.ui.ScreenRoles
import io.github.zahakj.tandem.ui.ScreenSlot
import io.github.zahakj.tandem.ui.Sounds
import io.github.zahakj.tandem.ui.StartFlow
import io.github.zahakj.tandem.ui.TandemTheme
import io.github.zahakj.tandem.ui.isRtl
import io.github.zahakj.tandem.ui.rememberAmbient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min

/**
 * The first thing a new Tandem shows: a point of light that crosses the hinge, opens the night and becomes the name
 * ([Spark] has its course, [LightPainter] draws it). Then "Press A", and one line to change the language.
 *
 * Both screens draw from the one [clock], so neither is ever ahead. It starts only once both have drawn (black, the
 * light's shader made ready), and goes by time ([LightClock]). The first question is put together and drawn once under
 * that black too, then stands undrawn; until the light has settled nothing else is composed under it, and nothing on it
 * moves until that is done ([calm]). Any button or touch hurries it to its end. With motion turned off it is settled at once.
 */
object Opening {
    enum class Phase { Off, Waiting, Running, Settled, Leaving }

    var phase by mutableStateOf(Phase.Off)
        private set

    /** How far the light has come, in milliseconds. Read it where it is drawn. */
    internal val clock = mutableFloatStateOf(0f)

    /** How long the stars have been on their way, in seconds. Read it where it is drawn. */
    internal val sky = mutableDoubleStateOf(0.0)

    /** They are; with motion turned off they stand. */
    internal var drifts by mutableStateOf(false)
        private set

    /** How far its words have gone (0 to 1): they leave as A is pressed, before anything else can be read in their place. */
    internal var gone = Animatable(0f)
        private set

    /** The opening lies over both screens. */
    val on: Boolean get() = phase != Phase.Off

    /** Nothing under it can show, or needs to be there yet. */
    val alone: Boolean get() = phase == Phase.Waiting || phase == Phase.Running

    /** How much is composed under it once the light has settled: the wallpaper under the question, the other screen's, then the pages (the home is drawn a step after it is composed), the details' in [part]s, a few frames apart, so no frame has much to do. */
    private var depth by mutableIntStateOf(ALL)
    fun wall(slot: ScreenSlot): Boolean = depth >= if (slot == ScreenSlot.Bottom || ScreenRoles.oneScreen) 1 else 2
    fun page(slot: ScreenSlot): Boolean = depth >= if (slot == ScreenSlot.Top) 3 else 5
    fun paints(slot: ScreenSlot): Boolean = depth >= if (slot == ScreenSlot.Top) 4 else 5
    fun part(n: Int): Boolean = depth >= 5 + n
    private const val ALL = 9
    /** The question's own layer is there: before the light, under black. The home's, with what stands over it, comes with its wallpaper. */
    private var question by mutableStateOf(false)
    fun asks(slot: ScreenSlot): Boolean = wall(slot) || question && (ScreenRoles.oneScreen || (slot == ScreenSlot.Bottom) != ScreenRoles.libraryOnBottom)
    /** It isn't drawn while the light runs. */
    internal val veiled: Boolean get() = phase == Phase.Running
    /** As far as the first question and the home beside it: the details lie under the question. */
    private val seen: Int get() = if (ScreenRoles.libraryOnBottom) 5 else 4

    /** The night lets what is under it through. After an A before all was there, only once what can be seen has been drawn. */
    internal var lifting by mutableStateOf(false)
        private set
    /** Pressed before all was there. */
    internal var early = false
        private set
    /** How many are being drawn once, unseen, before the night lifts. */
    private var drawing by mutableIntStateOf(0)

    /** The home is there under it, so what moves now has every frame to itself. */
    internal var calm by mutableStateOf(false)
        private set

    private val drawn = mutableStateListOf(false, false)
    private var speed = 1f
    private var after: () -> Unit = {}
    private var ahead: () -> Unit = {}

    /** Nothing moves: Tandem's own setting, or Android's Remove animations. */
    internal val still: Boolean get() = Store.settings.reduceMotion || !ValueAnimator.areAnimatorsEnabled()

    /**
     * Before the first frame of a new Tandem. [then] runs as A is pressed; [ready] before that, once nothing moves, if
     * it wasn't pressed sooner: what comes next is put together under the opening, and the press has only to uncover it.
     */
    fun begin(ctx: Context, ready: () -> Unit = {}, then: () -> Unit = {}) {
        if (on) return
        after = then
        ahead = ready
        clock.floatValue = 0f
        sky.doubleValue = 0.0
        moved = 0L
        drifts = !still
        speed = 1f
        depth = 0
        held = false
        gone = Animatable(0f)
        calm = false
        lifting = false
        early = false
        // [drawing] is left alone: what is still being drawn from the time before counts itself off, and below none the night would never lift.
        question = false
        homeThere = false
        later = {}
        drawn[0] = false; drawn[1] = false
        phase = Phase.Waiting
        Music.hushed = true
        if (!still) SetupSound.prepare(ctx)
    }

    /** Held for a still picture: nothing is made ready for motion. */
    internal var held = false
        private set

    /** Stands still at [t], the stars after [stars] seconds, for pictures of it. */
    internal fun hold(t: Float, stars: Double = 0.0) { held = true; sky.doubleValue = stars; drifts = stars > 0; clock.floatValue = t; depth = ALL; phase = if (t < Spark.END) Phase.Running else Phase.Settled }

    /** Off at once, whatever it was doing (the pictures' door, to begin it anew). */
    internal fun off() { phase = Phase.Off; depth = ALL }

    private val READY = floatArrayOf(450f, 640f, 970f, 1020f, 1095f, 1200f, 1350f, 1700f, 2000f)

    internal fun shown(slot: ScreenSlot) { drawn[slot.ordinal] = true }

    private val ready: Boolean get() = drawn[ScreenSlot.Top.ordinal] && (drawn[ScreenSlot.Bottom.ordinal] || ScreenRoles.oneScreen)

    /** Runs the light, on the top screen's frames. */
    internal suspend fun run() {
        if (held) return
        if (phase == Phase.Waiting) {
            // The other screen comes up a moment after this one; without it (an app has it) the light runs here alone.
            withTimeoutOrNull(1500) { snapshotFlow { ready }.first { it } }
            if (still) { drifts = false; clock.floatValue = Spark.END; phase = Phase.Settled; depth = ALL; return }
            // Everything the light is made of is drawn once under black, so none of it is made ready on the way.
            for (t in READY) { clock.floatValue = t; withFrameNanos { } }
            clock.floatValue = 0f
            // The question as well: its first drawing is the longest there is, and A asks for it.
            put()
            question = true
            repeat(3) { withFrameNanos { } }
            withTimeoutOrNull(1000) { snapshotFlow { drawing }.first { it == 0 } }
            withFrameNanos { }
            phase = Phase.Running
            SetupSound.play { clock.floatValue }
        }
        val time = LightClock()
        while (phase == Phase.Running) {
            withFrameNanos { now -> clock.floatValue = time.at(now, speed) }
            if (clock.floatValue >= Spark.END) phase = Phase.Settled
        }
        if (phase == Phase.Settled) { put(); later.also { later = {} }() }
        while (phase == Phase.Settled && depth < ALL) if (stands(2)) deeper { phase == Phase.Settled }
        if (phase == Phase.Settled && stands(16)) { calm = true; return }
        if (phase != Phase.Leaving || lifting) return
        // Pressed sooner: the words have every frame while they leave. Then what will be seen is put together under
        // the night, which stands still meanwhile, and only then does it lift.
        wordsGone()
        while (on && depth < seen) { withFrameNanos { }; deeper { on } }
        repeat(2) { withFrameNanos { } }
        snapshotFlow { drawing }.first { it == 0 }
        lifting = true
    }

    /**
     * The stars go from when the light begins until the opening is gone, whatever else happens in it. Every frame while
     * the light runs, then thirty times a second: they move a sixth of a pixel in that. A screen that is off gives no
     * frames, and they go on from where they stood.
     */
    internal suspend fun drift() {
        if (held || !drifts) return
        snapshotFlow { phase }.first { it != Phase.Waiting }
        flow { on }
    }

    /** The same sky stands behind the setup's shelf: they go on there, for as long as it is shown. */
    internal suspend fun driftOn() {
        snapshotFlow { on }.first { !it }
        flow { !on }
    }

    /** The frame they last moved in. */
    private var moved = 0L

    private suspend fun flow(goesOn: () -> Boolean) {
        // Endless, so a test that waits for everything to rest need not wait for this.
        var last = withInfiniteAnimationFrameNanos { it }
        while (goesOn() && !still) {
            if (!alone) {
                val rest = (last + 1_000_000_000L / 30 - 5_000_000L - System.nanoTime()) / 1_000_000L
                if (rest > 0) delay(rest)
            }
            val now = withInfiniteAnimationFrameNanos { it }
            // Two of these at once, while one shelf goes and the next comes, are no faster than one.
            sky.doubleValue += (now - maxOf(last, moved)).coerceIn(0L, 100_000_000L) / 1e9
            last = now
            moved = maxOf(moved, now)
        }
    }

    /** One piece more. The home is drawn once it really is composed, never in that same frame. */
    private suspend fun deeper(goesOn: () -> Boolean) {
        depth++
        if (depth == 3) for (i in 0 until 30) if (!homeThere && goesOn()) withFrameNanos { }
    }

    private var homeThere = false
    internal fun homeComposed() { homeThere = true }

    /** The first question. Once: an activity made anew runs this again while the opening stands. */
    private fun put() { val it = ahead; ahead = {}; it() }

    /** Does [it] now, or when the light has settled: nothing else has a frame of its. */
    internal fun afterLight(it: () -> Unit) { if (alone) { val had = later; later = { had(); it() } } else it() }
    private var later: () -> Unit = {}

    /** Lets [frames] go by; false as soon as A is pressed. */
    private suspend fun stands(frames: Int): Boolean {
        repeat(frames) { if (phase != Phase.Settled) return false; withFrameNanos { } }
        return phase == Phase.Settled
    }

    private suspend fun wordsGone() { snapshotFlow { gone.value >= 1f || !on }.first { it } }

    /** After an early A: the details under the question, a part at a time, once the question has come in; at once when the setup is closed. */
    internal suspend fun rest() {
        if (on || depth >= ALL) return
        withTimeoutOrNull(700) { snapshotFlow { Setup.open }.first { !it } }
        while (depth < ALL) if (Setup.open) { repeat(4) { withFrameNanos { } }; depth++ } else depth = ALL
    }

    /** Straight to the end, quickly rather than with a cut. */
    fun hurry() { speed = maxOf(9f, (Spark.END - clock.floatValue) / 80f) }

    /** A: on to the setup. */
    fun go() {
        if (phase != Phase.Settled) { hurry(); return }
        Sounds.confirm()
        SetupSound.leave()
        after()
        early = !calm && !held && !still
        lifting = !early
        phase = Phase.Leaving
    }

    internal fun end() {
        if (phase != Phase.Leaving) return
        phase = Phase.Off
        Music.hushed = false
    }

    /**
     * Comes back once the opening lets what is under it be seen; at once without one. Until then what comes in by
     * [shown] is drawn there a piece more every few frames, so the graphics have all they need when it does. A press ends
     * that in its own frame: nobody may see it stand there and go again.
     */
    internal suspend fun uncovers(shown: Animatable<Float, *>, afterLight: Boolean = false, there: suspend () -> Unit = {}) {
        if (!on || lifting) return
        if (afterLight) lightOver()
        var whole = false
        if (phase == Phase.Waiting) { drawnOnce(shown, 4); whole = true }
        else for (at in floatArrayOf(0.12f, 0.24f, 0.36f, 0.48f, 0.6f, 0.75f, 1f)) for (frame in 0..2) if (on && phase != Phase.Leaving) { if (frame == 0) shown.snapTo(at); withFrameNanos { }; whole = at == 1f }
        shown.snapTo(0f)
        if (phase == Phase.Leaving && !lifting && !whole) {
            // Cut short: drawn whole once behind the night, when the words have gone.
            drawnOnce(shown, 2) { wordsGone(); there() }
        }
        snapshotFlow { !on || lifting }.first { it }
        if (!early) delay(90)
    }

    /** Comes back when the light has settled; at once without one. */
    internal suspend fun lightOver() { snapshotFlow { alone }.first { !it } }

    /** Whole for [frames], where nobody sees it; the light, or the night's lifting, waits for that. */
    private suspend fun drawnOnce(shown: Animatable<Float, *>, frames: Int, first: suspend () -> Unit = {}) {
        drawing++
        try { first(); shown.snapTo(1f); repeat(frames) { withFrameNanos { } }; shown.snapTo(0f) } finally { drawing-- }
    }

    /** The language shown now, as one of [Lang.listed]. */
    internal val language: Int
        get() {
            Lang.revision.intValue
            val now = Lang.locale
            return Lang.listed.indexOfFirst { it.tag == Lang.chosen }.takeIf { it >= 0 }
                ?: Lang.listed.indexOfFirst { java.util.Locale.forLanguageTag(it.tag).language == now.language }.coerceAtLeast(0)
        }

    /** The next language ([by] 1) or the one before (-1), round and round; everything on screen follows at once. */
    fun turn(by: Int) {
        if (phase != Phase.Settled) return
        val n = Lang.listed.size
        Sounds.move()
        Lang.choose(Lang.listed[((language + by) % n + n) % n].tag)
    }

    /** Every key while the opening is up. The arrows point at the language beside, so they swap in a right-to-left one. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (!on) return false
        if (!down) return true
        if (phase != Phase.Settled) { if (repeat == 0) hurry(); return true }
        val next = if (Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE ->
                if (repeat == 0) go()
            KeyEvent.KEYCODE_DPAD_RIGHT -> turn(next)
            KeyEvent.KEYCODE_DPAD_LEFT -> turn(-next)
        }
        return true
    }
}

private val Ink = Color(0xFFF6F3FF)
/** Black to the eye. Fully opaque, what is drawn under it is thrown away unseen, and nothing would be made ready. */
private val ALMOST = Color(0xFE000000)
private val Quiet = Color(0xFFAEA9C9)

/** What an early A left to put together under the setup. */
@Composable
internal fun OpeningRest() { if (!Opening.on) LaunchedEffect(Unit) { Opening.rest() } }

/** The opening's layer on [slot]'s screen, over everything else there. Composed only while it is up. */
@Composable
internal fun OpeningStage(slot: ScreenSlot, one: Boolean = ScreenRoles.oneScreen) {
    if (!Opening.on) return
    if (slot == ScreenSlot.Top) {
        InterceptButtons(true, front = true) { b ->
            if (b == io.github.zahakj.tandem.Button.Start) Opening.go() else Opening.hurry()
            true
        }
        LaunchedEffect(Unit) { StartFlow.ready(); Opening.run() }
        LaunchedEffect(Unit) { Opening.drift() }
    }
    // The very first frame is black and nothing else: Android shows Tandem sooner, and the light is composed behind it.
    var here by remember { mutableStateOf(false) }
    LaunchedEffect(slot) { withFrameNanos { }; here = true }
    if (!here) { Box(Modifier.fillMaxSize().background(Color.Black)); return }
    val away = remember { Animatable(0f) }
    LaunchedEffect(Opening.phase) {
        if (Opening.phase != Opening.Phase.Leaving) return@LaunchedEffect
        if (Opening.still) delay(1) else {
            // The words first, at once; the setup is put together under the night meanwhile, and then the night lets it through.
            if (slot == ScreenSlot.Top) launch { Opening.gone.animateTo(1f, tween(170, easing = LinearOutSlowInEasing)) }
            // Never longer than a second and a half, whatever keeps it.
            if (Opening.early) withTimeoutOrNull(1500) { snapshotFlow { Opening.lifting }.first { it } }
            away.animateTo(1f, tween(360, if (Opening.early) 0 else 130, FastOutSlowInEasing))
        }
        if (slot == ScreenSlot.Top) Opening.end()
    }
    // Bare: a ground of its own would stay under what fades, and hide the setup until the last frame.
    TandemTheme(bare = true) {
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = 1f - away.value }
                .drawWithContent { drawContent(); if (Opening.phase == Opening.Phase.Waiting) drawRect(ALMOST) }
                .pointerInput(Unit) { detectTapGestures { Opening.go() } },
        ) {
            val density = LocalDensity.current
            val w = with(density) { maxWidth.toPx() }
            val h = with(density) { maxHeight.toPx() }
            // A design unit: a 1080th of the height, less where the screen is narrow.
            val u = min(h / 1080f, w / (if (one) 1240f else 1180f))
            val place = remember(slot, one, h) {
                when {
                    one -> LightPlace(h * 0.62f, 0.7f, 1.25f)
                    slot == ScreenSlot.Top -> LightPlace(h, 1f, 1f)
                    else -> LightPlace(0f, 1f, 1f)
                }
            }
            Light(slot, w.toInt(), h.toInt(), place, remember(slot, one, h) { if (one) SparkPlace.one(h, place.hinge) else if (slot == ScreenSlot.Top) SparkPlace.upper(h) else SparkPlace.lower(h) })
            if (slot == ScreenSlot.Top) OpeningName(u, with(density) { place.hinge.toDp() }, (if (one) 170f else 176f) * u) { Opening.gone.value }
            if (one) {
                val under = h - place.hinge
                Box(Modifier.offset(y = with(density) { place.hinge.toDp() }).fillMaxWidth().height(with(density) { under.toDp() })) {
                    PressA(0.8f * u, Modifier.align(Alignment.TopCenter).padding(top = with(density) { (under * 0.17f).toDp() }))
                    LanguageLine(0.86f * u, Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (under * 0.09f).toDp() }))
                }
            } else if (slot == ScreenSlot.Bottom) {
                PressA(u, Modifier.align(Alignment.TopCenter).offset(y = with(density) { (h / 2 - 145f * u).toDp() }))
                LanguageLine(u, Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (92f * u).toDp() }))
            }
        }
    }
}

@Composable
private fun Light(slot: ScreenSlot, w: Int, h: Int, place: LightPlace, spark: SparkPlace) {
    val painter = remember { LightPainter.make() }
    LaunchedEffect(slot, w, h, place) {
        if (!Opening.still && !Opening.held) painter.prepare(w, h, place)
        repeat(2) { withFrameNanos { } }
        Opening.shown(slot)
    }
    // Settled, the light keeps its picture: what moves above it doesn't draw it again.
    val resting = !Opening.alone
    // The stars that move lie over it then, and only they are drawn.
    val apart = resting && Opening.drifts
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = if (resting) CompositingStrategy.Offscreen else CompositingStrategy.Auto }) {
        with(painter) { light(Opening.clock.floatValue, place, if (apart) 0.0 else Opening.sky.doubleValue, stars = !apart) }
        spark(Opening.clock.floatValue, spark)
    }
    // Under black once as well, so the first of them come without a wait.
    if (apart || Opening.drifts && Opening.phase == Opening.Phase.Waiting) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        with(painter) { stars(place, Opening.sky.doubleValue) }
    }
}

/** Tandem's mark and name in the middle of the part above the hinge, opened out of the line the point has become, at [clock]'s moment. */
@Composable
internal fun OpeningName(u: Float, room: Dp, size: Float, clock: () -> Float = { Opening.clock.floatValue }, away: () -> Float) {
    val density = LocalDensity.current
    val line = @Composable { glow: Boolean ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(with(density) { (size * 0.2f).toDp() })) {
            Box(Modifier.size(with(density) { (size * 0.72f).toDp() })) { if (!glow) Pip(with(density) { (size * 0.72f).toDp() }, bounce = false, alive = false) }
            Text(
                "Tandem", // tx-ok: the app's name
                style = TextStyle(
                    fontFamily = io.github.zahakj.tandem.ui.Nunito, fontWeight = FontWeight.Black, fontSize = with(density) { size.toSp() }, color = Color.White,
                    shadow = if (glow) Shadow(Color(0xFFD9D0FF), Offset.Zero, size * 0.24f) else null,
                ),
                maxLines = 1, softWrap = false,
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(room), contentAlignment = Alignment.Center) {
        // The name runs left to right in every language.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Box(
                Modifier
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        val a = away()
                        alpha = 1f - a
                        translationY = -a * 40f * u
                        val s = 1f + 0.03f * a
                        scaleX = s; scaleY = s
                    }
                    .drawWithContent {
                        opened(clock(), size)
                    },
                contentAlignment = Alignment.Center,
            ) {
                val halo = with(density) { (size * 0.5f).toDp() }
                Box(Modifier.graphicsLayer { alpha = Spark.glow(clock()); compositingStrategy = CompositingStrategy.Offscreen }.padding(halo)) { line(true) }
                line(false)
            }
        }
    }
}

/** The point has become a line; it parts, up and down at once, and the name is between its halves. [size]: the letters'. */
private fun ContentDrawScope.opened(t: Float, size: Float) {
    val open = Spark.name(t)
    val c = this.size.height / 2
    // From the middle of the letters to just past them.
    val reach = size * 0.46f * open
    if (open >= 1f) drawContent() else if (open > 0f) {
        val soft = size * 0.1f * open
        clipRect(top = c - reach - soft, bottom = c + reach + soft) {
            this@opened.drawContent()
            val part = soft / (reach + soft)
            drawRect(
                Brush.verticalGradient(0f to Color.Transparent, part to Color.Black, 1f - part to Color.Black, 1f to Color.Transparent, startY = c - reach - soft, endY = c + reach + soft),
                Offset(0f, c - reach - soft), Size(this.size.width, 2 * (reach + soft)), blendMode = BlendMode.DstIn,
            )
        }
    }
    val light = Spark.lineLight(t)
    if (light <= 0f) return
    val half = (this.size.width / 2 - size * 0.5f) * 1.06f * Spark.line(t)
    if (half < 1f) return
    val x = this.size.width / 2
    fun line(y: Float, high: Float, a: Float) = drawRect(
        Brush.horizontalGradient(0f to Color.Transparent, 0.3f to Color(0xFFD9D0FF), 0.5f to Color.White, 0.7f to Color(0xFFCFE6FF), 1f to Color.Transparent, startX = x - half, endX = x + half),
        Offset(x - half, y - high / 2), Size(half * 2, high), alpha = a * light, blendMode = BlendMode.Screen,
    )
    fun lit(y: Float) { line(y, size * 0.028f, 1f); line(y, size * 0.09f, 0.35f); line(y, size * 0.22f, 0.12f) }
    if (open <= 0f) lit(c) else { lit(c - reach); lit(c + reach) }
}

private fun asked(): Float = Spark.ask(Opening.clock.floatValue) * (1 - Opening.gone.value)

/** "Press" and the button that starts, as the player's controller names it. */
@Composable
private fun PressA(u: Float, modifier: Modifier) {
    val density = LocalDensity.current
    // The sentence around the button: before it, after it, or both, as the language has it.
    val words = Tx.s(R.string.start_press, "\u0001").split('\u0001').map { it.trim() }
    val before = words.getOrElse(0) { "" }
    val after = words.getOrElse(1) { "" }
    val p = Prompts.of("A")
    val mint = Color(0xFF8EECC8)
    val said = Tx.s(R.string.start_press, p.glyph)
    val size = (if (before.length + after.length > 9) 100f else 128f) * u
    val style = TextStyle(
        fontFamily = io.github.zahakj.tandem.ui.Nunito, fontWeight = FontWeight.Black, fontSize = with(density) { size.toSp() }, color = Ink,
        localeList = MaterialTheme.typography.titleLarge.localeList,
    )
    val alive = rememberAmbient(Opening.calm && Opening.phase == Opening.Phase.Settled && !Opening.still, livelyOnly = true)
    // It begins to breathe from how it stood.
    val breath = animateFloatAsState(if (alive) 1f else 0f, tween(900), label = "breath")
    Row(
        modifier
            // Alpha on each part: as one picture the glow would be cut off square while it fades in.
            .graphicsLayer { val a = asked(); alpha = a; compositingStrategy = CompositingStrategy.ModulateAlpha; translationY = (1f - a) * 12f * u }
            .semantics(mergeDescendants = true) { contentDescription = said; role = Role.Button; onClick { Opening.go(); true } },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(with(density) { (36f * u).toDp() }),
    ) {
        if (before.isNotEmpty()) Text(before, style = style, maxLines = 1, softWrap = false)
        val disc = with(density) { (150f * u).toDp() }
        Box(Modifier.height(disc).then(if (p.glyph.length > 1) Modifier else Modifier.width(disc)), contentAlignment = Alignment.Center) {
            val badge = p.color ?: mint
            Box(
                Modifier.matchParentSize().drawBehind {
                    val r = this.size.minDimension / 2
                    val a = if (breath.value > 0f) 0.9f + breath.value * (0.3f * Ambient.pingPong(1900, lively = true) - 0.2f) else 0.9f
                    drawCircle(Brush.radialGradient(0f to badge.copy(alpha = 0.42f), 0.45f to badge.copy(alpha = 0.34f), 0.7f to badge.copy(alpha = 0.1f), 1f to Color.Transparent, center = center, radius = r * 2.3f), r * 2.3f, alpha = a)
                    drawCircle(badge.copy(alpha = 0.2f), r + 14f * u, alpha = a)
                },
            )
            Box(
                Modifier.height(disc).then(if (p.glyph.length > 1) Modifier.clip(RoundedCornerShape(50)).background(badge).padding(horizontal = disc * 0.3f) else Modifier.width(disc).clip(RoundedCornerShape(50)).background(badge)),
                contentAlignment = Alignment.Center,
            ) {
                Text(p.glyph, style = style.copy(fontSize = with(density) { (84f * u).toSp() }, color = p.onColor ?: Color(0xFF13121C)), maxLines = 1, softWrap = false)
            }
        }
        if (after.isNotEmpty()) Text(after, style = style, maxLines = 1, softWrap = false)
    }
}

/** The language, in itself, between two arrows, and a dot for each there is. A tap on either half goes that way. */
@Composable
private fun LanguageLine(u: Float, modifier: Modifier) {
    val density = LocalDensity.current
    fun d(px: Float) = with(density) { (px * u).toDp() }
    val at = Opening.language
    val rtl = isRtl
    val label = Tx.s(R.string.look_welcome_language) + ": " + Lang.listed[at].name
    Column(
        modifier
            .graphicsLayer { alpha = asked() }
            .semantics(mergeDescendants = true) { contentDescription = label; onClick { Opening.turn(1); true } }
            .pointerInput(rtl) {
                detectTapGestures { p ->
                    if (Opening.phase != Opening.Phase.Settled) Opening.hurry()
                    else Opening.turn(if ((p.x > size.width / 2) != rtl) 1 else -1)
                }
            }
            .padding(horizontal = d(40f), vertical = d(24f)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d(22f)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(26f))) {
            val arrow = Modifier.size(d(38f))
            // The glyph mirrors itself with the language (GlyphIcon), so the first is turned round.
            GlyphIcon(Glyph.Chevron, Quiet, arrow.graphicsLayer { rotationZ = 180f })
            Row(Modifier.width(d(350f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d(18f), Alignment.CenterHorizontally)) {
                GlyphIcon(Glyph.Globe, Quiet, Modifier.size(d(46f)))
                AnimatedContent(
                    at, label = "language",
                    transitionSpec = {
                        val n = Lang.listed.size
                        val on = if ((targetState - initialState + n) % n <= n / 2) 1 else -1
                        val way = if (rtl) -on else on
                        (slideInHorizontally(tween(200)) { it / 4 * way } + fadeIn(tween(160))) togetherWith (slideOutHorizontally(tween(160)) { -it / 4 * way } + fadeOut(tween(90)))
                    },
                ) { i ->
                    Text(
                        Lang.listed[i].name.substringBefore(" ("),
                        style = TextStyle(
                            fontFamily = io.github.zahakj.tandem.ui.Nunito, fontWeight = FontWeight.ExtraBold, fontSize = with(density) { (52f * u).toSp() }, color = Ink,
                            localeList = androidx.compose.ui.text.intl.LocaleList(Lang.listed[i].tag), textAlign = TextAlign.Center,
                        ),
                        maxLines = 1, softWrap = false,
                    )
                }
            }
            GlyphIcon(Glyph.Chevron, Quiet, arrow)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(d(12f))) {
            for (i in Lang.listed.indices) {
                val on by animateFloatAsState(if (i == at) 1f else 0f, tween(180), label = "language-dot")
                Box(
                    Modifier.size(width = d(30f), height = d(12f)).drawBehind {
                        val wide = this.size.height + (this.size.width - this.size.height) * on
                        drawRoundRect(
                            Color.White.copy(alpha = 0.28f + 0.72f * on), Offset((this.size.width - wide) / 2, 0f),
                            androidx.compose.ui.geometry.Size(wide, this.size.height), androidx.compose.ui.geometry.CornerRadius(this.size.height / 2),
                        )
                    },
                )
            }
        }
    }
}
