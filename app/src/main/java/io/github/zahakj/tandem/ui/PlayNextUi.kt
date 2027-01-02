package io.github.zahakj.tandem.ui

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import android.content.Context
import android.util.Log
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateMapOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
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
import io.github.zahakj.tandem.data.PlayBoard
import io.github.zahakj.tandem.data.PlayIdea
import io.github.zahakj.tandem.data.PlayKind
import io.github.zahakj.tandem.data.PlayNext
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.PlayNote
import io.github.zahakj.tandem.data.PlaySay
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolLook
import io.github.zahakj.tandem.data.ToolPlan
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.UpNextEntry
import io.github.zahakj.tandem.data.WeekStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Play next, one page: what to play for the time there is, and your own list. The ideas, their reasons and what is
 * left out come from data/PlayNext.kt by way of PlayNextPicks; nothing here decides what to suggest. How it is laid
 * out is a choice (data/ToolStore.kt, ui/ToolChange.kt), drawn in PlayNextParts.kt.
 *
 * The page is state, not focus: the D-pad, A and B are caught in the activity (onKey) and every other button ahead
 * of the screen under it (onButton), so a press changes what shows in the same frame's composition. The ideas are
 * made before the page opens, its pictures decoded ahead.
 */

/**
 * The three places as one: Play next, the Journal and Achievements. They are pages over the home with their own
 * state, so what puts every page away (Home, a game starting, another screen opening) asks here.
 */
object Places {
    val open: Boolean get() = PlayNextUi.open || JournalUi.open || AchievementsUi.open || PlayPageUi.open

    fun closeAll() {
        JournalUi.close(); AchievementsUi.close(); PlayNextUi.close(); PlayPageUi.close()
        AchievementAccounts.close()
    }

    /** Another screen opens. A place that went there itself waits under it; one that did not is put away. */
    fun routeChanges() {
        if (JournalUi.open && !JournalUi.away) JournalUi.close()
        if (AchievementsUi.open && !AchievementsUi.away) AchievementsUi.close()
        if (PlayNextUi.open && !PlayNextUi.away) PlayNextUi.close()
        if (PlayPageUi.open && !PlayPageUi.away) PlayPageUi.close()
    }
}

/**
 * The screens a place fills, all of the way there: what is behind it isn't drawn ([underPlaces]). It is seen by nobody, and
 * drawn at every frame of a place's own motion it took as long as the place itself.
 */
internal object PlaceCover {
    private val whole = Array(2) { io.github.zahakj.tandem.data.mutableIntStateOf(0) }
    private val quiet = io.github.zahakj.tandem.data.mutableIntStateOf(0)

    fun covers(slot: ScreenSlot): Boolean = whole[slot.ordinal].intValue > 0

    /** Every screen in use is under a place in which nothing moves by itself: the clock of such motion can rest ([Ambient]). */
    val still: Boolean get() = quiet.intValue > 0 && quiet.intValue >= if (ScreenRoles.alone) 1 else 2

    /** [turns]: the place comes and goes over time. [opaque]: leaving, its cover still hides everything. */
    @Composable
    fun Cover(slot: ScreenSlot, on: Boolean, still: Boolean, turns: Boolean, opaque: () -> Boolean) {
        // Leaving, what is behind comes back a frame or two later, one screen after the other, while the cover is still
        // whole; its motion goes on once the place has gone. All of it in the press's own frame made that one late.
        var lingers by remember { mutableStateOf(false) }
        var rests by remember { mutableStateOf(false) }
        LaunchedEffect(on) {
            if (on) { lingers = true; rests = true }
            else if (lingers) {
                var left = if (slot == ScreenSlot.Bottom) 2 else 1
                do withFrameNanos { } while (--left > 0 && opaque())
                lingers = false
            }
        }
        if (on || lingers && turns) DisposableEffect(slot) { whole[slot.ordinal].intValue++; onDispose { whole[slot.ordinal].intValue-- } }
        if ((on || rests) && still) DisposableEffect(Unit) { quiet.intValue++; onDispose { quiet.intValue-- } }
    }
}

/** What stands behind the places on this screen: neither drawn nor read aloud while one fills it (what is see-through all the way isn't). It stays composed, so it is there at once. */
@Composable
internal fun Modifier.underPlaces(): Modifier {
    val slot = LocalScreenSlot.current
    return graphicsLayer { alpha = if (PlaceCover.covers(slot)) 0f else 1f }
}

/**
 * How a place comes and goes over what is behind it, on either screen: like a page change, what was there goes first
 * (under the night's own colour) and then the place comes; leaving, the place goes and then what is behind comes back.
 * The two are never read over each other. The lower screen's page is made a moment after the upper one's. No press waits
 * for either: a place takes its buttons beside its pages, not in them.
 */
