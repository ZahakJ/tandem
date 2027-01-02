package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.Feat
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.JournalDay
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.JournalMonth
import io.github.zahakj.tandem.data.JournalNote
import io.github.zahakj.tandem.data.LogGame
import io.github.zahakj.tandem.data.LogOrder
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.io.File
import android.graphics.Bitmap
import io.github.zahakj.tandem.GameShot
import io.github.zahakj.tandem.Launcher
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTime
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.playStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

/*
 * Journal: how much was played, on which days, and what a day held. One rule: the big screen shows a span (a week, a
 * month or a year) and its total, the other one what is highlighted in it. L1 and R1 go between the spans, the D-pad
 * over their days or months and past an edge to the time before or after; A goes into the day, where A opens the game or
 * the note, X its achievements and Y the rest. Y also has the lists: all time, by system and by status (StatStep).
 * This file is its state and its buttons. The pages are in JournalPages.kt, the week in JournalWeek.kt, the month in
 * JournalCalendar.kt, the year in JournalYear.kt, the play log in JournalLog.kt, a day's lines in JournalDayPane.kt; data/JournalDays.kt owns the days,
 * data/StatsRange.kt the spans, StatsScene.kt what is said of them. Like Play next it is a page over the home, driven
 * by its own state.
 */

/** What the Journal draws from. Hidden games stay out of it while they are hidden. */
object JournalData {
    /** The days with play, up to today; of one game alone while [JournalUi.only] is set. */
    var days by mutableStateOf<Map<LocalDate, JournalDay>>(emptyMap())
        private set
    /** The notes by their day, those whose sitting is gone too. */
    var notes by mutableStateOf<Map<LocalDate, List<JournalNote>>>(emptyMap())
        private set
    /** The days with play or a note, the newest first. */
    var played by mutableStateOf<List<LocalDate>>(emptyList())
        private set
    var pictures by mutableStateOf<Map<LocalDate, List<Shot>>>(emptyMap())
        private set
    var today: LocalDate = LocalDate.now()
        private set
    /** Today, and the day weeks begin on, from elsewhere: the picture tests' fixed ones. */
    internal var clock: (() -> LocalDate)? = null
    internal var weekStart: DayOfWeek? = null
    var earliest: LocalDate = today
        private set
    private var byKey: Map<String, Game> = emptyMap()
    private var months = HashMap<YearMonth, JournalMonth>()

    /** Pictures from elsewhere, counted in: the picture tests' made-up ones. */
    internal var extraPictures: List<Shot> = emptyList()

    val zone: ZoneId get() = ZoneId.systemDefault()
    /** The day weeks begin on, here and in Stats: the one chosen, or where the handheld's region has it, whatever language Tandem speaks. */
    val first: DayOfWeek get() = weekStart ?: ToolPlans.weekStart(ToolsStore.state) ?: WeekFields.of(Locale("", Lang.region)).firstDayOfWeek

    fun game(key: String): Game? = byKey[key]
    fun title(key: String): String = sessionTitle(key, byKey[key])
    fun sessions(): List<PlaySession> = HomeStore.sessions.filter { Privacy.canShowKey(it.k) }
    fun noteKey(s: PlaySession) = "${s.k}@${s.s}"

    /** [month]'s sums: the same days the calendar shows, added up once. */
    fun month(month: YearMonth): JournalMonth {
        val from = days
        return months.getOrPut(month) { JournalDays.sum(month, from, today) }
    }

    /** The days and the notes as they are now: a pass over the sessions, done where it is asked for. */
    fun gather() {
        val only = JournalUi.only
        val all = sessions().filter { only == null || it.k == only }
        byKey = Libraries.games.associateBy { it.key }
        today = clock?.invoke() ?: LocalDate.now(zone)
        val made = JournalDays.byDay(all, zone).filterKeys { it <= today }
        val kept = JournalDays.notes(ExtrasStore.notes.sessions.filterKeys { k -> k.substringBeforeLast('@').let { Privacy.canShowKey(it) && (only == null || it == only) } }, all, zone).filterKeys { it <= today }
        // A note whose day has no play left reaches back as far as one with.
        earliest = minOf(JournalDays.earliest(made, today), (kept.keys.minOrNull() ?: today).withDayOfMonth(1))
        months = HashMap()
        days = made
        notes = kept
        played = (made.keys + kept.keys).sortedDescending()
    }

    /** The pictures by the day they were taken: read from the folders, so off the main thread. */
    suspend fun loadPictures() {
        val found = (GalleryUi.shots ?: runCatching { withContext(Dispatchers.IO) { Gallery.scan() } }.getOrDefault(emptyList())) + extraPictures
        val made = found.filter { !it.video && (it.game == null || Privacy.canShow(it.game)) }.groupBy { JournalDays.dayOf(it.time, zone) }
        withContext(Dispatchers.Main) { pictures = made }
    }

