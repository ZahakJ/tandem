package io.github.zahakj.tandem.ui

import android.content.Context
import android.util.Log
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlayNextPicks
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.PlayIdea
import io.github.zahakj.tandem.data.PlayKind
import io.github.zahakj.tandem.data.PlayNextState
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.PlayNote
import io.github.zahakj.tandem.data.PlaySay
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TimeToBeat
import io.github.zahakj.tandem.data.WeekStore
import io.github.zahakj.tandem.data.WidgetStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Play next, the page: one idea in full art on the main screen, the choices on the other. The ideas, their reasons
 * and what is left out come from data/PlayNext.kt by way of PlayNextPicks; nothing here decides what to suggest.
 *
 * The page is state, not focus: the D-pad, A and B are caught in the activity (onKey) and every other button ahead
 * of the screen under it (onButton), so a press changes the idea in the same frame's composition and the next idea
 * is on the first frame after it. The line is made before the page opens, its pictures decoded ahead.
 */

/** Play next's state and what its buttons do. */
/**
 * The four places as one: Play next, the Journal, Trophies and Stats. They are pages over the home with their own
 * state, so what puts every page away (Home, a game starting, another screen opening) asks here.
 */
object Places {
    val open: Boolean get() = PlayNextUi.open || JournalUi.open || TrophiesUi.open || StatsUi.open

    fun closeAll() {
        TrophyMore.close()
        StatsUi.close(); JournalUi.close(); TrophiesUi.close(); PlayNextUi.close()
    }

    /** Another screen opens. A place that went there itself waits under it; one that did not is put away. */
    fun routeChanges() {
        if (StatsUi.open && !StatsUi.away) StatsUi.close()
        if (JournalUi.open && !JournalUi.away) JournalUi.close()
        if (TrophiesUi.open && !TrophiesUi.away) TrophiesUi.close()
        if (PlayNextUi.open && !PlayNextUi.away) PlayNextUi.close()
    }
}

/**
 * How a place comes and goes over what is behind it, on either screen: like a page change, what was there goes first
 * (under the night's own colour) and then the place comes; leaving, the place goes and then what is behind comes back.
 * The two are never read over each other. The place is composed from the first frame, so it has the buttons at once.
 */
/** What of a page shows in its first frame: enough to be there, as a page change has it. */
private const val PLACE_TRACE = 0.12f

@Composable
fun PlaceTurn(showing: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // How far along the change is, 0 to 1, and which way it goes; [cover] and [page] are read from it while drawing.
    val along = remember { Animatable(1f) }
    var coming by remember { mutableStateOf(showing) }
    var held by remember { mutableStateOf(showing) }
    // Going while another place comes: that one covers what is behind by the time this page is gone, so this one's
    // cover goes a frame after its page and, whichever of the two is drawn on top, the one coming is not kept waiting.
    var handing by remember { mutableStateOf(false) }
    val out = Motion.turnOutMs.toFloat()
    val into = Motion.turnInMs.toFloat()
    val whole = out + into
    // Coming: what is behind goes under the cover, then the page comes, from a trace of itself so no frame is empty.
    // Going: the page goes, then the cover lifts.
    fun cover(t: Float, coming: Boolean) = if (whole <= 0f) (if (coming) 1f else 0f) else if (coming) (t * whole / (out * 0.8f)).coerceAtMost(1f) else 1f - ((t * whole - out) / into).coerceIn(0f, 1f)
    fun page(t: Float, coming: Boolean): Float {
        if (whole <= 0f) return if (coming) 1f else 0f
        if (coming) return if (t * whole < out) 0f else (PLACE_TRACE + (1f - PLACE_TRACE) * (t * whole - out) / into).coerceAtMost(1f)
        val left = 1f - t * whole / out
        return if (left <= PLACE_TRACE) 0f else left
    }
    LaunchedEffect(showing) {
        if (showing == coming && along.value >= 1f) { held = showing; return@LaunchedEffect }
        // Turned round part of the way: go on from what shows now.
        val c = cover(along.value, coming)
        val g = page(along.value, coming)
        val from = if (whole <= 0f) 1f else if (showing) (if (g > 0f) (out + g * into) / whole else c * out * 0.8f / whole) else (if (c < 1f) (out + (1f - c) * into) / whole else (1f - g) * out / whole)
        coming = showing
        handing = !showing && Places.open
        if (showing) held = true
        along.snapTo(from.coerceIn(0f, 1f))
        along.animateTo(1f, tween((whole * (1f - along.value)).toInt(), easing = LinearEasing))
        if (!showing) held = false
    }
    if (!showing && !held) return
    val night = Palette.NightDeep
    Box(modifier.drawBehind { drawRect(night, alpha = if (handing && !coming) (if (along.value * whole < out + 10f) 1f else 0f) else cover(along.value, coming)) }) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = page(along.value, coming) }) { OnePlace(content) }
    }
}

object PlayNextUi {
    private const val TAG = "PlayNext"

