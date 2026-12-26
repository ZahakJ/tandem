package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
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
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
 * A folder of the icon grid in Tandem itself, both screens side by side: the buttons while the artwork chooser is
 * open over it (they are the chooser's, and the folder behind stays as it is), and the folder following the games
 * view setting until a view is picked inside it. Pictures of the chooser's header and of the list view, English and
 * Arabic, in `gridfolder/`. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class GridFolderShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "gridfolder").apply { mkdirs() } }
    private val id = "testfolder"

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun picture(save: String? = null): IntArray {
        val b = SettingsClarityShot.picture(rule.activity)
        val out = IntArray((b.width / 4) * (b.height / 4))
        for (y in 0 until b.height / 4) for (x in 0 until b.width / 4) out[y * (b.width / 4) + x] = b.getPixel(x * 4, y * 4)
        if (save != null) File(dir, "$save.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return out
    }

    private fun apart(a: IntArray, b: IntArray): Double {
        var n = 0
        for (i in a.indices) {
            val p = a[i]; val q = b[i]
            if (kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255)) > 48) n++
        }
        return n.toDouble() / a.size
    }

    private fun press(b: Button) { rule.runOnUiThread { Buttons.press(b) }; settle(600) }

    private fun folder(): HomeFolder = IconGridStore.folder(id)!!

    private fun open(lang: String, top: Int = 960, opened: Boolean = true, grid: (io.github.zahakj.tandem.data.IconGridConfig) -> io.github.zahakj.tandem.data.IconGridConfig = { it }) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(lang)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "grid")) }
        val games = Libraries.all.orEmpty().flatMap { it.games }.take(9)
        assertTrue("games to put in the folder", games.size >= 4)
        IconGridStore.update { c -> c.copy(folders = c.folders.filter { it.id != id } + HomeFolder(id, "Favourites of mine", games.map { "game:${it.key}" })) }
        IconGridStore.update(grid)
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); SettingsSearch.close(); IconGrid.openFolder = null; TextEntry.request = null
        while (Nav.back()) Unit
        Nav.menuFor = null
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { top.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(5000)
        if (opened) IconGrid.openFolder = id
        settle(2500)
    }

    /** Y on a game in a folder: every row of the card is whole, and the hint under them is clear of the last. */
    private fun menu(lang: String) {
        open(lang)
        val first = "game:" + Libraries.all.orEmpty().flatMap { it.games }.first().key
        rule.runOnUiThread { FocusMemory.remember(IconGrid.folderRoute(id), first); Nav.focusTick++ }
        settle(800)
        rule.runOnUiThread { IconGrid.openMenu(first, id) }
        settle(2000)
        picture("menu-$lang")
        rule.runOnUiThread { IconGrid.closeMenu() }
        settle(800)
        rule.runOnUiThread { startMove(first, id, folder().items, announce = false) }
        assertTrue("picked up", IconGrid.moving != null)
        settle(800)
        picture("lifted-$lang")
        rule.runOnUiThread { cancelMoveNow() }; settle(600)
    }
    @Test fun menuInAFolder() = menu("en")
    @Test fun menuInAFolderArabic() = menu("ar")

    /** A tile lifted on the home grid: the corner buttons and the pill over the grid say the same. */
    private fun liftedHome(lang: String) {
        open(lang, opened = false)
        rule.runOnUiThread { val keys = IconGrid.home!!.slots.toList(); startMove(keys.first { it.startsWith("s:") }, null, keys, announce = false) }
        assertTrue("picked up", IconGrid.moving != null)
        settle(800)
        picture("lifted-home-$lang")
        rule.runOnUiThread { cancelMoveNow() }
        settle(800)
        picture("rest-home-$lang")
    }
    @Test fun liftedOnTheHome() = liftedHome("en")
    @Test fun liftedOnTheHomeArabic() = liftedHome("ar")

    /**
     * Make it yours, Games view on the icon grid: the folder that goes by the setting stands on the top screen, each
     * value shows in it, and nothing is opened, saved or changed by that. A press that is the folder's own (X, R1)
     * does nothing to it, and the home is back with the next option.
     */
    /** The system with the most games that have box art, as the Studio ranks them. */
    private fun bestSystem(): String = Libraries.all.orEmpty().maxWith(
        compareBy<io.github.zahakj.tandem.PlatformLibrary> { lib -> io.github.zahakj.tandem.Collections.visible(lib.gamesIn(null)).count { lib.box(it) != null } }
            .thenBy { io.github.zahakj.tandem.Collections.visible(it.gamesIn(null)).size },
    ).platform.id

    /** A folder of apps first on the grid, fuller than anything, and then the systems' own folders of icons. */
    private fun appsFirst(c: io.github.zahakj.tandem.data.IconGridConfig, systems: Boolean): io.github.zahakj.tandem.data.IconGridConfig {
        val apps = HomeFolder("emus", "Emulators", List(24) { "app:org.example.emulator$it" })
        val own = if (systems) Libraries.all.orEmpty().map { HomeFolder("sys-${it.platform.id}", it.platform.name, system = it.platform.id) } else emptyList()
        return c.copy(folders = listOf(apps) + c.folders.filter { f -> f.id != "emus" && !f.id.startsWith("sys-") } + own)
    }

    /**
     * A library whose first folder is one of apps: Games view is shown in a game system all the same, the one with
     * the most box art. In its folder of icons when it has one, in the folder panel when no system has one yet;
     * never in the apps folder, nor in a folder made by hand.
     */
    @Test fun gamesViewIsShownInAGameSystem() {
        open("en", opened = false) { appsFirst(it, systems = true) }
        rule.runOnUiThread { Studio.show(spot = "games") }
        settle(2500)
        rule.runOnUiThread { Studio.focusKnob("Games view") }
        settle(2500)
        val best = bestSystem()
        assertEquals(StudioPlace.How.Folder, StudioPlace.at()?.how)
        assertEquals("the system with the most box art, not the folder of apps", "sys-$best", StudioPlace.folder())
        picture("studio-apps-first")
        // No system has a folder of icons yet: the same system, in the folder panel.
        rule.runOnUiThread { IconGridStore.update { appsFirst(it, systems = false) } }
        settle(2500)
        assertEquals(StudioPlace.How.Popup, StudioPlace.at()?.how)
        assertEquals(Route.System(best, null), StudioPlace.popup())
        assertNull(StudioPlace.folder())
        picture("studio-apps-first-panel")
        assertNull(IconGrid.openFolder)
        rule.runOnUiThread { if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) } }
        settle()
    }

    private fun standsIn(lang: String) {
        // The system Games view is shown in has a folder of icons, as one opened on the grid has.
        open(lang, opened = false) { c -> c.copy(folders = c.folders.filter { it.id != id } + HomeFolder(id, "Favourites of mine", system = bestSystem())) }
        val home = picture("studio-$lang-home")
        val saved = IconGridStore.config
        rule.runOnUiThread { Studio.show(spot = "games") }
        settle(2500)
        assertTrue("Games view is an option of the games on the icon grid", Studio.rows().any { it.en == "Games view" })
        rule.runOnUiThread { Studio.focusKnob("Games view") }
        settle(2500)
        val at = StudioPlace.at()
        assertEquals("a folder of the icon grid stands in", StudioPlace.How.Folder, at?.how)
        assertEquals(id, at?.folder)
        assertNull("no folder is opened for it", IconGrid.openFolder)
        assertNull(FolderPopup.route)
        assertTrue("no panel is counted open", !Nav.overlayOpen)
        val lit = picture("studio-$lang-folder")
        assertTrue("the folder shows on the top screen", apart(home, lit) > 0.05)
        // Held, and each value tried: the folder shows it.
        rule.runOnUiThread { Studio.tapKnob("Games view") }
        settle(1500)
        assertEquals(Studio.Level.Adjust, Studio.level)
        val options = Studio.rows().first { it.en == "Games view" }.options!!
        val seen = options.indices.map { i ->
            rule.runOnUiThread { Studio.tapOption(i) }
            settle(1800)
            assertEquals("the folder stays up on ${options[i].first}", id, StudioPlace.folder())
            picture("studio-$lang-${options[i].first}")
        }
        val list = options.indexOfFirst { it.first == "list" }; val grid = options.indexOfFirst { it.first == "grid" }
        assertTrue("List is one of the values", list >= 0 && grid >= 0)
        assertTrue("the folder looks different as a list and as a grid", apart(seen[list], seen[grid]) > 0.05)
        assertTrue("the icon grid is as it was saved: no view, no size, nothing arranged", saved == IconGridStore.config)
        // The next option, one that shows on the home: the home is back.
        rule.runOnUiThread { Studio.tapB() }
        settle()
        val other = Studio.rows().map { it.en }.firstOrNull { StudioPlan.place(it, Studio.state()) != StudioPlan.Place.Pages }
        rule.runOnUiThread { if (other != null) Studio.focusKnob(other) else Studio.show() }
        settle(2500)
        assertNull("the home is back with the next option", StudioPlace.at())
        // Up again, the folder's own buttons are not the folder's: they do nothing to it.
        rule.runOnUiThread { Studio.focusKnob("Games view") }
        settle(2500)
        assertEquals(id, StudioPlace.folder())
        press(Button.X); press(Button.R1); press(Button.Y)
        assertNull("nothing is opened by a press", IconGrid.openFolder)
        assertNull(IconGrid.menu)
        assertNull("the folder got no view of its own", folder().view)
        assertEquals("nor another size", saved.folders.first { it.id == id }.across, folder().across)
        rule.runOnUiThread { if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) } }
        settle()
        assertNull(IconGrid.openFolder)
        assertTrue(saved == IconGridStore.config)
    }

    @Test fun studioShowsGamesViewInAFolder() = standsIn("en")
    @Test fun studioShowsGamesViewInAFolderArabic() = standsIn("ar")

    /** L1, R1 and X with the artwork chooser over a folder: the chooser's kinds change, the folder does not. */
    private fun chooser(lang: String) {
        open(lang)
        // The folder alone has the shoulders: R1 changes how many tiles go across.
        val across = folder().across
        press(Button.R1)
        assertNotEquals("R1 in the folder alone resizes it", across, folder().across)
        val before = folder()
        val game = Libraries.all.orEmpty().flatMap { it.games }.first()
        rule.runOnUiThread { GameEditor.chooseArt(game, MediaKind.Box) }
        settle(2500)
        assertEquals(MediaKind.Box, GameEditor.artKind)
        picture("chooser-$lang")
        press(Button.R1)
        assertEquals("R1 goes to the next kind of artwork", MediaKind.Hero, GameEditor.artKind)
        assertEquals("the folder behind is not resized", before.across, folder().across)
        press(Button.L1); press(Button.L1)
        assertEquals("L1 goes back, and round", MediaKind.Logo, GameEditor.artKind)
        assertEquals(before.across, folder().across)
        press(Button.X)
        assertEquals("X does not change the folder's view behind the chooser", before.view, folder().view)
        picture("chooser-$lang-logo")
        rule.runOnUiThread { GameEditor.close() }
        settle()
    }

    /** The chooser's header on a narrow screen, in every language: the title whole, clear of the kinds. */
    @Test fun chooserHeaderNarrow() {
        open("en", top = 620)
        val game = Libraries.all.orEmpty().flatMap { it.games }.first()
        rule.runOnUiThread { GameEditor.chooseArt(game, MediaKind.Box) }
        settle(2500)
        for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            rule.runOnUiThread { Lang.choose(lang) }
            settle(2000)
            val b = SettingsClarityShot.picture(rule.activity)
            val cut = Bitmap.createBitmap(b, 0, 0, 620, 200)
            File(dir, "header-$lang.png").outputStream().use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }
            cut.recycle(); b.recycle()
        }
        rule.runOnUiThread { GameEditor.close() }
        settle()
    }

    @Test fun chooserOverAFolder() = chooser("en")
    @Test fun chooserOverAFolderArabic() = chooser("ar")

    /** The games view setting reaches a folder that has no view of its own; one picked inside it with X stays. */
    private fun follows(lang: String) {
        open(lang)
        val grid = picture("folder-$lang-grid")
        Store.updateSettings { it.copy(look = it.look.withView("list")) }
        settle(2500)
        val list = picture("folder-$lang-list")
        assertTrue("the folder shows the list the setting asks for: ${apart(grid, list)}", apart(grid, list) > 0.05)
        Store.updateSettings { it.copy(look = it.look.withView("shelf")) }
        settle(2500)
        val shelf = picture("folder-$lang-shelf")
        assertTrue("and the shelf: ${apart(list, shelf)}", apart(list, shelf) > 0.05)
        // X inside it: the next view, and from then on the folder's own.
        Store.updateSettings { it.copy(look = it.look.withView("grid")) }
        settle(2500)
        press(Button.X)
        settle(2000)
        val own = picture("folder-$lang-own-list")
        assertTrue("X from the grid shows the list: ${apart(grid, own)}", apart(grid, own) > 0.05)
        Store.updateSettings { it.copy(look = it.look.withView("shelf")) }
        settle(2500)
        val kept = picture()
        assertTrue("the folder's own view stays when the setting changes: ${apart(own, kept)}", apart(own, kept) < 0.01)
    }

    @Test fun folderFollowsTheSetting() = follows("en")
    @Test fun folderFollowsTheSettingArabic() = follows("ar")
}