    private class Earned(val of: List<Feat>, val only: String?, val days: Map<LocalDate, List<Feat>>)
    private var feats: Earned? = null

    /** What was earned on [date], in the order it was: only what has a date. */
    fun earned(date: LocalDate): List<Feat> {
        val all = GameFeats.all
        val only = JournalUi.only
        val f = feats?.takeIf { it.of === all && it.only == only } ?: Earned(
            all, only, all.filter { it.earned && it.earnedAt > 0 && (only == null || it.game == only) }.sortedBy { it.earnedAt }.groupBy { JournalDays.dayOf(it.earnedAt, zone) },
        ).also { feats = it }
        return f.days[date].orEmpty()
    }
}

/** A line of the day in view, or of the month in view in the year. */
internal sealed interface DayItem {
    data class Sitting(val s: PlaySession) : DayItem
    data class Note(val note: JournalNote) : DayItem
    /** No note yet: one written here goes with [s]. */
    data class NoNote(val s: PlaySession) : DayItem
    data class Earned(val feat: Feat) : DayItem
    data class Picture(val shot: Shot) : DayItem
    /** A game of the month, with its time. */
    data class Played(val hill: Hill) : DayItem
    /** A game of the play log ([JournalLog]). */
    data class Logged(val game: LogGame) : DayItem

    companion object {
        /** The day's lines: its sittings in order, each with its note under it, or the place for a first one; then what was earned and the pictures taken. */
        fun of(d: JournalDay?, notes: List<JournalNote>, earned: List<Feat> = emptyList(), pictures: List<Shot> = emptyList()): List<DayItem> = buildList {
            val sittings = d?.sessions.orEmpty()
            for (s in sittings) { add(Sitting(s)); notes.filterTo(ArrayList()) { it.sitting == s }.forEach { add(Note(it)) } }
            notes.filter { it.sitting == null || it.sitting !in sittings }.forEach { add(Note(it)) }
            if (notes.isEmpty()) sittings.lastOrNull { it.k == d?.main }?.let { add(NoNote(it)) }
            earned.forEach { add(Earned(it)) }
            pictures.forEach { add(Picture(it)) }
        }
    }
}

object JournalUi {
    /** Its choices, kept in data/ToolStore.kt. */
    val plan = ToolPlans.Journal

    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The achievements opened from a sitting stand over it; B there comes back here. */
    val showing: Boolean get() = open && !away && !AchievementsUi.showing
    private var origin: Route? = null

    /** What the big screen shows, and how much one step of L1 and R1 widens or narrows. */
    var span by mutableStateOf(StatSpan.Week)
        private set
    /** A list in place of the span: all time, by system, by status. */
    internal var step by mutableStateOf<StatStep?>(null)
        private set
    /** Where its highlight is. */
    var at by mutableIntStateOf(0)
        private set
    private var kept = ArrayList<Int>()

    /** Each day split among all its games instead of its main one, and the pencil on days with a note. */
    val everyGame: Boolean get() = ToolsStore.of(plan).value(plan, ToolPlans.DAY_SHOWS) == ToolPlans.EVERY
    val noteMarks: Boolean get() = ToolsStore.of(plan).value(plan, ToolPlans.NOTE_MARKS) == ToolChoice.ON

    var day by mutableStateOf(LocalDate.now())
        private set
    /** Where the highlight is: on the calendar, or in the day's lines at [pick]. */
    var inDay by mutableStateOf(false)
        private set
    var pick by mutableIntStateOf(0)
        private set
    /** One game's days alone, by its key: where "its days" leads from anywhere. */
    var only by mutableStateOf<String?>(null)
        private set
    /** [only] was chosen in here: B gives every game back before it leaves. */
    private var onlyHere = false

    internal val hosts = PageHosts()
    private val ctx: Context? get() = hosts.ctx
    private var wanted: Long = 0
    private var wantedGame: String? = null

    /** The play log is in view: bars over the games as icons. There the highlight is on the bars, or on a game ([inDay]). */
    internal val logged: Boolean get() = step == null && StatsLook.log
    /** In the log L1 and R1 go one further either way: to one day, and to all time. */
    private var beyond by mutableStateOf<LogFar?>(null)
    internal val far: LogFar? get() = beyond.takeIf { logged }
    /** What its games are in order of. */
    internal var order by mutableStateOf(LogOrder.Time)
        private set
    /** How many of its icons stand in a row, as they were laid out. */
    internal var across = 4
    /** What A led here from, in the log: B goes back to it. */
    private val led = ArrayList<Pair<StatSpan, LogFar?>>()

    val today: JournalDay? get() = JournalData.days[day]
    internal val items: List<DayItem> get() = itemsOf(day)
    internal fun itemsOf(date: LocalDate): List<DayItem> =
        if (logged) JournalLog.now.items
        else if (span == StatSpan.Year) monthOf(date).hills.map { DayItem.Played(it) }
        else DayItem.of(JournalData.days[date], JournalData.notes[date].orEmpty(), JournalData.earned(date), JournalData.pictures[date].orEmpty())