    /** Open, though perhaps waiting under a page it led to ([away]). */
    var open by mutableStateOf(false)
        private set
    /** At Journal, Trophies, Stats or your list for a moment: back when that page is left. */
    var away by mutableStateOf(false)
        private set
    /** Not while Trophies stands over it: that is a place of its own, and this one is back when it closes. */
    val showing: Boolean get() = open && !away && !TrophiesUi.open && !JournalUi.open

    var line by mutableStateOf<PlayNextPicks.Line?>(null)
        private set
    var index by mutableIntStateOf(0)
        private set
    var span by mutableStateOf(PlaySpan.Any)
        private set
    var kind by mutableStateOf<PlayKind?>(null)
        private set

    /** Where the highlight is on the choices: null while it is on the idea. */
    var spot by mutableStateOf<Spot?>(null)
        private set
    private var column = 0

    /** A place on the choices: a row and how far along it. */
    data class Spot(val row: Int, val col: Int)

    const val ROW_TIME = 0
    const val ROW_KIND = 1
    const val ROW_YOURS = 2
    const val ROW_LIST = 3
    private fun width(row: Int) = if (row == ROW_LIST) 1 else 3

    val spans = listOf(PlaySpan.Short, PlaySpan.Hours, PlaySpan.Evening)
    val kinds = listOf(PlayKind.Carry, PlayKind.Fresh, PlayKind.Quick)

    val idea: PlayIdea? get() = line?.get(index)
    val game: Game? get() = line?.game(idea)

    internal var ctx: Context? = null
    private var origin: Route? = null

    // ------------------------------------------------------------------------------------------- how fast

    /** Milliseconds from the press that opened the page to its first frame, and to the picture; -1 until known. */
    var openMs by mutableStateOf(-1f)
        private set
    var openArtMs = -1f
        private set
    /** The same from a press for another idea. */
    var nextMs = -1f
        private set
    var nextArtMs = -1f
        private set
    /** Counts the presses that changed what shows: a frame after it rose, the new idea is drawn. */
    var turn by mutableIntStateOf(0)
        private set
    private var pressedAt = 0L
    private var opening = false
    private var artWanted = false

    /** The games this opening has shown for each time: they go down for the others. */
    private val shown = HashMap<PlaySpan, Set<String>>()

    private fun pressed(open: Boolean) { idea?.let { shown[span] = shown[span].orEmpty() + it.key }; pressedAt = System.nanoTime(); opening = open; artWanted = true; turn++ }

    internal fun drawn() {
        val ms = (System.nanoTime() - pressedAt) / 1e6f
        if (opening) { openMs = ms; Log.i(TAG, "open: first frame %.1f ms".format(ms)) } else { nextMs = ms; Log.i(TAG, "next: first frame %.1f ms".format(ms)) }
    }

    internal fun artShown() {
        if (!artWanted) return
        artWanted = false
        val ms = (System.nanoTime() - pressedAt) / 1e6f
        if (opening) { openArtMs = ms; Log.i(TAG, "open: picture %.1f ms".format(ms)) } else { nextArtMs = ms; Log.i(TAG, "next: picture %.1f ms".format(ms)) }
    }

    // ------------------------------------------------------------------------------------------- open and close

    /** Opens the page on the best idea. */
    fun show() {
        if (open) { away = false; return }
        shown.clear()
        span = PlaySpan.Any; kind = null; spot = null; column = 0; index = 0
        line = PlayNextPicks.line()
        origin = Nav.route
        away = false
        open = true
        pressed(open = true)
        Sounds.page()
    }

    /** The best ideas again, with nothing opened: what [PlayNextPreview] shows. */
    internal fun peek() {
        if (open) return
        span = PlaySpan.Any; kind = null; spot = null; column = 0; index = 0
        line = PlayNextPicks.line()
    }

    fun close() {
        if (!open) return
        open = false; away = false; origin = null
    }

    /** The route under the page changed: away while it is another, back when it is the one the page opened over. */
    internal fun routeIs(route: Route) {
        if (!open) return
        if (away && route == origin) { away = false; refresh() }
    }

    private fun leave(go: () -> Unit) {
        val from = Nav.route
        away = true
        Sounds.select()
        go()
        // Nowhere to go after all (a press too soon after the last page): the page stays.
        if (Nav.route == from) away = false
    }

    /** Makes the line again for the choices as they are, keeping the idea in view if it is still on it. */
    private fun refresh(keep: String? = idea?.key, at: Int = 0) {
        val made = PlayNextPicks.line(span, kind, shown.filterKeys { it != span }.values.flatten().toSet())
        line = made
        val same = keep?.let { k -> made.ideas.ideas.indexOfFirst { it.key == k } } ?: -1
        index = if (same >= 0) same else at.coerceIn(0, (made.size - 1).coerceAtLeast(0))
    }

    // ------------------------------------------------------------------------------------------- what the buttons do