/** What of a page shows in its first frame: enough to be there, as a page change has it. */
private const val PLACE_TRACE = 0.12f

/** How far what is behind a place goes under the cover: dim, never the whole way to dark. The rest goes as the page comes. */
private const val PLACE_DIM = 0.78f

/** The places on show or still leaving, on each screen: one coming over another hides it altogether. */
private val placesHeld = io.github.zahakj.tandem.data.mutableStateListOf<Pair<ScreenSlot, Any>>()

@Composable
fun PlaceTurn(showing: Boolean, modifier: Modifier = Modifier, still: Boolean = false, /** Start opens over it: it blurs behind the panel, as the home does. */ start: Boolean = false, content: @Composable () -> Unit) {
    // How far along the change is, 0 to 1, and which way it goes; [cover] and [page] are read from it while drawing.
    val along = remember { Animatable(1f) }
    var coming by remember { mutableStateOf(showing) }
    var held by remember { mutableStateOf(showing) }
    // Going while another place comes: that one covers what is behind by the time this page is gone, so this one's
    // cover goes a frame after its page and, whichever of the two is drawn on top, the one coming is not kept waiting.
    var handing by remember { mutableStateOf(false) }
    // Coming while another place goes (or lies under it): nothing of the home may show between the two.
    var over by remember { mutableStateOf(false) }
    val slot = LocalScreenSlot.current
    val token = remember { Any() }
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
        if (showing) { over = placesHeld.any { it.first == slot && it.second !== token }; held = true }
        along.snapTo(from.coerceIn(0f, 1f))
        along.animateTo(1f, tween((whole * (1f - along.value)).toInt(), easing = LinearEasing))
        if (!showing) held = false
    }
    if (!showing && !held) return
    val there by remember { androidx.compose.runtime.derivedStateOf { coming && along.value >= 1f } }
    PlaceCover.Cover(slot, there && showing, still, turns = whole > 0f) { coming || cover(along.value, false) >= 1f }
    androidx.compose.runtime.DisposableEffect(slot) { val e = slot to token; placesHeld.add(e); onDispose { placesHeld.remove(e) } }
    // Of two screens the lower one's page is made two frames after the other's, before either shows: both in one frame
    // made it late. Not when it would show by then, not for a place already leaving, and at once where nothing turns.
    var made by remember { mutableStateOf(slot != ScreenSlot.Bottom || ScreenRoles.alone || whole <= 0f || coming && along.value >= 1f) }
    if (!made && showing) LaunchedEffect(Unit) {
        var left = 2
        do withFrameNanos { } while (--left > 0 && along.value * whole < out)
        made = true
    }
    val night = Palette.NightDeep
    Box(modifier.menuBackdrop(enabled = start, start = true).drawBehind { drawRect(night, alpha = if (handing && !coming) (if (along.value * whole < out + 10f) 1f else 0f) else cover(along.value, coming) * (if (over) 1f else PLACE_DIM + (1f - PLACE_DIM) * (page(along.value, coming) * 2f).coerceAtMost(1f))) }) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = page(along.value, coming) }) {
            if (made) OnePlace(content)
            // Until then a finger reaches nothing of what is behind.
            else Box(Modifier.fillMaxSize().swallowTaps())
        }
    }
}


/** Play next's state and what its buttons do. */
object PlayNextUi {
    private const val TAG = "PlayNext"
    val plan: ToolPlan get() = ToolPlans.PlayNext

    /** Open, though perhaps waiting under a page it led to ([away]). */
    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** Not while another of the places stands over it. */
    val showing: Boolean get() = open && !away && !AchievementsUi.open && !JournalUi.open

    /** The ideas; null until they were first made. */
    var picks by mutableStateOf<PlayNextPicks.Picks?>(null)
        private set
    val board: PlayBoard get() = picks?.board ?: PlayBoard.Empty
    val spans: List<PlaySpan> get() = board.spans

    /** The length chosen: rows proven not to fit it step back. [PlaySpan.Any]: none is. */
    var span by mutableStateOf(PlaySpan.Any)
        private set
    /** The window the highlight is on, or was on last. */
    var at by mutableIntStateOf(1)
        private set
    /** Which idea of each length's line shows, by Surprise or by going along it. */
    private val picked = mutableStateMapOf<PlaySpan, Int>()

    /** Where the highlight is: on what leads the page (a window, the idea, your list side by side), or on row [row]. */
    enum class Area { Lead, Rows }
    var area by mutableStateOf(Area.Lead)
        private set
    var row by mutableIntStateOf(0)
        private set
    /** The game of your list in front, in the layout where the list leads. */
    var listAt by mutableIntStateOf(0)
        private set