    /** The days every sum here is made of: every game's, or those of [only]. */
    internal val counted: Map<LocalDate, JournalDay> get() = if (only != null) JournalData.days else StatsData.days
    val time: StatTime get() = StatTimes.around(span, day, JournalData.first)
    /** The span in view, or the list, in words and figures. */
    internal val scene: StatView get() = StatsAhead.scene(time, if (far == LogFar.All) StatStep.All else step)
    internal fun monthOf(date: LocalDate): StatView = StatsAhead.scene(StatTimes.around(StatSpan.Month, date, JournalData.first), null)
    /** The row of a list the highlight is on. */
    internal val hill: Hill? get() = if (step != null) scene.hills.getOrNull(at) else null
    internal val item: DayItem? get() = if (inDay) items.getOrNull(pick) else null

    /** The sitting the highlight is on, or the one its note belongs to. */
    val session: PlaySession? get() = when (val i = item) { is DayItem.Sitting -> i.s; is DayItem.Note -> i.note.sitting; is DayItem.NoNote -> i.s; else -> null }

    /** The game in view, by its key: the line's, or the one the Journal is of. */
    val gameKey: String? get() = if (step != null) hill?.game?.key else when (val i = item) {
        is DayItem.Note -> i.note.sitting?.k ?: i.note.game
        is DayItem.Earned -> i.feat.game
        is DayItem.Played -> i.hill.key
        is DayItem.Logged -> i.game.key
        is DayItem.Picture -> i.shot.game?.key
        else -> session?.k
    } ?: only

    /** A moment to open on: its day, where a panel that showed a session leads. */
    fun want(ms: Long) {
        wanted = ms
        if (open) arrive()
    }

    /** A game to open on: the days it was played, the latest first in view. */
    fun showGame(key: String) {
        wantedGame = key
        if (open) arrive() else show()
    }

    private fun arrive() {
        val game = wantedGame
        val ms = wanted
        wantedGame = null; wanted = 0
        step = null; entry = null; kept.clear()
        // The days of one game are far apart: a month shows several.
        if (game != null) { onlyHere = false; span = StatSpan.Month; beyond = null; led.clear(); keepTo(game) }
        else if (ms > 0) {
            if (only != null) { only = null; JournalData.gather() }
            inDay = false; pick = 0; led.clear()
            beyond = LogFar.Day.takeIf { StatsLook.log }
            day = JournalDays.dayOf(ms, JournalData.zone).coerceIn(JournalData.earliest, JournalData.today)
        }
    }

    /** One game's days alone, from in here: B gives every game back. */
    internal fun keepOne(key: String) { onlyHere = true; Sounds.select(); keepTo(key) }

    private fun keepTo(key: String?) {
        only = key
        JournalData.gather()
        inDay = far == LogFar.All && items.isNotEmpty(); pick = 0
        // The day stays when the game was played then too.
        if (day !in JournalData.days) day = JournalDays.opening(JournalData.days, JournalData.today)
        day = day.coerceIn(JournalData.earliest, JournalData.today)
    }

    /** Everything as it opens, on the latest day played. */
    private fun fresh() {
        only = null; onlyHere = false
        StatsData.ready()
        JournalData.gather()
        inDay = false; pick = 0
        beyond = null; led.clear(); order = LogOrder.Time
        span = StatsLook.opensOn; step = null; at = 0; kept.clear(); entry = null; back = null
        day = JournalDays.opening(JournalData.days, JournalData.today)
    }

    /** [on]: the span to open on, where a place leads to more than the player's own first page. */
    fun show(on: StatSpan? = null) {
        if (open) { away = false; if (on != null) { step = null; span = on }; if (wanted > 0 || wantedGame != null) arrive(); return }
        fresh()
        if (on != null) span = on
        arrive()
        origin = Nav.route
        away = false
        open = true
        Sounds.page()
    }

    /** The list the Journal was opened on from Achievements: B there goes back to them, and to what stood here before ([back]). */
    private var entry: StatStep? = null
    private var back: (() -> Unit)? = null

    /** The games finished, over Achievements; every status when none is. */
    internal fun showFinished() {
        val to = if (Libraries.games.any { it.meta.playStatus?.beaten == true }) StatStep.Status(GameStatus.Finished.id) else StatStep.Library
        val s = step; val a = at; val k = ArrayList(kept); val i = inDay; val p = pick; val e = entry; val b = back
        val was: (() -> Unit)? = if (open) ({ step = s; at = a; kept = k; inDay = i; pick = p; entry = e; back = b }) else null
        if (!open) { fresh(); origin = Nav.route; open = true }
        away = false; ToolMenu.drop(MENU)
        step = to; at = 0; kept = ArrayList(); inDay = false; entry = to; back = was
        Sounds.page()
    }

    /** The page as it opens, made without opening it: what [JournalPreview] shows. */
    internal fun peek() { if (!open) fresh() }

