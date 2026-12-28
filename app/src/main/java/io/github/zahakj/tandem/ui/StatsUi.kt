package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.CalendarSystem
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameShot
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.JournalDay
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.Change
import io.github.zahakj.tandem.data.Daypart
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Mounts
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.PlayStatus
import io.github.zahakj.tandem.data.StatPage
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTime
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.StatsStories
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlans
import kotlin.math.min
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clipToBounds
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.playStatus
import io.github.zahakj.tandem.everPlayed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle

/*
 * Stats: how much was played, on which days and against the time before. The top screen has the picture (a layout:
 * the range, the hills or the hours) with the figures beside it; the other has the games ranked. On one screen the two
 * stand side by side. L1 and R1 go between week, month and year, left and right to earlier ones, up and down through
 * the games. Under Y: all time, by system, the library by status, the picture as a file and the spreadsheet.
 * data/StatsRange.kt owns the times and decides what may be said; all sums are the Journal's. Like Play next it is a
 * page over the home, driven by its own state.
 */

/** One thing that stands in the picture and in the list. */
internal class Hill(
    val key: String, val name: String, val amount: Long, val value: String, val sub: String,
    /** Its game, for its picture and its color; or the color itself. */
    val game: Game? = null, val color: Color? = null,
    /** What [sub] says: more than before (1), less (-1), neither (0). */
    val way: Int = 0,
    /** [value] where there is little room. */
    val short: String = value,
    /** Said after [sub] where the picked one is told in full. */
    val more: String = "",
    val act: (() -> Unit)? = null,
)

/** What a view of Stats shows. */
internal class StatView(
    val title: String, val hills: List<Hill>, val facts: List<Pair<String, String>> = emptyList(),
    /** The large figure, and the lines under it: against the time before (and which way), and how many games and days. */
    val figure: String = "", val change: String? = null, val way: Int = 0, val line: String = "",
    /** [change] where there is little room: "+1 h 35 min". */
    val less: String? = null,
    /** The time before and its total. */
    val before: String? = null,
    /** The dates it covers. */
    val dates: String = "",
    /** What A does on a row, as its hint says it. */
    val hint: String? = null,
    /** Said when there is nothing. */
    val none: String = "", val noneMore: String = "",
    /** In the empty list's place: what to do for something to come there. */
    val how: String? = null,
    val page: StatPage? = null,
    /** A status's games: each with its picture behind the figures. */
    val games: Boolean = false,
    /** [line] says what to do here, and is there in full however many lines it takes. */
    val tip: Boolean = false,
)

/**
 * What Stats draws from. Hidden games stay out of it while they are hidden. It is worked out beside the page whenever the
 * play data changes, open or not, so the page opens on what is known already; [version] counts only what really differs.
 */
object StatsData {
    var version by mutableIntStateOf(0)
        private set

    /** What everything here is worked out from. */
    private class From(val sessions: List<PlaySession>, val meta: Map<String, GameMeta>, val libs: List<PlatformLibrary>?, val own: Any, val view: Any, val today: LocalDate, val zone: ZoneId) {
        /** The same games may be told of, on the same day. */
        fun near(o: From) = view == o.view && today == o.today && zone == o.zone
        fun same(o: From) = sessions === o.sessions && meta === o.meta && libs === o.libs && own == o.own && near(o)

        companion object {
            fun now() = From(HomeStore.sessions, Store.meta, Libraries.all, OwnStore.data, Privacy.view, JournalData.clock?.invoke() ?: LocalDate.now(JournalData.zone), JournalData.zone)
        }
    }

    private class Made(val sessions: List<PlaySession>, val days: Map<LocalDate, JournalDay>, val games: List<Game>, val byKey: Map<String, Game>, val perGame: Map<String, Long>, val today: LocalDate) {
        val mounts = Mounts(days, today)
    }

    @Volatile private var from: From? = null
    @Volatile private var made = Made(emptyList(), emptyMap(), emptyList(), emptyMap(), emptyMap(), LocalDate.now())

    internal val sessions: List<PlaySession> get() = made.sessions
    /** The days with play, every game of them. */
    internal val days: Map<LocalDate, JournalDay> get() = made.days
    internal val games: List<Game> get() = made.games
    internal val byKey: Map<String, Game> get() = made.byKey
    /** How long each game was played, the ones that are gone too ([PlayFacts.perGame]). */
    internal val perGame: Map<String, Long> get() = made.perGame
    internal val today: LocalDate get() = made.today
    internal val mounts: Mounts get() = made.mounts

    private fun make(f: From): Made {
        val sessions = f.sessions.filter { Privacy.canShowKey(it.k) }
        return Made(sessions, JournalDays.byDay(sessions, f.zone).filterKeys { it <= f.today }, Libraries.games.filter { Privacy.canShow(it) }, Libraries.games.associateBy { it.key }, PlayFacts.perGame(), f.today)
    }

    /** Whether [next], worked out from [now], says anything that is not known yet. */
    private fun differs(now: From, next: Made): Boolean {
        val f = from ?: return true
        val m = made
        return !f.near(now) || f.own != now.own || m.sessions != next.sessions || m.perGame != next.perGame || m.games != next.games || next.games.any { f.meta[it.key] != now.meta[it.key] }
    }

    private fun put(now: From, next: Made, differs: Boolean) {
        from = now
        if (differs) { made = next; version++ }
    }

    /** All of it, at once. */
    fun gather() {
        val now = From.now()
        val next = make(now)
        put(now, next, differs(now, next))
    }

    /** For the page as it opens: what is known stands, unless nothing is, it is of another day, or a game in it was hidden since. */
    internal fun ready() {
        val f = from
        val now = From.now()
        if (f == null || !f.near(now) || !f.same(now) && !(games.all { Privacy.canShow(it) } && perGame.keys.all { Privacy.canShowKey(it) })) gather()
    }

    /** Works it out again off the main thread, if anything it comes from has changed. */
    internal suspend fun refresh() {
        val had = from
        val now = From.now()
        if (had?.same(now) == true) return
        val (next, differs) = withContext(Dispatchers.Default) { make(now).let { it to differs(now, it) } }
        // A game was hidden, or the page opened, while this was being added up: that is taken care of there.
        if (from === had && Privacy.view == now.view && Store.meta === now.meta) put(now, next, differs)
    }
}

/** How Stats is laid out. */
internal object StatsLook {
    private val look get() = ToolsStore.of(ToolPlans.Stats)
    /** One of the plan's layouts. */
    val id: String get() = look.layout(ToolPlans.Stats)
    val opensOn: StatSpan get() = span(look.value(ToolPlans.Stats, ToolPlans.OPENS))
    /** The time before is drawn behind, and what changed is said. */
    val before: Boolean get() = look.value(ToolPlans.Stats, ToolPlans.BEFORE) == ToolChoice.ON

    fun span(id: String): StatSpan = when (id) { "month" -> StatSpan.Month; "year" -> StatSpan.Year; else -> StatSpan.Week }
}

object StatsUi {
    /** One step in from the week, month and year. */
    sealed interface Step {
        data object All : Step
        data object Systems : Step
        data object Library : Step
        data class Status(val id: String) : Step
    }

    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The Journal or Trophies opened from a row stand over it; B there comes back here. */
    val showing: Boolean get() = open && !away && !JournalUi.open && (!TrophiesUi.open || overTrophies)

    /** Opened from Trophies, on [entry]: B there goes back to them, and to what stood here before ([was]). */
    private class Lent(val entry: Step, val was: (() -> Unit)?)
    private var lent by mutableStateOf<Lent?>(null)
    internal val overTrophies: Boolean get() = open && lent != null
    private var origin: Route? = null

    var span by mutableStateOf(StatSpan.Week)
        private set
    /** How many weeks, months or years before this one. */
    var back by mutableIntStateOf(0)
        private set
    var step by mutableStateOf<Step?>(null)
        private set
    var at by mutableIntStateOf(0)
        private set
    /** The player went to a game in the list: its part of the picture is lit. */
    var picked by mutableStateOf(false)
        private set
    private var kept = ArrayList<Int>()

    internal const val TOP = "top"
    internal const val UNSORTED = "unsorted"

    internal var ctx: Context? = null
    /** The scene in view, as the page last made it: what the keys move in. */
    internal var scene: StatView? = null

