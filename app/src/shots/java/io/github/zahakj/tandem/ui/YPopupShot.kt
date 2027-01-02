package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import io.github.zahakj.tandem.Libraries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Y in every layout and list, on two screens and on one: <shots>/ypopup/, each alone and all on a sheet. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class YPopupShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "ypopup").apply { mkdirs() } }

    /** The screens there are: their widths in px, 540 high. */
    private enum class On(val top: Int, val bottom: Int) { Two(960, 620), Wide(960, 0), Square(720, 0) }
    private class Case(val name: String, val home: String, val route: Route = Route.Home, val view: String = "grid", val downs: Int = 0, val search: String? = null, /** The icon grid's wide card or strip, by the row Customize opens on. */ val row: String? = null) {
        val slug = name.replace(Regex("[^A-Za-z0-9]+"), "-").lowercase()
    }

    private val cases = listOf(
        Case("Icon grid", "grid"), Case("Continue card", "grid", row = "Continue card"), Case("Recent strip", "grid", row = "Recently played strip"), Case("Library", "list"), Case("Library, down 3", "list", downs = 3), Case("Shelves", "shelves"), Case("Shelves, down", "shelves", downs = 2),
        Case("Carousel", "carousel"), Case("Spotlight", "spotlight"), Case("Orbit", "orbit"), Case("Stage", "stage"), Case("Console", "console"), Case("Console, down", "console", downs = 1), Case("Prism", "prism"),
        Case("System as grid", "shelves", Route.System("snes")), Case("System as list", "shelves", Route.System("snes"), "list"), Case("System as list, last", "shelves", Route.System("snes"), "list", downs = 8),
        Case("System as carousel", "shelves", Route.System("snes"), "carousel"), Case("System as shelf", "shelves", Route.System("snes"), "shelf"), Case("System as case", "shelves", Route.System("snes"), "case"),
        Case("Favorites as list", "shelves", Route.Collection("fav"), "list"), Case("All systems", "shelves", Route.Systems, downs = 1), Case("Search", "shelves", search = "a"),
    )

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(12) }
    }

    private fun ui(f: () -> Unit) = rule.runOnUiThread(f)
    private fun key(code: Int) { ui { rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }; settle(300) }

    private fun picture(on: On): Bitmap {
        val all = SettingsClarityShot.picture(rule.activity)
        return Bitmap.createBitmap(all, 0, 0, on.top + on.bottom, 540).also { if (it !== all) all.recycle() }
    }

    private fun save(name: String, b: Bitmap) = File(dir, "$name.webp").outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }

    private fun start(on: On, lang: String, font: Float) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ScreenRoles.hasBottom = on == On.Two
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, reduceMotion = false, look = it.look.copy(accent = null, swapScreens = false)) }
        val coral = "game:" + game("Coral Quest").key
        IconGridStore.update { it.copy(styles = emptyMap(), added = listOf(coral), order = listOf(coral)) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, font), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { on.top.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (on.bottom > 0) Box(Modifier.width(with(d) { on.bottom.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(3000)
    }

    private fun clear() {
        ui { ActionMenu.dismiss(); Nav.search = false; FolderPopup.close(); GameEditor.close(); HomeExtras.recentOpen = false; while (Nav.back()) Unit; Nav.route = Route.Home }
        settle(500)
    }

    /** Y as the app hears it; where this test's activity isn't the one it listens to, the same call it makes. */
    private fun y(row: String? = null) {
        if (row != null) {
            ui {
                if (row == "Continue card") { FocusMemory.remember(Route.Home.key, HomeExtras.RESUME); Nav.focusTick++ } else HomeExtras.toggleRecent()
            }
            settle(2000)
            assertEquals("$row has the highlight", row == "Continue card", HomeExtras.cardFocused)
            if (row != "Continue card") assertTrue("$row has the highlight: ${here()}", FocusMemory.get(Route.Home.key).orEmpty().startsWith("recent:"))
        }
        // The grid's own, on a game's tile.
        else if (Store.settings.look.homeLayout == "grid" && Nav.route == Route.Home && Nav.search.not()) {
            val coral = "game:${game("Coral Quest").key}"
            ui { FocusMemory.remember(Route.Home.key, coral); Nav.focusTick++ }; settle()
            ui { IconGrid.openMenu(coral, null) }; settle(2000); return
        }
        ui { Buttons.press(Button.Y) }; settle(600)
        if (Nav.menuFor == null && !Nav.groupMenu && IconGrid.menu == null) ui {
            Class.forName("io.github.zahakj.tandem.ui.AppKt").getDeclaredMethod("openMenuFor", Selected::class.java).apply { isAccessible = true }.invoke(null, Selection.current)
        }
        settle(1400)
    }

    private fun game(title: String) = Libraries.games.first { it.title == title }
    private fun box(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()?.boundsInRoot

    /** The card is off what it is about, whole on the screen and never at its edge. */
    private fun apart(on: On, what: String) {
        val card = box(LIFT_CARD_TAG) ?: error("$what: no card")
        val item = box(LIFTED_TAG) ?: error("$what: nothing lifted")
        println("ypopup ${on.name} $what: item $item card $card")
        assertFalse("$what: the card $card is on $item", card.overlaps(item))
        assertTrue("$what: $card", card.left >= 15f && card.top >= 15f && card.right <= on.top - 15f && card.bottom <= 540f - 15f)
        assertTrue("$what: $item", item.left >= 15f && item.right <= on.top - 15f)
    }

    private fun sheet(on: On, lang: String = "en", font: Float = 1f, begun: Boolean = false, only: (Case) -> Boolean = { true }) {
        if (!begun) start(on, lang, font)
        val shots = ArrayList<Pair<String, Bitmap>>()
        for (c in cases.filter(only)) {
            clear()
            ui {
                FocusMemory.forget(c.route.key)
                Store.updateSettings { it.copy(look = it.look.copy(homeLayout = c.home, gameViews = mapOf(c.home to c.view), folderPopup = false, fullscreenFolders = true)) }
                if (c.route != Route.Home) Nav.goNow(c.route)
                if (c.search != null) { SearchState.query = c.search; SearchState.inResults = true; Nav.search = true }
            }
            settle(2500)
            if (c.search != null) repeat(9) { key(KeyEvent.KEYCODE_DPAD_RIGHT) }
            repeat(c.downs) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
            save("${on.name.lowercase()}-$lang${if (font != 1f) "-big" else ""}-${c.slug}-before", picture(on))
            y(c.row)
            if (Nav.menuFor != null || Nav.groupMenu || Panels.appMenu != null) apart(on, c.name)
            val p = picture(on)
            val what = Selection.current::class.simpleName
            save("${on.name.lowercase()}-$lang${if (font != 1f) "-big" else ""}-${c.slug}", p)
            shots += "${c.name} ($what)" to p
        }
        val across = if (on == On.Two) 3 else 4
        val w = (on.top + on.bottom) / 2; val h = 270; val label = 26
        val out = Bitmap.createBitmap(across * (w + 10), ((shots.size + across - 1) / across) * (h + label + 8), Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(0xFF202028.toInt())
        val ink = Paint().apply { color = -1; textSize = 17f; isAntiAlias = true }
        val smooth = Paint().apply { isFilterBitmap = true }
        shots.forEachIndexed { i, (n, b) ->
            val x = (i % across) * (w + 10); val y = (i / across) * (h + label + 8)
            c.drawText(n, x + 4f, y + 19f, ink)
            c.drawBitmap(b, null, android.graphics.Rect(x, y + label, x + w, y + label + h), smooth)
        }
        save("sheet-${on.name.lowercase()}-$lang${if (font != 1f) "-big" else ""}", out)
    }

    @After fun after() { ActionMenu.dismiss(); Nav.search = false; ScreenRoles.hasBottom = true; Lang.choose("en") }

    @Test fun twoScreens() = sheet(On.Two)
    @Test fun oneWide() = sheet(On.Wide)
    @Test fun oneSquare() = sheet(On.Square)

    /** What Y offers belongs to what it was pressed on, and Customize opens where the things around it are changed. */
    private fun rows(on: On) {
        start(on, "en", 1f)
        val wrong = ArrayList<String>()
        for (c in cases) {
            clear()
            ui {
                FocusMemory.forget(c.route.key)
                Store.updateSettings { it.copy(look = it.look.copy(homeLayout = c.home, gameViews = mapOf(c.home to c.view), folderPopup = false, fullscreenFolders = true)) }
                if (c.route != Route.Home) Nav.goNow(c.route)
                if (c.search != null) { SearchState.query = c.search; SearchState.inResults = true; Nav.search = true }
            }
            settle(2500)
            if (c.search != null) repeat(9) { key(KeyEvent.KEYCODE_DPAD_RIGHT) }
            repeat(c.downs) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
            y(c.row)
            fun says(w: String) = rule.onAllNodes(hasText(w), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            fun check(ok: Boolean, what: String) { if (!ok) wrong += "${c.name}: $what" }
            val game = Nav.menuFor != null || c.home == "grid"
            val list = c.route != Route.Home
            check(!says("Show hidden games"), "the switch for every hidden game")
            check(says("Hide this game") == game, "hide this game, for a ${if (game) "game" else "group"}")
            if (game) check(says("View options") == (c.home != "grid" && c.search == null && (list || c.home == "list")), "View options")
            if (game && Nav.menuFor != null && says("View options")) { ui { ActionMenu.dismiss(); Nav.closeMenus(); Nav.openGroupMenu(routeTarget()) }; settle(1500); save("${on.name.lowercase()}-view-${c.slug}", picture(on)) }
            if (Nav.groupMenu) {
                check(!says("Show hidden games"), "the switch for every hidden game, in View options")
                check(says("Game titles") == (c.view == "grid" && (Nav.groupTarget != null)), "names under covers")
            }
            val t = if (Nav.groupMenu) Nav.groupTarget else routeTarget()
            if ((c.home != "grid" || c.row != null) && c.search == null) {
                val (spot, knob) = if (c.row != null) "hero" to c.row else StudioPlan.looksOf(c.home, !list, if (t != null) StudioPlan.On.Tile else StudioPlan.On.Game)
                save("${on.name.lowercase()}-menu-${c.slug}", picture(on))
                ui { viewActions(t).last().onClick() }; settle(1800)
                check(Studio.open && Studio.spot == spot, "Customize is on ${Studio.spot}, not $spot")
                if (knob != null) check(Studio.rows().getOrNull(Studio.knob)?.en == knob, "Customize stands on ${Studio.rows().getOrNull(Studio.knob)?.en}, not $knob")
                if (!list) check(!StudioPlace.up, "Customize put ${StudioPlace.at()?.route} in the home's place")
                save("${on.name.lowercase()}-customize-${c.slug}", picture(on))
                ui { Studio.close() }; settle(800)
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
    @Test(timeout = 900_000) fun rowsTwoScreens() = rows(On.Two)
    @Test(timeout = 900_000) fun rowsOneScreen() = rows(On.Square)

    private val some = setOf("Library", "Library, down 3", "Shelves", "Carousel", "Spotlight", "Orbit", "Stage", "Prism", "System as grid", "System as list", "System as list, last", "System as shelf")
    @Test fun arabic() = sheet(On.Wide, "ar") { it.name in some }
    @Test fun arabicSquare() = sheet(On.Square, "ar") { it.name in some }
    @Test fun largeText() = sheet(On.Wide, "en", 1.5f) { it.name in some }
    @Test fun languages() = listOf("fr", "es", "ja", "pt-BR", "zh-CN").forEachIndexed { i, l ->
        if (i == 0) sheet(On.Square, l) { it.name in setOf("Library", "Spotlight", "Orbit") }
        else { Lang.choose(l); settle(); sheet(On.Square, l, begun = true) { it.name in setOf("Library", "Spotlight", "Orbit") } }
    }

    private fun back() { ui { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(900) }
    /** What is highlighted and what the home remembers, step by step, for a failure to say. */
    private val way = ArrayList<String>()
    private fun here(): String = "${Selection.current?.let { s -> (s as? Selected.GameItem)?.game?.key ?: s.toString().take(60) }} / ${FocusMemory.get(Route.Home.key)}"

    private fun list(downs: Int = 2) {
        clear()
        ui { FocusMemory.forget(Route.Home.key); Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "list")) } }
        settle(2500); way.clear(); way += here(); repeat(downs) { key(KeyEvent.KEYCODE_DPAD_DOWN); way += here() }
    }

    /** B, a tap outside, a level inside, a long name and Reduce motion, on a row of the Library. */
    @Test fun usingIt() {
        start(On.Wide, "en", 1f)
        list(2)
        val game = (Selection.current as? Selected.GameItem)?.game ?: throw AssertionError("no game after two Down: $way")
        // Long, and in the same place by name: the list goes by it, and at its end Down leads on to the dock.
        Store.update(game.key) { it.copy(title = "${game.title}, or the Voyage of the Smallest Lighthouse Keeper and Her Brass Umbrella") }; settle()
        fun same(why: String) {
            assertNull(why, Nav.menuFor)
            assertEquals(why, game.key, (Selection.current as? Selected.GameItem)?.game?.key)
            assertTrue("$why: the row has the highlight", rule.onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        }
        y(); apart(On.Wide, "long name"); save("use-long-name", picture(On.Wide))
        // The statuses open in place; B goes back to the list, then closes.
        ui { ActionMenu.group = "status" }; settle(); apart(On.Wide, "statuses"); save("use-status", picture(On.Wide))
        back(); assertNull(ActionMenu.group); assertNotNull(Nav.menuFor)
        back(); same("B")
        // The next row is one Down away, and back.
        key(KeyEvent.KEYCODE_DPAD_DOWN); assertTrue("$way, then ${here()}", (Selection.current as? Selected.GameItem)?.game?.key.let { it != null && it != game.key }); key(KeyEvent.KEYCODE_DPAD_UP); same("Down and Up")
        // A tap beside the card closes it.
        y(); assertNotNull(Nav.menuFor)
        rule.onRoot().performTouchInput { click(Offset(940f, 530f)) }; settle(900); same("a tap outside")
        // Held, a row with nothing to explain does nothing and the menu stays.
        y(); rule.onNode(hasText("Status") and hasAnyAncestor(hasTestTag(LIFT_CARD_TAG)), useUnmergedTree = true).performTouchInput { longClick() }; settle(400)
        assertNotNull(Nav.menuFor); assertNull(ActionMenu.group)
        back(); same("after holding")
        // The rating, on its own.
        y(); ui { RatingUi.open(game) }; settle(); save("use-rating", picture(On.Wide)); back(); ui { Nav.closeMenus() }; settle()
        // Reduce motion: there at once, whole.
        ui { Store.updateSettings { it.copy(reduceMotion = true) } }; settle()
        ui { Nav.openMenu(game) }
        repeat(6) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        save("use-reduced", picture(On.Wide)); settle(); apart(On.Wide, "Reduce motion"); back(); same("Reduce motion")
        ui { Store.updateSettings { it.copy(reduceMotion = false) } }
    }

    /** How it comes and goes, frame by frame. */
    @Test fun motion() {
        start(On.Wide, "en", 1f); list(3)
        fun strip(name: String, go: () -> Unit) {
            ui(go); val out = Bitmap.createBitmap(960, 270 * 5, Bitmap.Config.ARGB_8888); val c = Canvas(out)
            for (i in 0 until 10) {
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                c.drawBitmap(picture(On.Wide), null, android.graphics.Rect(i % 2 * 480, i / 2 * 270, i % 2 * 480 + 480, i / 2 * 270 + 270), Paint().apply { isFilterBitmap = true })
            }
            save(name, out); settle()
        }
        strip("motion-open") { Nav.openMenu((Selection.current as Selected.GameItem).game) }
        strip("motion-close") { Nav.closeMenus() }
    }
}