    /** Another layout or choice was put on ([ToolChange]). Another layout shows the span in view, a choice what the Journal opens on. */
    internal fun relaid(layoutToo: Boolean) {
        inDay = false; pick = 0; step = null; at = 0; kept.clear(); beyond = null; led.clear()
        if (!layoutToo) span = StatsLook.opensOn
    }

    /** The Journal's layouts and choices, from the Y menu. */
    fun changeLayout() {
        if (!open) return
        inDay = false; pick = 0; step = null; beyond = null; led.clear()
        ToolChange.show(plan)
    }

    private val changing: Boolean get() = ToolChange.plan == plan

    fun close() {
        if (!open) return
        if (changing) ToolChange.drop()
        ToolMenu.drop(MENU)
        open = false; away = false; origin = null; sheet = false; entry = null; back = null
        shown(0)
    }

    private var pages = 0
    /** Pages of the Journal on a screen: once it is closed and the last has gone, so have the pictures of the hills. */
    internal fun shown(by: Int) {
        pages += by
        if (pages > 0 || open) return
        Peaks.clear(); StatsArt.clear(); StatsAhead.clear()
    }

    internal fun routeIs(route: Route) {
        if (open && away && route == origin) away = false
    }

    /** The sessions or the notes changed: the same day and the same place, as far as they are still there. */
    internal fun gathered() {
        if (!open) return
        day = day.coerceIn(JournalData.earliest, JournalData.today)
        val n = items.size
        if (n == 0) inDay = false else if (far == LogFar.All) inDay = true
        pick = pick.coerceIn(0, (n - 1).coerceAtLeast(0))
        if (step != null) at = at.coerceIn(0, (scene.hills.size - 1).coerceAtLeast(0))
    }

    /** Another span with the same day in it: from a month to the week of the day in view, and the other way. */
    fun pickSpan(to: StatSpan) {
        if (to == span && step == null && far == null) return
        beyond = null; led.clear()
        span = to; step = null; at = 0; kept.clear(); inDay = false; pick = 0
        Sounds.select()
    }

    /** The log's spans in their order: one day, the Journal's three, all time. */
    private fun logStep(by: Int) {
        val now = when (far) { LogFar.Day -> -1; LogFar.All -> StatSpan.entries.size; null -> span.ordinal }
        when (val to = now + by) {
            -1 -> goBeyond(LogFar.Day)
            in StatSpan.entries.indices -> pickSpan(StatSpan.entries[to])
            StatSpan.entries.size -> goBeyond(LogFar.All)
        }
    }

    /** One day, or all time: no bars there to be on, so the highlight is on the games. */
    private fun goBeyond(to: LogFar) {
        if (to == LogFar.Day) span = StatSpan.Week else span = StatSpan.Year
        beyond = to; led.clear(); pick = 0
        inDay = to == LogFar.All && items.isNotEmpty()
        Sounds.select()
    }

    /** A on a bar: a month of the year, or a day by its hours. There A goes on to the games. */
    private fun logIn() {
        val day = JournalData.days[day]
        when {
            far != null -> if (items.isNotEmpty()) { inDay = true; pick = 0; Sounds.select() } else Sounds.error()
            span == StatSpan.Year -> if (JournalData.month(YearMonth.from(this.day)).seconds > 0) { led += span to far; span = StatSpan.Month; pick = 0; Sounds.select() } else Sounds.error()
            day != null && day.seconds > 0 -> { led += span to far; beyond = LogFar.Day; pick = 0; Sounds.select() }
            else -> Sounds.error()
        }
    }

    /** Something A can go into from the bar in view. */
    internal val leads: Boolean get() = if (far != null) items.isNotEmpty() else if (span == StatSpan.Year) JournalData.month(YearMonth.from(day)).seconds > 0 else (today?.seconds ?: 0L) > 0

    /** The games in another order, the highlight still on the same one. */
    private fun reorder() {
        val was = (item as? DayItem.Logged)?.game?.key
        order = order.next
        if (was != null) pick = items.indexOfFirst { (it as? DayItem.Logged)?.game?.key == was }.coerceAtLeast(0)
        Sounds.select()
    }

    /** By [by] weeks, months or years: -1 is the one before. */
    fun turn(by: Int) = if (far == LogFar.All) Unit else if (far == LogFar.Day) goFar(day.plusDays(by.toLong())) else when (span) {
        StatSpan.Week -> goFar(day.plusWeeks(by.toLong()))
        StatSpan.Month -> goMonth(by)
        StatSpan.Year -> goFar(JournalDays.inMonth(day, YearMonth.from(day).plusYears(by.toLong()), LocalDate.MIN, LocalDate.MAX))
    }

    /** [to], or as near as the first play and today allow; past them there is nothing. */
    private fun goFar(to: LocalDate) { if (to.coerceIn(JournalData.earliest, JournalData.today) == day) Sounds.error() else goDay(to) }