    private val size: Int get() = scene?.hills?.size ?: 0
    internal val hill: Hill? get() = scene?.hills?.getOrNull(at)
    val time: StatTime get() = StatTimes.back(span, back, StatsData.today, JournalData.first)
    /** There is play before the time in view. */
    val earlier: Boolean get() = StatsData.mounts.days.firstOrNull()?.let { it.from < time.from } ?: false

    fun show() {
        if (open) { away = false; return }
        fresh()
        origin = Nav.route
        away = false
        open = true
        Sounds.page()
    }

    /** The games finished, over Trophies; every status when none is. */
    internal fun showFinished() {
        val entry = if (io.github.zahakj.tandem.Libraries.games.any { it.meta.playStatus?.beaten == true }) Step.Status(GameStatus.Finished.id) else Step.Library
        val s = step; val a = at; val k = ArrayList(kept)
        val was = if (open) ({ step = s; at = a; picked = false; kept = k }) else null
        // One over the other, never three: what is under Trophies then is the home.
        JournalUi.close()
        if (!open) { fresh(); origin = Nav.route; open = true }
        away = false; ToolMenu.drop(MENU)
        lent = Lent(entry, was)
        step = entry; at = 0; picked = false; kept = ArrayList()
        Sounds.page()
    }

    private fun giveBack() {
        val l = lent ?: return
        lent = null
        l.was?.invoke() ?: close()
    }

    private fun fresh() {
        StatsData.ready()
        span = StatsLook.opensOn; back = 0; step = null; at = 0; picked = false; kept.clear()
        scene = null; ToolMenu.drop(MENU)
    }

    /** The page as it opens, made without opening it: what [StatsPreview] shows. */
    internal fun peek() { if (!open) fresh() }

    /** Another layout or choice was put on ([ToolChange]): what it opens on is seen at once. */
    internal fun relaid() {
        if (span != StatsLook.opensOn || step != null) { span = StatsLook.opensOn; back = 0; step = null; kept.clear() }
        at = 0; picked = false
    }

    /** Change layout, from the Y menu or from Tandem's own panel. */
    fun changeLayout() {
        if (!open) return
        ToolChange.show(ToolPlans.Stats)
    }

    fun close() {
        if (!open) return
        if (ToolChange.inTool) ToolChange.drop()
        ToolMenu.drop(MENU)
        open = false; away = false; origin = null; sheet = false; lent = null
        shown(0)
    }

    private var pages = 0
    /** Pages of Stats on a screen: once it is closed and the last has gone, so have its pictures. */
    internal fun shown(by: Int) {
        pages += by
        if (pages > 0 || open) return
        Peaks.clear(); StatsArt.clear(); StatsAhead.clear()
    }

    internal fun routeIs(route: Route) {
        if (open && away && route == origin) away = false
    }

    internal fun made(s: StatView) {
        scene = s
        val to = at.coerceIn(0, (s.hills.size - 1).coerceAtLeast(0))
        if (to != at) at = to
    }

    private fun rtl() = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    /** [to] with the same days in it: from a week to its month, from a month to the week it ends with or today's. */
    fun pickSpan(to: StatSpan) {
        if (to == span && step == null) return
        val held = time
        val day = if (StatsData.today in held) StatsData.today else held.to
        span = to; back = StatTimes.stepsTo(to, day, StatsData.today, JournalData.first)
        step = null; at = 0; picked = false; kept.clear()
        Sounds.select()
    }

    /** By [by] weeks, months or years: -1 is the one before. */
    fun turn(by: Int) {
        if (step != null) return
        val to = back - by
        if (to < 0 || by < 0 && !earlier) return
        back = to; at = 0; picked = false
        Sounds.move()
    }

    /** The month [day] is in, or its day in the Journal: a tap on a mountain. */
    internal fun tapped(day: LocalDate) {
        if (day > StatsData.today) return
        if (span == StatSpan.Year) {
            span = StatSpan.Month; back = StatTimes.stepsTo(StatSpan.Month, day, StatsData.today, JournalData.first); at = 0; picked = false
            Sounds.select()
        } else if ((StatsData.days[day]?.seconds ?: 0) > 0) {
            Sounds.select()
            JournalUi.want(day.atTime(12, 0).atZone(JournalData.zone).toInstant().toEpochMilli()); JournalUi.show()
        }
    }

    fun goTo(i: Int) {
        if (i !in 0 until size) return
        if (at == i && picked) { act(); return }
        at = i; picked = true
        Sounds.move()
    }

    internal fun stepIn(s: Step) {
        // Another way to look at it takes this one's place; only a status is a step further in.
        if (s is Step.Status || step == null) kept.add(at) else while (kept.size > 1) kept.removeLastOrNull()
        step = s; at = 0; picked = false
        Sounds.select()
    }

    /** A: what the row in view opens; with nothing played at all, something to play. */
    fun act() {
        if (size == 0 && step == null) { if (lent != null) TrophiesUi.close(); close(); PlayNextUi.show(); return }
        val a = hill?.act ?: run { Sounds.error(); return }
        a()
    }

    /** The first thing to earn in the game in view, when it has any. */
    private fun feat(): String? = hill?.game?.key?.let { k -> TrophyFeats.whole.shelves.firstOrNull { it.game == k }?.tab(io.github.zahakj.tandem.data.ShelfTab.Closest)?.firstOrNull()?.key }
    val hasTrophies: Boolean get() = feat() != null

    /** X: the game's trophies. */
    fun trophies() {
        val f = feat() ?: run { Sounds.error(); return }
        giveBack()
        TrophiesUi.want(f); TrophiesUi.show()
    }

    internal fun play(g: Game) {
        val c = ctx ?: return
        Launcher.launch(Host.activity ?: c, g)
    }

    /** Y: the other ways to look at it, and what can be saved. */
    fun more() {
        val some = StatsData.sessions.isNotEmpty()
        val hills = size > 0
        ToolMenu.open(MENU, buildList {
            fun item(id: String, label: Int, glyph: Glyph, color: Color, run: () -> Unit) = add(MenuAction(id, Tx.s(label), glyph, color, onClick = run))
            if (hills) item("save", R.string.story_save, Glyph.Image, Palette.Sky) { savePicture() }
            item("layout", R.string.tools_change, Glyph.Sliders, Palette.Butter) { changeLayout() }
            if (step != Step.All) item("all", R.string.story_all, Glyph.Clock, Palette.Mint) { stepIn(Step.All) }
            if (step != Step.Systems) item("systems", R.string.stats_by_system, Glyph.Gamepad, Palette.Lavender) { stepIn(Step.Systems) }
            if (step != Step.Library) item("library", R.string.story_library, Glyph.Checklist, Palette.Peach) { stepIn(Step.Library) }
            if (some) item("export", R.string.home_play_export, Glyph.Export, Palette.Sky) { (Host.activity ?: ctx)?.let { exportStats(it) } }
        })
    }
    /** The picture saved last, for the tests to look at. */
    internal var saved: File? = null

    /** The sheet to save is being laid out ([StatsSheet]). */
    internal var sheet by mutableStateOf(false)
        private set

    /** What is in view as a picture in ROMs/screenshots, where the Gallery finds it. */
    private fun savePicture() { if (size > 0) sheet = true else Sounds.error() }

