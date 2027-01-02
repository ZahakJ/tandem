package io.github.zahakj.tandem.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.coroutines.coroutineContext

/**
 * What a page was opened from: the item A or a tap was on, as a share of the screen (0..1 each way). The page grows out of
 * that point and goes back into it. A page turned to with L1 and R1, or opened by a button of its own, has none.
 */
internal object PageFrom {
    private var at: Offset? = null
    private var pressedAt = 0L
    private val of = HashMap<Route, Offset>()

    /** The highlighted item is being opened, now. */
    fun pressed(on: LayoutCoordinates? = null) {
        val c = (on ?: ActionMenu.origin)?.takeIf { it.isAttached } ?: return
        val root = c.findRootCoordinates().size
        if (root.width <= 0 || root.height <= 0) return
        val mid = c.boundsInRoot().center
        at = Offset((mid.x / root.width).coerceIn(0f, 1f), (mid.y / root.height).coerceIn(0f, 1f))
        pressedAt = SystemClock.uptimeMillis()
    }

    /** [page] opens over [under]: from the item just pressed, if it was one. */
    fun opens(page: Route, under: Route) {
        val p = at?.takeIf { page != under && SystemClock.uptimeMillis() - pressedAt < 120 }
        at = null
        if (p != null) of[page] = p else of.remove(page)
    }

    fun point(page: Route): Offset? = of[page]

    /** [page] opens out of [p] (null: out of nothing). */
    internal fun set(page: Route, p: Offset?) { if (p == null) of.remove(page) else of[page] = p }
}

/**
 * The page change: the page in front fades away, then the one coming fades in with a small move. Only [front] is ever
 * drawn, so two pages can never be read over each other, whatever interrupts the change. The page coming is composed
 * and laid out (unseen) from the first frame, so it is whole when it appears and takes the buttons at once.
 */
@Stable
class PageTurn(first: Route) {
    /** The page that shows: the old one while it leaves, then the new one. */
    var front by mutableStateOf(first)
        private set
    /** How much of [front] shows. Read while drawing only. */
    var fade by mutableFloatStateOf(0f)
        private set
    /** What is left of the arriving page's move, 1 to 0. */
    private var lift by mutableFloatStateOf(0f)
    /** 1 when the page came from the right, -1 from the left. */
    private var side = 1f
    private var went = 1f
    /** The point the page came out of or goes back into (PageFrom), and whether it goes back; null: it comes from a side. */
    private var point: Offset? = null
    private var home = false
    /** [front] had come all the way in. */
    private var arrived = false

    /** [front] had begun to leave and comes back: the page turned round halfway. Asked as things appear, never followed. */
    val round: Boolean get() = arrived && fade < 1f

    /** How much of [route] shows: nothing until it is in front. */
    fun shownOf(route: Route): Float = if (front == route) fade else 0f

    /** Runs the change to [to] from wherever the last one had got to; cancelled and called again when interrupted. */
    suspend fun turn(to: Route, from: Float, back: Boolean = false) {
        if (front == to && fade >= 1f) return
        if (front != to) point = PageFrom.point(if (back) front else to)
        // Turned round before it had gone: from the size it had got to.
        else if (point != null) { went = fade; lift = if (Motion.still) 0f else 1f - LinearOutSlowInEasing.transform(went.coerceIn(0f, 1f)) }
        home = back
        goal = to
        val out = Motion.turnOutMs
        val into = Motion.turnInMs
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (into == 0 || scale == 0f) { front = to; fade = 1f; lift = 0f; arrived = true; return }
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val ms = (now - last) / 1_000_000f / scale
            last = now
            if (front != to) {
                fade -= ms / out
                // Changed over at a trace of the page, not at nothing: no frame is ever empty.
                if (fade <= TRACE) { front = to; arrived = false; fade = TRACE; went = TRACE; lift = if (Motion.still) 0f else 1f; side = from }
            } else {
                fade = (fade + ms / into).coerceAtMost(1f)
                went = (went + ms / into).coerceAtMost(1f)
                lift = if (Motion.still) 0f else 1f - LinearOutSlowInEasing.transform(went)
                if (fade >= 1f && went >= 1f) { lift = 0f; arrived = true; return }
            }
        }
    }

    /**
     * [route]'s layer. It arrives a touch larger, held at the edge it moves towards, and settles: it moves like a
     * slide, but always covers the screen, so none of its edges is ever seen inside it.
     *
     * Opened from an item ([PageFrom]) it comes out of that one: the page under it draws near round the item as it goes, and
     * back again it draws away from there. The page over it keeps its size: smaller, its edges would show.
     */
    fun layer(route: Route): Modifier = Modifier.graphicsLayer {
        val mine = front == route
        alpha = if (mine) fade else 0f
        val out = point
        if (out != null) {
            val leaves = route != goal
            // The page under: the one leaving on the way in, the one coming on the way back.
            if (!mine || Motion.still || leaves == home) return@graphicsLayer
            val off = if (leaves) 1f - LinearOutSlowInEasing.transform(fade.coerceIn(0f, 1f)) else lift
            if (off <= 0f) return@graphicsLayer
            val s = 1f + DRAW_NEAR * Flair.amount * off
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(out.x, out.y)
        } else if (mine && lift > 0f) {
            val s = 1f + PAGE_LIFT * Flair.amount * lift
            scaleX = s
            scaleY = s
            transformOrigin = TransformOrigin(if (side > 0f) 0f else 1f, 0.5f)
        }
    }

    /** Where the change goes to. */
    private var goal by mutableStateOf(first)

    private companion object {
        const val DRAW_NEAR = 0.06f
        const val TRACE = 0.12f
        const val PAGE_LIFT = 0.03f
    }
}