    private fun rtl() = io.github.zahakj.tandem.Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    /** Another idea: [by] 1 the next, -1 the one before. */
    fun step(by: Int) {
        val n = line?.size ?: 0
        if (n < 2) { if (n == 1) Sounds.error(); return }
        index = (index + by + n) % n
        pressed(open = false)
        Sounds.move()
    }

    /** Onto idea [i] of the line (a tap on one of the following ideas). */
    fun goTo(i: Int) {
        if (i == index || i !in 0 until (line?.size ?: 0)) return
        index = i
        pressed(open = false)
        Sounds.move()
    }

    fun play() {
        val g = game ?: run { Sounds.error(); return }
        val c = ctx ?: return
        close()
        Launcher.launch(Host.activity ?: c, g)
    }

    /** X on an idea: away for a few days, and on to the next. */
    fun notNow() {
        val i = idea ?: run { Sounds.error(); return }
        PlayNextPicks.notNow(i.key)
        refresh(keep = null, at = index)
        if (line?.size == 0) index = 0 else if (index >= (line?.size ?: 0)) index = 0
        pressed(open = false)
        Sounds.back()
    }

    /** The reel of covers, landing on another of the ideas. */
    fun surprise() {
        val l = line ?: return
        val others = (0 until l.size).filter { it != index }
        val to = others.randomOrNull() ?: run { Sounds.error(); return }
        val pick = l.game(to) ?: return
        index = to
        spot = null
        pressed(open = false)
        SlotSpin.roll(pick, Collections.visibleGames())
    }

    private fun choose(s: Spot) {
        when (s.row) {
            // The time chosen already: the next idea for it. X clears it.
            ROW_TIME -> { val v = spans[s.col]; if (span == v) { step(1); return }; span = v; refresh(keep = null); pressed(open = false); Sounds.toggle() }
            ROW_KIND -> { val v = kinds[s.col]; kind = if (kind == v) null else v; refresh(keep = null); pressed(open = false); Sounds.toggle() }
            ROW_YOURS -> goPlace(s.col + 1)
            ROW_LIST -> leave { Nav.go(Route.Tool("upnext")) }
        }
    }

    /** Tapped or chosen on the other screen. */
    fun tap(s: Spot) { spot = s; column = s.col; choose(s) }

    private fun clear() {
        if (span == PlaySpan.Any && kind == null) { Sounds.error(); return }
        span = PlaySpan.Any; kind = null
        refresh(keep = null)
        pressed(open = false)
        Sounds.back()
    }

    /** The places along the strip: 0 this one, the Journal, Trophies, Stats. Going along it leaves this one: B there goes back to where the places were opened from. */
    fun goPlace(i: Int) {
        when (i) {
            1 -> { close(); JournalUi.show() }
            2 -> { close(); TrophiesUi.show() }
            3 -> { close(); StatsUi.show() }
        }
    }

    /** Three ideas at once, as posters, in place of one in full art. */
    val three: Boolean get() = PlayNextStore.state.view == PlayNextState.THREE

    /** Y: how many ideas show at once, each with its picture; chosen while looking at the page. */
    fun viewMenu() {
        Sounds.select()
        ChoicePicker.open(playViewRow())
    }

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null

    private var aDown = false
    private var spent = 0

    /** The D-pad, A and B while the page shows. True when the key was the page's. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press, repeats and release, belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; return false }
        if (SlotSpin.spin != null) return true
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) pad(if (rtl()) -dx else dx, dy); return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else when (role) {
            TryOnKeys.Role.Keep -> if (aDown) { aDown = false; spot?.let { Sounds.select(); choose(it) } ?: play() }
            TryOnKeys.Role.Cancel -> Unit
        }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        val s = spot
        if (s == null) {
            if (dx != 0) step(dx) else if (dy > 0) { spot = Spot(ROW_TIME, column.coerceIn(0, 2)); Sounds.move() }
            return
        }
        if (dx != 0) {
            val to = s.col + dx
            if (to !in 0 until width(s.row)) return
            column = to; spot = s.copy(col = to); Sounds.move()
        } else {
            val row = s.row + dy
            if (row < 0) { spot = null; Sounds.move(); return }
            if (row > ROW_LIST) return
            spot = Spot(row, column.coerceIn(0, width(row) - 1)); Sounds.move()
        }
    }

    fun back() {
        Sounds.back()
        if (spot != null) spot = null else close()
    }

    /** Every other button while the page shows. True when the press was used up. */
    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (SlotSpin.spin != null) return true
        when (b) {
            Button.X -> if (spot != null) clear() else notNow()
            Button.Select -> surprise()
            Button.R1 -> goPlace(1)
            Button.L1 -> goPlace(3)
            Button.Y -> viewMenu()
            // The Start panel, a screenshot and a clip are as everywhere.
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }
}

// ---------------------------------------------------------------------------------------------------- words