    /** One line of the page: an entry of your list, or an idea ([entry] null). */
    class Row(val entry: UpNextEntry?, idea: PlayIdea?, val game: Game?) {
        val idea: PlayIdea? = idea?.said(game)
        val key: String get() = if (entry != null) entryKey(entry) else "idea:${idea?.key}"
    }

    /** An idea as a page may tell it: of a present neither why nor how long ([Game.said]). */
    private fun PlayIdea.said(g: Game?): PlayIdea = if (!NewWrap.hides(g)) this else copy(says = emptyList(), fits = emptySet(), misses = emptySet(), known = false, whole = 0, off = emptyMap())

    fun entryKey(e: UpNextEntry) = "list:${e.added}:${e.key ?: e.note}"

    val look: ToolLook get() = ToolsStore.of(plan)
    val layout: String get() = look.layout(plan)
    val reasons: Boolean get() = look.value(plan, ToolPlans.REASONS) == ToolChoice.ON

    /** Your list as it may be shown. */
    val list: List<Row> by io.github.zahakj.tandem.data.derivedStateOf { UpNext.shown().map { (e, g) -> Row(e, e.key?.let { board.listed[it] }, g) } }

    /** The ideas that show in what leads the page: none of them is under Ideas as well. */
    private fun leading(): Set<String> = when (layout) {
        ToolPlans.WINDOWS -> spans.mapNotNull { shown(it)?.key }.toSet()
        ToolPlans.ONE -> line().map { it.key }.toSet()
        else -> emptySet()
    }

    val ideas: List<Row> by io.github.zahakj.tandem.data.derivedStateOf {
        val lead = leading()
        val p = picks
        if (p == null) emptyList() else board.ideas(if (layout == ToolPlans.LIST) PlaySpan.Any else span).filter { it.key !in lead }.take(IDEAS).mapNotNull { i -> p.game(i)?.let { Row(null, i, it) } }
    }

    /** The rows as the D-pad goes down them: your list (where it doesn't lead), then the ideas. */
    val rows: List<Row> get() = (if (layout == ToolPlans.LIST) emptyList() else list) + ideas

    /** The ideas of the length chosen, as One at a time goes along them. */
    fun line(s: PlaySpan = span): List<PlayIdea> = board.line(s).take(PlayNext.EACH)
    fun index(s: PlaySpan = span): Int = (picked[s] ?: 0).coerceIn(0, (line(s).size - 1).coerceAtLeast(0))
    /** The idea that shows for [s]. */
    fun shown(s: PlaySpan): PlayIdea? = line(s).getOrNull(index(s))?.let { it.said(game(it)) }
    fun game(i: PlayIdea?): Game? = picks?.game(i)

    /** What the highlight is on. */
    val current: Row? get() = when {
        area == Area.Rows -> rows.getOrNull(row)
        layout == ToolPlans.LIST -> list.getOrNull(listAt)
        else -> shown(if (layout == ToolPlans.WINDOWS) spans[at.coerceIn(spans.indices)] else span)?.let { Row(null, it, game(it)) }
    }

    internal val hosts = PageHosts()
    private val ctx: Context? get() = hosts.ctx
    private var origin: Route? = null

    // ------------------------------------------------------------------------------------------- how fast

    /** Milliseconds from the press that opened the page to its first frame; -1 until known. */
    var openMs by mutableStateOf(-1f)
        private set
    /** The same from a press on the page. */
    var nextMs = -1f
        private set
    /** Counts the presses that changed what shows: a frame after it rose, that is drawn. */
    var turn by mutableIntStateOf(0)
        private set
    private var pressedAt = 0L
    private var opening = false

    private fun pressed(open: Boolean = false) { pressedAt = System.nanoTime(); opening = open; turn++ }

    internal fun drawn() {
        val ms = (System.nanoTime() - pressedAt) / 1e6f
        if (opening) { openMs = ms; Log.i(TAG, "open: first frame %.1f ms".format(ms)) } else { nextMs = ms; Log.i(TAG, "next: first frame %.1f ms".format(ms)) }
    }

    // ------------------------------------------------------------------------------------------- open and close

    /** Opens the page; [onList]: with the highlight on that entry of your list. */
    fun show(onList: UpNextEntry? = null) {
        if (!open) {
            peek()
            origin = Nav.route
            open = true
            Sounds.page()
        }
        away = false
        if (onList != null) aim(onList)
        pressed(open = true)
    }

