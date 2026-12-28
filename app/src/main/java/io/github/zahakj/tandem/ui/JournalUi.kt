package io.github.zahakj.tandem.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

/*
 * Journal: the month as a calendar of what was played, and the day in it. This file is its state and its buttons;
 * the calendar is drawn in JournalCalendar.kt, a day's sittings in JournalDayPane.kt, and the pages of each layout in
 * JournalPages.kt. data/JournalDays.kt owns the days and their sums. On the calendar the D-pad moves over the days and
 * L1 and R1 change the month; A goes into the day, where A opens the game or the note, X its trophies and Y the rest:
 * the sitting's length, day, merging and deleting (PlaySessions.kt), the game's note and rating, clearing, the CSV files.
 * Like Play next it is a page over the home, driven by its own state.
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

    /** What was earned on [date], Tandem's own and the achievements that came with a day. */
    fun earned(date: LocalDate): List<Feat> = TrophyFeats.all.filter { it.earned && it.earnedAt > 0 && JournalDays.dayOf(it.earnedAt, zone) == date }
}

/** A line under a day: one of its sittings, one of its notes, or the place for a first one. */
sealed interface DayItem {
    data class Sitting(val s: PlaySession) : DayItem
    data class Note(val note: JournalNote) : DayItem
    /** No note yet: one written here goes with [s]. */
    data class NoNote(val s: PlaySession) : DayItem

    companion object {
        /** The day's lines: its sittings in order, then its notes, or the place for one. */
        fun of(d: JournalDay?, notes: List<JournalNote>): List<DayItem> =
            d?.sessions.orEmpty().map { Sitting(it) } + notes.map { Note(it) } +
                (if (notes.isEmpty()) listOfNotNull(d?.let { day -> day.sessions.lastOrNull { it.k == day.main } }).map { NoNote(it) } else emptyList())
    }
}

object JournalUi {
    /** Its layouts and choices, kept in data/ToolStore.kt. */
    val plan = ToolPlans.Journal

    var open by mutableStateOf(false)
        private set
    var away by mutableStateOf(false)
        private set
    /** The trophies opened from a sitting stand over it; B there comes back here. */
    val showing: Boolean get() = open && !away && !TrophiesUi.showing
    private var origin: Route? = null

    /** How the Journal is laid out, by its name. */
    val layout: String get() = ToolsStore.of(plan).layout(plan)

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

    internal var ctx: Context? = null
    private var wanted: Long = 0
    private var wantedGame: String? = null

    val today: JournalDay? get() = JournalData.days[day]
    val items: List<DayItem> get() = itemsOf(day)
    internal fun itemsOf(date: LocalDate): List<DayItem> = DayItem.of(JournalData.days[date], JournalData.notes[date].orEmpty())
    val item: DayItem? get() = if (inDay) items.getOrNull(pick) else null

    /** The sitting the highlight is on, or the one its note belongs to. */
    val session: PlaySession? get() = when (val i = item) { is DayItem.Sitting -> i.s; is DayItem.Note -> i.note.sitting; is DayItem.NoNote -> i.s; null -> null }