    internal fun sheetDone(b: Bitmap?) {
        sheet = false
        CoroutineScope(Dispatchers.Main).launch {
            val ok = b != null && runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(io.github.zahakj.tandem.Library.romsDir, "screenshots").apply { mkdirs() }
                    val f = File(dir, GameShot.fileName("Tandem Stats", LocalDateTime.now())) // tx-ok: a file's name
                    // A layer's picture is the graphics chip's: read back before it is written.
                    val own = if (b.config == Bitmap.Config.HARDWARE) checkNotNull(b.copy(Bitmap.Config.ARGB_8888, false)) else b
                    check(f.outputStream().use { own.compress(Bitmap.CompressFormat.PNG, 100, it) }) { "not written" }
                    saved = f
                    true
                }
            }.onFailure { android.util.Log.w("Tandem", "stats picture", it) }.getOrDefault(false)
            Toasts.show(Tx.s(if (ok) R.string.story_saved else R.string.story_save_failed))
        }
    }

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "stats"

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null && StatusSorter.queue == null

    private var aDown = false
    private var spent = 0

    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        // B went back on its press: what is left of that press, repeats and release, belongs to nobody.
        if (code == spent) { if (!down) spent = 0; return true }
        if (!owning()) { aDown = false; return false }
        if (ToolMenu.onKey(code, down, repeat)) return true
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) { if (down) pad(if (rtl()) -dx else dx, dy); return true }
        val role = TryOnKeys.of(code) ?: return false
        if (down) {
            if (repeat == 0) { if (role == TryOnKeys.Role.Keep) aDown = true else { spent = code; back() } }
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; if (ToolChange.inTool) ToolChange.a() else act() }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        if (ToolChange.inTool) { ToolChange.pad(dx, dy); return }
        if (dx != 0) { turn(dx); return }
        // The first press lights the game the list stands on; from there it moves.
        val to = if (picked) at + dy else at
        if (to in 0 until size) { at = to; picked = true; Sounds.move() }
    }

    fun back() {
        if (ToolChange.inTool) { ToolChange.b(); return }
        Sounds.back()
        if (lent?.let { step == null || step == it.entry } == true) { giveBack(); return }
        if (step == null) { close(); return }
        step = if (step is Step.Status) Step.Library else null
        at = kept.removeLastOrNull() ?: 0; picked = false
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (b == Button.Screenshot || b == Button.Clip) return false
        if (ToolChange.inTool) return ToolChange.onButton(b)
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        when (b) {
            Button.R1 -> pickSpan(StatSpan.entries[if (step != null) span.ordinal else (span.ordinal + 1).coerceAtMost(2)])
            Button.L1 -> pickSpan(StatSpan.entries[if (step != null) span.ordinal else (span.ordinal - 1).coerceAtLeast(0)])
            Button.X -> trophies()
            Button.Y -> more()
            Button.Start -> return false
            else -> Unit
        }
        return true
    }
}

// ---------------------------------------------------------------------------------------------------- the words

/** Stats in words. What may be said is data/StatsRange.kt's to decide. */
internal object StatsText {
    fun span(s: StatSpan): String = Tx.s(when (s) { StatSpan.Week -> R.string.story_span_week; StatSpan.Month -> R.string.story_span_month; StatSpan.Year -> R.string.story_span_year })
    private fun pair(a: String, b: String) = Tx.s(R.string.story_pair, a, b)

    /** Whole hours, to the nearest, from ten hours up: under that the minutes are too much of it to leave out. */
    fun hours(seconds: Long): String = if (seconds < 36_000) formatPlayLong(seconds) else ((seconds + 1800) / 3600).toInt().let { Tx.p(R.plurals.menus_time_long_hours, it) }

    private fun steps(t: StatTime) = StatTimes.stepsTo(t.span, t.from, StatsData.today, JournalData.first)

    /** "This week", "Last week" or its dates; "December", with its year when it isn't this one; "2026". */
    fun title(t: StatTime): String = when (t.span) {
        StatSpan.Week -> when (steps(t)) { 0 -> Tx.s(R.string.story_tab_week); 1 -> Tx.s(R.string.story_last_week); else -> dates(t) }
        StatSpan.Month -> if (Dates.choice.main == CalendarSystem.Gregorian && t.from.year == StatsData.today.year) t.from.month.getDisplayName(TextStyle.FULL_STANDALONE, Lang.locale).replaceFirstChar { it.titlecase(Lang.locale) } else Dates.main(t.from, DateKind.JournalMonth)
        StatSpan.Year -> Tx.numbers(t.from.year.toString())
    }

    /** What the time before [t] is called on the picture. */
    fun before(t: StatTime): String = if (t.span == StatSpan.Week && steps(t) > 0) Tx.s(R.string.story_week_before) else title(t.before)

    /** "Dec 21 to 27", as the language and the handheld's region write it; a week over New Year names its year once at most, or its row has no room. */
    fun dates(t: StatTime, today: LocalDate = StatsData.today): String {
        if (t.span == StatSpan.Year) return Tx.numbers(t.from.year.toString())
        if (Dates.choice.main != CalendarSystem.Gregorian) return Dates.main(t.from, DateKind.DayMonth) + " – " + Dates.main(t.to, DateKind.DayMonth)
        val utc = android.icu.util.TimeZone.getTimeZone("UTC")
        val near = today.year == t.from.year || today.year == t.to.year
        val s = if (t.from.year != t.to.year) {
            fun day(d: LocalDate, skeleton: String) = android.icu.text.DateFormat.getInstanceForSkeleton(skeleton, Lang.regional).apply { timeZone = utc }.format(java.util.Date(d.toEpochDay() * 86_400_000L))
            day(t.from, "MMMd") + " – " + day(t.to, if (near) "MMMd" else "yMMMd")
        } else android.icu.text.DateIntervalFormat.getInstance(if (near) "MMMd" else "yMMMd", Lang.regional).apply { timeZone = utc }
            .format(android.icu.util.DateInterval(t.from.toEpochDay() * 86_400_000L, t.to.toEpochDay() * 86_400_000L))
        return Tx.numbers(if (Lang.locale.language == "en") s.replace(DASH, " to ") else s)
    }

    /** The dash of a stretch of dates, with the thin spaces some regions write about it. */
    private val DASH = Regex("[\\s\\u2009\\u202F\\u00A0]*–[\\s\\u2009\\u202F\\u00A0]*")