    /** A month of the year touched: the highlight goes there; the one it is on already opens. */
    fun tapMonth(m: YearMonth) {
        if (m < YearMonth.from(JournalData.earliest) || m > YearMonth.from(JournalData.today)) return
        if (m == YearMonth.from(day) && !inDay) { act(); return }
        goDay(JournalDays.inMonth(day, m, JournalData.earliest, JournalData.today))
    }

    /** Into a list, or from one to another way to look at it. Only a status is a step further in. */
    internal fun stepIn(s: StatStep) {
        beyond = null; led.clear()
        if (s is StatStep.Status || step == null) kept.add(at) else while (kept.size > 1) kept.removeLastOrNull()
        step = s; at = 0; inDay = false; pick = 0
        Sounds.select()
    }

    fun goTo(i: Int) {
        if (i !in scene.hills.indices) return
        if (at == i) { act(); return }
        at = i
        Sounds.move()
    }

    internal fun play(g: Game) {
        val c = ctx ?: return
        Launcher.launch(Host.activity ?: c, g)
    }

    private fun rtl() = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

    /** A day touched: the highlight goes there; the one it is on already opens. */
    fun tapDay(to: LocalDate) {
        if (to > JournalData.today || to < JournalData.earliest) return
        if (to == day && !inDay) { act(); return }
        goDay(to)
    }

    fun goDay(to: LocalDate) {
        val d = to.coerceIn(JournalData.earliest, JournalData.today)
        val was = inDay
        inDay = false
        if (d == day) { if (was) Sounds.move(); return }
        day = d; pick = 0
        Sounds.move()
    }

    /** [by] months on (or back), on the day of the same number. */
    fun goMonth(by: Int) {
        val to = YearMonth.from(day).plusMonths(by.toLong())
        if (to < YearMonth.from(JournalData.earliest) || to > YearMonth.from(JournalData.today)) { Sounds.error(); return }
        goDay(JournalDays.inMonth(day, to, JournalData.earliest, JournalData.today))
    }

    fun tapItem(i: Int) {
        if (i !in items.indices) return
        // The other screen's lines act on the second touch, like every entry.
        if (inDay && pick == i) { act(); return }
        inDay = true; pick = i
        Sounds.move()
    }

    /** A: into the day from the calendar; there it opens the game, or writes the note. */
    fun act() {
        if (changing) { ToolChange.a(); return }
        if (step != null) { hill?.act?.invoke() ?: Sounds.error(); return }
        if (logged && !inDay && StatsData.days.isNotEmpty()) { logIn(); return }
        // Nothing played at all: something to play.
        if (!inDay && StatsData.days.isEmpty() && items.isEmpty()) { AchievementsUi.close(); close(); PlayNextUi.show(); return }
        if (!inDay) { if (items.isNotEmpty()) { inDay = true; pick = 0; Sounds.select() } else Sounds.error(); return }
        when (val i = item) {
            is DayItem.Sitting -> JournalData.game(i.s.k)?.let { Sounds.select(); Nav.openMenu(it) } ?: run { Sounds.error(); Toasts.show(Tx.s(R.string.journal_game_gone)) }
            is DayItem.Note -> { Sounds.select(); writeNote(i.note.key, i.note.sitting, i.note.game) }
            is DayItem.NoNote -> { Sounds.select(); writeNote(JournalData.noteKey(i.s), i.s, i.s.k) }
            is DayItem.Earned -> achievementsOf(i.feat.game)
            is DayItem.Picture -> (Host.activity ?: ctx)?.let { c -> Sounds.select(); away = true; openTool(c, "gallery") { GalleryUi.landOn = i.shot.file.path; FocusMemory.remember(Route.Tool("gallery").key, i.shot.file.path) } }
            is DayItem.Played -> keepOne(i.hill.key)
            is DayItem.Logged -> JournalData.game(i.game.key)?.let { Sounds.select(); Nav.openMenu(it) } ?: run { Sounds.error(); Toasts.show(Tx.s(R.string.journal_game_gone)) }
            null -> Sounds.error()
        }
    }

    /** The key [s]'s note is kept under: its own, or the one it had before its game's key changed. */
    private fun noteKeyOf(s: PlaySession): String =
        JournalData.notes[JournalDays.dayOf(s.s, JournalData.zone)]?.firstOrNull { n -> n.sitting?.let { it.k == s.k && it.s == s.s } == true }?.key ?: JournalData.noteKey(s)

    private fun writeNote(key: String, s: PlaySession?, game: String) {
        TextEntry.ask(
            { if (s != null) Tx.s(R.string.apps_journal_note_for, JournalData.title(game), formatPlayLong(s.d)) else Tx.s(R.string.apps_journal_note_about, JournalData.title(game)) },
            ExtrasStore.notes.sessions[key].orEmpty(),
        ) { t ->
            ExtrasStore.updateNotes { n -> n.copy(sessions = if (t.isBlank()) n.sessions - key else n.sessions + (key to t.trim().take(240))) }
        }
    }