    /** The game in view, by its key: the line's, or the one the Journal is of. */
    val gameKey: String? get() = session?.k ?: (item as? DayItem.Note)?.note?.game ?: only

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
        if (game != null) { onlyHere = false; keepTo(game) }
        else if (ms > 0) {
            if (only != null) { only = null; JournalData.gather() }
            inDay = false; pick = 0
            day = JournalDays.dayOf(ms, JournalData.zone).coerceIn(JournalData.earliest, JournalData.today)
        }
    }

    private fun keepTo(key: String?) {
        only = key
        JournalData.gather()
        inDay = false; pick = 0
        // The day stays when the game was played then too.
        if (day !in JournalData.days) day = JournalDays.opening(JournalData.days, JournalData.today)
        day = day.coerceIn(JournalData.earliest, JournalData.today)
    }

    fun show() {
        if (open) { away = false; if (wanted > 0 || wantedGame != null) arrive(); return }
        only = null; onlyHere = false
        JournalData.gather()
        inDay = false; pick = 0
        day = JournalDays.opening(JournalData.days, JournalData.today)
        arrive()
        origin = Nav.route
        away = false
        open = true
        Sounds.page()
    }

    /** The page as it opens, made without opening it: what [JournalPreview] shows. */
    internal fun peek() {
        if (open) return
        only = null; onlyHere = false; inDay = false; pick = 0
        JournalData.gather()
        day = JournalDays.opening(JournalData.days, JournalData.today)
    }

    /** Another layout or choice was put on ([ToolChange]): the same day in it, the highlight on it. */
    internal fun relaid() {
        inDay = false; pick = 0
        // Only days with something in them stand in Days played.
        if (layout == ToolPlans.PLAYED && day !in JournalData.played) (JournalData.played.firstOrNull { it < day } ?: JournalData.played.lastOrNull())?.let { day = it }
    }

    /** Change layout, from the Y menu or from Tandem's own panel. */
    fun changeLayout() {
        if (!open) return
        inDay = false; pick = 0
        ToolChange.show(plan)
    }

    private val changing: Boolean get() = ToolChange.plan == plan

    fun close() {
        if (!open) return
        if (changing) ToolChange.drop()
        ToolMenu.drop(MENU)
        open = false; away = false; origin = null
    }

    internal fun routeIs(route: Route) {
        if (open && away && route == origin) away = false
    }

    /** The sessions or the notes changed: the same day and the same place, as far as they are still there. */
    internal fun gathered() {
        if (!open) return
        day = day.coerceIn(JournalData.earliest, JournalData.today)
        val n = items.size
        if (n == 0) inDay = false
        pick = pick.coerceIn(0, (n - 1).coerceAtLeast(0))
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
        if (layout == ToolPlans.PLAYED) {
            val here = YearMonth.from(day)
            val to = if (by < 0) JournalData.played.firstOrNull { YearMonth.from(it) < here } else JournalData.played.lastOrNull { YearMonth.from(it) > here }?.let { m -> JournalData.played.first { YearMonth.from(it) == YearMonth.from(m) } }
            if (to != null) goDay(to) else Sounds.error()
            return
        }
        val to = YearMonth.from(day).plusMonths(by.toLong())
        if (to < YearMonth.from(JournalData.earliest) || to > YearMonth.from(JournalData.today)) { Sounds.error(); return }
        goDay(JournalDays.inMonth(day, to, JournalData.earliest, JournalData.today))
    }

    /** From one day played to the next: [by] 1 goes back in time, as the days are listed. */
    private fun goPlayed(by: Int) {
        val l = JournalData.played
        val at = l.indexOf(day)
        val to = if (at >= 0) l.getOrNull(at + by) else if (by > 0) l.firstOrNull { it < day } else l.lastOrNull { it > day }
        if (to != null) goDay(to)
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
        if (!inDay) { if (items.isNotEmpty()) { inDay = true; pick = 0; Sounds.select() } else Sounds.error(); return }
        when (val i = item) {
            is DayItem.Sitting -> JournalData.game(i.s.k)?.let { Sounds.select(); Nav.openMenu(it) } ?: run { Sounds.error(); Toasts.show(Tx.s(R.string.journal_game_gone)) }
            is DayItem.Note -> { Sounds.select(); writeNote(i.note.key, i.note.sitting, i.note.game) }
            is DayItem.NoNote -> { Sounds.select(); writeNote(JournalData.noteKey(i.s), i.s, i.s.k) }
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

    /** The trophy X opens on: the first of the sitting's game, when it has any. */
    val feat: Feat? get() = (item as? DayItem.Sitting)?.s?.k?.let { k -> TrophyFeats.all.firstOrNull { it.game == k } }

    private fun trophies() {
        val f = feat ?: run { Sounds.error(); return }
        TrophiesUi.want(f.key)
        TrophiesUi.show()
    }

    /** Y: what else can be done with the line in view and its game, and with the whole history. */
    fun more() {
        val s = session ?: (items.firstNotNullOfOrNull { (it as? DayItem.NoNote)?.s ?: (it as? DayItem.Note)?.note?.sitting }.takeIf { !inDay })
        val k = gameKey
        val g = k?.let { JournalData.game(it) }
        val all = JournalData.sessions()
        val about = k?.let { JournalData.title(it) }
        val actions = buildList {
            // Whose note and whose stars: a line of its own, for the history's rows are not about that game.
            if (s != null) add(MenuAction("note", Tx.s(R.string.apps_journal_note), Glyph.Pencil, Palette.Butter, sub = JournalData.title(s.k)) { writeNote(noteKeyOf(s), s, s.k) })
            if (inDay && s != null) add(MenuAction("edit", Tx.s(R.string.journal_more_edit), Glyph.Clock, Palette.Sky) { PlaySessions.openMenu(s) })
            if (k != null) add(MenuAction("game", Tx.s(R.string.apps_journal_game_note), Glyph.Journal, Palette.Peach, sub = about) { writeGameNote(k) })
            if (g != null) add(MenuAction("rate", Tx.s(R.string.apps_journal_rate), Glyph.Star, Palette.Butter, sub = about) { RatingUi.open(g) })
            if (only != null) add(MenuAction("every", Tx.s(R.string.journal_more_every), Glyph.Covers, Palette.Mint) { onlyHere = false; keepTo(null) })
            else if (k != null) add(MenuAction("only", Tx.s(R.string.journal_more_only), Glyph.Eye, Palette.Mint, sub = about) { onlyHere = true; keepTo(k) })
            add(MenuAction("layout", Tx.s(R.string.tools_change), Glyph.Sliders, Palette.Butter) { changeLayout() })
            if (all.isNotEmpty()) add(MenuAction("export", Tx.s(R.string.home_play_export), Glyph.Export, Palette.Sky) { (Host.activity ?: ctx)?.let { exportStats(it) } })
            if (all.isNotEmpty()) add(MenuAction("clear", Tx.s(R.string.stats_sessions_clear_all), Glyph.Trash, Palette.Peach) {
                Confirm.hold({ Tx.s(R.string.stats_sessions_clear_all_ask) }, { clearDetail(all, null) }, { Tx.s(R.string.common_clear) }) {
                    PlaySessions.clear(all)
                    Toasts.show(Tx.p(R.plurals.stats_sessions_cleared, all.size))
                }
            })
        }
        // Nothing played or written yet: the one thing there is, without a list of one.
        if (actions.size == 1) { changeLayout(); return }
        ToolMenu.open(MENU, actions)
    }

    /** Whose menu [ToolMenu] shows. */
    const val MENU = "journal"

    private fun owning() = showing && !Nav.overlayOpen && ChoicePicker.row == null && !PlaySessions.open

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
        if (inDay) {
            val to = pick + dy
            // The day large on the big screen: its sittings stand side by side there.
            if (layout == ToolPlans.DAY && dx != 0) { if (pick + dx in items.indices) { pick += dx; Sounds.move() } }
            else if (dy != 0 && to in items.indices) { pick = to; Sounds.move() }
            else if (dy < 0) { inDay = false; Sounds.move() }
            // Sideways the day itself changes, and the highlight goes back to it.
            else if (dx != 0) step(dx)
        } else if (layout == ToolPlans.PLAYED && dy != 0) { if (dy > 0) act() } else step(if (dx != 0) dx else dy * 7)
    }

    private fun step(by: Int) {
        if (layout == ToolPlans.PLAYED) goPlayed(by) else goDay(JournalDays.step(day, by, JournalData.earliest, JournalData.today))
    }

    fun back() {
        if (changing) { ToolChange.b(); return }
        Sounds.back()
        when {
            inDay -> inDay = false
            only != null && onlyHere -> { onlyHere = false; keepTo(null) }
            else -> close()
        }
    }

    fun onButton(b: Button): Boolean {
        if (!owning()) return false
        if (ToolMenu.isOf(MENU)) return ToolMenu.onButton(b)
        if (changing && b != Button.Screenshot && b != Button.Clip) return ToolChange.onButton(b)
        when (b) {
            Button.R1 -> goMonth(1)
            Button.L1 -> goMonth(-1)
            Button.X -> if (feat != null) trophies()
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
    val ctx = LocalContext.current
    DisposableEffect(ctx) {
        JournalUi.ctx = ctx
        onDispose { if (JournalUi.ctx === ctx) JournalUi.ctx = null }
    }
    val open = JournalUi.open
    val showing = JournalUi.showing
    val sessions = HomeStore.sessions
    val notes = ExtrasStore.notes
    val libs = Libraries.all
    val view = Privacy.view
    LaunchedEffect(open, sessions, notes, libs, view) { if (open) { JournalData.gather(); JournalUi.gathered() } else JournalCovers.rest() }
    LaunchedEffect(open, libs, view) { if (open) JournalData.loadPictures() }
    BackHandler(showing && !Nav.overlayOpen && !PlaySessions.open) { JournalUi.back() }
    InterceptButtons(showing, front = true) { b: Button -> JournalUi.onButton(b) }
    val route = Nav.route
    LaunchedEffect(route) { JournalUi.routeIs(route) }
    PlaceTurn(showing, Modifier.fillMaxSize(), still = true) { ToolStage(ToolChange.plan == JournalUi.plan) { JournalPage() } }
    // A session's own menu and its two editors, over the page.
    if (showing) PlaySessionPopups()
}

/** Make it yours, on Tools: the page itself over the home, in the layout being tried. */
@Composable
fun JournalPreview() {
    val up = Studio.toolHeld == JournalUi.plan && !JournalUi.open
    LaunchedEffect(up) { if (up) JournalUi.peek() else if (!JournalUi.open) JournalCovers.rest() }
    val layout = JournalUi.layout
    LaunchedEffect(layout) { if (up) JournalUi.relaid() }
    ToolPreview(up) { JournalPage() }
}
