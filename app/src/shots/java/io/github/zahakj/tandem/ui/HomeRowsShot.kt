package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeRows
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.RowSpec
import io.github.zahakj.tandem.data.SmartRule
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Home rows held in Make it yours (RowPicker) on Tandem itself, with [HomeLayoutsShot]'s made-up library: the buttons,
 * what the home shows, that nothing is kept before Save, and a picture of the home with the deck under it at each step.
 * Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HomeRowsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "rows").apply { mkdirs() } }
    private val px = 369f / 160f
    private var deck by mutableStateOf(false)
    private val rows get() = HomeRows.all(Store.settings.look)
    private val shown get() = HomeRows.shown(Store.settings.look).map { it.id }

    private fun settle(ms: Long = 1500) {
        var spent = 0L
        while (spent < ms) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(60); spent += 250 }
    }

    private fun picture(): Bitmap {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        Canvas(bmp).drawBitmap(SettingsClarityShot.picture(rule.activity), 0f, 0f, null)
        return bmp
    }

    private fun write(bmp: Bitmap, name: String) = File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The home, and the deck in the middle under it as the handheld has them; the home alone when it isn't held. */
    private fun save(name: String) {
        settle()
        val top = picture()
        if (!Studio.showing) { write(top, name); return }
        deck = true; settle(1000)
        val low = picture()
        deck = false; settle(500)
        val w = 1240; val h = 1080
        val both = Bitmap.createBitmap(1920, 1080 + 24 + h, Bitmap.Config.ARGB_8888)
        both.eraseColor(android.graphics.Color.rgb(8, 8, 12))
        val c = Canvas(both)
        c.drawBitmap(top, 0f, 0f, null)
        val x = if (Lang.locale.language == "ar") low.width - w else 0
        c.drawBitmap(low, android.graphics.Rect(x, 0, x + w, h), android.graphics.Rect(340, 1104, 340 + w, 1104 + h), null)
        write(both, name)
    }

    private fun start(layout: String, tag: String = "en", change: (Look) -> Look = { it }) {
        HomeLayoutsShot().run { library(); loader() }
        val games = Libraries.all.orEmpty().flatMap { it.games }
        // Some lists of the player's, made up like the games.
        val backlog = listOf("Night Bloom", "Paper Lantern", "Thunder Pass", "Puddle Patrol", "Glass Garden", "Drift Island")
        val done = listOf("Comet Courier", "Owl Night", "Sky Relay")
        Store.updateAll(games.associate { g -> g.key to { m: GameMeta -> m.copy(status = when (g.title) { in backlog -> Collections.BACKLOG; in done -> "beaten"; else -> m.status }) } })
        Lang.choose(tag)
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Panels.switcher = false; ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key); GroupPaging.last = null
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = change(it.look.copy(homeLayout = layout, wallTop = "theme", homeSections = Look().homeSections, homeRows = emptyList()))) }
        // Nothing between the rows here: they are what is looked at.
        io.github.zahakj.tandem.data.WidgetStore.update { it.copy(homeEnabled = false) }
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(px, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) {
                    Main(1)
                    // The other screen's own 1240 x 1080 pixels, whole ones.
                    if (deck) StudioDeck(Modifier.size((1240 / px).dp, (1080 / px).dp).background(Palette.Night))
                } } }
            }
        }
        settle(4000)
    }

    private fun hold() {
        Studio.show(spot = "tiles")
        settle()
        Studio.tapKnob(RowPicker.ROW)
        settle()
        assertTrue("held", Studio.holdsRows)
    }

    private fun press(code: Int) { Studio.onKey(code, true, 0); Studio.onKey(code, false, 0); settle(700) }

    private fun l1() { Studio.onButton(io.github.zahakj.tandem.Button.L1); settle(700) }

    private fun nodes(): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = n.children.flatMap { listOf(it) + all(it) }
        return all(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
    }

    private fun said() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private fun handles() = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { t -> t.startsWith("row-handle:") }?.removePrefix("row-handle:") }.distinct()

    @Test fun console() {
        start("console")
        save("console-before")
        hold()
        assertEquals("every row and + in place of the tabs", HomeRows.BUILT_IN + "+", handles())
        save("console-1-held")
        // Collections two to the front, Systems hidden.
        press(KeyEvent.KEYCODE_DPAD_RIGHT); press(KeyEvent.KEYCODE_DPAD_RIGHT)
        l1(); l1()
        assertEquals(listOf("collections", "continue", "systems"), shown)
        Studio.tapHomeRow("systems"); Studio.tapA(); settle()
        assertEquals(listOf("collections", "continue"), shown)
        assertEquals(listOf("collections", "continue", "systems", "+"), handles())
        save("console-2-hidden")
        // + : resting on a pick shows it on the home and leaves the draft alone; A keeps it.
        Studio.tapHomeRow(RowPicker.ADD); settle()
        assertEquals(RowPicker.Page.Add, RowPicker.page)
        RowPicker.tryPick(); settle()
        assertEquals("backlog", RowPicker.trial?.of)
        assertTrue("only tried", rows.none { it.own })
        assertTrue("on the home", RowPicker.onHome().any { it.own })
        assertTrue("the row's first game speaks", said().any { "Pixel Harbor" in it })
        save("console-3-add")
        Studio.tapA(); settle()
        assertEquals("row-1", shown.last())
        assertNull(RowPicker.trial)
        assertEquals("row-1", RowPicker.at)
        save("console-4-added")
        // Its page: ten games at most, then away with it.
        RowPicker.change(); settle()
        assertEquals(RowPicker.Page.Change, RowPicker.page)
        save("console-5-change")
        Studio.tapRowPick(RowPicker.fields().indexOf(RowPicker.Field.Most)); press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(20, rows.first { it.own }.most)
        // B: the rows again, then done as one step that Y takes back.
        Studio.tapB(); settle(); assertTrue(Studio.holdsRows)
        val kept = rows
        Studio.tapB(); settle(); assertFalse(Studio.holdsRows)
        assertEquals("done keeps it", kept, rows)
        Studio.undoLast(); settle()
        assertEquals("one step back", HomeRows.BUILT_IN, shown)
        // Left without saving, the home is as it was.
        Studio.tapKnob(RowPicker.ROW); settle(); Studio.tapA(); settle()
        assertEquals(listOf("systems", "collections"), shown)
        Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        settle()
        assertEquals(HomeRows.BUILT_IN, shown)
        assertTrue(Store.settings.look.homeRows.isEmpty())
    }

    /** Leaving from + takes the row that was only tried with it. */
    @Test fun aTriedRowNeverStays() {
        start("console")
        hold()
        Studio.tapHomeRow(RowPicker.ADD); settle()
        assertEquals(RowPicker.Page.Add, RowPicker.page)
        assertNull("the deck tries what it rests on; no deck, no try", RowPicker.trial)
        RowPicker.tryPick(); settle()
        assertTrue(RowPicker.trial != null)
        Studio.close(); if (Studio.leaving) Studio.leaveWith(1)
        settle()
        assertNull(RowPicker.trial)
        assertEquals(HomeRows.BUILT_IN, shown)
    }

    private val own = listOf(
        RowSpec("continue"), RowSpec("row-1", of = "backlog"), RowSpec("row-2", rule = SmartRule(genres = listOf("Racing")), name = "Quick races"),
        RowSpec("row-3", of = "s:switch"), RowSpec("systems"), RowSpec("collections", hidden = true),
    )

    /** The same game stands in several rows, each place its own: the highlight goes along one and stays in it. */
    @Test fun consoleOwnRows() {
        start("console") { HomeRows.put(it, own) }
        assertEquals(listOf("continue", "row-1", "row-2", "row-3", "systems"), shown)
        FocusMemory.remember(Route.Home.key, GroupPaging.keyIn("row-1", "switch/Night Bloom.bin")); Nav.focusTick++
        settle(2500)
        assertEquals("row-1", GroupPaging.section(FocusMemory.get(Route.Home.key).orEmpty()))
        save("console-own-rows")
    }

    @Test fun consoleArabic() { start("console", "ar") { HomeRows.put(it, own) }; hold(); Studio.tapHomeRow("row-1"); save("console-held-ar") }

    /** The deck's pages in every language: no label cut. */
    @Test fun deckInEveryLanguage() {
        start("console") { HomeRows.put(it, own) }
        for (tag in listOf("ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            Lang.choose(tag); settle()
            if (!Studio.open) hold()
            Studio.tapHomeRow("row-1"); save("deck-$tag-rows")
            RowPicker.change(); save("deck-$tag-change")
            Studio.tapB(); Studio.tapHomeRow(RowPicker.ADD); settle(); save("deck-$tag-add")
            Studio.tapB(); settle()
        }
    }

    @Test fun shelves() {
        start("shelves")
        save("shelves-before")
        hold()
        save("shelves-1-held")
        Studio.tapHomeRow(RowPicker.ADD); settle()
        Studio.tapA(); settle()
        l1(); l1()
        assertEquals(listOf("continue", "row-1", "systems", "collections"), shown)
        save("shelves-2-moved")
        Studio.tapB(); settle(); Studio.save(); settle()
        assertEquals("saved", listOf("continue", "row-1", "systems", "collections"), shown)
        Studio.close(); settle(2500)
        assertFalse(Studio.showing)
        save("shelves-after")
    }

    /** One row alone: no switcher over it on the Console and no name on Shelves; with a second one they are back. */
    @Test fun oneRowAlone() {
        val cont = Tx.s(R.string.look_home_rows_continue)
        val name = Tx.s(R.string.home_shelves_continue)
        val only = listOf(RowSpec("continue")) + (HomeRows.BUILT_IN - "continue").map { RowSpec(it, hidden = true) }
        // Tandem's own apps on the home are a row as well: with them there are two, and the switcher is right.
        val grid = io.github.zahakj.tandem.data.IconGridStore
        val before = grid.config
        assertTrue("an own app stands on the home", OwnApps.home().isNotEmpty())
        start("console") { HomeRows.put(it, only) }
        save("one-console-and-apps")
        assertTrue("two rows: ${said()}", cont in said() && "L1" in said())
        grid.update { it.copy(hidden = it.hidden + OwnApps.home().map { a -> a.key }) }; settle(2500)
        save("one-console")
        assertFalse("no tab alone: ${said()}", cont in said()); assertFalse("no L1", "L1" in said())
        assertTrue("the game's system stays: ${said()}", said().any { "Switch" in it || "Nintendo" in it || "PlayStation" in it || "Game Boy" in it })
        l1()
        assertEquals("continue", GroupPaging.section(FocusMemory.get(Route.Home.key).orEmpty()))
        Store.updateSettings { it.copy(look = HomeRows.put(it.look, own)) }; settle(2500)
        assertTrue("${said()}", cont in said()); assertTrue("L1" in said())
        Store.updateSettings { it.copy(look = HomeRows.put(it.look, only).copy(homeLayout = "shelves")) }; settle(3000)
        save("one-shelves")
        assertFalse("no name alone: ${said()}", name in said())
        Store.updateSettings { it.copy(look = HomeRows.put(it.look, own)) }; settle(2500)
        assertTrue("${said()}", name in said())
        grid.update { before }
    }

    /** Rows of one's own with nothing in them just now: the systems, not a home with no games. */
    @Test fun nothingToShow() {
        val empty = listOf(RowSpec("row-1", of = "playing")) + HomeRows.BUILT_IN.map { RowSpec(it, hidden = true) }
        for (layout in listOf("console", "shelves")) {
            if (layout == "console") start(layout) { HomeRows.put(it, empty) } else { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }; settle(3000) }
            val said = said()
            assertTrue("$layout shows the systems: $said", said.any { "Switch" in it })
        }
    }
}