    /** An hour on its own: "6 PM", or "18:00" on a 24-hour handheld. */
    fun hour(h: Int): String {
        val at = LocalDate.of(2026, 1, 1).atTime(h, 0).atZone(JournalData.zone).toInstant().toEpochMilli().let { java.util.Date(it) }
        if (android.text.format.DateFormat.is24HourFormat(Tx.context)) return Tx.time(at)
        return Tx.numbers(java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Lang.locale, "h"), Lang.locale).format(at)).replace('\u202F', ' ')
    }

    private fun change(t: StatTime, seconds: Long, before: Long): Pair<String, Int>? {
        if (seconds == 0L || before == 0L) return null
        val d = seconds - before
        if (kotlin.math.abs(d) < 60) return Tx.s(R.string.story_same) to 0
        val by = formatPlayLong(kotlin.math.abs(d))
        val up = d > 0
        val s = when {
            t.span != StatSpan.Week -> Tx.s(if (up) R.string.story_named_more else R.string.story_named_less, by, title(t.before))
            steps(t) == 0 -> Tx.s(if (up) R.string.story_week_more else R.string.story_week_less, by)
            else -> Tx.s(if (up) R.string.story_prior_more else R.string.story_prior_less, by)
        }
        return s to if (up) 1 else -1
    }

    private fun sittings(n: Int) = Tx.p(R.plurals.stats_sessions_count, n, n)

    fun time(t: StatTime): StatView {
        val zone = JournalData.zone
        val p = StatPage(t, StatsData.days, StatsData.today, zone)
        val against = StatsLook.before && p.before > 0
        // Not over yet: less than the whole of the time before says nothing about it.
        val here = StatsData.today in t
        // With nothing played before, all would be new: how often says more.
        val first = p.games.all { it.change is Change.New }
        val hills = p.games.map { r ->
            val c = r.change
            val (sub, way) = when {
                !StatsLook.before || first -> sittings(r.sittings) to 0
                c is Change.New -> Tx.s(R.string.story_change_new) to 1
                c is Change.By && c.seconds >= 60 -> Tx.s(R.string.story_change_more, formatPlayLong(c.seconds)) to 1
                c is Change.By && c.seconds <= -60 -> Tx.s(R.string.story_change_less, formatPlayLong(-c.seconds)) to if (here) 0 else -1
                else -> Tx.s(R.string.story_change_same) to 0
            }
            Hill(r.key, sessionTitle(r.key, StatsData.byKey[r.key]), r.seconds, formatPlayLong(r.seconds), sub, game = StatsData.byKey[r.key], way = way, short = formatPlayLong(r.seconds)) { JournalUi.showGame(r.key) }
        }
        val facts = ArrayList<Pair<String, String>>()
        p.longest?.let { s ->
            val day = StatsStories.dayOf(s.s, zone)
            facts += Tx.s(R.string.story_longest) to pair(formatPlayLong(s.d), if (t.span == StatSpan.Week) day.dayOfWeek.getDisplayName(TextStyle.FULL, Lang.locale) else Dates.main(day, DateKind.DayMonth))
        }
        val b = p.daypart
        if (b != null) facts += Tx.s(R.string.story_daypart) to Tx.s(when (b) { Daypart.Morning -> R.string.story_daypart_morning; Daypart.Afternoon -> R.string.story_daypart_afternoon; Daypart.Evening -> R.string.story_daypart_evening; Daypart.Night -> R.string.story_daypart_night })
        else if (p.played > 0) facts += Tx.s(R.string.story_days_played) to p.played.toString()
        val ever = StatsData.mounts.days.isNotEmpty()
        val none = when {
            !ever -> Tx.s(R.string.story_empty)
            !here -> Tx.s(R.string.story_none_then)
            else -> Tx.s(when (t.span) { StatSpan.Week -> R.string.story_none_week; StatSpan.Month -> R.string.story_none_month; StatSpan.Year -> R.string.story_none_year })
        }
        val c = if (against) change(t, p.seconds, p.before) else null
        val line = listOf(
            Tx.p(R.plurals.story_games, hills.size, hills.size),
            if (t.span == StatSpan.Week && p.toGo > 0) Tx.p(R.plurals.story_to_go, p.toGo) else Tx.p(R.plurals.story_days_count, p.played),
        ).joinParts()
        return StatView(
            title(t), hills, facts, figure = if (hills.isEmpty()) "" else formatPlayLong(p.seconds), change = c?.first, way = c?.second?.let { if (here) kotlin.math.max(it, 0) else it } ?: 0, less = c?.takeIf { it.second != 0 }?.let { Tx.s(if (it.second > 0) R.string.story_change_more else R.string.story_change_less, formatPlayLong(kotlin.math.abs(p.seconds - p.before))) }, line = if (hills.isEmpty()) "" else line,
            before = if (against) listOf(before(t), formatPlayLong(p.before)).joinParts() else null, dates = dates(t),
            hint = Tx.s(R.string.story_hint_days), none = none, noneMore = if (ever) "" else Tx.s(R.string.story_empty_more), page = p,
        )
    }

    /** Everything ever played, imported time included, and how many times: the history's, or what came with the game where it has none. */
    fun all(): StatView {
        val timed = StatsData.games.filter { it.key in StatsData.perGame }
        // A game that is gone but whose history was kept still stands: the total is the one the Journal and Trophies say.
        val times = StatsData.sessions.groupingBy { it.k }.eachCount()
        val gone = StatsData.perGame.filterKeys { it !in StatsData.byKey }.map { (k, s) ->
            val n = times[k] ?: 0
            val on = SmartFolders.systemName(k.substringBefore('/'))
            Hill(k, sessionTitle(k, null), s, formatPlayLong(s), if (n > 0) sittings(n) else on, short = formatPlayLong(s), more = if (n > 0) on else "")
        }
        val here = timed.map { g ->
            val s = StatsData.perGame.getValue(g.key)
            val n = times[g.key] ?: g.meta.playCount
            Hill(g.key, g.title, s, formatPlayLong(s), if (n > 0) sittings(n) else g.platform.name, game = g, short = formatPlayLong(s), more = if (n > 0) g.platform.name else "") { StatsUi.play(g) }
        }
        val hills = (here + gone).sortedByDescending { it.amount }
        return StatView(Tx.s(R.string.story_all), hills, figure = if (hills.isEmpty()) "" else formatPlayLong(hills.sumOf { it.amount }), line = Tx.p(R.plurals.story_games, hills.size, hills.size), hint = Tx.s(R.string.apps_upnext_play), none = Tx.s(R.string.story_empty), noneMore = Tx.s(R.string.story_empty_more))
    }

    /** As [all], by system: a game that is gone counts for the system it was on, so both pages say the same time. */
    fun systems(): StatView {
        val names = StatsData.games.associate { it.platform.id to it.platform.name }
        val per = StatsData.perGame.entries.groupBy { (k, _) -> StatsData.byKey[k]?.platform?.id ?: k.substringBefore('/') }.map { (id, l) -> Triple(id, l.sumOf { it.value }, l.size) }.sortedByDescending { it.second }
        val hills = per.map { (id, s, n) -> Hill("sys:$id", names[id] ?: SmartFolders.systemName(id), s, formatPlayLong(s), Tx.p(R.plurals.story_games, n, n), color = SystemColors.of(id), short = formatPlayLong(s)) }
        return StatView(Tx.s(R.string.stats_by_system), hills, figure = if (hills.isEmpty()) "" else formatPlayLong(per.sumOf { it.second }), line = Tx.p(R.plurals.story_systems, hills.size), none = Tx.s(R.string.story_empty), noneMore = Tx.s(R.string.story_empty_more))
    }

    private class Shelf(val id: String, val name: String, val color: Color, val games: List<Game>, val sub: String, val caption: (Game) -> String)

    private fun shelves(): List<Shelf> {
        val games = StatsData.games
        val by = games.filter { it.meta.playStatus != null }.groupBy { it.meta.playStatus!! }
        fun of(s: GameStatus) = by[s].orEmpty()
        val playing = of(GameStatus.Playing).sortedByDescending { maxOf(PlayFacts.lastPlayed(it), it.meta.statusAt) }
        val backlog = of(GameStatus.Backlog).sortedBy { it.meta.statusAt }
        val beaten = (of(GameStatus.Finished) + of(GameStatus.Completed)).sortedByDescending { it.meta.finishedAt }
        val top = games.filter { it.myRating != null }.sortedWith(compareByDescending<Game> { it.myRating }.thenBy { it.title }).take(20)
        fun shelf(s: GameStatus, name: String, list: List<Game>, sub: String) = Shelf(s.id, name, s.color, list, sub) { shelfCaption(it, s) }
        return (listOf(
            shelf(GameStatus.Playing, GameStatus.Playing.label, playing, playing.firstOrNull()?.let { Tx.s(R.string.stats_library_playing_latest, brief(it.title)) }.orEmpty()),
            shelf(GameStatus.Backlog, GameStatus.Backlog.label, backlog, ""),
            shelf(GameStatus.Finished, Tx.s(R.string.home_collection_finished), beaten, ""),
            shelf(GameStatus.Shelved, GameStatus.Shelved.label, of(GameStatus.Shelved).sortedByDescending { it.meta.statusAt }, ""),
            shelf(GameStatus.Endless, GameStatus.Endless.label, of(GameStatus.Endless).sortedByDescending { it.meta.playSeconds }, ""),
        ) + OwnStore.data.statuses.map { s ->
            Shelf(s.id, s.name, s.color, games.filter { it.meta.status == s.id }.sortedByDescending { it.meta.statusAt }, "") { if (it.meta.playSeconds >= 60) formatPlayLong(it.meta.playSeconds) else s.name }
        } + Shelf(StatsUi.TOP, Tx.s(R.string.stats_library_shelf_top), Palette.Butter, top, "") { g -> g.myRating?.let { "★ ${RatingUi.stars(it)}" }.orEmpty() }).filter { it.games.isNotEmpty() }
    }

    /** "About 12 h to clear", from the main story of the backlog games that have one; said to be more when some have none. */
    private fun backlogLeft(backlog: List<Game>): String? {
        val timed = backlog.mapNotNull { it.meta.timeToBeat?.main?.takeIf { s -> s > 0 } }
        if (timed.isEmpty()) return null
        val sum = timed.sumOf { it.toLong() }
        // "At least" stays true rounded down; "about" goes to the nearer half hour.
        return if (timed.size < backlog.size) Tx.s(R.string.story_backlog_least, formatPlayLong(roughly(sum, down = true)))
        else Tx.s(R.string.story_backlog_about, formatPlayLong(roughly(sum, down = false)))
    }

    /** A title for a row's small line, cut here so that its end is where it is cut in either direction of writing. */
    internal fun brief(title: String): String = if (title.length <= 14) title else title.take(13).trimEnd() + "…"

    /** [seconds] to the half hour from an hour up, written like every other time on these pages. */
    internal fun roughly(seconds: Long, down: Boolean): Long =
        if (seconds < 3600) seconds else if (down) seconds / 1800 * 1800 else (seconds + 900) / 1800 * 1800

    fun library(): StatView {
        val all = shelves()
        val games = StatsData.games
        val hills = all.map { s -> Hill(s.id, s.name, s.games.size.toLong(), Tx.p(R.plurals.story_games, s.games.size, s.games.size), s.sub, color = s.color) { StatsUi.stepIn(StatsUi.Step.Status(s.id)) } }.toMutableList()
        val unsorted = games.count { it.meta.status == null && it.meta.everPlayed }
        // Games played that have no status yet: A sorts them, one at a time.
        if (unsorted > 0) hills += Hill(StatsUi.UNSORTED, Tx.s(R.string.story_unsorted), unsorted.toLong(), Tx.p(R.plurals.story_games, unsorted, unsorted), Tx.s(R.string.story_unsorted_sub), color = Palette.Lavender) { Sounds.select(); StatusSorter.open() }
        val with = games.count { it.meta.playStatus != null }
        val beaten = games.filter { it.meta.playStatus?.beaten == true }
        val year = StatsData.today.year
        val thisYear = beaten.count { it.meta.finishedAt > 0 && StatsStories.dayOf(it.meta.finishedAt, JournalData.zone).year == year }
        val done = beaten.count { it.meta.playStatus == GameStatus.Completed }
        val facts = if (beaten.isEmpty()) emptyList() else listOf(
            Tx.s(R.string.story_finished_year) to thisYear.toString(),
            GameStatus.Completed.label to Tx.s(R.string.story_completed_of, done, beaten.size),
        )
        return StatView(
            Tx.s(R.string.story_library), hills, facts, figure = if (with == 0) "" else Tx.p(R.plurals.story_games, with, with),
            line = if (with == 0) Tx.s(R.string.stats_library_empty) else backlogLeft(games.filter { it.meta.playStatus == GameStatus.Backlog }).orEmpty(), hint = Tx.s(R.string.journal_hint_open), none = Tx.s(R.string.stats_library_none), how = Tx.s(R.string.stats_library_empty), tip = with == 0,
        )
    }

    /** A status's games, one step in: each with what its shelf says of it. */
    fun status(id: String): StatView {
        val s = shelves().firstOrNull { it.id == id } ?: return StatView("", emptyList(), games = true)
        val hills = s.games.map { g -> Hill(g.key, g.title, g.meta.playSeconds, if (g.meta.playSeconds >= 60) formatPlayLong(g.meta.playSeconds) else "", s.caption(g), game = g) { StatsUi.play(g) } }
        return StatView(s.name, hills, line = Tx.p(R.plurals.story_games, hills.size, hills.size), hint = Tx.s(R.string.apps_upnext_play), games = true)
    }

    fun scene(time: StatTime, step: StatsUi.Step?): StatView = when (step) {
        StatsUi.Step.All -> all()
        StatsUi.Step.Systems -> systems()
        StatsUi.Step.Library -> library()
        is StatsUi.Step.Status -> status(step.id)
        null -> time(time)
    }
}