    /** Your list, wherever the layout has it: what "Up next" opened. */
    fun showList(e: UpNextEntry? = null) = show(e ?: UpNext.shown().firstOrNull()?.first)

    private fun aim(e: UpNextEntry) {
        val i = list.indexOfFirst { it.entry == e }
        if (i < 0) return
        if (layout == ToolPlans.LIST) { area = Area.Lead; listAt = i } else { area = Area.Rows; row = i }
    }

    /** The page as it opens, made without opening it: what [PlayNextPreview] shows. */
    internal fun peek() {
        if (open) return
        picked.clear()
        moving = null; ToolMenu.drop(MENU)
        picks = PlayNextPicks.board()
        start()
    }

    /** Where the highlight begins in the layout there is. */
    private fun start() {
        area = Area.Lead; row = 0; listAt = 0
        at = 1
        if (layout == ToolPlans.WINDOWS) {
            if (shown(spans[1]) == null) at = spans.indices.firstOrNull { shown(spans[it]) != null } ?: 1
            span = spans[at]
        } else span = PlaySpan.Any
        if (layout == ToolPlans.LIST && list.isEmpty() && ideas.isNotEmpty()) area = Area.Rows
    }

    fun close() {
        if (!open) return
        if (ToolChange.inTool) ToolChange.drop()
        open = false; away = false; origin = null; moving = null; ToolMenu.drop(MENU)
    }

    /** The route under the page changed: away while it is another, back when it is the one the page opened over. */
    internal fun routeIs(route: Route) {
        if (!open) return
        if (away && route == origin) { away = false; refresh() }
    }

    /** Makes the ideas again, keeping what the highlight is on where it still is. */
    internal fun refresh() {
        val was = if (area == Area.Rows) rows.getOrNull(row)?.key else null
        val leads = spans.associateWith { shown(it)?.key }
        val i = spans.indexOf(span)
        picks = PlayNextPicks.board()
        // Other lengths were chosen: the one in the same place stands for it.
        if (span != PlaySpan.Any && span !in spans) span = spans.getOrElse(i) { spans[1] }
        picked.clear()
        for ((s, k) in leads) line(s).indexOfFirst { it.key == k }.let { if (it > 0) picked[s] = it }
        settle(was)
    }

    /** The highlight on something that is there: on [key] when it still is. */
    private fun settle(key: String? = null) {
        listAt = listAt.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        if (area != Area.Rows) return
        val all = rows
        val same = key?.let { k -> all.indexOfFirst { it.key == k } } ?: -1
        row = if (same >= 0) same else row.coerceIn(0, (all.size - 1).coerceAtLeast(0))
        if (all.isEmpty()) area = Area.Lead
    }

    /** Another layout or choice was put on ([ToolChange]): the same page in it, from its beginning. */
    internal fun relaid(layoutToo: Boolean) {
        if (picks == null) return
        picks = PlayNextPicks.board()
        picked.clear()
        if (layoutToo || span != PlaySpan.Any && span !in spans) start() else settle()
    }

    // ------------------------------------------------------------------------------------------- what the buttons do

    private fun rtl() = io.github.zahakj.tandem.Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    /** Chooses length [s] (a tap on its chip, or a step). */
    fun choose(s: PlaySpan) {
        if (s == span) return
        val was = if (area == Area.Rows) rows.getOrNull(row)?.key else null
        span = s
        spans.indexOf(s).let { if (it >= 0) at = it }
        settle(was)
        pressed()
        Sounds.toggle()
    }

    /** The length [by] after this one, Any before the shortest. False at either end. */
    private fun stepSpan(by: Int): Boolean {
        // The three windows are the lengths; any time is a choice where one game shows at a time.
        val all = if (layout == ToolPlans.WINDOWS) spans else listOf(PlaySpan.Any) + spans
        val to = all.getOrNull(all.indexOf(span) + by) ?: return false
        choose(to)
        return true
    }

    /** Another idea of the line: [by] 1 the next, -1 the one before. */
    fun step(by: Int) {
        val n = line().size
        if (n < 2) { if (n == 1) Sounds.error(); return }
        picked[span] = (index() + by + n) % n
        pressed()
        Sounds.move()
    }

    /** Shows idea [i] for its length (a tap on one of those that also fit). */
    fun goTo(s: PlaySpan, i: Int) {
        if (i !in line(s).indices) return
        picked[s] = i
        area = Area.Lead
        if (layout == ToolPlans.WINDOWS) spans.indexOf(s).let { if (it >= 0) at = it }
        span = s
        pressed()
        Sounds.move()
    }

    /** A tap on window [i]: onto it, and again plays. */
    fun tapWindow(i: Int) {
        if (area == Area.Lead && at == i && span == spans[i]) { play(); return }
        area = Area.Lead; at = i; span = spans[i]
        pressed()
        Sounds.move()
    }