    private fun writeGameNote(k: String) {
        TextEntry.ask({ Tx.s(R.string.apps_journal_note_about, JournalData.title(k)) }, ExtrasStore.notes.games[k].orEmpty()) { t ->
            ExtrasStore.updateNotes { n -> n.copy(games = if (t.isBlank()) n.games - k else n.games + (k to t.trim().take(400))) }
        }
    }

    /** The first achievement of the game in view, when it has any: X opens them. */
    val feat: Feat? get() = (if (step != null) hill?.game?.key else if (item is DayItem.Sitting || item is DayItem.Earned || item is DayItem.Played || item is DayItem.Logged) gameKey else null)?.let { k -> GameFeats.all.firstOrNull { it.game == k } }

    private fun achievementsOf(key: String?) {
        val g = key?.let { Libraries.byKey(it) } ?: run { Sounds.error(); return }
        AchievementsUi.showGame(g)
    }

    /** Y: what else can be done with the line in view and its game, and with the whole history. */
    fun more() {
        // In the log a sitting is only meant where one day is in view.
        val sat = if (far == LogFar.Day) today?.sessions.orEmpty().filter { !inDay || it.k == gameKey } else emptyList()
        val s = if (logged) sat.lastOrNull { inDay || it.k == today?.main } else if (step != null || span == StatSpan.Year) null else session ?: (items.firstNotNullOfOrNull { (it as? DayItem.NoNote)?.s ?: (it as? DayItem.Note)?.note?.sitting }.takeIf { !inDay })
        val k = gameKey
        val g = k?.let { JournalData.game(it) }
        val all = JournalData.sessions()
        val about = k?.let { JournalData.title(it) }
        val actions = buildList {
            // Whose note and whose stars: a line of its own, for the history's rows are not about that game.
            if (s != null) add(MenuAction("note", Tx.s(R.string.apps_journal_note), Glyph.Pencil, Palette.Butter, sub = JournalData.title(s.k)) { writeNote(noteKeyOf(s), s, s.k) })
            if (inDay && s != null && sat.size <= 1) add(MenuAction("edit", Tx.s(R.string.journal_more_edit), Glyph.Clock, Palette.Sky) { PlaySessions.openMenu(s) })
            if (k != null && step == null) add(MenuAction("game", Tx.s(R.string.apps_journal_game_note), Glyph.Journal, Palette.Peach, sub = about) { writeGameNote(k) })
            if (g != null && step == null) add(MenuAction("rate", Tx.s(R.string.apps_journal_rate), Glyph.Star, Palette.Butter, sub = about) { RatingUi.open(g) })
            // X has the order of the games there.
            if (logged && feat != null) add(MenuAction("feats", Tx.s(R.string.apps_achievements_title), Glyph.Trophy, Palette.Sky, sub = about) { achievementsOf(k) })
            if (only != null) add(MenuAction("every", Tx.s(R.string.journal_more_every), Glyph.Covers, Palette.Mint) { onlyHere = false; keepTo(null) })
            else if (k != null && step == null) add(MenuAction("only", Tx.s(R.string.journal_more_only), Glyph.Eye, Palette.Mint, sub = about) { onlyHere = true; keepTo(k) })
            if (step != StatStep.All && far != LogFar.All) add(MenuAction("all", Tx.s(R.string.story_all), Glyph.Clock, Palette.Mint) { if (logged) goBeyond(LogFar.All) else stepIn(StatStep.All) })
            if (step != StatStep.Systems) add(MenuAction("systems", Tx.s(R.string.stats_by_system), Glyph.Gamepad, Palette.Lavender) { stepIn(StatStep.Systems) })
            if (step != StatStep.Library) add(MenuAction("library", Tx.s(R.string.story_library), Glyph.Checklist, Palette.Peach) { stepIn(StatStep.Library) })
            add(MenuAction("layout", Tx.s(R.string.tools_change), Glyph.Sliders, Palette.Butter) { changeLayout() })
            if (scene.hills.isNotEmpty() && far != LogFar.Day) add(MenuAction("save", Tx.s(R.string.story_save), Glyph.Image, Palette.Sky) { sheet = true })
            if (all.isNotEmpty()) add(MenuAction("export", Tx.s(R.string.home_play_export), Glyph.Export, Palette.Sky) { (Host.activity ?: ctx)?.let { exportStats(it) } })
            if (all.isNotEmpty()) add(MenuAction("clear", Tx.s(R.string.stats_sessions_clear_all), Glyph.Trash, Palette.Peach) {
                Confirm.hold({ Tx.s(R.string.stats_sessions_clear_all_ask) }, { clearDetail(all, null) }, { Tx.s(R.string.common_clear) }) {
                    PlaySessions.clear(all)
                    Toasts.show(Tx.p(R.plurals.stats_sessions_cleared, all.size))
                }
            })
        }
        ToolMenu.open(MENU, actions)
    }