// ---------------------------------------------------------------------------------------------------- the page

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun StatsHost() {
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        StatsUi.ctx = ctx
        onDispose { if (StatsUi.ctx === ctx) StatsUi.ctx = null }
    }
    val open = StatsUi.open
    val showing = StatsUi.showing
    val sessions = HomeStore.sessions
    val meta = Store.meta
    val libs = Libraries.all
    val view = Privacy.view
    val own = OwnStore.data
    LaunchedEffect(open, sessions, meta, libs, view, own) {
        // Closed there is time: many changes in a row, as while a library is read, are taken together.
        if (open) StatsData.ready() else { if (libs == null) return@LaunchedEffect; delay(600) }
        StatsData.refresh()
        // The page it opens on, made too.
        if (!open) withContext(Dispatchers.Default) { runCatching { StatsAhead.scene(StatTimes.back(StatsLook.opensOn, 0, StatsData.today, JournalData.first), null) } }
    }
    LaunchedEffect(open) { if (open) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { TrophyFeats.load() } } }
    BackHandler(showing && !Nav.overlayOpen && StatusSorter.queue == null) { StatsUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> StatsUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { StatsUi.routeIs(route) }
    PlaceTurn(showing, Modifier.fillMaxSize(), still = true) {
        ToolStage(ToolChange.inTool) { StatsPage() }
    }
    // Sorting the played games with no status, over the page.
    StatusSorterPopup()
}

/** Make it yours, on Tools: the page itself over the home, in the layout being tried. */
@Composable
fun StatsPreview() {
    val up = Studio.toolHeld == ToolPlans.Stats && !StatsUi.open
    LaunchedEffect(up) { if (up) StatsUi.peek() }
    val opens = StatsLook.opensOn
    LaunchedEffect(opens) { if (up) StatsUi.relaid() }
    ToolPreview(up) { StatsPage() }
}

/** The scene in view, made again when what it draws from changes; the keys move in the one last made. */
@Composable
internal fun statsScene(): StatView {
    val time = StatsUi.time
    val step = StatsUi.step
    val v = StatsData.version
    val lang = Lang.revision.intValue
    val calendar = Dates.choice
    val before = StatsLook.before
    val s = remember(time, step, v, lang, calendar, before) { StatsAhead.scene(time, step) }
    StatsUi.made(s)
    return s
}

/** How many games have a color of their own; the rest share a quiet one. */
internal const val NAMED = 5

/** The games that lead a week or a month of the range: each has a color and its art there, listed among the first or not. */
private fun leading(scene: StatView): List<Hill> {
    val t = scene.page?.time ?: return emptyList()
    if (t.span == StatSpan.Week || StatsLook.id != ToolPlans.RANGE) return emptyList()
    val keys = StatsData.mounts.of(t, JournalData.first).mapNotNullTo(HashSet()) { it.bands.firstOrNull()?.key }
    return scene.hills.filter { it.key in keys }
}

/** The games with a color of their own. */
private fun inked(scene: StatView): List<Hill> =
    scene.hills.take(if (scene.page != null && StatsLook.id != ToolPlans.HILLS) NAMED else StatsStories.NAMED).let { l -> l + leading(scene).filter { it !in l }.take(4) }

/** The games whose pictures are drawn. */
internal fun pictured(scene: StatView): List<String> = (scene.hills.take(StatsStories.NAMED) + leading(scene)).filter { it.game != null }.map { it.key }.distinct()

/** The colors and pictures [scene] will have, for painting it before it is asked for. */
internal suspend fun dressed(ctx: android.content.Context, scene: StatView): Pair<Map<String, Color>, Map<String, Bitmap>> {
    val keys = inked(scene).map { it.key }
    val inks = StatsAhead.inks(keys, coversOf(ctx, keys), Themes.live)
    return inks to pictured(scene).mapNotNull { k -> StatsArt.load(ctx, k)?.let { k to it } }.toMap()
}

/** The colors of what is in view, by key: the same on both screens. */
@Composable
internal fun inksOf(scene: StatView): Map<String, Color> {
    val top = remember(scene, StatsLook.id) { inked(scene) }
    if (top.any { it.color != null }) {
        val look = Themes.live
        return remember(top, look) { StatsAhead.inks(top.map { it.key }, top.map { it.color }, look) }
    }
    return rememberInks(top.map { it.key })
}

@Composable
private fun StatsPage() {
    val scene = statsScene()
    val inks = inksOf(scene)
    val arts = rememberArts(remember(scene, StatsLook.id) { pictured(scene) })
    val ctx = LocalContext.current
    LaunchedEffect(scene) { if (scene.page != null) StatsAhead.arts(ctx, scene, ::pictured) }
    DisposableEffect(Unit) { StatsUi.shown(1); onDispose { StatsUi.shown(-1) } }
    val deep = Palette.NightDeep
    Box(
        Modifier.fillMaxSize().clipToBounds().background(deep).pointerInput(Unit) { detectTapGestures { } }.testTag("stats"),
    ) {
        StatsSky(leadOf(scene, inks), Modifier.fillMaxSize(), side = !ScreenRoles.alone, bare = if (ScreenRoles.alone) OneWords else TopWords)
        if (ScreenRoles.alone) { StatsOne(scene, inks, arts) } else StatsTop(scene, inks, arts)
        ToolMenuCard(StatsUi.MENU, page = true)
        if (StatsUi.sheet) StatsSheet(scene, inks, arts, StatsUi::sheetDone)
    }
}