    /** A tap on row [i]: onto it, and again plays. */
    fun tapRow(i: Int) {
        if (area == Area.Rows && row == i) { press(); return }
        if (i !in rows.indices) return
        area = Area.Rows; row = i
        pressed()
        Sounds.move()
    }

    fun tapList(i: Int) {
        if (area == Area.Lead && listAt == i) { press(); return }
        if (i !in list.indices) return
        area = Area.Lead; listAt = i
        pressed()
        Sounds.move()
    }

    /** A: plays the game, or opens a note to be written again. */
    private fun press() {
        val r = current ?: run {
            // Nothing on your list and nothing else to be on: the obvious thing is to add something.
            if (layout == ToolPlans.LIST && area == Area.Lead) { Sounds.select(); UpNext.ask() } else Sounds.error()
            return
        }
        if (r.game == null && r.entry?.note != null) { Sounds.select(); UpNext.editNote(r.entry) } else play()
    }

    fun play() {
        val g = current?.game ?: run { Sounds.error(); return }
        val c = ctx ?: return
        close()
        Launcher.launch(Host.activity ?: c, g)
    }

    /** X: an idea stays away for a few days and the next takes its place; a game of your list, where the list leads, is taken off. */
    private fun x() {
        val r = current ?: run { Sounds.error(); return }
        if (r.entry != null) { if (layout == ToolPlans.LIST) takeOff(r) else Sounds.error(); return }
        notNow(r)
    }

    private fun notNow(r: Row) {
        val key = r.idea?.key ?: return
        PlayNextPicks.notNow(key)
        picks = PlayNextPicks.board()
        settle()
        pressed()
        Sounds.back()
    }

    /** Puts an idea at the end of your list. */
    fun add(r: Row) {
        val g = r.game ?: return
        if (UpNext.contains(g)) return
        UpNext.toggle(g)
        refresh()
        Sounds.toggle()
        pressed()
    }

    private fun takeOff(r: Row) {
        val e = r.entry ?: return
        UpNext.removeWithUndo(e, r.game?.let { Tx.s(R.string.apps_upnext_took_off, NewWrap.name(it)) } ?: Tx.s(R.string.apps_upnext_took_off_note))
        refresh()
        Sounds.back()
        pressed()
    }

    /** Lands on another idea, by the reel of covers; where your list leads, on another game of it. */
    private fun surprise() {
        val p = picks ?: return
        val onto = if (layout == ToolPlans.LIST) list.indices.filter { it != listAt && list[it].game != null }.randomOrNull()?.also { listAt = it }?.let { list[it].game }
        else {
            val of = if (layout == ToolPlans.WINDOWS) spans else listOf(span)
            val now = current?.idea?.key
            of.flatMap { s -> line(s).mapIndexed { i, idea -> Triple(s, i, idea) } }.filter { it.third.key != now }.randomOrNull()?.let { (s, i, idea) ->
                picked[s] = i; span = s
                spans.indexOf(s).let { if (it >= 0) at = it }
                p.game(idea)
            }
        }
        if (onto == null) { Sounds.error(); return }
        area = Area.Lead
        pressed()
        SlotSpin.roll(onto, NewWrap.told(Collections.visibleGames()))
    }

    // ------------------------------------------------------------------------------------------- moving in your list

    /** The entry being moved, and the list as it was, for B. */
    var moving by mutableStateOf<UpNextEntry?>(null)
        private set
    private var movedFrom: List<UpNextEntry> = emptyList()

    private fun lift(e: UpNextEntry) { moving = e; movedFrom = PlayNextStore.list; aim(e); Sounds.select() }

    /** Moves [e] to where [to] is now, past anything of the list that isn't shown. */
    fun moveTo(e: UpNextEntry, to: Int) {
        val target = list.getOrNull(to)?.entry ?: return
        val all = PlayNextStore.list
        if (target == e) return
        PlayNextStore.move(all.indexOf(e), all.indexOf(target))
        aim(e)
    }

    private fun carry(by: Int) {
        val e = moving ?: return
        val i = list.indexOfFirst { it.entry == e }
        if (i + by !in list.indices) { Sounds.error(); return }
        moveTo(e, i + by)
        Sounds.move()
    }

    private fun putDown(keep: Boolean) {
        val e = moving ?: return
        if (!keep) { val was = movedFrom; PlayNextStore.updateList { l -> if (l.toSet() == was.toSet()) was else l }; aim(e); Sounds.back() } else Sounds.confirm()
        moving = null
    }