    /** The picture saved last, for the tests to look at. */
    internal var saved: File? = null
    /** The sheet to save is being laid out ([StatsSheet]). */
    internal var sheet by mutableStateOf(false)
        private set

    /** What is in view as a picture in ROMs/screenshots, where the Gallery finds it. */
    internal fun sheetDone(b: Bitmap?) {
        sheet = false
        CoroutineScope(Dispatchers.Main).launch {
            val ok = b != null && runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(io.github.zahakj.tandem.Library.romsDir, "screenshots").apply { mkdirs() }
                    val f = File(dir, GameShot.fileName("Tandem Journal", LocalDateTime.now())) // tx-ok: a file's name
                    // A layer's picture is the graphics chip's: read back before it is written.
                    val own = if (b.config == Bitmap.Config.HARDWARE) checkNotNull(b.copy(Bitmap.Config.ARGB_8888, false)) else b
                    check(f.outputStream().use { own.compress(Bitmap.CompressFormat.PNG, 100, it) }) { "not written" }
                    saved = f
                    true
                }
            }.onFailure { android.util.Log.w("Tandem", "journal picture", it) }.getOrDefault(false)
            Toasts.show(Tx.s(if (ok) R.string.story_saved else R.string.story_save_failed))
        }
    }

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "journal"

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null && !PlaySessions.open && StatusSorter.queue == null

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
        } else if (role == TryOnKeys.Role.Keep && aDown) { aDown = false; act() }
        return true
    }

    private fun pad(dx: Int, dy: Int) {
        if (changing) { ToolChange.pad(dx, dy); return }
        if (step != null) { if (dy != 0 && at + dy in scene.hills.indices) { at += dy; Sounds.move() }; return }
        if (logged) { logPad(dx, dy); return }
        if (inDay) {
            val to = pick + dy
            if (dy != 0 && to in items.indices) { pick = to; Sounds.move() }
            else if (dy < 0) { inDay = false; Sounds.move() }
            // Sideways the day itself changes, and the highlight goes back to it.
            else if (dx != 0) move(dx, 0)
        } else move(dx, dy)
    }

    /** Along the bars, and down to the icons, which stand [across] in a row; up from their first row is the bars again. */
    private fun logPad(dx: Int, dy: Int) {
        if (!inDay) {
            if (dy > 0 && items.isNotEmpty()) { inDay = true; Sounds.move() }
            else if (dx != 0) move(dx, 0)
            return
        }
        val last = items.lastIndex
        val to = pick + dx + dy * across
        when {
            to < 0 && dy < 0 -> if (far != LogFar.All) { inDay = false; Sounds.move() }
            to in 0..last -> { pick = to; Sounds.move() }
            // Under it nothing stands, but there is a row below.
            dy > 0 && pick / across < last / across -> { pick = last; Sounds.move() }
        }
    }

    /** Over the days, or over the months of the year, as they stand: past an edge comes the time before or after. */
    private fun move(dx: Int, dy: Int) {
        // Over the hills and in the log the months stand in one row.
        val row = StatsLook.hills || StatsLook.log
        if (span == StatSpan.Year) {
            val by = dx + dy * if (row) 12 else YEAR_ACROSS
            val m = YearMonth.from(day).plusMonths(by.toLong()).coerceIn(YearMonth.from(JournalData.earliest), YearMonth.from(JournalData.today))
            if (m == YearMonth.from(day) && !inDay) Sounds.error() else goDay(JournalDays.inMonth(day, m, JournalData.earliest, JournalData.today))
        } else goDay(JournalDays.step(day, dx + dy * 7, JournalData.earliest, JournalData.today))
    }

    /** The months of a year stand four in a row. */
    internal const val YEAR_ACROSS = 4

    fun back() {
        if (changing) { ToolChange.b(); return }
        Sounds.back()
        when {
            step != null && step == entry -> { val b = back; entry = null; back = null; if (b != null) { b(); AchievementsUi.uncover() } else close() }
            step != null -> { step = if (step is StatStep.Status) StatStep.Library else null; at = kept.removeLastOrNull() ?: 0 }
            inDay && far != LogFar.All -> inDay = false
            logged && led.isNotEmpty() -> led.removeAt(led.lastIndex).let { (s, f) -> span = s; beyond = f; pick = 0 }
            only != null && onlyHere -> { onlyHere = false; keepTo(null) }
            else -> close()
        }
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        if (changing && b != Button.Screenshot && b != Button.Clip) return ToolChange.onButton(b)
        if (logged) when (b) {
            Button.R1 -> { logStep(1); return true }
            Button.L1 -> { logStep(-1); return true }
            Button.X -> { if (items.size > 1) reorder(); return true }
            else -> Unit
        }
        when (b) {
            Button.R1 -> if (step == null) StatSpan.entries.getOrNull(span.ordinal + 1)?.let { pickSpan(it) }
            Button.L1 -> if (step == null) StatSpan.entries.getOrNull(span.ordinal - 1)?.let { pickSpan(it) }
            Button.X -> if (feat != null) achievementsOf(gameKey)
            Button.Y -> more()
            Button.Start, Button.Screenshot, Button.Clip -> return false
            else -> Unit
        }
        return true
    }
}

