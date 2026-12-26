package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.StatLead
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.TimeToBeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Stats in the whole of Tandem, both screens side by side, over the made-up library with a made-up year of play:
 * stats/<what>-<language>.png. On the way it checks what the sentences claim, what the buttons do and where A leads.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class StatsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "stats").apply { mkdirs() } }
    private lateinit var tag: String
    /** 1: half the Thor's pixels, as every picture test has it. 2: the Thor's own, for the guide. */
    private var scale = 1

    private fun game(title: String): Game = Libraries.games.first { it.title == title }
    private val today = LocalDate.of(2026, 12, 24)
    private fun at(month: Int, day: Int, hour: Int, minute: Int = 0) = LocalDate.of(2026, month, day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun at(date: LocalDate) = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    /**
     * What holds on every page of Stats: a hill's label stands directly over that hill's own top, the chosen hill has
     * its name and time, no label is nearer another than the gap, in the title's words or off the screen, and every
     * row's bar is in the same column.
     */
    private fun tidy(name: String) {
        if (!StatsUi.showing) return
        val page = rule.onAllNodesWithTag("stats").fetchSemanticsNodes().first().boundsInRoot
        val shown = StatsUi.scene!!.hills.take(6)
        val tops = peaks(shown.map { it.amount })
        val labels = ArrayList<androidx.compose.ui.geometry.Rect>()
        var names = 0
        var chosen = true
        where = "words " + listOf("stats-title", "stats-line").flatMap { rule.onAllNodesWithTag(it).fetchSemanticsNodes().map { n -> n.boundsInRoot } } + "; "
        for (i in shown.indices) {
            val full = rule.onAllNodesWithTag("stats-hill-$i").fetchSemanticsNodes().map { it.boundsInRoot }
            val time = rule.onAllNodesWithTag("stats-time-$i").fetchSemanticsNodes().map { it.boundsInRoot }
            assertTrue("$name-$tag: hill $i has more than one label", full.size + time.size <= 1)
            if (StatsUi.row == StatsUi.ROW_LIST && StatsUi.at == i) chosen = full.isNotEmpty()
            names += full.size
            val a = (full + time).firstOrNull() ?: continue
            where += "${if (full.isEmpty()) "time" else "name"} $i $a; "
            val cx = page.width * tops[i].cx
            val over = page.left + if (tag == "ar") page.width - cx else cx
            // The chosen one may stand aside of the title's words, never so far that its top is not under it.
            val picked = StatsUi.row == StatsUi.ROW_LIST && StatsUi.at == i
            assertEquals("$name-$tag: label $i is not over its own top: $a", over, a.center.x, if (picked) a.width / 2 - 8f else 3f * scale)
            assertEquals("$name-$tag: label $i does not stand on its own top: $a", page.height * tops[i].top, a.bottom, 9f * scale)
            labels += a
        }
        if (labels.isNotEmpty()) assertTrue("$name-$tag: the chosen hill has no name", chosen)
        labelled["$name-$tag"] = names to labels.size
        val gap = 6f * scale
        for (i in labels.indices) for (j in i + 1 until labels.size) {
            val a = labels[i]; val b = labels[j]
            val apart = a.right + gap <= b.left || b.right + gap <= a.left || a.bottom + gap <= b.top || b.bottom + gap <= a.top
            assertTrue("$name-$tag: names $i and $j are too near: $a $b", apart)
        }
        val words = listOf("stats-title", "stats-line").flatMap { rule.onAllNodesWithTag(it).fetchSemanticsNodes().map { n -> n.boundsInRoot } }
        for ((i, a) in labels.withIndex()) {
            assertTrue("$name-$tag: name $i leaves the screen: $a", a.left >= 4f && a.right <= page.right - 4f && a.top >= 4f && a.bottom <= page.bottom)
            for (w in words) assertTrue("$name-$tag: name $i is in the words: $a $w", !a.overlaps(w))
        }
        val bars = rule.onAllNodesWithTag("stats-bar", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals("$name-$tag: the bars begin in one column", 1, bars.map { Math.round(it.left) }.distinct().size.coerceAtLeast(1))
        assertEquals("$name-$tag: the bars end in one column", 1, bars.map { Math.round(it.right) }.distinct().size.coerceAtLeast(1))
    }

    /** Where the labels of the last picture checked stand, for a failure to say. */
    private var where = ""

    /** For each picture: how many hills have their name, and how many have any label. */
    private val labelled = LinkedHashMap<String, Pair<Int, Int>>()

    private fun save(name: String) {
        tidy(name)
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    /**
     * A year. This week (Monday the 21st to today, Thursday): 6 h 20 min in four games, 3 h of it in one, which is
     * ahead but not most. December: seven games, one more than the picture names. The year: one game with a little
     * over half of it.
     */
    private fun year() {
        fun s(title: String, month: Int, day: Int, hour: Int, minute: Int, minutes: Int) = PlaySession(game(title).key, at(month, day, hour, minute), minutes * 60L)
        val week = listOf(
            s("Coral Quest", 12, 21, 19, 0, 70), s("Tiny Tactics", 12, 21, 21, 0, 30),
            s("Coral Quest", 12, 22, 18, 30, 40), s("Comet Courier", 12, 22, 20, 0, 40), s("Star Kite Racing", 12, 22, 21, 30, 25),
            s("Coral Quest", 12, 23, 19, 0, 35), s("Tiny Tactics", 12, 23, 20, 30, 30), s("Comet Courier", 12, 23, 21, 30, 30),
            s("Coral Quest", 12, 24, 18, 0, 35), s("Tiny Tactics", 12, 24, 19, 0, 25), s("Star Kite Racing", 12, 24, 20, 0, 20),
        )
        val month = listOf(1, 2, 3, 5, 6).map { s("Meadow Makers", 12, it, 20, 0, 60) } + listOf(8, 9, 10).map { s("Lantern Bay", 12, it, 20, 0, 90) } +
            listOf(12, 13).map { s("Drift Island", 12, it, 15, 0, 60) } + s("Coral Quest", 12, 15, 20, 0, 60)
        val year = (3..8).map { s("Meadow Makers", 8, it, 20, 0, 120) } + s("Lantern Bay", 3, 14, 14, 0, 150)
        HomeStore.editSessions { week + month + year }
        fun set(title: String, change: (GameMeta) -> GameMeta) = Store.update(game(title).key, change)
        set("Coral Quest") { it.copy(status = "playing", statusAt = at(12, 21, 19)) }
        set("Tiny Tactics") { it.copy(status = "playing", statusAt = at(12, 20, 19)) }
        set("Night Bloom") { it.copy(status = "backlog", statusAt = at(11, 2, 10), timeToBeat = TimeToBeat(main = 12 * 3600)) }
        set("Echo Shrine") { it.copy(status = "backlog", statusAt = at(10, 5, 10)) }
        set("Lantern Bay") { it.copy(status = "finished", statusAt = at(12, 10, 22), finishedAt = at(12, 10, 22)) }
        set("Meadow Makers") { it.copy(status = "completed", statusAt = at(8, 8, 22), finishedAt = at(8, 8, 22)) }
        set("Paper Lantern") { it.copy(status = "finished", statusAt = at(1, 2, 10) - 40L * 86_400_000, finishedAt = at(1, 2, 10) - 40L * 86_400_000) }
        set("Owl Night") { it.copy(status = "shelved", statusAt = at(6, 1, 10)) }
    }

    private fun open(tag: String, one: Boolean = false, fresh: Boolean = false) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves")) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; ChoicePicker.close(); PlaySessions.close(); StatusSorter.close()
        PlayNextUi.close(); TrophiesUi.close(); TrophyMore.close(); JournalUi.close(); StatsUi.close()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        JournalData.clock = { today }
        JournalData.weekStart = DayOfWeek.MONDAY
        JournalData.extraPictures = emptyList(); TrophyFeats.extra = emptyList()
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, statusAt = 0, finishedAt = 0, timeToBeat = null) } })
        HomeStore.editSessions { emptyList() }
        ExtrasStore.updateNotes { it.copy(sessions = emptyMap(), games = emptyMap()) }
        ExtrasStore.updateTrophies { it.copy(unlocked = emptyMap()) }
        if (!fresh) year()
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(scale * 369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (scale * if (one) 1580 else 960).toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (!one) Box(Modifier.width(with(d) { (scale * 620).toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    private fun key(code: Int) { rule.runOnUiThread { StatsUi.onKey(code, true, 0); StatsUi.onKey(code, false, 0) }; settle(600) }
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private fun names() = StatsUi.scene!!.hills.map { it.name }
    private fun time(minutes: Int) = formatPlayLong(minutes * 60L)

    private fun pages(tag: String) {
        open(tag)
        val next = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT

        // It opens on the week: 3 h of 6 h 20 min is the most of any game, and is not "most of it".
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        assertTrue(StatsUi.showing)
        rule.onNodeWithTag("stats-title").assertTextEquals(Tx.s(R.string.story_week))
        assertEquals(listOf("Coral Quest", "Tiny Tactics", "Comet Courier", "Star Kite Racing"), names())
        rule.onNodeWithTag("stats-line").assertTextEquals(Tx.p(R.plurals.story_across, 4, time(380), 4) + " " + Tx.s(R.string.story_ahead, "Coral Quest"))
        assertFalse(StatsUi.scene!!.line.contains(Tx.s(R.string.story_most, "Coral Quest")))
        assertEquals(listOf(Tx.s(R.string.story_longest), Tx.s(R.string.story_daypart)), StatsUi.scene!!.facts.map { it.first })
        assertEquals(Tx.s(R.string.story_daypart_evening), StatsUi.scene!!.facts[1].second)
        save("s-1-opens")
        assertEquals("short names: every hill has its name and time: $where", 4 to 4, labelled["s-1-opens-$tag"])

        // The month has seven games: six stand named, the seventh low before them, and all seven are in the list.
        key(up); key(next)
        assertEquals(StatsUi.Tab.Month, StatsUi.tab)
        assertEquals(7, names().size)
        save("s-2-month")
        assertTrue("most of the six hills keep a label: ${labelled["s-2-month-$tag"]}", labelled["s-2-month-$tag"]!!.second >= 4)
        repeat(7) { key(down) }
        assertEquals("the list reaches the one the picture does not name", "Star Kite Racing", StatsUi.hill?.name)
        save("s-3-month-end")

        // The year: a little over half of it in one game, so "most of it" is said; and the longest sitting with its day.
        repeat(7) { key(up) }; key(next)
        assertEquals(StatsUi.Tab.Year, StatsUi.tab)
        rule.onNodeWithTag("stats-title").assertTextEquals(Tx.s(R.string.story_year, 2026))
        val st = io.github.zahakj.tandem.data.StatsStories.of(JournalData.sessions(), io.github.zahakj.tandem.data.StatSpan.Year, today, ZoneId.systemDefault(), DayOfWeek.MONDAY)
        assertEquals(StatLead.Most, st.lead)
        assertTrue(st.hills[0].seconds * 2 > st.seconds)
        rule.onNodeWithTag("stats-line").assertTextEquals(Tx.p(R.plurals.story_across, 7, formatPlayLong(st.seconds), 7) + " " + Tx.s(R.string.story_most, "Meadow Makers"))
        assertEquals(Tx.s(R.string.story_pair, time(150), io.github.zahakj.tandem.Dates.main(LocalDate.of(2026, 3, 14), io.github.zahakj.tandem.DateKind.WidgetDayMonth)), StatsUi.scene!!.facts[0].second)
        assertEquals(Tx.s(R.string.story_busiest), StatsUi.scene!!.facts[1].first)
        save("s-4-year")

        // A on a game opens the Journal on it; B there comes back to the same row.
        key(down); key(down)
        assertEquals("Lantern Bay", StatsUi.hill?.name)
        key(a)
        assertTrue(JournalUi.showing && !StatsUi.showing)
        assertEquals(JournalUi.View.Games, JournalUi.view)
        assertEquals(game("Lantern Bay").key, JournalUi.gameKey)
        rule.runOnUiThread { JournalUi.onKey(b, true, 0); JournalUi.onKey(b, false, 0) }; settle()
        assertTrue(StatsUi.showing && !JournalUi.open)
        assertEquals("Lantern Bay", StatsUi.hill?.name)

        // The library: a hill a status, the backlog's hours said as "at least" while one game has none, and what is left to sort.
        key(up); key(up); key(next)
        assertEquals(StatsUi.Tab.Library, StatsUi.tab)
        rule.onNodeWithTag("stats-line").assertTextEquals(Tx.p(R.plurals.story_library_line, 8, 8) + " " + Tx.s(R.string.story_sentence, Tx.s(R.string.story_backlog_least, formatPlayLong(12 * 3600L))))
        assertEquals(StatsUi.UNSORTED, StatsUi.scene!!.hills.last().key)
        assertEquals(listOf(Tx.s(R.string.story_finished_year) to "2", io.github.zahakj.tandem.data.GameStatus.Completed.label to Tx.s(R.string.story_completed_of, 1, 3)), StatsUi.scene!!.facts)
        save("s-5-library")
        // One step in: a status's games, each with what is said of it; B steps back out to the same row.
        key(down); key(down); key(down)
        assertEquals(Tx.s(R.string.stats_library_shelf_beaten), StatsUi.hill?.name)
        key(a)
        assertEquals(StatsUi.Step.Status("finished"), StatsUi.step)
        assertEquals(listOf("Lantern Bay", "Meadow Makers", "Paper Lantern"), names())
        rule.onNodeWithTag("stats-title").assertTextEquals("Lantern Bay")
        save("s-6-finished")
        rule.runOnUiThread { StatsUi.onKey(b, true, 0); StatsUi.onKey(b, false, 0) }; settle()
        assertNull(StatsUi.step)
        assertEquals(Tx.s(R.string.stats_library_shelf_beaten), StatsUi.hill?.name)
        // The last row sorts the played games that have no status.
        while (StatsUi.hill?.key != StatsUi.UNSORTED) { val was = StatsUi.at; key(down); assertTrue(StatsUi.at > was) }
        key(a)
        assertNotNull(StatusSorter.queue)
        save("s-7-sort")
        rule.runOnUiThread { StatusSorter.close() }; settle()

        // Y: all time, the systems, the last 30 days, and the picture as a file.
        rule.runOnUiThread { StatsUi.onButton(Button.Y) }; settle()
        assertNotNull(ChoicePicker.row)
        save("s-8-more")
        rule.runOnUiThread { ChoicePicker.row!!.pick!!("systems"); ChoicePicker.close() }; settle(2000)
        assertEquals(StatsUi.Step.Systems, StatsUi.step)
        rule.onNodeWithTag("stats-title").assertTextEquals(Tx.s(R.string.stats_by_system))
        assertTrue(names().size >= 3)
        save("s-9-systems")
        rule.runOnUiThread { StatsUi.back(); StatsUi.stepIn(StatsUi.Step.Days) }; settle(2000)
        assertEquals("four days of this week and nineteen before, back to the 25th of November", 15, names().size)
        save("s-10-days")
        // A on a day opens the Journal on it.
        key(a)
        assertTrue(JournalUi.showing)
        assertEquals(today, JournalUi.day)
        rule.runOnUiThread { JournalUi.back() }; settle()
        assertTrue(StatsUi.showing)
        rule.runOnUiThread { StatsUi.back(); StatsUi.stepIn(StatsUi.Step.All) }; settle(2000)
        assertEquals("Meadow Makers", names().first())
        save("s-11-all-time")
        rule.runOnUiThread { StatsUi.back() }; settle()

        // The strip goes round: R1 to Play next, and from there L1 comes back; L1 to Trophies.
        rule.runOnUiThread { StatsUi.onButton(Button.R1) }; settle()
        assertTrue(PlayNextUi.showing && !StatsUi.open)
        rule.runOnUiThread { PlayNextUi.onButton(Button.L1) }; settle()
        assertTrue(StatsUi.showing && !PlayNextUi.open)
        rule.runOnUiThread { StatsUi.onButton(Button.L1) }; settle()
        assertTrue(TrophiesUi.showing && !StatsUi.open)
        rule.runOnUiThread { TrophiesUi.onButton(Button.R1) }; settle()
        assertTrue(StatsUi.showing && !TrophiesUi.open)

        // B leaves on its press; the rest of that press goes nowhere. A held Y finds no tile to pick up.
        assertFalse("the page has Y to itself", gridCanGrab())
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(StatsUi.onKey(b, true, 0), !StatsUi.open, StatsUi.onKey(b, true, 1), StatsUi.onKey(b, false, 0), !StatsUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
        assertFalse("nothing of the places is left under it", PlayNextUi.open || TrophiesUi.open || JournalUi.open)
    }

    @Test fun english() = pages("en")
    @Test fun arabic() = pages("ar")

    private fun newPlayer(tag: String) {
        open(tag, fresh = true)
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        rule.onNodeWithTag("stats-line").assertTextEquals(Tx.s(R.string.story_none_week))
        assertEquals(StatsUi.ROW_VIEW, StatsUi.row)
        assertTrue(StatsUi.scene!!.facts.isEmpty())
        save("new-1-opens")
        rule.runOnUiThread { StatsUi.pickTab(StatsUi.Tab.Library) }; settle()
        rule.onNodeWithTag("stats-line").assertTextEquals(Tx.s(R.string.stats_library_empty))
        assertEquals("said once, on the page", 0, rule.onAllNodesWithTag("stats-none").fetchSemanticsNodes().size)
        save("new-2-library")
    }

    /**
     * The four places as one: each opened twice from the home and timed to its first frame (the first time with
     * everything still to gather, the second as it is after that), pictured at rest for laying side by side, then
     * round the strip both ways with only one of them ever open, and put away by B, by Home and by another screen.
     */
    private fun four(tag: String) {
        open(tag)
        class Place(val name: String, val show: () -> Unit, val isOpen: () -> Boolean, val button: (Button) -> Boolean)
        val places = listOf(
            Place("play-next", { PlayNextUi.show() }, { PlayNextUi.showing }, { PlayNextUi.onButton(it) }),
            Place("journal", { JournalUi.show() }, { JournalUi.showing }, { JournalUi.onButton(it) }),
            Place("trophies", { TrophiesUi.show() }, { TrophiesUi.showing }, { TrophiesUi.onButton(it) }),
            Place("stats", { StatsUi.show() }, { StatsUi.showing }, { StatsUi.onButton(it) }),
        )
        fun only(i: Int, what: String) = assertEquals(what, List(4) { it == i }, places.map { it.isOpen() })
        val times = StringBuilder("To the first frame, in ms on the machine that ran the tests: first opening, then again\n")
        for ((i, p) in places.withIndex()) {
            val ms = List(2) {
                val t = System.nanoTime()
                rule.runOnUiThread { p.show() }
                Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val took = (System.nanoTime() - t) / 1_000_000
                settle(2500)
                only(i, "${p.name} is the one open")
                if (it == 0) save("four-${i + 1}-${p.name}")
                rule.runOnUiThread { Places.closeAll() }; settle()
                assertFalse(Places.open)
                took
            }
            times.append("${p.name}: ${ms[0]}, ${ms[1]}\n")
            assertTrue("${p.name} opens in a frame's work, not seconds: $ms", ms[1] < 1500)
        }
        File(dir, "open-times-$tag.txt").writeText(times.toString())

        // One total for all four: the games' own time, which here is all in sessions, so the Journal says one number.
        val total = PlayFacts.total()
        assertEquals(total.all, total.sessions)
        assertEquals(total.all, StatsText.all().hills.sumOf { it.amount })
        assertEquals(Tx.s(R.string.apps_journal_logged, formatPlayLong(total.all)), JournalText.logged(total.sessions, total.all))
        // Time without a session: both, each said for what it is, from the minute they read differently.
        assertEquals(Tx.s(R.string.apps_journal_logged, time(60)), JournalText.logged(3600, 3600 + 59))
        assertEquals(Tx.s(R.string.journal_logged_of, time(59), time(60)), JournalText.logged(3599, 3600))
        assertEquals("never a whole smaller than its part", Tx.s(R.string.apps_journal_logged, time(60)), JournalText.logged(3600, 1800))
        // The rule: each game's own total, and the sessions of a game that is gone.
        val ruled = PlayFacts.total(mapOf("a/x" to 7200L, "a/y" to 0L), listOf(PlaySession("a/x", 0, 3600), PlaySession("a/gone", 0, 600)))
        assertEquals(7200L + 600L to 3600L + 600L, ruled.all to ruled.sessions)
        assertEquals("what Trophies counts", total.all, Trophies.facts().totalSeconds)
        Store.update(game("Echo Shrine").key) { it.copy(playSeconds = 2 * 3600) }
        rule.runOnUiThread { JournalUi.show() }; settle(2500)
        assertEquals(total.all + 2 * 3600, JournalData.total)
        assertEquals(total.sessions, JournalData.seconds)
        save("four-5-journal-both")
        rule.runOnUiThread { Places.closeAll() }; settle()
        Store.update(game("Echo Shrine").key) { it.copy(playSeconds = 0) }

        // Round the strip: R1 four times and L1 four times, one page open after each.
        rule.runOnUiThread { places[0].show() }; settle()
        var at = 0
        for (step in listOf(1, 1, 1, 1, -1, -1, -1, -1)) {
            rule.runOnUiThread { places[at].button(if (step > 0) Button.R1 else Button.L1) }; settle(900)
            at = (at + step + 4) % 4
            only(at, "after ${if (step > 0) "R1" else "L1"}")
        }
        // B leaves them all for where they were opened from, whichever is in front.
        for (i in 0..3) {
            rule.runOnUiThread { places[0].show(); repeat(i) { n -> places[n].button(Button.R1) } }; settle(900)
            only(i, "reached along the strip")
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle()
            assertFalse("B in ${places[i].name} leaves the places", Places.open)
            assertEquals(Route.Home, Nav.route)
        }
        // So do a Home press and another screen opening.
        for (p in places) {
            rule.runOnUiThread { p.show() }; settle(600)
            rule.runOnUiThread { Host.onNewIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)) }; settle(600)
            assertFalse("Home puts ${p.name} away", Places.open)
            rule.runOnUiThread { p.show() }; settle(600)
            rule.runOnUiThread { Nav.goNow(Route.Widgets) }; settle(600)
            assertFalse("another screen puts ${p.name} away", Places.open)
            rule.runOnUiThread { while (Nav.back()) Unit }; settle(600)
        }
    }

    @Test fun fourPlacesEnglish() = four("en")
    @Test fun fourPlacesArabic() = four("ar")

    @Test fun newPlayerEnglish() = newPlayer("en")
    @Test fun newPlayerArabic() = newPlayer("ar")

    /** "At least" never says more than there is; "about" goes to the nearer half hour; under an hour it is the minutes. */
    @Test fun backlogHoursAtTheBorders() {
        assertEquals(3599L, StatsText.roughly(3599, down = true))
        assertEquals(3600L, StatsText.roughly(3600 + 1799, down = true))
        assertEquals(5400L, StatsText.roughly(5400, down = true))
        assertEquals(3600L, StatsText.roughly(3600 + 899, down = false))
        assertEquals(5400L, StatsText.roughly(3600 + 900, down = false))
    }

    /**
     * Long names: titles of forty letters and more, in the languages whose words run longest and in Arabic. Every tab
     * and step keeps its names apart and its bars in one column ([tidy], on each picture).
     */
    private fun longNames(tag: String) {
        open(tag)
        val long = mapOf(
            "Coral Quest" to "The Legend of Lanterns: Harbour of Time", "Tiny Tactics" to "Tiny Tactics Advance: The Clockwork Campaign",
            "Comet Courier" to "Comet Courier and the Midnight Post Office", "Star Kite Racing" to "Star Kite Racing Double Dash Deluxe Edition",
            "Meadow Makers" to if (tag == "ar") "صانعو المروج: حكاية القرية الصغيرة والنهر الطويل" else "Meadow Makers: A Wonderful Little Village Life",
            "Lantern Bay" to "Lantern Bay Chronicles: Definitive Edition", "Drift Island" to "Drift Island 2: Return to the Archipelago",
        )
        for ((was, now) in long) Store.update(game(was).key) { it.copy(title = now) }
        try { longPages() } finally {
            rule.runOnUiThread { Places.closeAll() }
            for (was in long.keys) Store.update(Libraries.games.first { it.fileTitle == was }.key) { it.copy(title = null) }
        }
    }

    private fun longPages() {
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        save("long-1-week")
        for ((i, t) in listOf(StatsUi.Tab.Month, StatsUi.Tab.Year, StatsUi.Tab.Library).withIndex()) {
            rule.runOnUiThread { StatsUi.pickTab(t) }; settle(2000)
            save("long-${i + 2}-${t.name.lowercase()}")
        }
        for ((i, step) in listOf(StatsUi.Step.All, StatsUi.Step.Systems, StatsUi.Step.Days).withIndex()) {
            rule.runOnUiThread { if (StatsUi.step != null) StatsUi.back(); StatsUi.stepIn(step) }; settle(2000)
            save("long-${i + 5}-${step.toString().lowercase()}")
        }
        // The chosen hill's white line, with the names over it.
        rule.runOnUiThread { StatsUi.back(); StatsUi.pickTab(StatsUi.Tab.Year) }; settle(2000)
        key(down); key(down)
        save("long-8-chosen")
        // Long names: where they don't all fit, some hills keep their time alone; the chosen one always has its name.
        File(dir, "long-labels-$tag.txt").writeText(labelled.entries.joinToString("\n") { "${it.key}: ${it.value.first} names, ${it.value.second} labels" })
    }

    @Test fun longNamesEnglish() = longNames("en")
    @Test fun longNamesSpanish() = longNames("es")
    @Test fun longNamesFrench() = longNames("fr")
    @Test fun longNamesPortuguese() = longNames("pt-BR")
    @Test fun longNamesArabic() = longNames("ar")

    /** Save picture writes the top screen as a picture the Gallery finds; the Journal's export writes both files. */
    @Test fun savesThePictureAndTheFiles() {
        open("en")
        fun waitFor(what: String, done: () -> Boolean) {
            repeat(80) { if (done()) return; settle(200); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(40) }
            assertTrue(what, done())
        }
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        StatsUi.saved = null
        rule.runOnUiThread { StatsUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ChoicePicker.row!!.pick!!("save"); ChoicePicker.close() }
        // Here nothing is drawn until a picture is asked for: one frame as the device has it, the menu gone, before the page takes its own.
        rule.mainClock.advanceTimeBy(350); rule.waitForIdle()
        SettingsClarityShot.picture(rule.activity).recycle()
        waitFor("no picture was saved") { StatsUi.saved != null || org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").any { it.msg == "stats picture" } }
        assertNotNull("the picture failed: " + org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").filter { it.msg == "stats picture" }.map { it.throwable }, StatsUi.saved)
        val f = StatsUi.saved!!
        assertTrue("in the Gallery's folder: $f", f.parentFile!!.path.endsWith("ROMs/screenshots") && f.name.endsWith(".png"))
        val pic = android.graphics.BitmapFactory.decodeFile(f.path)
        assertNotNull("the file is a picture", pic)
        assertEquals("the top screen, whole", 960 to 540, pic.width to pic.height)
        // Not an empty picture, and without the menu that asked for it: the hills' own colours are in it.
        val seen = HashSet<Int>()
        for (x in 0 until pic.width step 16) for (y in 0 until pic.height step 16) seen += pic.getPixel(x, y) and 0xF0F0F0
        assertTrue("the picture has ${seen.size} colours", seen.size > 40)
        f.copyTo(File(dir, "saved-picture-en.png"), overwrite = true)
        rule.runOnUiThread { Places.closeAll() }; settle()

        // The export, from the Journal's menu: one row a game played, one row a session, the times in minutes.
        val out = File(io.github.zahakj.tandem.Library.romsDir, "tandem")
        File(out, "play-stats.csv").delete(); File(out, "play-sessions.csv").delete()
        rule.runOnUiThread { JournalUi.show() }; settle(2500)
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ChoicePicker.row!!.pick!!("export"); ChoicePicker.close() }; settle()
        waitFor("no files were written") { File(out, "play-sessions.csv").length() > 0 && File(out, "play-stats.csv").length() > 0 }
        val games = File(out, "play-stats.csv").readLines()
        val sessions = File(out, "play-sessions.csv").readLines()
        assertEquals("Title,System,File,Minutes played,Times played,Last played", games.first())
        assertEquals("Title,System,Started,Minutes", sessions.first())
        assertEquals(HomeStore.sessions.size, sessions.size - 1)
        assertEquals("every minute of the sessions", HomeStore.sessions.sumOf { it.d / 60 }, sessions.drop(1).sumOf { it.substringAfterLast(',').toLong() })
        assertTrue("the most played first: ${games[1]}", games[1].startsWith("Meadow Makers,"))
        assertTrue("last played is when it was last started, as on the pages: ${games[1]}", games[1].endsWith(",2026-12-06 20:00"))
        assertEquals("its minutes", PlayFacts.total().all / 60, games.drop(1).sumOf { it.split(',')[3].toLong() })
        File(dir, "export-en.txt").writeText((games.take(4) + "" + sessions.take(4)).joinToString("\n"))
        rule.runOnUiThread { Places.closeAll() }; settle()
    }

    /**
     * The guide's pictures of the four places, at the Thor's own size with the made-up library: each screen by itself,
     * as the page stands when it opens.
     */
    @Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
    @Test fun guidePictures() {
        scale = 2
        open("en")
        val out = File(dir, "guide").apply { mkdirs() }
        fun take(name: String) {
            val b = SettingsClarityShot.picture(rule.activity)
            assertEquals(3160 to 1080, b.width to b.height)
            for ((part, x, w) in listOf(Triple("top", 0, 1920), Triple("bottom", 1920, 1240))) {
                val c = Bitmap.createBitmap(b, x, 0, w, 1080)
                File(out, "$name-$part.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) }
                c.recycle()
            }
            b.recycle()
        }
        rule.runOnUiThread { PlayNextUi.show() }; settle(4000); take("play-next")
        rule.runOnUiThread { Places.closeAll(); JournalUi.show() }; settle(4000); take("journal")
        rule.runOnUiThread { Places.closeAll(); TrophiesUi.show() }; settle(4000); take("trophies")
        rule.runOnUiThread { Places.closeAll(); StatsUi.show() }; settle(4000); tidy("guide"); take("stats")
        rule.runOnUiThread { StatsUi.pickTab(StatsUi.Tab.Library) }; settle(3000); take("stats-library")
        rule.runOnUiThread { Places.closeAll() }; settle()
    }

    @Test fun oneScreen() {
        open("en", one = true)
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        save("one-1-opens")
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("the tabs turn on the page itself", StatsUi.Tab.Month, StatsUi.tab)
        key(down)
        assertTrue(StatsUi.deck)
        save("one-2-list")
        rule.runOnUiThread { StatsUi.back() }; settle()
        assertTrue(StatsUi.open && !StatsUi.deck)
        rule.runOnUiThread { StatsUi.back() }; settle()
        assertFalse(StatsUi.open)
    }
}