/** The page change of the screen this is on (App.kt); null outside it. */
val LocalPageTurn = staticCompositionLocalOf<PageTurn?> { null }

/** The page that shows here: [Nav.route], or the one still leaving. */
@Composable
fun frontRoute(): Route = LocalPageTurn.current?.front ?: Nav.route

/**
 * The library's page change, for the other screen: what it shows leaves and comes with the page, so both screens start
 * and end together. Null while no library is on show (one behind another app stands still, and would hold this up).
 */
internal object PageAlong {
    var turn by mutableStateOf<PageTurn?>(null)

    /** The page is still leaving: the other screen keeps what it showed for it. */
    val leaving: Boolean get() = turn.let { it != null && it.front != shownRoute() }

    /** A page change is under way, either half of it. */
    val turning: Boolean by derivedStateOf { turn.let { it != null && (it.front != shownRoute() || it.fade < 1f) } }

    /**
     * The new page has only just begun to show, so what goes with it comes along with it: a change beside it makes no
     * change of its own, and nothing in it makes an entrance. The same for one turned round, back with what it has. Asked as things appear, never followed.
     */
    val brings: Boolean get() = Snapshot.withoutReadObservation { !stays && turn.let { it != null && (it.front != shownRoute() || it.fade < 0.5f || it.round || late < 0.5f) } }

    /** What appears now makes no entrance: it comes with a page ([brings]), or is back from under a popup that closed. */
    val settled: Boolean get() = brings || io.github.zahakj.tandem.Selection.returning

    /** What the other screen shows is the same for both pages: it stays where it is, and a change in it is its own. */
    var stays by mutableStateOf(false)

    /** How much shows of what the new page has to say, when that came after the page itself: 0 until it is there. */
    var late by mutableFloatStateOf(1f)

    /** How much of the page shows. Read while drawing only. */
    val fade: Float get() = turn?.fade ?: 1f

    /**
     * [value], or what it was when the page still leaving was the one open. In the details also until the new page has said
     * something: what stands there till then is the old page's, and turned round now that one is back.
     */
    @Composable
    fun <T> kept(value: T): T = held(!leaving && !LocalPageWaits.current, value)

    /** [value], or what it was on the page still leaving; and where that one was turned round, until it is all back or there is another. */
    @Composable
    fun <T : Any> untilBack(value: T?): T? {
        val last = remember { arrayOf<Any?>(value) }
        val of = remember { arrayOf(turn?.front) }
        if (!leaving && (value != null || !turning || of[0] != turn?.front)) { last[0] = value; of[0] = turn?.front }
        @Suppress("UNCHECKED_CAST")
        return last[0] as T?
    }

    /** [value] as it was when the home was last the page open: what the home itself shows goes with it as it was. */
    @Composable
    fun <T> atHome(value: T): T = held(shownRoute() == Route.Home, value)