    // ------------------------------------------------------------------------------------------- the Y menu

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "playnext"

    fun openMenu() {
        val r = current
        val e = r?.entry
        ToolMenu.open(MENU, buildList {
            if (e != null) {
                if (list.size > 1) add(MenuAction("move", Tx.s(R.string.playnext_menu_move), Glyph.Move, Palette.Sky) { lift(e) })
                if (r.game == null && e.note != null) add(MenuAction("edit", Tx.s(R.string.playnext_menu_note), Glyph.Pencil, Palette.Butter) { UpNext.editNote(e) })
                add(MenuAction("off", Tx.s(R.string.playnext_menu_off), Glyph.Close, Palette.Peach) { takeOff(r) })
            } else if (r?.game != null) {
                add(MenuAction("on", Tx.s(R.string.playnext_menu_on), Glyph.Plus, Palette.Mint) { add(r) })
                add(MenuAction("later", Tx.s(R.string.playnext_hint_not_now), Glyph.Clock, Palette.Sky) { notNow(r) })
            }
            add(MenuAction("write", Tx.s(R.string.widgets_act_add_upnext), Glyph.Search, Palette.Sky) { UpNext.ask() })
            if (list.any { UpNext.played(it.entry!!, it.game) }) add(MenuAction("played", Tx.s(R.string.apps_upnext_clear_played), Glyph.Checklist, Palette.Lavender) {
                val n = UpNext.clearPlayed()
                Toasts.show(Tx.p(R.plurals.apps_upnext_cleared, n)); refresh()
            })
            add(MenuAction("layout", Tx.s(R.string.tools_change), Glyph.Sliders, Palette.Butter) { changeLayout() })
        }, r?.let { it.game?.let { NewWrap.name(it) } ?: it.entry?.note })
    }

    /** Change layout, from the Y menu or from Tandem's own panel. */
    fun changeLayout() {
        if (!open) return
        moving = null
        ToolChange.show(plan)
    }

    // ------------------------------------------------------------------------------------------- keys

    /** The places after this one: the Journal and Achievements. B there goes back to where the places were opened from. */
    fun goPlace(i: Int) {
        when (i) {
            1 -> { close(); JournalUi.show() }
            2 -> { close(); AchievementsUi.show() }
        }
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
        if (ToolMenu.onKey(code, down, repeat)) return true
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) pad(if (rtl()) -dx else dx, dy); return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; a() }
        return true
    }

    private fun a() = when {
        ToolChange.inTool -> ToolChange.a()
        moving != null -> putDown(keep = true)
        else -> press()
    }

    private fun pad(dx: Int, dy: Int) {
        if (ToolChange.inTool) { ToolChange.pad(dx, dy); return }
        if (moving != null) { carry(if (area == Area.Rows) dy else dx); return }
        if (area == Area.Rows) {
            // Beside the rows Left and Right choose the length, so what fits it is seen where one is.
            if (dx != 0) { if (layout != ToolPlans.LIST) stepSpan(dx); return }
            val to = row + dy
            if (to < 0) { area = Area.Lead; if (layout == ToolPlans.WINDOWS && span == PlaySpan.Any) span = spans[at]; pressed(); Sounds.move() }
            else if (to in rows.indices) { row = to; pressed(); Sounds.move() }
            return
        }
        when (layout) {
            ToolPlans.WINDOWS -> if (dx != 0) {
                val to = at + dx
                if (to in spans.indices) { at = to; span = spans[to]; pressed(); Sounds.move() }
            } else if (dy > 0) enterRows()
            ToolPlans.ONE -> if (dx != 0) step(dx) else if (!stepSpan(dy) && dy > 0) enterRows()
            else -> if (dx != 0) {
                val to = listAt + dx
                if (to in list.indices) { listAt = to; pressed(); Sounds.move() }
            } else if (dy > 0) enterRows()
        }
    }

    private fun enterRows() {
        if (rows.isEmpty()) return
        area = Area.Rows; row = 0
        pressed()
        Sounds.move()
    }

    fun back() {
        when {
            ToolChange.inTool -> ToolChange.b()
            moving != null -> putDown(keep = false)
            else -> { Sounds.back(); close() }
        }
    }

    /** Every other button while the page shows. True when the press was used up. */
    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (SlotSpin.spin != null) return true
        // A screenshot and a clip are as everywhere.
        if (b == Button.Screenshot || b == Button.Clip) return false
        if (ToolChange.inTool) return ToolChange.onButton(b)
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        if (moving != null) return true
        when (b) {
            Button.X -> x()
            Button.Select -> surprise()
            Button.R1 -> goPlace(1)
            Button.L1 -> goPlace(2)
            Button.Y -> openMenu()
            // Tandem's own panel, as everywhere; Change layout is its first row here.
            Button.Start -> return false
            else -> Unit
        }
        return true
    }

    /** Ideas under your list, at most. */
    private const val IDEAS = 8
}

