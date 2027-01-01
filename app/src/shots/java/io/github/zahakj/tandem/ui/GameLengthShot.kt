package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameLength
import io.github.zahakj.tandem.data.SearchFilter
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TimeToBeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Games by how long they take: search and the Library with the filter, the order, and no times yet; two screens and one. To `length/`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class GameLengthShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "length").apply { mkdirs() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10) }
    }

    private fun save(name: String, r: Rect) {
        val whole = SettingsClarityShot.picture(rule.activity)
        val b = Bitmap.createBitmap(whole, r.left, r.top, r.width(), r.height())
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun open(one: Rect? = null, scale: Float = 369f / 160f, both: Boolean = false) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        ScreenRoles.hasBottom = one == null
        for (g in Libraries.games) Store.update(g.key) { it.copy(timeToBeat = null) }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, sort = SortOrder.Name, look = it.look.copy(homeLayout = "list", systemBar = true)) }
        SearchState.filter = SearchFilter(); SearchState.query = ""
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(scale, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    val r = one ?: Top
                    Box(Modifier.width(with(d) { r.width().toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        Box(Modifier.width(with(d) { r.width().toDp() }).then(if (one == null) Modifier.fillMaxHeight() else Modifier.height(with(d) { r.height().toDp() }))) {
                            SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1); ToastCard() } } }
                        }
                    }
                    if (both) Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    /** Every third game without a time; some begun. */
    private fun times() {
        val hours = listOf(2, 4, 0, 7, 9, 0, 14, 28, 0, 45, 3, 10)
        Libraries.games.forEachIndexed { i, g ->
            val n = hours[i % hours.size]
            Store.update(g.key) { it.copy(timeToBeat = if (n > 0) TimeToBeat(main = n * 3600) else null, playSeconds = if (i % 4 == 1) n * 2400L else 0, lastPlayed = if (i % 4 == 1) 1_760_000_000_000 else 0) }
        }
        settle(500)
    }

    private fun search(f: SearchFilter, q: String = "", results: Boolean = true) {
        Nav.search = true; settle(1500)
        SearchState.filter = f; SearchState.query = q; settle(300)
        SearchState.inResults = results; Nav.focusTick++; settle()
    }

    @Test fun twoScreens() {
        open()
        search(SearchFilter(length = GameLength.WEEKEND)); save("none-yet", Top)
        Nav.search = false; settle(500)
        save("library-none", Top)
        times()
        search(SearchFilter(length = GameLength.WEEKEND)); save("search-weekend", Top)
        search(SearchFilter(left = GameLength.WEEKEND)); save("search-left", Top)
        search(SearchFilter(length = GameLength.UNKNOWN)); save("search-unknown", Top)
        SearchState.sheet = SearchFilter.Chip.Length; settle(); save("sheet", Top); SearchState.sheet = null; settle(500)
        search(SearchFilter(), "under 5 hours"); save("typed", Top)
        // The Library's games without a time: the row that gets them.
        Nav.search = false; SearchState.filter = SearchFilter(length = GameLength.UNKNOWN); SearchState.query = ""; settle(800); save("library-unknown", Top)
        rule.onNodeWithText("5 of 19 games").assertIsDisplayed()
        rule.onNodeWithText(Tx.s(R.string.length_get)).assertIsDisplayed()
        for (l in listOf("ar", "fr", "ja")) { Lang.choose(l); search(SearchFilter(length = GameLength.WEEKEND)); save("search-$l", Top) }
        Lang.choose("en"); Nav.search = false; SearchState.filter = SearchFilter(); SearchState.query = ""; settle(800)
        for (o in listOf(SortOrder.Length, SortOrder.Progress)) { Store.updateSettings { it.copy(sort = o) }; settle(300)
            FocusMemory.remember(Route.Home.key, LayoutFocus.LIBRARY + io.github.zahakj.tandem.Library.sorted(io.github.zahakj.tandem.Collections.visibleGames(), o).first().key); Nav.focusTick++; settle(); save("library-${o.name.lowercase()}", Top) }
        assertEquals(SortOrder.Progress, Store.settings.sort)
    }

    private fun put(run: io.github.zahakj.tandem.data.ScrapeRun?) {
        val scraper = io.github.zahakj.tandem.data.Scraper
        val state = scraper::class.java.getDeclaredField("run\$delegate").apply { isAccessible = true }.get(scraper)
        @Suppress("UNCHECKED_CAST")
        (state as androidx.compose.runtime.MutableState<io.github.zahakj.tandem.data.ScrapeRun?>).value = run
    }

    /** With no source on, the button opens the card that says what is sent; closed as it is, nothing is asked for. Then the times on their way, and there. */
    @Test fun consentThenComing() {
        open()
        Nav.search = false; SearchState.filter = SearchFilter(length = GameLength.WEEKEND); settle(800)
        assertEquals("no source gives times", emptyList<Any>(), io.github.zahakj.tandem.data.ScrapeConfig.settings.active.filter { io.github.zahakj.tandem.data.MetaType.TimeToBeat in it.details })
        GameTimes.get(); settle(); save("consent", Top)
        assertTrue("the card is open", ArtSetup.sheet == io.github.zahakj.tandem.data.ScrapeSource.Hltb)
        assertEquals("nothing asked yet", null, GameTimes.run())
        ArtSetup.close(); settle()
        assertEquals("nothing asked without a yes", null, GameTimes.run())
        val o = io.github.zahakj.tandem.data.Scraper.options(io.github.zahakj.tandem.data.ScrapeMode.Missing).copy(kinds = emptySet(), metadata = true, details = setOf(io.github.zahakj.tandem.data.MetaType.TimeToBeat))
        val run = io.github.zahakj.tandem.data.ScrapeRun(io.github.zahakj.tandem.data.ScrapeScope.All, o, 19).apply { done = 7; eta = 40 }
        put(run)
        try {
            settle(); save("library-coming", Top)
            search(SearchFilter(length = GameLength.WEEKEND)); save("search-coming", Top)
            times(); settle(); save("search-coming-some", Top)
        } finally { put(null); Nav.search = false }
    }

    /** Up from any of the things found over the games comes to the filters, and what was found keeps nothing back. */
    @Test fun upToTheFilters() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        open(); times()
        search(SearchFilter(), "la")
        val said = StringBuilder()
        val stuck = ArrayList<String>()
        for ((q, right) in listOf("la" to 0, "la" to 1, "under 5 hours" to 0)) {
            SearchState.query = q; settle(300)
            SearchState.inFilters = false; SearchState.inResults = true
            FocusMemory.forget("search:results"); Nav.focusTick++; settle(800)
            repeat(right) { press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT) }
            val from = FocusMemory.holder("search:results")
            if (from == null) save("up-none", Top)
            assertTrue("$q: a result has the highlight", from != null)
            press(android.view.KeyEvent.KEYCODE_DPAD_UP, 0)
            for (i in 1..12) { said.appendLine("$right +${i * 16}: filters ${SearchState.inFilters}, results ${FocusMemory.holder("search:results")}"); settleFrame() }
            settle(600)
            said.appendLine("$q $right from $from: ${SearchState.inFilters}")
            if (!SearchState.inFilters || FocusMemory.holder("search:results") != null) stuck += "$from"
            save("up-${q.length}-$right", Top)
        }
        File(dir, "up.txt").writeText(said.toString())
        assertEquals("Up stayed on", emptyList<String>(), stuck)
        // A length chosen there: the way to get the times comes in over what was found, in sight.
        SearchState.query = "la"; settle(500); SearchState.filter = SearchFilter(length = GameLength.UNKNOWN); settle(900); save("up-unknown", Top)
        // Beside the keys: the Library behind has a row of its own that says the same.
        val gets = rule.onAllNodesWithText(Tx.s(R.string.length_get)).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("in sight: $gets", gets.any { it.left > 900f && it.top > 200f && it.bottom < 940f && it.height > 0f })
        Nav.search = false
    }

    /** The word beside A, and B in the card that the button opens. */
    @Test fun theButtonAndItsCard() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        open(both = true); times()
        search(SearchFilter(length = GameLength.UNKNOWN), "la", results = false)
        // A says what it does on what is highlighted now, wherever the highlight stood when it came to what was found.
        fun says(word: Int) = rule.onAllNodes(androidx.compose.ui.test.hasText(Tx.s(word)) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("keys-foot")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        // Over the keys and out of them, as a person goes: the last key passed must not want the highlight back later.
        for (i in 1..12) if (!SearchState.inResults) press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("out of the keys", SearchState.inResults && FocusMemory.get("search")?.startsWith("key:") == true)
        for (i in 1..6) if (!SearchState.inFilters) press(android.view.KeyEvent.KEYCODE_DPAD_UP)
        for (i in 1..3) if (FocusMemory.holder("search:results") != GameTimes.KEY) press(android.view.KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(GameTimes.KEY, FocusMemory.holder("search:results"))
        press(android.view.KeyEvent.KEYCODE_DPAD_DOWN); Nav.focusTick++; settle(800)
        assertTrue("a find opens: ${FocusMemory.holder("search:results")}", says(R.string.home_find_open))
        press(android.view.KeyEvent.KEYCODE_DPAD_UP); settle(800)
        assertEquals(GameTimes.KEY, FocusMemory.holder("search:results"))
        assertTrue("the button is chosen", says(R.string.common_choose) && !says(R.string.home_find_open))
        // Its card, and B: the button has the highlight again, not the keyboard.
        rule.runOnUiThread { GameTimes.get() }; settle(1200)
        assertTrue("the card is open", ArtSetup.sheet != null)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(1200)
        assertTrue("B closed the card and nothing more", ArtSetup.sheet == null && Nav.search && SearchState.inResults)
        assertEquals(GameTimes.KEY, FocusMemory.holder("search:results"))
        Nav.search = false
    }

    /** Find over the Library, which has the same filters behind it: one of them offers Time left and the other doesn't, and both stand still. */
    @OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
    @Test fun twoRowsOfFiltersStandStill() {
        open(); times()
        SearchState.filter = SearchFilter(length = GameLength.UNKNOWN); settle(900)
        val unplayed = Libraries.games.first { it.meta.playSeconds == 0L }
        SearchState.find("Unknown", listOf(unplayed)) { }; settle(2500)
        assertTrue("the Library knows of time left, Find doesn't", GameTimes.anyLeft(Libraries.games) && !GameTimes.anyLeft(listOf(unplayed)))
        val n = java.util.concurrent.atomic.AtomicInteger()
        fun trace(on: Boolean) = androidx.compose.runtime.Composer.setTracer(object : androidx.compose.runtime.CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { if (on && ".SearchFilterRow (" in info) n.incrementAndGet() }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = on
        })
        try {
            trace(true)
            settle(700); assertEquals("with nothing pressed", 0, n.get())
            SearchState.filter = SearchFilter(length = GameLength.WEEKEND); settle(700)
            assertTrue("a filter set is seen, a few times: ${n.get()}", n.get() in 1..8)
        } finally { trace(false); Nav.search = false; SearchState.reset(); SearchState.filter = SearchFilter() }
    }

    /** Nothing found but the way to get the times: once they are coming it is gone, and the keyboard has the highlight at once. */
    @Test fun theHighlightWhileTheTimesCome() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        open()
        search(SearchFilter(length = GameLength.WEEKEND), "qqzz")
        assertEquals(GameTimes.KEY, FocusMemory.holder("search:results"))
        val o = io.github.zahakj.tandem.data.Scraper.options(io.github.zahakj.tandem.data.ScrapeMode.Missing).copy(kinds = emptySet(), metadata = true, details = setOf(io.github.zahakj.tandem.data.MetaType.TimeToBeat))
        try {
            put(io.github.zahakj.tandem.data.ScrapeRun(io.github.zahakj.tandem.data.ScrapeScope.All, o, 19).apply { done = 7; eta = 40 }); settle(1200)
            assertTrue("a key has it", !SearchState.inResults && FocusMemory.holder("search")?.startsWith("key:") == true)
        } finally { put(null); Nav.search = false }
    }

    private fun settleFrame() { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }

    private fun press(code: Int, after: Int = 400) {
        val t = android.os.SystemClock.uptimeMillis()
        rule.runOnUiThread {
            for (act in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) rule.activity.window.decorView.dispatchKeyEvent(android.view.KeyEvent(t, t, act, code, 0))
        }
        settle(after)
    }

    @Test fun oneScreen() {
        val r = Rect(0, 0, 1280, 960)
        open(r, 2f)
        search(SearchFilter(length = GameLength.WEEKEND)); save("one-640-none", r)
        times()
        search(SearchFilter(length = GameLength.WEEKEND)); save("one-640", r)
        SearchState.sheet = SearchFilter.Chip.Length; settle(); save("one-640-sheet", r)
        SearchState.sheet = null; Nav.search = false
    }

    @Test fun filmTwoScreens() { open(both = true); film("film-two", Rect(0, 0, 3160, 1080)) }

    @Test fun filmOneScreen() { val r = Rect(0, 0, 1280, 960); open(r, 2f); film("film-one", r) }

    /**
     * Every frame of: a length chosen and taken off again, Up to the filters and back down, the way to get the times, its
     * card, the bar while they come, and the times there. The card is closed as it was: no real source is asked, the run
     * is a made-up one.
     */
    private fun film(name: String, r: Rect) {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val to = File(dir, name).apply { deleteRecursively(); mkdirs() }
        var n = 0
        val said = StringBuilder()
        fun frames(what: String, count: Int = 30) {
            said.appendLine("${n + 1}: $what")
            repeat(count) {
                settleFrame(); if (it % 4 == 0) Thread.sleep(8)
                if (it % 2 == 1) return@repeat
                val whole = SettingsClarityShot.picture(rule.activity)
                val b = Bitmap.createBitmap(whole, r.left, r.top, r.width(), r.height())
                val w = minOf(r.width(), 1280)
                File(to, "%04d.jpg".format(++n)).outputStream().use { o -> Bitmap.createScaledBitmap(b, w, r.height() * w / r.width(), true).compress(Bitmap.CompressFormat.JPEG, 90, o) }
            }
        }
        fun key(code: Int) = press(code, 0)
        times()
        search(SearchFilter(), "la")
        SearchState.inFilters = false; SearchState.inResults = true
        FocusMemory.forget("search:results"); Nav.focusTick++; settle(800)
        frames("search, a result has the highlight", 4)
        key(android.view.KeyEvent.KEYCODE_DPAD_UP); frames("Up: to the filters")
        assertTrue("the filters have it", SearchState.inFilters)
        SearchState.sheet = SearchFilter.Chip.Length; frames("the lengths open", 40)
        SearchState.filter = SearchFilter(length = GameLength.WEEKEND); SearchState.sheet = null; frames("Weekend chosen: its chip goes to the front", 44)
        SearchState.filter = SearchFilter(); frames("taken off again", 40)
        run {
            // The pane's own, not the Library's behind it nor what was found.
            val all = rule.onAllNodesWithText(Tx.s(R.string.menus_search_filter_system)).fetchSemanticsNodes().filter { it.boundsInRoot.left > 500f && it.boundsInRoot.width > 0f }.minBy { it.boundsInRoot.top }
            val c = all.boundsInRoot
            assertTrue("the highlighted chip is whole: $c of ${all.size}", c.width >= all.size.width - 1f)
        }
        SearchState.filter = SearchFilter(length = GameLength.UNKNOWN); frames("Unknown chosen: the way to get the times comes in", 44)
        key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); frames("Down", 24)
        key(android.view.KeyEvent.KEYCODE_DPAD_DOWN); frames("Down again", 24)
        key(android.view.KeyEvent.KEYCODE_DPAD_UP); frames("Up", 24)
        GameTimes.get(); frames("Get the times: the card opens", 44)
        assertTrue("the card is open", ArtSetup.sheet == io.github.zahakj.tandem.data.ScrapeSource.Hltb)
        ArtSetup.close(); frames("Done", 40)
        val o = io.github.zahakj.tandem.data.Scraper.options(io.github.zahakj.tandem.data.ScrapeMode.Missing).copy(kinds = emptySet(), metadata = true, details = setOf(io.github.zahakj.tandem.data.MetaType.TimeToBeat))
        try {
            put(io.github.zahakj.tandem.data.ScrapeRun(io.github.zahakj.tandem.data.ScrapeScope.All, o, 19).apply { done = 7; eta = 40 }); frames("the bar while they come", 40)
            // Once in the search. The Library behind it has the same filter and says it too, all under the search.
            rule.onNode(androidx.compose.ui.test.hasText(Tx.s(R.string.length_getting, 7, 19)) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("search-found")), useUnmergedTree = true).assertIsDisplayed()
            if (ScreenRoles.hasBottom) {
                // The buttons of the page stand under the run's card, not on it.
                val card = rule.onNodeWithText(Tx.s(R.string.scrape_run_pause), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val keys = rule.onNodeWithTag("keys-foot", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                assertTrue("the card $card over the buttons $keys", card.bottom < keys.top + 20f)
                rule.onNodeWithText(Tx.s(R.string.length_getting_run), useUnmergedTree = true).assertIsDisplayed()
            }
            for (g in Libraries.games) if (g.meta.timeToBeat == null) Store.update(g.key) { it.copy(timeToBeat = TimeToBeat(main = 6 * 3600)) }
            put(null); frames("the times are there", 50)
        } finally { put(null); Nav.search = false; File(to, "steps.txt").writeText(said.toString()) }
    }

    private companion object { val Top = Rect(0, 0, 1920, 1080) }
}