    /** [value], or what it last was while [now]. */
    @Composable
    fun <T> held(now: Boolean, value: T): T {
        val last = remember { arrayOf<Any?>(value) }
        if (now) last[0] = value
        @Suppress("UNCHECKED_CAST")
        return last[0] as T
    }
}

/** Whether this is on the other screen, in what goes along with the page ([PageAlong]). */
internal val LocalAlongPage = staticCompositionLocalOf { false }

/** In the details: the new page has shown and says nothing yet, so what stands there is still the old page's. */
internal val LocalPageWaits = androidx.compose.runtime.compositionLocalOf { false }

/** Follows [Nav.route] with one [PageTurn]. */
@Composable
internal fun rememberPageTurn(): PageTurn {
    val turn = remember { PageTurn(shownRoute()) }
    val life = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(turn, life) {
        val watch = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) PageAlong.turn = turn
            else if (e == Lifecycle.Event.ON_STOP && PageAlong.turn === turn) PageAlong.turn = null
        }
        // Told of the start at once when it is started already.
        life.addObserver(watch)
        onDispose {
            life.removeObserver(watch)
            if (PageAlong.turn === turn) PageAlong.turn = null
        }
    }
    val route = shownRoute()
    // Forward comes in from the end side: the right, or the left in right to left.
    val sign = startSign
    // A page standing in for the home (StudioPlace) comes as a page opened does, and goes as one left.
    val standIn = StudioPlace.page()
    val stood = remember { arrayOfNulls<Route>(1) }
    val dir = when { standIn != null -> 1; stood[0] != null && route == Route.Home -> -1; else -> Nav.dir }
    androidx.compose.runtime.SideEffect { stood[0] = standIn }
    LaunchedEffect(route) { turn.turn(route, dir * sign, back = dir < 0) }
    return turn
}

/**
 * The same change for pages inside a page or a panel (AnimatedContent): the old one is gone before the new one comes.
 * [side] is where the new one comes from: 1 the right, -1 the left, 0 no move. A few pixels only, less than the
 * padding pages leave at their sides, so nothing is cut. [wide]: it runs off its box's edge (a row of covers), so it
 * moves as a whole page does, a touch larger and settling, and always covers its box.
 */
fun Motion.turn(side: Int = 0, wide: Boolean = false): ContentTransform {
    if (turnInMs == 0) return EnterTransition.None togetherWith ExitTransition.None
    val fade = fadeIn(tween(turnInMs, turnOutMs, LinearEasing))
    val enter = if (side == 0 || still) fade
        else if (wide) fade + scaleIn(tween(turnInMs, turnOutMs, LinearOutSlowInEasing), 1.03f, TransformOrigin(if (side > 0) 0f else 1f, 0.5f))
        else fade + slideInHorizontally(tween(turnInMs, turnOutMs, LinearOutSlowInEasing)) { side * it / 36 }
    return enter togetherWith fadeOut(tween(turnOutMs, easing = LinearEasing))
}

/** One picture for another in the same place: the new one over the old one, which goes once it is nearly covered. */
fun Motion.over(): ContentTransform =
    if (turnInMs == 0) EnterTransition.None togetherWith ExitTransition.None
    else (fadeIn(tween(110, easing = LinearOutSlowInEasing)) togetherWith fadeOut(tween(70, 80, LinearEasing))).apply { targetContentZIndex = 1f }

/** A present gives way to its game: that page comes in over it, and it stands beneath until the page's picture is there too, a moment after the page. */
internal fun Motion.unwrapped(): ContentTransform =
    if (turnInMs == 0) EnterTransition.None togetherWith ExitTransition.None
    else (fadeIn(tween(110, easing = LinearOutSlowInEasing)) togetherWith fadeOut(tween(140, 190, LinearEasing))).apply { targetContentZIndex = 1f }

/**
 * The pages of a change from [turn]'s front to [to], but for those [kept] composed elsewhere. A page coming stays the
 * same one as it takes the front: what it has loaded, its scrolling and its highlight go with it. (An `if` around the
 * key would build it again at that moment, and show it empty for a frame.)
 */
@Composable
internal fun TurningPages(turn: PageTurn, to: Route, kept: Set<Route>, page: @Composable (Route) -> Unit) {
    for (route in listOf(turn.front, to).distinct().filter { it !in kept }) key(route) { page(route) }
}