// ---------------------------------------------------------------------------------------------------- words

/** Play next in words, in the language of the moment. */
object PlayText {
    fun kind(k: PlayKind): String = Tx.s(
        when (k) {
            PlayKind.Carry -> R.string.playnext_kind_carry
            PlayKind.Near -> R.string.playnext_kind_near
            PlayKind.Fresh -> R.string.playnext_kind_fresh
            PlayKind.Done -> R.string.playnext_kind_done
        },
    )

    fun color(k: PlayKind): Color = when (k) {
        PlayKind.Carry -> Palette.Mint
        PlayKind.Near -> Palette.Butter
        PlayKind.Fresh -> Palette.Sky
        PlayKind.Done -> Palette.Lavender
    }

    fun span(s: PlaySpan): String = Tx.s(
        when (s) {
            PlaySpan.Any -> R.string.playnext_time_any
            PlaySpan.Short -> R.string.playnext_time_short
            PlaySpan.Hours -> R.string.playnext_time_hours
            PlaySpan.Evening -> R.string.playnext_time_evening
            PlaySpan.Ten -> R.string.playnext_time_ten
            PlaySpan.Half -> R.string.playnext_time_half
            PlaySpan.Hour -> R.string.playnext_time_hour
        },
    )

    /** A rough time ("About ..."), written like every other time on these pages. */
    internal fun about(seconds: Int) = formatPlayLong(StatsText.roughly(seconds.toLong(), down = false).coerceAtLeast(60))

    /** A number and its short unit stay on one line. */
    private val unit = Regex("(\\d) (?=\\p{L}{1,4}(?!\\p{L}))")

    fun say(s: PlaySay): String = unit.replace(said(s), "$1\u00A0")

    private fun said(s: PlaySay): String = when (s) {
        is PlaySay.Last -> when {
            s.days == 0 -> Tx.s(R.string.playnext_say_last_today)
            s.days == 1 -> Tx.s(R.string.playnext_say_last_yesterday)
            s.days < 14 -> Tx.p(R.plurals.playnext_say_last_days, s.days, s.days)
            else -> Tx.p(R.plurals.playnext_say_last_weeks, s.days / 7, s.days / 7)
        }
        PlaySay.Begun -> Tx.s(R.string.playnext_say_begun)
        is PlaySay.Left -> Tx.s(R.string.playnext_say_left, about(s.seconds), about(s.whole))
        is PlaySay.Sittings -> Tx.s(R.string.playnext_say_sittings, formatPlayLong(maxOf(60, s.seconds).toLong()))
        is PlaySay.Trophies -> Tx.p(R.plurals.playnext_say_trophies, s.left, s.left)
        PlaySay.Unstarted -> Tx.s(R.string.playnext_say_unstarted)
        is PlaySay.Series -> Tx.s(R.string.playnext_say_series, s.finished)
        is PlaySay.Maker -> Tx.s(R.string.playnext_say_maker, s.finished)
        is PlaySay.Added -> if (s.days == 0) Tx.s(R.string.playnext_say_added_today) else Tx.p(R.plurals.playnext_say_added, s.days, s.days)
        is PlaySay.Waiting -> Tx.s(R.string.playnext_say_waiting, Dates.text(s.since, DateKind.MonthYear))
        is PlaySay.Whole -> Tx.s(R.string.playnext_say_whole, about(s.seconds))
        // The length stays in one piece: "1 h" on one line and "8 min" on the next read as two.
        is PlaySay.Closest -> formatPlayLong(maxOf(60, s.seconds).toLong()).replace(' ', '\u00A0').let { Tx.s(if (s.aTime) R.string.playnext_say_closest_time else R.string.playnext_say_closest, it) }
        PlaySay.Finished -> Tx.s(R.string.playnext_say_finished)
    }

    /** [say] as a label under a name: short, without the sentence's full stop. */
    fun fact(s: PlaySay): String =
        if (s is PlaySay.Sittings) unit.replace(Tx.s(R.string.playnext_say_sittings_short, formatPlayLong(maxOf(60, s.seconds).toLong())), "$1\u00A0")
        else say(s).trimEnd('.', '。')

    fun note(n: PlayNote): String = Tx.s(
        when (n) {
            PlayNote.NoGames -> R.string.playnext_note_none
            PlayNote.NothingFits -> R.string.playnext_note_nothing
            PlayNote.NoMore -> R.string.playnext_note_no_more
            PlayNote.OnList -> R.string.playnext_note_on_list
            PlayNote.AllSetAside -> R.string.playnext_note_aside
        },
    )
}