/** Play next in words, in the language of the moment. */
object PlayText {
    fun kind(k: PlayKind): String = Tx.s(
        when (k) {
            PlayKind.Carry -> R.string.playnext_kind_carry
            PlayKind.Fresh -> R.string.playnext_kind_fresh
            PlayKind.Quick -> R.string.playnext_kind_quick
        },
    )

    fun color(k: PlayKind): Color = when (k) {
        PlayKind.Carry -> Palette.Mint
        PlayKind.Fresh -> Palette.Sky
        PlayKind.Quick -> Palette.Butter
    }

    fun span(s: PlaySpan): String = Tx.s(
        when (s) {
            PlaySpan.Short -> R.string.playnext_time_short
            PlaySpan.Hours -> R.string.playnext_time_hours
            else -> R.string.playnext_time_evening
        },
    )

    /** A length said roughly ("About …"): minutes under an hour, else hours to the half. */
    /** A rough time, written like every other time on these pages. */
    internal fun about(seconds: Int) = formatPlayLong(StatsText.roughly(seconds.toLong(), down = false).coerceAtLeast(60))

    fun say(s: PlaySay): String = when (s) {
        is PlaySay.Last -> when {
            s.days == 0 -> Tx.s(R.string.playnext_say_last_today)
            s.days == 1 -> Tx.s(R.string.playnext_say_last_yesterday)
            s.days < 14 -> Tx.p(R.plurals.playnext_say_last_days, s.days, s.days)
            else -> Tx.p(R.plurals.playnext_say_last_weeks, s.days / 7, s.days / 7)
        }
        PlaySay.Begun -> Tx.s(R.string.playnext_say_begun)
        is PlaySay.Left -> Tx.s(R.string.playnext_say_left, about(s.seconds))
        is PlaySay.Sittings -> Tx.s(R.string.playnext_say_sittings, formatPlayLong(maxOf(60, s.seconds).toLong()))
        is PlaySay.Trophies -> Tx.p(R.plurals.playnext_say_trophies, s.left, s.left)
        PlaySay.Queued -> Tx.s(R.string.playnext_say_queued)
        PlaySay.Unstarted -> Tx.s(R.string.playnext_say_unstarted)
        is PlaySay.Series -> Tx.s(R.string.playnext_say_series, s.finished)
        is PlaySay.Maker -> Tx.s(R.string.playnext_say_maker, s.finished)
        is PlaySay.Added -> if (s.days == 0) Tx.s(R.string.playnext_say_added_today) else Tx.p(R.plurals.playnext_say_added, s.days, s.days)
        is PlaySay.Waiting -> Tx.s(R.string.playnext_say_waiting, Dates.text(s.since, DateKind.MonthYear))
        is PlaySay.Whole -> Tx.s(R.string.playnext_say_whole, about(s.seconds))
    }

    /** The idea's reason: its one or two halves, the more particular last. */
    fun reason(i: PlayIdea): String = i.says.joinToString(" ") { say(it) }

    /** [say] as a label under a name: without the sentence's full stop. */
    fun fact(s: PlaySay): String = say(s).trimEnd('.', '。')


    fun note(n: PlayNote): String = Tx.s(
        when (n) {
            PlayNote.NoGames -> R.string.playnext_note_none
            PlayNote.NoHistory -> R.string.playnext_note_start
            PlayNote.NothingFits -> R.string.playnext_note_nothing
            PlayNote.AllSetAside -> R.string.playnext_note_aside
        },
    )
}

// ---------------------------------------------------------------------------------------------------- main screen

/**
 * Play next on the main screen. Always there, so it can get ready: the games as the picker wants them whenever the
 * library changes, and the pictures of the first ideas decoded at this screen's size before the page is asked for.
 */
@Composable
fun PlayNextHost() {
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        PlayNextUi.ctx = ctx
        onDispose { if (PlayNextUi.ctx === ctx) PlayNextUi.ctx = null }
    }
    var room by remember { mutableStateOf(IntSize.Zero) }
    val strict = LocalScreenSlot.current == ScreenSlot.Bottom
    Box(Modifier.fillMaxSize().onSizeChanged { room = it })
    val libs = Libraries.all
    val meta = Store.meta
    val view = Privacy.view
    val aside = PlayNextStore.state.notNow
    val list = WidgetStore.config.upNext
    val no = WeekStore.state.notForMe
    LaunchedEffect(libs, meta, view, aside, list, no, room, strict) {
        if (room == IntSize.Zero) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            runCatching { PlayNextPicks.warm() }
            val first = runCatching { PlayNextPicks.line() }.getOrNull() ?: return@withContext
            warmArt(ctx, (0 until minOf(3, first.size)).mapNotNull { first.game(it) }, room, strict)
        }
    }
    val showing = PlayNextUi.showing
    BackHandler(showing && !Nav.overlayOpen) { PlayNextUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> PlayNextUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { PlayNextUi.routeIs(route) }
    // The ideas on either side of the one in view, ready before they are asked for.
    val at = PlayNextUi.index
    val line = PlayNextUi.line
    val shows = PlayNextStore.state.view
    LaunchedEffect(showing, at, line, room, shows) {
        if (!showing || line == null || line.size == 0 || room == IntSize.Zero) return@LaunchedEffect
        val n = line.size
        val near = listOf(at, at + 1, at + 2, at - 1).map { ((it % n) + n) % n }.distinct().mapNotNull { line.game(it) }
        withContext(Dispatchers.Default) { warmArt(ctx, near, room, strict) }
    }
    PlaceTurn(showing, Modifier.fillMaxSize()) {
        PlayNextPage()
    }
}

