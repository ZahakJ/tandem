package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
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
import io.github.zahakj.tandem.data.PlayTotals
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.TimeToBeat
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsStore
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

    /** Every row's bar is in the same column. */
    private fun tidy(name: String) {
        if (!StatsUi.showing) return
        val bars = rule.onAllNodesWithTag("stats-bar", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0f } // the ones in view
        assertEquals("$name-$tag: the bars begin in one column", 1, if (bars.isEmpty() || bars.maxOf { it.left } - bars.minOf { it.left } <= 1f) 1 else 2)
        assertEquals("$name-$tag: the bars end in one column", 1, if (bars.isEmpty() || bars.maxOf { it.right } - bars.minOf { it.right } <= 1f) 1 else 2)
    }

    private fun save(name: String) {
        tidy(name)
        val whole = SettingsClarityShot.picture(rule.activity)
        val b = panel?.let { Bitmap.createBitmap(whole, 0, 0, it.first, it.second) } ?: whole
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        whole.recycle()
    }

    /** One screen's pixels and density, when not the two of the Thor. */
    private var panel: Triple<Int, Int, Float>? = null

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
        val last = listOf(s("Coral Quest", 12, 15, 21, 30, 40), s("Drift Island", 12, 19, 14, 0, 70), s("Tiny Tactics", 12, 20, 16, 0, 80))
        val year = (3..8).map { s("Meadow Makers", 8, it, 20, 0, 120) } + s("Lantern Bay", 3, 14, 14, 0, 150)
        HomeStore.editSessions { week + month + last + year }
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

    private fun open(tag: String, one: Boolean = panel != null, fresh: Boolean = false, theme: String = "", alone: (@Composable () -> Unit)? = null) {
        this.tag = tag
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves").let { l -> if (theme.isEmpty()) l else l.copy(theme = theme) }) }
        SystemPrefs.update { it.copy(singleScreen = one) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; ChoicePicker.close(); PlaySessions.close(); StatusSorter.close()
        PlayNextUi.close(); TrophiesUi.close(); TrophyMore.close(); JournalUi.close(); StatsUi.close()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        ToolsStore.update { io.github.zahakj.tandem.data.ToolsState() }
        JournalData.clock = { today }
        JournalData.weekStart = DayOfWeek.MONDAY
        JournalData.extraPictures = emptyList(); TrophyFeats.extra = emptyList()
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, statusAt = 0, finishedAt = 0, timeToBeat = null) } })
        HomeStore.editSessions { emptyList() }
        ExtrasStore.updateNotes { it.copy(sessions = emptyMap(), games = emptyMap()) }
        ExtrasStore.updateTrophies { it.copy(unlocked = emptyMap()) }
        if (!fresh) year()
        StatsData.gather()
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(if (alone != null) 1f else panel?.third ?: (scale * 369f / 320f), 1f), LocalLibraryGuest provides true) {
                if (alone != null) { Themes.Driver(); TandemTheme { alone() } } else
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (panel?.first ?: (scale * if (one) 1580 else 960)).toDp() }).then(panel?.let { p -> Modifier.height(with(d) { p.second.toDp() }) } ?: Modifier.fillMaxHeight()).clipToBounds()) {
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
        // It opens on the week, against the one before.
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        assertTrue(StatsUi.showing)
        rule.onNodeWithTag("stats-title").assertTextEquals(Tx.s(R.string.story_tab_week))
        assertEquals(listOf("Coral Quest", "Tiny Tactics", "Comet Courier", "Star Kite Racing"), names())
        assertTrue("6 h 20", rule.onAllNodes(androidx.compose.ui.test.hasText(time(380)) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("stats-figure")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("stats-change").assertTextEquals(Tx.s(R.string.story_week_more, time(130)))
        rule.onNodeWithTag("stats-line").assertTextEquals(listOf(Tx.p(R.plurals.story_games, 4, 4), Tx.p(R.plurals.story_to_go, 3)).joinParts())
        assertEquals(listOf(Tx.s(R.string.story_change_more, time(80)), Tx.s(R.string.story_change_more, time(5)), Tx.s(R.string.story_change_new), Tx.s(R.string.story_change_new)), StatsUi.scene!!.hills.map { it.sub })
        assertEquals(listOf(Tx.s(R.string.story_longest), Tx.s(R.string.story_daypart)), StatsUi.scene!!.facts.map { it.first })
        assertEquals(Tx.s(R.string.story_daypart_evening), StatsUi.scene!!.facts[1].second)
        if (tag == "en") assertEquals("Dec 21 to 27", StatsUi.scene!!.dates)
        save("s-1-opens")
        key(down); key(down)
        assertEquals("the first press lights the game it stands on", 1, StatsUi.at)
        save("s-2-lit")

        // Earlier and later, the way the page reads.
        val prev = if (tag == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val next = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        key(prev); assertEquals(1, StatsUi.back)
        rule.onNodeWithTag("stats-title").assertTextEquals(Tx.s(R.string.story_last_week))
        save("s-3-last-week")
        key(next); key(next); assertEquals("not past today", 0, StatsUi.back)

        press(Button.R1); assertEquals(StatSpan.Month, StatsUi.span)
        assertEquals(7, names().size)
        save("s-4-month")
        repeat(8) { key(down) }
        assertEquals("the list reaches the last", names().last(), StatsUi.hill?.name)
        save("s-5-month-end")
        press(Button.R1); press(Button.R1); assertEquals(StatSpan.Year, StatsUi.span)
        rule.onNodeWithTag("stats-title").assertTextEquals("2026")
        save("s-6-year")

        // A on a game opens the Journal on it; B there comes back to the same row.
        key(down); key(down); val here = StatsUi.hill?.name
        key(a)
        assertTrue(JournalUi.showing && !StatsUi.showing)
        assertEquals("its days alone", game("Lantern Bay").key, JournalUi.only)
        assertEquals(setOf(game("Lantern Bay").key), JournalData.days.values.flatMap { it.games }.toSet())
        rule.runOnUiThread { JournalUi.onKey(b, true, 0); JournalUi.onKey(b, false, 0) }; settle()
        assertTrue(StatsUi.showing && !JournalUi.open)
        assertEquals(here, StatsUi.hill?.name)
        // Left and opened again, it counts every game, not the Journal's one.
        val every = StatsText.time(StatsUi.time).hills.size
        rule.runOnUiThread { StatsData.gather() }; settle()
        assertEquals(every, StatsText.time(StatsUi.time).hills.size)
        assertTrue(every > 1)

        // Y: everything else there is, and back.
        press(Button.Y); assertTrue(ToolMenu.isOf(StatsUi.MENU)); save("s-7-more")
        // Change layout: tried on the page, a draft until X.
        key(down); key(a); assertEquals(ToolPlans.Stats, ToolChange.plan); settle(); save("s-7b-change")
        val along = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        key(along); assertEquals(ToolPlans.HILLS, StatsLook.id); assertTrue(ToolsStore.dirty); settle(); save("s-7c-hills-draft")
        key(b); assertTrue(ToolChange.asking); key(down); key(a); assertNull(ToolChange.plan); assertEquals(ToolPlans.RANGE, StatsLook.id)
        for ((i, id) in listOf("all", "systems", "library").withIndex()) {
            rule.runOnUiThread { StatsUi.more(); ToolMenu.pick(id) }; settle(2000)
            assertTrue(StatsUi.step != null && names().size >= 3)
            save("s-${8 + i}-$id")
            if (id == "all") {
                // Each game's time and how many times it was played.
                val times = StatsData.sessions.groupingBy { it.k }.eachCount()
                assertTrue(times.isNotEmpty())
                for (h in StatsText.all().hills) times[h.key]?.let { n -> assertEquals(h.name, Tx.p(R.plurals.stats_sessions_count, n, n), h.sub) }
            }
            if (id != "library") { rule.runOnUiThread { StatsUi.back() }; settle(600) }
        }
        // One step further in: a status's games; B steps back out to the same row, and out of the library.
        key(down); key(down); key(down)
        val shelf = StatsUi.hill?.name
        key(a)
        assertTrue(StatsUi.step is StatsUi.Step.Status)
        save("s-11-status")
        rule.runOnUiThread { StatsUi.onKey(b, true, 0); StatsUi.onKey(b, false, 0) }; settle()
        assertEquals(StatsUi.Step.Library to shelf, StatsUi.step to StatsUi.hill?.name)
        // The last row sorts the played games that have no status.
        repeat(9) { key(down) }
        assertEquals(StatsUi.UNSORTED, StatsUi.hill?.key)
        key(a); assertNotNull(StatusSorter.queue)
        rule.runOnUiThread { StatusSorter.close(); StatsUi.back() }; settle()
        assertNull(StatsUi.step)

        // B leaves on its press; the rest of that press goes nowhere.
        assertFalse("the page has Y to itself", gridCanGrab())
        var took = listOf<Boolean>()
        rule.runOnUiThread { took = listOf(StatsUi.onKey(b, true, 0), !StatsUi.open, StatsUi.onKey(b, true, 1), StatsUi.onKey(b, false, 0), !StatsUi.onKey(b, false, 0)) }; settle()
        assertEquals(listOf(true, true, true, true, true), took)
    }
    private fun lay(id: String) = ToolsStore.update(ToolPlans.Stats) { it.withLayout(ToolPlans.Stats, id) }
    private fun press(b: Button) { rule.runOnUiThread { StatsUi.onButton(b) }; settle(1500) }

    /** The hard ones: a full month, one day, one month of a year, forty games, and the lights of other looks. */
    private fun edges(tag: String, prefix: String = "edge") {
        open(tag, fresh = true)
        fun s(g: Game, date: LocalDate, hour: Int, minutes: Int) = PlaySession(g.key, date.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), minutes * 60L)
        val games = Libraries.games
        fun look(name: String, span: StatSpan, l: List<PlaySession>, back: Int = 0) {
            rule.runOnUiThread { Places.closeAll(); HomeStore.editSessions { l } }; settle(300)
            rule.runOnUiThread { StatsUi.show(); StatsUi.pickSpan(span); repeat(back) { StatsUi.turn(-1) } }; settle(2500)
            for (layout in ToolPlans.Stats.layouts) { lay(layout); settle(1000); save("$prefix-$name-${layout.substringAfter('/')}") }
            lay(ToolPlans.RANGE)
        }
        val dec = LocalDate.of(2026, 12, 1)
        look("full-month", StatSpan.Month, (0 until 30).flatMap { d -> listOf(s(games[d % 5], dec.minusMonths(1).plusDays(d.toLong()), 18, 20 + d * 17 % 90), s(games[(d + 2) % 6], dec.minusMonths(1).plusDays(d.toLong()), 21, 5 + d * 11 % 60)) }, back = 1)
        look("one-day-month", StatSpan.Month, listOf(s(games[0], dec.plusDays(8), 19, 85), s(games[1], dec.plusDays(8), 21, 25)))
        look("one-day-week", StatSpan.Week, listOf(s(games[0], today, 1, 4)))
        look("full-week", StatSpan.Week, (0..6).flatMap { d -> listOf(s(games[d % 4], LocalDate.of(2026, 12, 14).plusDays(d.toLong()), 9 + d * 2, 1 + d * 37 % 150), s(games[4], LocalDate.of(2026, 12, 14).plusDays(d.toLong()), 23, 90)) }, back = 1)
        look("one-month-year", StatSpan.Year, listOf(s(games[0], dec.plusDays(8), 19, 85), s(games[1], dec.plusDays(9), 21, 25)))
        look("forty-games-year", StatSpan.Year, (0 until 340).map { d -> s(games[(d * d + d / 9) % minOf(40, games.size)], LocalDate.of(2026, 1, 3).plusDays(d.toLong()), 10 + d % 13, 10 + d * 23 % 140) })
        // Someone who played, and nothing this week.
        look("quiet-week", StatSpan.Week, listOf(s(games[0], dec.plusDays(8), 19, 85)))
        look("quiet-week-after", StatSpan.Week, listOf(s(games[0], dec.plusDays(15), 19, 85), s(games[1], dec.plusDays(17), 21, 25)))
    }

    @Test fun edgesEnglish() = edges("en")
    @Test fun edgesArabic() = edges("ar")
    @Test fun edgesSmall() { panel = Triple(640, 480, 1.5f); edges("en", "edge-640") }

    /** The card on the system bar's panel: the week Stats opens on, a quiet one, each layout, long and narrow. */
    private fun card(name: String, tag: String, theme: String = "", wide: Boolean = false) {
        val size = if (wide) 800 to 400 else 640 to 480
        open(tag, theme = theme) { Box(Modifier.size(size.first.dp, size.second.dp).background(Palette.NightDeep)) { SystemBarPreview("stats") } }
        fun take(what: String) {
            val whole = SettingsClarityShot.picture(rule.activity)
            File(dir, "card-$name-$what-$tag.png").outputStream().use { whole.compress(Bitmap.CompressFormat.PNG, 100, it) }
            whole.recycle()
        }
        val week = StatTimes.back(StatSpan.Week, 0, today, JournalData.first)
        val figure = StatsText.time(week).figure
        assertTrue("the card says $figure", rule.onAllNodes(androidx.compose.ui.test.hasText(figure) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("stats-card-figure")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        for (layout in ToolPlans.Stats.layouts) { lay(layout); settle(1000); take(layout.substringAfter('/')) }
        lay(ToolPlans.RANGE)
        rule.runOnUiThread { HomeStore.editSessions { l -> l.filter { it.s < at(week.from) - 43_200_000L } }; StatsData.gather() }; settle(1500)
        rule.onNodeWithTag("stats-card-none", useUnmergedTree = true).assertTextEquals(Tx.s(R.string.story_none_week))
        take("quiet")
    }

    @Test fun cardEnglish() = card("two", "en")
    @Test fun cardArabic() = card("two", "ar")
    @Test fun cardSpanish() = card("two", "es")
    @Test fun cardPaper() = card("paper", "en", "paper")
    @Test fun cardWide() = card("wide", "en", wide = true)

    /** Less than the time before is said without alarm while the week, month or year is still running. */
    @Test fun aRunningWeekIsNotScolded() {
        open("en")
        for (span in StatSpan.entries) {
            val now = StatsText.time(StatTimes.back(span, 0, today, JournalData.first))
            assertTrue("$span", now.way >= 0 && now.hills.all { it.way >= 0 })
        }
        val last = StatsText.time(StatTimes.back(StatSpan.Week, 1, today, JournalData.first))
        assertTrue("over, it may say so", (listOf(last.way) + last.hills.map { it.way }).any { it < 0 })
    }

    /** Every length in one look or on one screen, in the three layouts. */
    private fun looks(name: String, tag: String, theme: String = "") {
        open(tag, theme = theme)
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        for (layout in ToolPlans.Stats.layouts) {
            lay(layout)
            for (span in StatSpan.entries) { rule.runOnUiThread { StatsUi.pickSpan(span) }; settle(1500); save("$name-${layout.substringAfter('/')}-${span.name.lowercase()}") }
        }
        lay(ToolPlans.RANGE)
        rule.runOnUiThread { StatsUi.stepIn(StatsUi.Step.Library) }; settle(1500); save("$name-library")
        // The same choices in Make it yours, Stats chosen above them.
        rule.runOnUiThread { Places.closeAll(); Studio.show(tab = Studio.Tab.Tools) }; settle(3000)
        rule.runOnUiThread { ToolChange.moveRow(Studio.tool, -1); repeat(ToolPlans.all.indexOf(ToolPlans.Stats)) { ToolChange.step(Studio.tool, 1) } }; settle(2500); assertEquals(ToolPlans.Stats, Studio.toolHeld); save("$name-studio")
        rule.runOnUiThread { ToolsStore.update { io.github.zahakj.tandem.data.ToolsState() }; Studio.pickTool(ToolPlans.PlayNext); Studio.close() }; settle()
    }
    @Test fun layoutsEnglish() = looks("two", "en")
    @Test fun layoutsArabic() = looks("two", "ar")
    /** What is chosen and the Y menu, the same in Play next, the Journal, Trophies and Stats: one shot of each per tool. */
    private fun same(name: String, tag: String, theme: String = "") {
        open(tag, theme = theme)
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        key(down); key(down); save("same-row-$name")
        press(Button.Y); save("same-menu-$name")
        rule.runOnUiThread { StatsUi.close() }; settle()
    }
    @Test fun sameDark() = same("dark", "en")
    @Test fun samePaper() = same("paper", "en", "paper")
    @Test fun sameSmall() { panel = Triple(640, 480, 1.5f); same("small", "fr") }
    @Test fun sameArabic() = same("dark", "ar")

    @Test fun lightPaper() = looks("paper", "en", "paper")
    @Test fun lightMist() = looks("mist", "en", "mist")
    @Test fun lightPaperArabic() = looks("paper", "ar", "paper")
    @Test fun lightPaperSmall() { panel = Triple(640, 480, 1.5f); looks("paper-small", "en", "paper") }
    @Test fun oneWide() { panel = Triple(960, 540, 369f / 320f); looks("wide", "en") }
    @Test fun oneFourThree() { panel = Triple(720, 540, 1.2f); looks("four3", "en") }
    @Test fun oneSmall() { panel = Triple(640, 480, 1.5f); looks("small", "en") }
    @Test fun oneSmallArabic() { panel = Triple(640, 480, 1.5f); looks("small", "ar") }

    /** Each change of length as frames, a sixtieth of a second apart: none may be empty, and a press on the way is taken. */
    @Test fun film() = film("film")
    @Test fun filmOneWide() { panel = Triple(960, 540, 369f / 320f); film("film-wide") }
    @Test fun filmOneFourThree() { panel = Triple(720, 540, 1.2f); film("film-four3") }
    @Test fun filmOneSmall() { panel = Triple(640, 480, 1.5f); film("film-small") }

    private fun film(prefix: String) {
        open("en")
        rule.runOnUiThread { StatsUi.show() }
        fun frames(name: String, n: Int) = repeat(n) { i ->
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(48); rule.waitForIdle(); save("$prefix-$name-${"%02d".format(i)}")
        }
        fun press(b: Button, name: String, n: Int) { rule.runOnUiThread { StatsUi.onButton(b) }; frames(name, n) }
        fun back(name: String, n: Int) { rule.runOnUiThread { StatsUi.onKey(b, true, 0); StatsUi.onKey(b, false, 0) }; frames(name, n) }
        frames("0-opens", 20)
        settle(2500)
        press(Button.R1, "1-to-month", 12); settle()
        press(Button.R1, "2-to-year", 12); settle()
        press(Button.L1, "3-back", 3)
        press(Button.L1, "4-in-between", 12); settle()
        assertEquals(StatSpan.Week, StatsUi.span)
        rule.runOnUiThread { StatsUi.turn(-1) }; frames("5-earlier", 12); settle()
        press(Button.Y, "6-menu", 8); settle()
        back("7-menu-away", 8); settle()
        back("8-out", 12)
    }

    @Test fun english() = pages("en")
    @Test fun arabic() = pages("ar")

    private fun newPlayer(tag: String) {
        open(tag, fresh = true)
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        rule.onNodeWithTag("stats-line").assertTextEquals(Tx.s(R.string.story_empty))
        assertTrue(StatsUi.scene!!.facts.isEmpty())
        save("new-1-opens")
        key(a)
        assertTrue("something to play instead", PlayNextUi.showing && !StatsUi.open)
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
        rule.runOnUiThread { JournalUi.show() }; settle(600)
        assertEquals("the Journal's days", total.sessions, JournalData.days.values.sumOf { it.seconds })
        assertEquals("and its months", total.sessions, JournalData.days.keys.map { java.time.YearMonth.from(it) }.distinct().sumOf { JournalData.month(it).seconds })
        rule.runOnUiThread { Places.closeAll() }; settle()
        // The rule: each game's own total, and the sessions of a game that is gone.
        val sat = listOf(PlaySession("a/x", 0, 3600), PlaySession("a/gone", 0, 600))
        val ruled = PlayFacts.total(PlayTotals.perGame(mapOf("a/x" to 7200L, "a/y" to 0L), emptyMap(), sat), sat)
        assertEquals(7200L + 600L to 3600L + 600L, ruled.all to ruled.sessions)
        assertEquals("what Trophies counts", total.all, Trophies.facts().totalSeconds)
        Store.update(game("Echo Shrine").key) { it.copy(playSeconds = 2 * 3600) }
        rule.runOnUiThread { JournalUi.show() }; settle(2500)
        // Time without a session has no day: the Journal's sums stay its sessions'.
        assertEquals(total.sessions, JournalData.days.values.sumOf { it.seconds })
        save("four-5-journal-both")
        rule.runOnUiThread { Places.closeAll() }; settle()
        Store.update(game("Echo Shrine").key) { it.copy(playSeconds = 0) }

        // Along the strip: in the Journal L1 and R1 change the month, in Stats the length, in Trophies its list. One page open after each.
        for ((from, b, to) in listOf(Triple(0, Button.R1, 1), Triple(0, Button.L1, 3), Triple(2, Button.L1, 2), Triple(2, Button.R1, 2))) {
            rule.runOnUiThread { places[from].show() }; settle()
            rule.runOnUiThread { places[from].button(b) }; settle(900); only(to, "after $b")
            rule.runOnUiThread { places[to].button(b) }; settle(900); only(to, "$b there stays")
            rule.runOnUiThread { Places.closeAll() }; settle()
        }
        rule.runOnUiThread { Places.closeAll() }; settle()
        // B leaves them all for where they were opened from, whichever is in front.
        for (i in 0..3) {
            rule.runOnUiThread { Places.closeAll(); places[i].show() }; settle(900)
            only(i, "opened")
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
        for (layout in listOf(ToolPlans.RANGE, ToolPlans.HILLS)) for (span in StatSpan.entries) {
            lay(layout)
            rule.runOnUiThread { StatsUi.pickSpan(span) }; settle(1500)
            save("long-${layout.substringAfter('/')}-${span.name.lowercase()}")
        }
        lay(ToolPlans.RANGE)
        for (step in listOf(StatsUi.Step.All, StatsUi.Step.Systems, StatsUi.Step.Library)) {
            rule.runOnUiThread { if (StatsUi.step != null) StatsUi.back(); StatsUi.stepIn(step) }; settle(1500)
            save("long-${step.toString().lowercase()}")
        }
    }

    @Test fun longNamesJapanese() = longNames("ja")
    @Test fun longNamesChinese() = longNames("zh-CN")
    @Test fun longNamesEnglish() = longNames("en")
    @Test fun longNamesSpanish() = longNames("es")
    @Test fun longNamesFrench() = longNames("fr")
    @Test fun longNamesPortuguese() = longNames("pt-BR")
    @Test fun longNamesArabic() = longNames("ar")

    /** Save picture writes the top screen as a picture the Gallery finds; the Journal's export writes both files. */
    @Test fun savesThePictureAndTheFiles() {
        open("en")
        fun waitFor(what: String, done: () -> Boolean) {
            repeat(80) { if (done()) return; settle(200); if (it % 8 == 0) SettingsClarityShot.picture(rule.activity).recycle(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(40) }
            assertTrue(what, done())
        }
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        StatsUi.saved = null
        rule.runOnUiThread { StatsUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ToolMenu.pick(0) }
        // Here nothing is drawn until a picture is asked for: one frame as the device has it.
        Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        SettingsClarityShot.picture(rule.activity).recycle()
        waitFor("no picture was saved") { StatsUi.saved != null || org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").orEmpty().any { it.msg == "stats picture" } }
        assertNotNull("the picture failed: " + org.robolectric.shadows.ShadowLog.getLogsForTag("Tandem").orEmpty().filter { it.msg == "stats picture" }.map { it.throwable }, StatsUi.saved)
        val f = StatsUi.saved!!
        assertTrue("in the Gallery's folder: $f", f.parentFile!!.path.endsWith("ROMs/screenshots") && f.name.endsWith(".png"))
        val pic = android.graphics.BitmapFactory.decodeFile(f.path)
        assertNotNull("the file is a picture", pic)
        assertEquals("a sheet of its own size", 1920 to 1080, pic.width to pic.height)
        // Not an empty picture, and without the menu that asked for it: the hills' own colours are in it.
        val seen = HashSet<Int>()
        for (x in 0 until pic.width step 16) for (y in 0 until pic.height step 16) seen += pic.getPixel(x, y) and 0xF0F0F0
        assertTrue("the picture has ${seen.size} colours", seen.size > 40)
        f.copyTo(File(dir, "saved-picture-en.png"), overwrite = true)
        for (span in listOf(StatSpan.Month, StatSpan.Year)) {
            StatsUi.saved = null
            rule.runOnUiThread { StatsUi.pickSpan(span) }; settle(1500)
            rule.runOnUiThread { StatsUi.more(); ToolMenu.pick(0) }
            Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            SettingsClarityShot.picture(rule.activity).recycle()
            waitFor("no picture of the $span") { StatsUi.saved != null }
            StatsUi.saved!!.copyTo(File(dir, "saved-${span.name.lowercase()}-en.png"), overwrite = true)
        }
        rule.runOnUiThread { Places.closeAll() }; settle()

        // The export, from the Journal's menu: one row a game played, one row a session, the times in minutes.
        val out = File(io.github.zahakj.tandem.Library.romsDir, "tandem")
        File(out, "play-stats.csv").delete(); File(out, "play-sessions.csv").delete()
        rule.runOnUiThread { JournalUi.show() }; settle(2500)
        rule.runOnUiThread { JournalUi.onButton(Button.Y) }; settle()
        rule.runOnUiThread { ToolMenu.pick("export") }; settle()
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
        io.github.zahakj.tandem.data.PlayNextStore.updateList { listOf("Pocket Orchard", "Tiny Tactics", "Rocket Rally").mapIndexed { i, t -> io.github.zahakj.tandem.data.UpNextEntry(game(t).key, null, 1L + i) } }
        rule.runOnUiThread { PlayNextUi.show() }; settle(4000); take("play-next")
        rule.runOnUiThread { Places.closeAll(); JournalUi.show() }; settle(4000); take("journal")
        rule.runOnUiThread { Places.closeAll(); StatsUi.show() }; settle(4000); take("stats")
        rule.runOnUiThread { StatsUi.stepIn(StatsUi.Step.Library) }; settle(3000); take("stats-library")
        rule.runOnUiThread { Places.closeAll() }; settle()
    }

    /** By status before any game has one: what to do about it is there to the last word, in every language. */
    private fun tips(name: String, theme: String = "") {
        open("en", theme = theme)
        rule.runOnUiThread { Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(status = null, statusAt = 0, finishedAt = 0) } }) }
        val cut = ArrayList<String>()
        fun whole(tag: String, lang: String, what: String, says: Int = R.string.stats_library_empty) {
            val n = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            val l = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(l)
            val t = l.first()
            assertEquals("$name-$lang", Tx.s(says), t.layoutInput.text.text)
            val seen = n.boundsInRoot
            if ((0 until t.lineCount).any { t.isLineEllipsized(it) } || t.lastBaseline > seen.height + 1 || t.lineCount == 0) cut += "$name-$lang $what"
        }
        fun all(what: String, tag: String, more: () -> Unit = {}) {
            for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
                this.tag = lang
                rule.runOnUiThread { Lang.choose(lang); StatsUi.close() }; settle(600)
                rule.runOnUiThread { StatsData.gather(); StatsUi.show(); StatsUi.stepIn(StatsUi.Step.Library) }; settle(1500)
                whole(tag, lang, what)
                more()
                save("tip-$name-$what")
            }
        }
        all("played", "stats-line")
        rule.runOnUiThread {
            HomeStore.editSessions { emptyList() }
            Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0) } })
        }
        all("nothing", "stats-none") { whole("stats-line", this.tag, "nothing", R.string.stats_library_none) }
        assertEquals("cut", emptyList<String>(), cut)
    }
    @Test fun tipTwoScreens() = tips("two")
    @Test fun tipPaper() = tips("paper-two", "paper")
    @Test fun tipPaperSmall() { panel = Triple(640, 480, 1.5f); tips("paper-640", "paper") }
    @Test fun tipSmall() { panel = Triple(640, 480, 1.5f); tips("640") }
    @Test fun tipFourThree() { panel = Triple(720, 540, 1.2f); tips("720") }
    @Test fun tipLarge() { panel = Triple(569, 427, 1.3f); tips("569") }

    @Test fun oneScreen() {
        open("en", one = true)
        rule.runOnUiThread { StatsUi.show() }; settle(3000)
        save("one-1-opens")
        key(down); assertTrue(StatsUi.picked)
        press(Button.R1); assertEquals(StatSpan.Month, StatsUi.span)
        save("one-2-month")
        rule.runOnUiThread { StatsUi.back() }; settle()
        assertFalse(StatsUi.open)
    }
}