/** The color of the sky: the game played most, or the page's own. */
internal fun leadOf(scene: StatView, inks: Map<String, Color>): Color = scene.hills.firstOrNull()?.let { inks[it.key] ?: it.color } ?: Palette.Sky

/** The picture of what is in view, as the layout has it. */
@Composable
internal fun StatsPicture(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>, small: Boolean, ground: Land, modifier: Modifier = Modifier, sheet: Boolean = false) {
    val land = ground.lit(leadOf(scene, inks))
    val focus = StatsUi.hill?.key?.takeIf { StatsUi.picked && !sheet }
    val now = scene.page
    val quiet = scene.hills.isEmpty() && now?.before?.takeIf { StatsLook.before } == null || scene.hills.isEmpty() && (now == null || now.before == 0L || now.time.span == StatSpan.Month)
    val own = if (now == null || StatsLook.id !in listOf(ToolPlans.RANGE, ToolPlans.HOURS)) ToolPlans.HILLS else StatsLook.id
    // The hills say nothing of the time before: with none of its own the land lies still.
    val kind = if (quiet || own == ToolPlans.HILLS && scene.hills.isEmpty()) QUIET else own
    // One ground under them all, or its color would jump where one takes over.
    val light = groundLight(land.lead)
    // One picture goes while the next is already coming: never an empty land between two.
    val held = remember { arrayOf<StatPage?>(null) }
    if (now != null) held[0] = now
    var last by remember { mutableStateOf(kind) }
    var on by remember { mutableStateOf(kind) }
    if (on != kind) { last = on; on = kind }
    val gone = remember(kind) { Animatable(if (last == kind || sheet || Motion.still) 1f else 0f) }
    LaunchedEffect(kind) {
        gone.animateTo(1f, tween(260))
        last = kind
    }
    Box(modifier) {
        for (k in listOf(last, kind).distinct()) key(k) {
            val part = Modifier.fillMaxSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = if (k != kind) 1f - gone.value else if (last != kind && (k == ToolPlans.HOURS || last == ToolPlans.HOURS)) gone.value else 1f
            }
            StatsPart(k, scene, held[0], inks, arts, focus, small, land, light, { if (k == kind) gone.value else 1f }, part, sheet)
        }
    }
}

private const val QUIET = "quiet"

@Composable
private fun StatsPart(kind: String, scene: StatView, page: StatPage?, inks: Map<String, Color>, arts: Map<String, Bitmap>, focus: String?, small: Boolean, land: Land, light: State<Color>, come: () -> Float, modifier: Modifier, sheet: Boolean) {
    when {
        kind == QUIET -> QuietLand(land, modifier, light, come)
        page != null && kind == ToolPlans.RANGE -> RangeView(page, StatsData.mounts, StatsLook.before, inks, arts, focus, small, land, modifier, still = sheet, light = light) { StatsUi.tapped(it) }
        page != null && kind == ToolPlans.HOURS -> HoursView(page, StatsLook.before, inks, arts, focus, small, if (small || sheet) modifier else modifier.padding(top = 28.dp, bottom = 24.dp), still = sheet) { StatsUi.tapped(it) }
        else -> HillsView(scene.hills, inks, arts, StatsUi.hill?.key?.takeIf { !sheet }, small, land, modifier, still = sheet, paged = scene.page != null && !sheet, light = light) { StatsUi.goTo(it) }
    }
}