/**
 * Make it yours, on Ideas at once: the page itself under the Studio, so One and Three are seen where they act. Nothing
 * is opened by it, and a tap goes nowhere.
 */
@Composable
fun PlayNextPreview() {
    val up = Studio.ideasHeld && !PlayNextUi.open
    LaunchedEffect(up) { if (up) PlayNextUi.peek() }
    AnimatedVisibility(up && PlayNextUi.line != null, Modifier.fillMaxSize(), enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(Motion.turnOutMs))) {
        PlayNextPage()
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
    }
}

/** Chooses and decodes the screen-filling picture of each of [games] for a [room] this size. Off the main thread. */
private fun warmArt(ctx: Context, games: List<Game>, room: IntSize, strict: Boolean) {
    val loader = coil.Coil.imageLoader(ctx)
    // Three at once shows covers, not screen-filling pictures.
    if (PlayNextUi.three) {
        for (g in games) runCatching { Libraries.of(g)?.box(g)?.let { loader.enqueue(sizedRequest(ctx, it, 600)) } }
        return
    }
    for (g in games) runCatching {
        val cands = Libraries.of(g)?.screenBackdrops(g, strict).orEmpty()
        val choice = ArtPick.choose(cands, room.width, room.height, strict) ?: return@runCatching
        loader.enqueue(sizedRequest(ctx, choice.file, maxOf(room.width, room.height)))
    }
}

@Composable
private fun PlayNextPage() {
    val line = PlayNextUi.line
    val idea = PlayNextUi.idea
    val game = PlayNextUi.game
    val turn = PlayNextUi.turn
    LaunchedEffect(turn) { withFrameNanos { }; PlayNextUi.drawn() }
    val single = ScreenRoles.alone
    Box(Modifier.fillMaxSize().background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.testTag("playnext")) {
        if (idea == null || game == null) {
            PlayNextEmpty(line?.ideas?.note ?: PlayNote.NoGames)
        } else if (PlayNextUi.three && line != null) {
            PlayNextThree(line, PlayNextUi.index, single)
        } else {
            KeyedContent(game, Modifier.fillMaxSize(), transitionSpec = { fadeIn(Motion.fade(220)) togetherWith fadeOut(Motion.fade(220)) }, contentKey = { it.key }, label = "playnext-art") { g ->
                HeroArt(g, Modifier.fillMaxSize(), onShown = { PlayNextUi.artShown() })
            }
            // The words stand on the start side, on a shade that lets the picture through on the other.
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (isRtl) listOf(Color.Transparent, Palette.NightDeep.copy(alpha = 0.55f), Palette.NightDeep.copy(alpha = 0.92f)) else listOf(Palette.NightDeep.copy(alpha = 0.92f), Palette.NightDeep.copy(alpha = 0.55f), Color.Transparent))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Palette.NightDeep.copy(alpha = 0.85f))))
            // On one screen the choices come up over the lower part: the words leave rather than show cut off above them.
            val covered = single && PlayNextUi.spot != null
            if (!covered) Column(Modifier.align(Alignment.CenterStart).padding(start = 56.dp, end = 56.dp, bottom = if (single) 70.dp else 0.dp).widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                line?.ideas?.note?.let { Text(PlayText.note(it), color = Palette.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(9.dp).background(PlayText.color(idea.kind), CircleShape))
                    Text(PlayText.kind(idea.kind), color = PlayText.color(idea.kind), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(game.title, color = Palette.Text, fontSize = if (game.title.length > 22) 38.sp else 48.sp, lineHeight = if (game.title.length > 22) 44.sp else 54.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("playnext-title"))
                Text(PlayText.reason(idea), color = Palette.Text.copy(alpha = 0.92f), fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (idea.whole > 0) PlayedBar(idea)
                val facts = listOfNotNull(game.platform.name, game.meta.developer?.takeIf { it.isNotBlank() }).joinToString("  ·  ")
                Text(facts, color = Palette.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!covered && line != null && line.size > 1) FollowingIdeas(line, PlayNextUi.index, Modifier.align(Alignment.BottomStart).padding(start = 56.dp, end = 56.dp, bottom = if (single) 64.dp else 30.dp))
        }
        if (single) {
            if (PlayNextUi.spot == null) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { PlayHints() }
            AnimatedVisibility(PlayNextUi.spot != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(120))) {
                PlayNextDeck(Modifier.fillMaxWidth().fillMaxHeight(0.72f), compact = true)
            }
        }
    }
}