// ---------------------------------------------------------------------------------------------------- main screen

/**
 * Play next on the main screen. Always there, so it can get ready: the games as the picker wants them whenever the
 * library changes, and the pictures of the first ideas decoded before the page is asked for.
 */
@Composable
fun PlayNextHost() {
    val ctx = LocalContext.current
    PlayNextUi.hosts.Here()
    var room by remember { mutableStateOf(IntSize.Zero) }
    val strict = LocalScreenSlot.current == ScreenSlot.Bottom
    Box(Modifier.fillMaxSize().onSizeChanged { room = it })
    val libs = Libraries.all
    val view = Privacy.view
    val kept = PlayNextStore.state
    val no = WeekStore.state.notForMe
    val look = PlayNextUi.look
    LaunchedEffect(libs, view, kept, no, look, room, strict) {
        if (room == IntSize.Zero) return@LaunchedEffect
        snapshotFlow { Store.meta }.collectLatest {
            // Something the ideas are made of changed while they show: they are made again under the highlight.
            if (PlayNextUi.showing) PlayNextUi.refresh()
            withContext(Dispatchers.Default) {
                runCatching { PlayNextPicks.warm() }
                val made = runCatching { PlayNextPicks.board(look) }.getOrNull() ?: return@withContext
                warmArt(ctx, made.board.spans.mapNotNull { made.game(made.board.lead(it)) }, room, strict)
            }
        }
    }
    val showing = PlayNextUi.showing
    // Made as the page comes up: a home drawn anew since the start would else have B before it.
    if (showing) BackHandler(!Nav.overlayOpen) { PlayNextUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> PlayNextUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { PlayNextUi.routeIs(route) }
    // One at a time: the ideas on either side of the one in view, ready before they are asked for.
    val near = if (showing && PlayNextUi.layout == ToolPlans.ONE) PlayNextUi.line().let { l -> val at = PlayNextUi.index(); listOf(at, at + 1, at - 1).mapNotNull { l.getOrNull(it)?.let(PlayNextUi::game) } } else emptyList()
    LaunchedEffect(near.map { it.key }, room) {
        if (near.isNotEmpty() && room != IntSize.Zero) withContext(Dispatchers.Default) { warmArt(ctx, near, room, strict) }
    }
    PlaceTurn(showing, Modifier.fillMaxSize(), start = true) {
        ToolStage(ToolChange.inTool) { PlayNextPage() }
    }
}

/** Make it yours, on Tools: the page itself over the home, in the layout being tried. A tap on it goes nowhere. */
@Composable
fun PlayNextPreview() {
    val up = Studio.toolHeld == PlayNextUi.plan && !PlayNextUi.open
    LaunchedEffect(up) { if (up) PlayNextUi.peek() }
    // What the panel, Undo or Before and after put on.
    val look = PlayNextUi.look
    LaunchedEffect(look) { if (up) PlayNextUi.relaid(true) }
    ToolPreview(up && PlayNextUi.picks != null) { PlayNextPage() }
}

/** A tool's [page] over the home while Make it yours is on it. A tap on it goes nowhere. */
@Composable
internal fun ToolPreview(up: Boolean, page: @Composable () -> Unit) {
    // Beside the panel on one screen it stands where the home does.
    val step = StudioStep.of[LocalScreenSlot.current.ordinal]
    val beside = ScreenRoles.alone
    AnimatedVisibility(
        up,
        Modifier.fillMaxSize().graphicsLayer { if (beside) { scaleX = step.scale(); scaleY = scaleX; translationY = step.shift(); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(step.pivot(), 0f) } },
        enter = fadeIn(Motion.fade(160)), exit = fadeOut(Motion.fade(Motion.turnOutMs))) {
        page()
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } })
    }
}

/** Chooses and decodes the wide picture of each of [games] for a [room] this size. Off the main thread. */
internal fun warmArt(ctx: Context, games: List<Game>, room: IntSize, strict: Boolean) {
    val loader = coil.Coil.imageLoader(ctx)
    for (g in games) runCatching {
        val cands = Libraries.of(g)?.screenBackdrops(g, strict).orEmpty()
        val choice = ArtPick.choose(cands, room.width, room.height, strict) ?: return@runCatching
        loader.enqueue(sizedRequest(ctx, choice.file, maxOf(room.width, room.height)))
    }
}

/** The text style in use with lines of even length, so no word is left alone on the last one. */
@Composable
internal fun balanced() = androidx.compose.material3.LocalTextStyle.current.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)
