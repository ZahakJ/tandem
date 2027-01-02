package io.github.zahakj.tandem.ui

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridConfig
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WidgetStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** "Customize this…" from inside a system, a collection or a folder shows that one, and the Studio closes on it again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StudioReturnTest {
    private val small = Route.System("snes")
    private val item get() = Libraries.byId("snes")!!.games[1].key

    @Before fun up() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx); HomeStore.init(ctx); ExtrasStore.init(ctx); IconGridStore.init(ctx); WidgetStore.init(ctx)
        io.github.zahakj.tandem.data.ToolsStore.init(ctx)
        home("shelves")
        val roms = File(ctx.cacheDir, "roms").apply { mkdirs() }
        // The system it is opened from never has the most games: that one is shown from anywhere else.
        Libraries.all = listOf("gba" to 9, "snes" to 3).map { (id, n) ->
            val p = Platforms.all(ctx).first { it.id == id }
            PlatformLibrary(p, (1..n).map { Game(p, File(roms, "$id/Game $it.bin"), "Game $it", null) }, ArtIndex(listOf(id), false, listOf(roms), roms))
        }
        FocusMemory.remember(Route.Home.key, "s:snes")
    }

    @After fun down() {
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        FolderPopup.close(); IconGrid.openFolder = null; ConsoleWorld.reset()
        while (Nav.back()) Unit
        Nav.route = Route.Home
        Libraries.all = null
        IconGridStore.put(IconGridConfig())
        Store.updateSettings { Settings() }
    }

    private fun home(layout: String, view: String = "grid") = Store.updateSettings { s -> s.copy(look = s.look.copy(homeLayout = layout, gameViews = mapOf(layout to view))) }
    private fun customize() = Studio.show(spot = "games", here = true)
    /** B off the board, and B out: as fast as a thumb can. */
    private fun leave() { Studio.tapB(); Studio.tapB() }

    @Test(timeout = 60_000) fun aSystemsPage() {
        Nav.goNow(Route.Systems); Nav.goNow(small)
        FocusMemory.remember(small.key, item)
        val game = io.github.zahakj.tandem.Selected.GameItem(Libraries.byId("snes")!!.games[1])
        io.github.zahakj.tandem.Selection.current = game
        val was = Store.allSettings
        customize()
        assertEquals("that very system is shown, from the first frame", small, StudioPlace.page())
        assertEquals(Route.Home, Nav.route)
        // What takes the highlight while the page stands in is not where the player was.
        FocusMemory.remember(small.key, "somewhere else")
        leave()
        assertFalse(Studio.open)
        assertEquals(listOf(Route.Home, Route.Systems, small), Nav.trail)
        assertEquals(item, FocusMemory.get(small.key))
        assertEquals("the other screen is on it too", game, io.github.zahakj.tandem.Selection.current)
        assertFalse(io.github.zahakj.tandem.Selection.unsaid)
        assertEquals("nothing saved by itself", was, Store.allSettings)
        assertNull(StudioPlace.at())
        // Still there once everything has settled, and B goes on as ever.
        Studio.refocus(); Studio.refocused()
        assertEquals(item, FocusMemory.get(small.key))
        Nav.back(); Nav.back()
        assertEquals(Route.Home, Nav.route)
        assertEquals("s:snes", FocusMemory.get(Route.Home.key))
    }

    /** Between the two presses of B the home would flash up. */
    @Test(timeout = 60_000) fun itStaysWhileGamesIsPicked() {
        Nav.goNow(small)
        FocusMemory.remember(small.key, item)
        customize()
        Studio.tapB()
        assertTrue("back on the parts", Studio.open && !Studio.onBoard)
        assertEquals("still that system", small, StudioPlace.page())
        Studio.tapSpot("dock")
        assertNull("another part is the home's", StudioPlace.at())
        Studio.tapB()
        assertEquals(small, Nav.route)
    }

    @Test(timeout = 60_000) fun aFolderOpenOverTheGrid() {
        home("grid")
        FolderPopup.open(small)
        FocusMemory.remember(small.key, item)
        customize()
        assertNull(FolderPopup.route)
        assertEquals("the panel stays, with the same system", small, StudioPlace.popup())
        leave()
        assertEquals(small, FolderPopup.route)
        // The page under it is the one it was open over: nothing closes it.
        FolderPopup.pageTurned()
        assertEquals(small, FolderPopup.route)
        assertEquals(item, FocusMemory.get(small.key))
        FolderPopup.back()
        assertEquals("s:snes", FocusMemory.get(Route.Home.key))
    }

    @Test(timeout = 60_000) fun aFolderOfIcons() {
        home("grid")
        IconGridStore.put(IconGridConfig(folders = listOf(HomeFolder("f1", "Mine", items = listOf("game:$item")))))
        IconGrid.openFolder = "f1"
        FocusMemory.remember(IconGrid.folderRoute("f1"), "game:$item")
        customize()
        assertNull("it would keep the buttons from the Studio", IconGrid.openFolder)
        assertEquals("f1", StudioPlace.folder())
        leave()
        assertEquals("f1", IconGrid.openFolder)
        assertEquals("game:$item", FocusMemory.get(IconGrid.folderRoute("f1")))
        // On a home without such folders it is gone: the home.
        customize()
        home("list")
        Studio.close(); assertTrue(Studio.leaving); Studio.leaveWith(0)
        assertNull(IconGrid.openFolder)
        assertEquals(listOf<Route>(Route.Home), Nav.trail)
    }

    @Test(timeout = 60_000) fun aSystemsWorld() {
        home("console", "world")
        ConsoleWorld.enter("snes")
        FocusMemory.remember(Route.Home.key, ConsoleWorld.ALL + item)
        customize()
        assertEquals("snes", StudioPlace.world() ?: (StudioPlace.at()?.route as? Route.System)?.platformId)
        // An option of the home takes it out of the world.
        ConsoleWorld.standIn(null)
        leave()
        assertEquals("snes", ConsoleWorld.system)
        assertEquals(ConsoleWorld.ALL + item, FocusMemory.get(Route.Home.key))
        // On a home without worlds the same system opens as a page, on the same game.
        customize()
        home("shelves")
        Studio.close(); Studio.leaveWith(0)
        assertEquals(small, Nav.route)
        assertEquals(item, FocusMemory.get(small.key))
    }

    @Test(timeout = 60_000) fun anotherHomeOrNothingLeft() {
        Nav.goNow(small)
        FocusMemory.remember(small.key, item)
        customize()
        home("carousel")
        Studio.close(); assertTrue("asked, not saved by itself", Studio.leaving); Studio.leaveWith(0)
        assertEquals("carousel", Store.allSettings.look.homeLayout)
        assertEquals(small, Nav.route)
        assertEquals(item, FocusMemory.get(small.key))
        customize()
        Libraries.all = Libraries.all!!.filter { it.platform.id != "snes" }
        leave()
        assertEquals("the system is gone: the home", listOf<Route>(Route.Home), Nav.trail)
    }

    /** From Start, Settings or the system bar it is the home that is dressed, as ever. */
    @Test(timeout = 60_000) fun fromAnywhereElseItEndsOnTheHome() {
        Nav.goNow(small)
        Studio.show()
        assertNull(StudioPlace.at())
        Studio.close()
        assertEquals(listOf<Route>(Route.Home), Nav.trail)
    }
}