/** How far along: played so far against the main story's stored length. Only drawn when both are known. */
@Composable
private fun PlayedBar(idea: PlayIdea) {
    val share = (idea.played.toFloat() / idea.whole).coerceIn(0f, 1f)
    Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().height(8.dp).background(Palette.Text.copy(alpha = 0.16f), CircleShape)) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(PlayText.color(idea.kind), CircleShape))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Tx.s(R.string.playnext_bar_played, formatPlayLong(idea.played)), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(Tx.s(R.string.playnext_bar_whole, PlayText.about(idea.whole)), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The ideas after this one, small: what the D-pad brings next. */
@Composable
private fun FollowingIdeas(line: PlayNextPicks.Line, at: Int, modifier: Modifier) {
    val n = line.size
    val next = (1..minOf(4, n - 1)).map { (at + it) % n }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in next) {
            val g = line.game(i) ?: continue
            val idea = line[i] ?: continue
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(Palette.Card.copy(alpha = 0.82f)).clickable { PlayNextUi.goTo(i) }.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp))) { GameCover(g, 40.dp, fill = true) }
                Column(Modifier.widthIn(max = 132.dp)) {
                    Text(g.title, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(PlayText.kind(idea.kind), color = PlayText.color(idea.kind), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** No idea to show: Pip says why, kindly, and nothing is made up. */
@Composable
private fun PlayNextEmpty(note: PlayNote) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.Night, Palette.NightDeep))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Pip(96.dp, mood = 1)
            Text(PlayText.note(note), color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 520.dp).testTag("playnext-note"))
        }
    }
}

// ---------------------------------------------------------------------------------------------------- other screen

/** What the buttons do, for the foot of the choices (or of the page, with one screen). */
@Composable
private fun RowScope.PlayHints() {
    if (PlayNextUi.spot == null) {
        if (PlayNextUi.game != null) {
            ButtonHint("A", Tx.s(R.string.apps_upnext_play), Palette.Mint)
            if ((PlayNextUi.line?.size ?: 0) > 1) ButtonHint("◀▶", Tx.s(R.string.playnext_hint_next), Palette.Sky, tappable = false)
            ButtonHint("X", Tx.s(R.string.playnext_hint_not_now), Palette.Sky)
            if ((PlayNextUi.line?.size ?: 0) > 1) ButtonHint("Select", Tx.s(R.string.controls_command_surprise), Palette.Lavender)
        }
        ButtonHint("Y", Tx.s(R.string.playnext_view), Palette.Butter)
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
    } else {
        ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
        if (PlayNextUi.span != PlaySpan.Any || PlayNextUi.kind != null) ButtonHint("X", Tx.s(R.string.playnext_hint_clear), Palette.Sky)
        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
    }
}

private val places = listOf(
    Triple(TIcon.UpNext, R.string.playnext_title, 0), Triple(TIcon.Journal, R.string.apps_journal_title, 1),
    Triple(TIcon.Trophy, R.string.apps_achievements_title, 2), Triple(TIcon.Stats, R.string.apps_stats_title, 3),
)

private val placeInk = listOf(Palette.Mint, Palette.Peach, Palette.Butter, Palette.Sky)

/** The four places, the one we are at ([at]) lit: L1 and R1 go along it. */
@Composable
internal fun PlacesStrip(at: Int = 0, modifier: Modifier = Modifier, go: (Int) -> Unit = { PlayNextUi.goPlace(it) }) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ButtonHint("L1", "", Palette.Lavender)
        Row(Modifier.weight(1f).background(Palette.Card, RoundedCornerShape(18.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((icon, name, i) in places) {
                val here = i == at
                Row(
                    // Room by the length of the name, so a long one isn't cut while a short one has room to spare.
                    Modifier.weight(Tx.s(name).length + 5f).clip(RoundedCornerShape(14.dp)).background(if (here) Palette.CardHigh else Color.Transparent).clickable(enabled = !here) { go(i) }.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                ) {
                    // Each place in its own colour, its details cut out in the strip's.
                    TIconGlyph(icon, if (here) placeInk[at] else Palette.Muted, Modifier.size(17.dp), cut = if (here) Palette.CardHigh else Palette.Card)
                    Spacer(Modifier.width(6.dp))
                    // A long name is written smaller before it is cut.
                    FitText(Tx.s(name), LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = if (here) FontWeight.ExtraBold else FontWeight.SemiBold), Modifier.weight(1f, fill = false), color = if (here) Palette.Text else Palette.Muted, minScale = 0.72f)
                }
            }
        }
        ButtonHint("R1", "", Palette.Lavender)
    }
}