@Composable
private fun StatsTop(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>) {
    val shelf = StatsUi.hill?.game?.takeIf { scene.games }
    if (shelf != null) {
        key(shelf.key) { HeroArt(shelf, Modifier.fillMaxSize(), video = false) }
        Box(Modifier.fillMaxSize().dayShade(Palette.NightDeep, isRtl))
    }
    Row(Modifier.fillMaxSize().padding(start = 44.dp, end = 32.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.zIndex(1f).width(248.dp).fillMaxHeight().padding(top = 28.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { StatsHead(); DraftMark() }
            Spacer(Modifier.height(24.dp))
            // A frame after the picture, so a press moves it at once.
            val late = lateBy(scene, 1)
            StatsFigures(late, if (late === scene) inks else inksOf(late))
        }
        if (shelf == null) StatsPicture(scene, inks, arts, small = false, TopLand, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun StatsHead(named: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(28.dp).background(Palette.Sky.copy(alpha = 0.18f), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { TIconGlyph(TIcon.Stats, Palette.Sky, Modifier.size(17.dp), cut = Palette.NightDeep) }
        if (named) Text(Tx.s(R.string.apps_stats_title), color = Palette.Text, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black)
    }
}

/** Where the page has words and no stars: the figures at the side, or the head and the list. */
private val TopWords = { x: Float, y: Float -> x < 0.34f && y > 0.04f }
private val OneWords = { x: Float, y: Float -> y < 0.15f || x > 0.54f }

/** On two screens the ground runs under the figures to both sides, and the days are written on it. */
private val TopLand = Land(320.dp, 32.dp, 0.dp, 72.dp)

/** Beside the list. As deep for every length, or the mountains would jump, and none made ahead would fit. */
private fun oneLand(edge: Dp) = Land(edge, 900.dp, 200.dp, 28.dp)

/** [now], [frames] later: what a press changes is spread over a few frames, the picture first, so none of them is late. */
@Composable
private fun <T> lateBy(now: T, frames: Int): T {
    if (Motion.still || frames == 0) return now
    var seen by remember { mutableStateOf(now) }
    LaunchedEffect(now) { repeat(frames) { withFrameNanos { } }; seen = now }
    return seen
}

/** The figures beside the picture: how much, against the time before, and the games it went to in their colors. */
@Composable
private fun StatsFigures(scene: StatView, inks: Map<String, Color>) {
    // Every line there can be: a little closer, so the last stays clear of the ground.
    val full = scene.before != null && scene.hills.size > NAMED
    val small = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 18.sp)
    Text(scene.title, Modifier.testTag("stats-title"), color = Palette.Muted, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (scene.hills.isEmpty()) {
        Text(scene.none, Modifier.padding(top = 4.dp).testTag("stats-line"), color = Palette.Text, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black, style = balanced())
        if (scene.noneMore.isNotEmpty()) Text(scene.noneMore, Modifier.padding(top = 8.dp), color = Palette.Muted, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, style = balanced())
    } else {
        val pick = StatsUi.hill?.takeIf { scene.games }
        val big = pick?.name ?: scene.figure
        if (pick != null) Text(big, Modifier.testTag("stats-figure"), color = Palette.Text, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, maxLines = 3, overflow = TextOverflow.Ellipsis, style = balanced().forNames())
        else if (big.isNotEmpty()) FitText(big, LocalTextStyle.current.copy(fontSize = 38.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black), Modifier.testTag("stats-figure"), color = Palette.Text, minScale = 0.6f)
        scene.change?.let { Text(it, Modifier.testTag("stats-change"), color = wayInk(scene.way), style = small.copy(fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        val line = if (pick != null) listOf(pick.value, pick.sub, pick.more).filter { it.isNotEmpty() }.joinParts() else scene.line
        if (line.isNotEmpty()) Text(line, Modifier.testTag("stats-line"), color = Palette.Muted, style = small.copy(fontWeight = FontWeight.SemiBold), maxLines = if (scene.tip) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
        if (pick == null) {
            Spacer(Modifier.height(if (full) 12.dp else 18.dp))
            val named = scene.hills.take(NAMED)
            Column(verticalArrangement = Arrangement.spacedBy(if (full) 3.dp else 5.dp)) {
                for (h in named) FigureRow(h.name, h.value, inks[h.key] ?: h.color ?: Palette.Muted, StatsUi.picked && StatsUi.hill?.key == h.key)
                val more = scene.hills.drop(NAMED)
                if (more.isNotEmpty()) FigureRow(Tx.p(R.plurals.story_more_games, more.size), if (scene.page != null) formatPlayLong(more.sumOf { it.amount }) else "", StatsInks.rest, StatsUi.picked && StatsUi.at >= NAMED)
            }
        }
    }
    if (scene.before != null) {
        Spacer(Modifier.height(if (full) 8.dp else 16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val line = Palette.Muted
            Box(Modifier.size(18.dp, 11.dp).drawBehind {
                val p = Path().apply { moveTo(0f, size.height); quadraticBezierTo(size.width / 2, -size.height * 0.9f, size.width, size.height) }
                drawPath(p, line, alpha = 0.28f)
                drawPath(p, line, style = androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()))))
            })
            Text(scene.before, color = Palette.Muted, style = small.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** More than before, less, or neither, as words. */
@Composable
private fun wayInk(way: Int, on: Color = Palette.NightDeep): Color = if (way == 0) Palette.Muted else StatsInks.words(if (way > 0) Palette.Mint else Palette.Peach, on)

@Composable
private fun FigureRow(name: String, value: String, ink: Color, on: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(10.dp).background(ink, CircleShape))
        Text(name, Modifier.weight(1f), color = Palette.Text, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = if (on) FontWeight.Black else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
        Text(value, color = if (on) Palette.Text else Palette.Muted, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** One screen: the picture and the games side by side under one line of figures. */
@Composable
private fun StatsOne(scene: StatView, inks: Map<String, Color>, arts: Map<String, Bitmap>) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxHeight < 360.dp
        val wide = maxWidth / maxHeight > 1.5f
        val tight = maxWidth < 480.dp
        val edge = if (wide) 28.dp else 18.dp
        Column(Modifier.fillMaxSize().padding(start = edge, end = edge, top = if (low) 10.dp else 16.dp, bottom = if (low) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
            // The picture moves at once; the words follow a frame or two behind it, as on two screens.
            val late = lateBy(scene, 1)
            OneFigures(late, tight)
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(if (wide) 22.dp else 14.dp)) {
                Box(Modifier.weight(if (wide) 0.57f else 0.52f).fillMaxHeight()) {
                    StatsPicture(scene, inks, arts, small = true, oneLand(edge), Modifier.fillMaxSize())
                }
                val list = lateBy(scene, 2)
                StatsList(list, if (list === scene) inks else inksOf(list), Modifier.weight(if (wide) 0.43f else 0.48f).fillMaxHeight(), narrow = true, facts = !low)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { StatsHints(late, one = true) } }
        }
    }
}

/** One screen's line of figures: how much, against the time before, and the dates. */
@Composable
private fun OneFigures(scene: StatView, tight: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // The smallest panels: the page's mark without its name, and shorter words.
        StatsHead(named = !tight)
        DraftMark()
        Column(Modifier.weight(1f)) {
            val said = if (scene.hills.isEmpty()) scene.title else listOf(scene.title, scene.figure).filter { it.isNotEmpty() }.joinParts()
            PartsText(said, LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black), Modifier.testTag("stats-figure"), color = Palette.Text)
            val under = (if (tight) scene.less else null) ?: scene.change ?: scene.line
            // With no rows the list's place says what to do; here, that there is nothing yet.
            if (scene.tip && scene.hills.isEmpty()) Text(scene.none, Modifier.testTag("stats-line"), color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
            else if (scene.tip) Text(under, Modifier.testTag("stats-line"), color = Palette.Muted, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
            else if (under.isNotEmpty()) FitText(under, LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold), Modifier.testTag("stats-line"), color = if (scene.change != null) wayInk(scene.way) else Palette.Muted, minScale = 0.7f)
        }
        if (StatsUi.step == null) DatesRow(scene.dates)
    }
}

/** Where nothing was played: low, still hills far off, and the ground. */
@Composable
private fun QuietLand(land: Land, modifier: Modifier, light: State<Color>, seen: () -> Float) {
    val deep = Palette.NightDeep.copy(alpha = 1f)
    val sky = Palette.Sky
    val earth by light
    val rtl = isRtl
    val path = remember { Path() }
    Box(modifier.testTag("stats-quiet").drawBehind {
        val base = size.height - land.deep.toPx()
        // The hills come softly over what goes; the ground is the same under both and stays.
        farHills(land, base, sky, deep, path, rtl, 1f, seen())
        ground(land, base, earth, deep, path, rtl)
    })
}

@Composable
internal fun RowScope.StatsHints(scene: StatView, one: Boolean = false) {
    if (toolMenuHints(StatsUi.MENU)) return
    if (scene.hills.isEmpty() && StatsUi.step == null) ButtonHint("A", Tx.s(R.string.story_play_something), Palette.Mint)
    else if (StatsUi.hill?.act != null) ButtonHint("A", if (StatsUi.hill?.key == StatsUi.UNSORTED) Tx.s(R.string.story_hint_sort) else scene.hint.orEmpty(), Palette.Mint)
    val feats = TrophyFeats.all
    val has = remember(feats, StatsUi.hill?.key) { StatsUi.hasTrophies }
    if (has) ButtonHint("X", Tx.s(R.string.story_hint_trophies), Palette.Sky)
    ButtonHint("Y", Tx.s(R.string.trophies_more), Palette.Butter)
    if (StatsUi.step == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PairHint("L1", "R1", StatsText.span(StatsUi.span), Palette.Lavender)
        }
        if (!one && (StatsUi.earlier || StatsUi.back > 0)) ButtonHint("◀▶", Tx.s(if (StatsUi.earlier) R.string.story_hint_earlier else R.string.story_hint_later), Palette.Text, tappable = false)
    }
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
}

/** A title in the light: white at the top into [ink], over the same words dark and a little lower with a tight glow. */
@Composable
internal fun LitTitle(text: String, ink: Color, tag: String, size: androidx.compose.ui.unit.TextUnit) {
    Box {
        val style = balanced().forNames()
        val line = size * 1.12f
        Text(
            text, color = Color.Black.copy(alpha = 0.55f), fontSize = size, lineHeight = line, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.offset(y = 3.dp).clearAndSetSemantics { }, style = style.copy(shadow = Shadow(ink.copy(alpha = 0.6f), Offset.Zero, 9f)),
        )
        Text(
            text, fontSize = size, lineHeight = line, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag(tag),
            style = style.copy(brush = Brush.verticalGradient(0f to Color.White, 0.4f to lerp(Color.White, ink, 0.3f), 1f to ink)),
        )
    }
}

// ---------------------------------------------------------------------------------------------------- the other screen

/** The other screen: week, month or year and its dates (or where one step in leads), the games, two facts, the hints. */
@Composable
fun StatsDeck(modifier: Modifier = Modifier) {
    if (ToolChange.inTool) { ToolChangeDeck(modifier); return }
    Box(modifier) {
        DeckRows(Modifier.fillMaxSize())
        ToolMenuCard(StatsUi.MENU, page = false)
    }
}

@Composable
private fun DeckRows(modifier: Modifier) {
    val now = statsScene()
    val scene = lateBy(now, 2)
    Column(
        modifier.background(Palette.NightDeep).pointerInput(Unit) { detectTapGestures { } }.padding(16.dp).testTag("stats-deck"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatsList(scene, inksOf(scene), Modifier.fillMaxWidth().weight(1f), narrow = false, facts = true)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { StatsHints(lateBy(now, 5)) } }
    }
}

/** The dates in view between two arrows, each lit while it leads somewhere. */
@Composable
private fun DatesRow(dates: String, modifier: Modifier = Modifier, fixed: Boolean = false) {
    @Composable fun arrow(by: Int, on: Boolean) = Box(
        Modifier.size(32.dp).clip(ButtonShape).then(if (on) Modifier.clickable { StatsUi.turn(by) } else Modifier).testTag(if (by < 0) "stats-earlier" else "stats-later"),
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(Glyph.Chevron, if (on) Palette.Text else Palette.Muted.copy(alpha = 0.3f), Modifier.size(15.dp).graphicsLayer { if (by < 0) rotationZ = 180f }) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        arrow(-1, StatsUi.earlier)
        FitText(dates, LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold), (if (fixed) Modifier.weight(1f).wrapContentWidth() else Modifier).testTag("stats-dates"), color = Palette.Muted, minScale = 0.7f)
        arrow(1, StatsUi.back > 0)
    }
}

@Composable
private fun StatsList(scene: StatView, inks: Map<String, Color>, modifier: Modifier, narrow: Boolean, facts: Boolean) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (narrow) 8.dp else 10.dp)) {
        ListHead(scene, narrow)
        ListRows(scene, inks, Modifier.fillMaxWidth().weight(1f), narrow)
        // Their room is there or gone with the list itself, or its rows would change their height on the way.
        val late = lateBy(scene, 3)
        if (facts) ListFacts(if (late.facts.isEmpty() == scene.facts.isEmpty()) late else scene, narrow)
    }
}

@Composable
private fun ListHead(scene: StatView, narrow: Boolean) {
    if (StatsUi.step == null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val spans = StatSpan.entries
        SegmentTrack(spans.map { StatsText.span(it) }, spans.indexOf(StatsUi.span), Palette.Sky, Modifier.weight(0.64f).testTag("stats-spans")) { StatsUi.pickSpan(spans[it]) }
        // As wide whatever the dates: the three beside them never move.
        if (!narrow) DatesRow(scene.dates, Modifier.weight(0.36f), fixed = true)
    } else Row(
        Modifier.fillMaxWidth().height(36.dp).clip(ButtonShape).background(Palette.Card).clickable { StatsUi.back() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // One step in: where we are, and the way back.
        GlyphIcon(Glyph.Chevron, Palette.Text, Modifier.size(14.dp).graphicsLayer { rotationZ = 180f })
        Text(scene.title, color = Palette.Text, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames(), modifier = Modifier.weight(1f).testTag("stats-step"))
    }
}

@Composable
private fun ListRows(scene: StatView, inks: Map<String, Color>, modifier: Modifier, narrow: Boolean) {
    // Where the list grows, a row that was not there comes after the others, one in a frame.
    val n = scene.hills.size
    var rows by remember { mutableIntStateOf(n) }
    LaunchedEffect(n) {
        if (!Motion.still) { if (rows > 0) repeat(2) { withFrameNanos { } }; while (rows < minOf(n, 5)) { rows++; withFrameNanos { } } }
        rows = n
    }
    if (scene.hills.isEmpty()) Box(modifier.clip(RoundedCornerShape(16.dp)).background(Palette.Card).padding(horizontal = if (narrow) 8.dp else 20.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(scene.how ?: if (narrow) scene.none else Tx.s(R.string.story_empty_list), Modifier.testTag("stats-none"), color = Palette.Muted, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, style = balanced())
            if (StatsUi.step == null) PillButton(Tx.s(R.string.story_play_something), Palette.Mint, Modifier, filled = true) { StatsUi.act() }
        }
    } else BoxWithConstraints(modifier) {
        // Whole rows only: as many as stand at a good height, and the rest by going down or by touch.
        val gap = if (narrow) 6.dp else 8.dp
        val tight = maxWidth < 236.dp
        val room = ((maxHeight + gap) / ((if (narrow) 42.dp else 50.dp) + gap)).toInt().coerceIn(2, 5)
        val tall = (maxHeight - gap * (room - 1)) / room
        val at = StatsUi.at
        val list = rememberLazyListState()
        LaunchedEffect(scene) { list.scrollToItem(0) }
        LaunchedEffect(at, room, n) {
            val from = (at - room / 2).coerceIn(0, (n - room).coerceAtLeast(0))
            if (Motion.still) list.scrollToItem(from) else list.animateScrollToItem(from)
        }
        val max = scene.hills.maxOf { it.amount }.coerceAtLeast(1)
        val rest = StatsInks.rest
        // The cards of the rows still to come are there from the first frame, or the sky would show through.
        val card = Palette.Card
        LazyColumn(Modifier.fillMaxSize().drawBehind {
            for (i in rows until minOf(n, room)) drawRoundRect(card, Offset(0f, (tall + gap).toPx() * i), Size(size.width, tall.toPx()), CornerRadius(14.dp.toPx()))
        }, list, verticalArrangement = Arrangement.spacedBy(gap)) {
            items(minOf(rows, n), key = { it }) { i ->
                val h = scene.hills[i]
                // From the top down, two in a frame.
                val say = lateBy(RowSay(h, max, inks[h.key] ?: h.color ?: rest), i.coerceAtMost(4) / 2)
                StatRow(say.hill, i, say.max, say.ink, i == at, tall, narrow, tight)
            }
        }
    }
}

/** What a row says, all of it changing at once. */
private data class RowSay(val hill: Hill, val max: Long, val ink: Color)

@Composable
private fun ListFacts(scene: StatView, narrow: Boolean) {
    if (scene.facts.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((label, value) in scene.facts) Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Palette.Card).padding(horizontal = if (narrow) 10.dp else 14.dp, vertical = if (narrow) 6.dp else 9.dp).testTag("stats-fact")) {
            FitText(label, LocalTextStyle.current.copy(fontSize = if (narrow) 11.sp else 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold), color = Palette.Muted, minScale = 0.7f)
            FitText(value, LocalTextStyle.current.copy(fontSize = if (narrow) 12.sp else 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black), color = Palette.Text, minScale = 0.6f)
        }
    }
}

/** A game's picture in the list: at once where it was read ahead. */
@Composable
private fun RowArt(key: String) {
    val b = remember(key, StatsData.version, StatsArt.changes) { StatsArt.row(key) }
    if (b != null) Image(remember(b) { b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium) else DayArt(key)
}

@Composable
private fun StatRow(h: Hill, i: Int, max: Long, ink: Color, here: Boolean, tall: Dp, narrow: Boolean, tight: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    val ground = if (here) Palette.CardHigh else Palette.Card
    Row(
        Modifier.fillMaxWidth().height(tall).clip(shape).background(ground).border(2.dp, if (here) chosenInk else Color.Transparent, shape).clickable { StatsUi.goTo(i) }
            .padding(start = 8.dp, end = if (narrow) 10.dp else 14.dp).testTag("stats-row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val high = (tall - 12.dp).coerceIn(24.dp, 40.dp)
        if (h.game != null || h.color == null) Box(Modifier.size(if (tight) high else high * 1.45f, high).clip(RoundedCornerShape(8.dp))) { RowArt(h.key) }
        else Box(Modifier.width(high), contentAlignment = Alignment.Center) { Box(Modifier.size(14.dp).background(ink, CircleShape)) }
        if (tight) {
            // The name on a line of its own, the time and the change under it.
            Column(Modifier.weight(1f)) {
                FitText(h.name, LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold).forNames(), color = Palette.Text, minScale = 0.66f)
                val value: @Composable () -> Unit = { if (h.value.isNotEmpty()) Text(h.short, color = Palette.Text, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, maxLines = 1) }
                if (h.sub.isEmpty() || StatsUi.step == StatsUi.Step.Library) value()
                else {
                    val sub: @Composable () -> Unit = { Text(h.sub, color = wayInk(h.way, ground), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = LocalTextStyle.current.forNames()) }
                    // Beside each other, else under each other: every row's words are one size. A low row says the time.
                    FirstThatFits(
                        Modifier.fillMaxWidth(),
                        { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { value(); sub() } },
                        { if (tall >= 50.dp * LocalDensity.current.fontScale) Column { value(); sub() } else value() },
                    )
                }
            }
            return@Row
        }
        Text(h.name, Modifier.weight(1f), color = Palette.Text, fontSize = if (narrow) 12.sp else 14.sp, lineHeight = if (narrow) 15.sp else 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.forNames())
        // How it stands beside the largest: the same column in every row.
        if (!narrow) Box(Modifier.width(76.dp).height(5.dp).testTag("stats-bar").clip(CircleShape).background(if (here && Themes.live.dark) Palette.NightDeep.copy(alpha = 0.35f) else StatsInks.none)) {
            if (h.amount > 0) Box(Modifier.fillMaxHeight().fillMaxWidth((h.amount.toFloat() / max).coerceIn(0.02f, 1f)).background(ink, CircleShape))
        }
        Column(Modifier.width(if (narrow) 78.dp else 96.dp), horizontalAlignment = Alignment.End) {
            if (h.value.isNotEmpty()) FitText(h.value, LocalTextStyle.current.copy(fontSize = if (narrow) 12.sp else 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black), color = Palette.Text, minScale = 0.7f)
            if (h.sub.isNotEmpty()) FitText(h.sub, LocalTextStyle.current.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold).forNames(), color = wayInk(h.way, ground), minScale = 0.7f)
        }
    }
}