/** The Journal in words. Every number comes from data/JournalDays.kt. */
object JournalText {
    /** "7:10 PM · 40 min". */
    fun sitting(s: PlaySession): String = Tx.s(R.string.apps_journal_day, Tx.time(Date(s.s)), formatPlayLong(s.d))

    /** What a day held: "1 h 10 min · 2 games". */
    fun day(d: JournalDay?): String =
        if (d == null || d.sessions.isEmpty()) Tx.s(R.string.journal_day_none) else Tx.p(R.plurals.journal_day_line, d.games.size, formatPlayLong(d.seconds), d.games.size)

    /** "Thursday, December 24", with its year when that is not this one. */
    fun date(date: LocalDate): String = capital(Dates.main(date, if (date.year == JournalData.today.year) DateKind.LongDay else DateKind.JournalDay))

    /** "Thu, Dec 24", with its year when that is not this one: a day on a card. */
    fun brief(date: LocalDate): String = capital(Dates.main(date, if (date.year == JournalData.today.year) DateKind.WidgetDay else DateKind.SessionDay))

    /** "December 24" under or over its weekday. */
    fun short(date: LocalDate): String = Dates.main(date, if (date.year == JournalData.today.year) DateKind.WidgetDayMonth else DateKind.JournalDate)

    /** The same where there is little room: "Dec 30, 2025" of another year. */
    fun played(date: LocalDate): String = if (date.year == JournalData.today.year) short(date) else Dates.main(date, DateKind.Date)

    fun weekday(date: LocalDate): String = capital(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, Lang.regional))

    /** "December": the month alone, as a title. */
    fun month(m: YearMonth): String = capital(m.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, Lang.regional))

    fun year(m: YearMonth): String = Tx.numbers(DateKind.JournalYear.gregorian(m.atDay(1).atStartOfDay(JournalData.zone)))

    /** "December 2026", in the order the language writes it. */
    fun monthYear(m: YearMonth): String = capital(Tx.numbers(DateKind.JournalMonth.gregorian(m.atDay(1).atStartOfDay(JournalData.zone))))

    /** A title begins with a capital, also where the language writes its months and days without one. */
    private fun capital(s: String): String = s.replaceFirstChar { it.titlecase(Lang.locale) }
}

/** Once in the app root, over the home: the page, its buttons, and the gathering whenever what it draws from changes. */
@Composable
fun JournalHost() {
    JournalUi.hosts.Here()
    val open = JournalUi.open
    val showing = JournalUi.showing
    val sessions = HomeStore.sessions
    val notes = ExtrasStore.notes
    val libs = Libraries.all
    val view = Privacy.view
    val meta = if (open) Store.meta else null
    val own = OwnStore.data
    LaunchedEffect(open, sessions, notes, libs, view) { if (open) { JournalData.gather(); JournalUi.gathered() } else JournalCovers.rest() }
    LaunchedEffect(open, sessions, meta, libs, view, own) {
        // Closed there is time: many changes in a row, as while a library is read, are taken together.
        if (open) StatsData.ready() else { if (libs == null) return@LaunchedEffect; delay(600) }
        StatsData.refresh()
        // The page it opens on, made too.
        if (!open) withContext(Dispatchers.Default) { runCatching { StatsAhead.scene(StatTimes.back(StatsLook.opensOn, 0, StatsData.today, JournalData.first), null) } }
    }
    LaunchedEffect(open) { if (open) withContext(Dispatchers.Default) { runCatching { GameFeats.load() } } }
    LaunchedEffect(open, libs, view) { if (open) JournalData.loadPictures() }
    // Made as the page comes up: a home drawn anew since the start would else have B before it.
    if (showing) BackHandler(!Nav.overlayOpen && !PlaySessions.open && StatusSorter.queue == null) { JournalUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> JournalUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { JournalUi.routeIs(route) }
    PlaceTurn(showing, Modifier.fillMaxSize(), still = true, start = true) { ToolStage(ToolChange.plan == JournalUi.plan) { JournalPage() } }
    // A session's own menu and its two editors, over the page.
    if (showing) PlaySessionPopups()
    // Sorting the played games with no status, over the page.
    StatusSorterPopup()
}

/** Make it yours, on Tools: the page itself over the home, with the choices being tried. */
@Composable
fun JournalPreview() {
    val up = Studio.toolHeld == JournalUi.plan && !JournalUi.open
    LaunchedEffect(up) { if (up) JournalUi.peek() else if (!JournalUi.open) JournalCovers.rest() }
    val opens = StatsLook.opensOn
    LaunchedEffect(opens) { if (up) JournalUi.relaid(layoutToo = false) }
    ToolPreview(up) { JournalPage() }
}