/** A choice on the deck: lit while it is on, ringed (inside its own edge) while the highlight is on it. */
@Composable
private fun RowScope.DeckTile(spot: PlayNextUi.Spot, on: Boolean, modifier: Modifier = Modifier, glow: Color = Palette.Mint, content: @Composable () -> Unit) {
    val focused = PlayNextUi.spot == spot
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.weight(1f).fillMaxHeight().clip(shape).background(if (on) Palette.CardHigh else Palette.Card)
            .border(2.dp, if (focused) glow else Color.Transparent, shape).clickable { PlayNextUi.tap(spot) }.padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("playnext-${spot.row}-${spot.col}"),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** How much of a ring is full: a third for twenty minutes, two for an hour or two, all of it for the evening. */
@Composable
private fun SpanRing(span: PlaySpan, on: Boolean) {
    val ink = Palette.Mint
    val rest = Palette.Mint.copy(alpha = 0.22f)
    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
        val w = size.minDimension * 0.2f
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val inset = androidx.compose.ui.geometry.Offset(w / 2, w / 2)
        val room = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
        drawArc(rest, 0f, 360f, false, inset, room, style = stroke)
        val sweep = when (span) { PlaySpan.Short -> 120f; PlaySpan.Hours -> 240f; else -> 360f }
        drawArc(ink, -90f, sweep, false, inset, room, alpha = if (on) 1f else 0.9f, style = stroke)
    }
}

/** A small sign for each kind: carry on (a bar and a play mark), something new (a spark), quick to finish (two short lines). */
@Composable
private fun KindSign(kind: PlayKind) {
    val ink = PlayText.color(kind)
    val rtl = isRtl
    androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        when (kind) {
            PlayKind.Carry -> scale(if (rtl) -1f else 1f, 1f) {
                drawRoundRect(ink, androidx.compose.ui.geometry.Offset(w * 0.08f, h * 0.14f), androidx.compose.ui.geometry.Size(w * 0.18f, h * 0.72f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
                val p = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.4f, h * 0.12f); lineTo(w * 0.96f, h * 0.5f); lineTo(w * 0.4f, h * 0.88f); close() }
                drawPath(p, ink)
            }
            PlayKind.Fresh -> {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.5f, 0f); quadraticTo(w * 0.56f, h * 0.44f, w, h * 0.5f); quadraticTo(w * 0.56f, h * 0.56f, w * 0.5f, h)
                    quadraticTo(w * 0.44f, h * 0.56f, 0f, h * 0.5f); quadraticTo(w * 0.44f, h * 0.44f, w * 0.5f, 0f); close()
                }
                drawPath(p, ink)
            }
            PlayKind.Quick -> scale(if (rtl) -1f else 1f, 1f) {
                val r = androidx.compose.ui.geometry.CornerRadius(h * 0.09f)
                drawRoundRect(ink.copy(alpha = 0.3f), androidx.compose.ui.geometry.Offset(0f, h * 0.22f), androidx.compose.ui.geometry.Size(w, h * 0.18f), r)
                drawRoundRect(ink, androidx.compose.ui.geometry.Offset(0f, h * 0.22f), androidx.compose.ui.geometry.Size(w * 0.42f, h * 0.18f), r)
                drawRoundRect(ink.copy(alpha = 0.3f), androidx.compose.ui.geometry.Offset(0f, h * 0.6f), androidx.compose.ui.geometry.Size(w, h * 0.18f), r)
                drawRoundRect(ink, androidx.compose.ui.geometry.Offset(0f, h * 0.6f), androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.18f), r)
            }
        }
    }
}

@Composable
private fun TileWords(top: String, bottom: String?, topColor: Color = Palette.Text, sign: (@Composable () -> Unit)? = null) {
    if (sign != null) {
        // A sign beside its word: one line, so three fit across the narrower screen at any length.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sign()
            Text(top, color = topColor, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, lineHeight = 17.sp, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(top, color = topColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (bottom != null) Text(bottom, color = Palette.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = balanced())
    }
}

/** The text style in use with lines of even length, so no word is left alone on the last one. */
@Composable
internal fun balanced() = androidx.compose.material3.LocalTextStyle.current.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)

/**
 * The choices: the places along the top, Pip asking how long there is, the time and the kind, what you have done in
 * the game in view (each leading to its place) and your own list. [compact]: over the lower part of the one screen.
 */
@Composable
fun PlayNextDeck(modifier: Modifier = Modifier, compact: Boolean = false) {
    val idea = PlayNextUi.idea
    val game = PlayNextUi.game
    Column(
        modifier.background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp).testTag("playnext-deck"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
    ) {
        if (!compact) PlacesStrip()
        Row(Modifier.fillMaxWidth().height(if (compact) 38.dp else 50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pip(if (compact) 32.dp else 42.dp, mood = if (idea?.fits == true) 1 else 0, bounce = false)
            val says = when {
                idea?.fits == true -> Tx.s(R.string.playnext_pip_fits)
                PlayNextUi.span == PlaySpan.Any -> Tx.s(R.string.playnext_ask_time)
                idea != null -> Tx.s(R.string.playnext_pip_idea)
                else -> PlayText.note(PlayNextUi.line?.ideas?.note ?: PlayNote.NothingFits)
            }
            Text(says, color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.background(Palette.Card, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 9.dp).testTag("playnext-pip"))
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayNextUi.spans.forEachIndexed { i, s ->
                val on = PlayNextUi.span == s
                DeckTile(PlayNextUi.Spot(PlayNextUi.ROW_TIME, i), on) { TileWords(PlayText.span(s), null, if (on) Palette.Mint else Palette.Text) { SpanRing(s, on) } }
            }
        }
        if (!compact) Text(Tx.s(R.string.playnext_ask_kind), color = Palette.Muted, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayNextUi.kinds.forEachIndexed { i, k ->
                val on = PlayNextUi.kind == k
                DeckTile(PlayNextUi.Spot(PlayNextUi.ROW_KIND, i), on, glow = PlayText.color(k)) { TileWords(PlayText.kind(k), null, if (on) PlayText.color(k) else Palette.Text) { KindSign(k) } }
            }
        }
        // Your play: what this device knows of the game in view, each a way into the place that tells the rest.
        Row(Modifier.fillMaxWidth().weight(1.25f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val m = game?.meta
            // Each tile the same: the place, and under it what the place holds of this game, or nothing.
            val last = game?.let { PlayFacts.lastPlayed(it) }?.takeIf { it > 0 }?.let { PlayText.fact(PlaySay.Last(PlayFacts.daysSince(it))) }
            val ach = game?.let { g -> runCatching { RetroAchievements.cachedProgress(g) }.getOrNull()?.takeIf { it.total > 0 } }
            // This game's whole time, and said to be that.
            val time = m?.playSeconds?.takeIf { it > 0 }?.let { Tx.s(R.string.playnext_your_time, formatPlayLong(it)) }
            DeckTile(PlayNextUi.Spot(PlayNextUi.ROW_YOURS, 0), false, glow = Palette.Butter) { TileWords(Tx.s(R.string.apps_journal_title), last) }
            DeckTile(PlayNextUi.Spot(PlayNextUi.ROW_YOURS, 1), false, glow = Palette.Butter) {
                TileWords(Tx.s(R.string.apps_achievements_title), ach?.let { Tx.s(R.string.playnext_your_trophies_of, it.earned, it.total) })
            }
            DeckTile(PlayNextUi.Spot(PlayNextUi.ROW_YOURS, 2), false, glow = Palette.Butter) { TileWords(Tx.s(R.string.apps_stats_title), time) }
        }
        Row(Modifier.fillMaxWidth().height(if (compact) 34.dp else 40.dp)) {
            DeckTile(PlayNextUi.Spot(PlayNextUi.ROW_LIST, 0), false, glow = Palette.Sky) {
                // Centred like every tile: the sign, the name, then the first few games on it.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TIconGlyph(TIcon.UpNext, Palette.Sky, Modifier.size(16.dp))
                    Text(Tx.s(R.string.playnext_list), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    // The games on it, first few: hidden ones stay out of sight here as everywhere.
                    val listed = WidgetStore.config.upNext
                    val libs = Libraries.all
                    val view = Privacy.view
                    val covers = remember(listed, libs, view) {
                        val byKey = Libraries.games.associateBy { it.key }
                        listed.mapNotNull { e -> e.key?.let { byKey[it] } }.filter { !Privacy.isHidden(it) }.take(6)
                    }
                    for (g in covers) Box(Modifier.size(if (compact) 22.dp else 28.dp).clip(RoundedCornerShape(7.dp))) { GameCover(g, 28.dp, fill = true) }
                }
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            KeyHintBar { PlayHints() }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- one or three

/** A miniature of the page: one wide picture with its words at the start, or three posters with the middle one forward. */
@Composable
fun PlayViewLook(id: String) {
    Box(Modifier.fillMaxSize().background(Palette.NightDeep, RoundedCornerShape(10.dp)).padding(8.dp), contentAlignment = Alignment.Center) {
        if (id == PlayNextState.THREE) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.fillMaxHeight(0.62f).fillMaxWidth(0.2f).background(Palette.Sky.copy(alpha = 0.55f), RoundedCornerShape(5.dp)))
                Box(Modifier.fillMaxHeight(0.84f).fillMaxWidth(0.34f).background(Palette.Mint, RoundedCornerShape(6.dp)))
                Box(Modifier.fillMaxHeight(0.62f).fillMaxWidth(0.5f).background(Palette.Butter.copy(alpha = 0.55f), RoundedCornerShape(5.dp)))
            }
        } else {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (isRtl) listOf(Palette.Mint.copy(alpha = 0.75f), Palette.Card) else listOf(Palette.Card, Palette.Mint.copy(alpha = 0.75f))), RoundedCornerShape(6.dp)).padding(8.dp), contentAlignment = Alignment.CenterStart) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.width(34.dp).height(7.dp).background(Palette.Text, CircleShape))
                    Box(Modifier.width(22.dp).height(4.dp).background(Palette.Muted, CircleShape))
                }
            }
        }
    }
}
