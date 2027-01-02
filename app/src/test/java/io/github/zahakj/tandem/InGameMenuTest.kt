package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.GameMarks
import io.github.zahakj.tandem.data.OwnMark
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.Pad
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The menu over a running game on one screen: who gets it, what it offers, and how the highlight goes. */
class InGameMenuTest {
    private val all = InGameMenu.items(shell = true, own = true, achievements = true, progress = true, close = true, music = true)

    @Test fun onlyOneScreenGetsIt() {
        assertTrue(InGameMenu.offered(second = false, kind = DeviceKind.Other))
        assertTrue(InGameMenu.offered(second = false, kind = DeviceKind.Retroid))
        for (k in DeviceKind.entries) assertFalse("$k with two screens", InGameMenu.offered(second = true, kind = k))
        // The Thor's middle button stays as it is, whatever is said of its screens.
        assertFalse(InGameMenu.offered(second = false, kind = DeviceKind.Thor))
    }

    @Test fun onlyWhatWorksIsOffered() {
        assertEquals(MenuItem.entries, all)
        assertEquals("without music, no row for it", all - MenuItem.Music, InGameMenu.items(shell = true, own = true, achievements = true, progress = true, close = true))
        // Android's own screenshot without a shell, but no clip.
        assertEquals(listOf(MenuItem.Resume, MenuItem.Screenshot, MenuItem.Monitor, MenuItem.Home), InGameMenu.items(shell = false, own = true, achievements = false))
        assertEquals(listOf(MenuItem.Resume, MenuItem.Monitor, MenuItem.Home), InGameMenu.items(shell = false, own = false, achievements = false))
    }

    @Test fun itOpensOnResumeAndStopsAtTheEnds() {
        val s = MenuState(all)
        assertEquals(MenuItem.Resume, s.item)
        assertFalse(s.move(Pad.Up))
        repeat(9) { s.move(Pad.Down) }
        assertEquals(MenuItem.Close, s.item)
        assertFalse(s.move(Pad.Down)); assertFalse(s.move(Pad.Left)); assertFalse(s.move(Pad.Right))
    }

    @Test fun itOpensOnResumeWhereverThatStands() {
        val last = all - MenuItem.Resume + MenuItem.Resume
        for (across in listOf(false, true)) assertEquals(MenuItem.Resume, MenuState(last, across = across).item)
        assertEquals("Close first: a press from habit doesn't arm it", MenuItem.Resume, MenuState(listOf(MenuItem.Close, MenuItem.Home, MenuItem.Resume)).item)
    }

    @Test fun theAchievementsAreWalkedAndLeft() {
        val s = MenuState(all).apply { put(MenuItem.Achievements); open(MenuState.Page.Achievements); count = 8 }
        assertFalse(s.move(Pad.Up)); assertFalse(s.move(Pad.Left))
        s.move(Pad.Down); assertEquals(1, s.row)
        s.move(Pad.R1); s.move(Pad.R1); assertEquals(7, s.row)
        s.count = 3; assertEquals(2, s.row)
        s.open(MenuState.Page.Items)
        // Back on the tile it was opened from.
        assertEquals(MenuItem.Achievements, s.item)
    }

    @Test fun theNextMarkIsTheSecondPress() {
        fun marks(has: OwnMark?, vararg to: OwnMark?) = MenuState(all).apply { put(MenuItem.Progress); openMarks(has, to.map { GameMarks.Choice(it?.words ?: "none", it) }) }
        val five = OwnMark("Chapter 5"); val six = OwnMark("Chapter 6")
        marks(five, six, null).let { s ->
            assertEquals(listOf("Chapter 5", "Chapter 6", "none"), s.marks.map { it.label })
            assertEquals(1, s.row)
            assertTrue(s.move(Pad.Down)); assertFalse(s.move(Pad.Down)); assertEquals(2, s.row)
            s.open(MenuState.Page.Items); assertEquals(MenuItem.Progress, s.item)
        }
        // Words without a number to count on: a hasty second press takes nothing away.
        marks(OwnMark("The castle"), null).let { s -> assertEquals(0, s.row); assertEquals("The castle", s.marks[0].label) }
        // Taken away, the row stays for this menu and offers the first again.
        marks(null, OwnMark("Chapter 1")).let { s -> assertEquals(0, s.row); assertEquals(1, s.marks.size) }
        assertFalse(MenuItem.Progress in InGameMenu.items(shell = true, own = true, achievements = true))
    }

    @Test fun theGameIsToldTheMiddleOnlyWhenItMissedIt() {
        val game = MenuGame("snes/x", "X", "snes", 1L)
        fun told(carried: Boolean = true, held: Boolean = false, toGame: Boolean = true, onTop: Boolean = true, g: MenuGame = game) = InGameMenu.tellsMiddle(carried, held, toGame, onTop, g)
        assertTrue(told())
        assertFalse("nothing was pushed", told(carried = false))
        assertFalse("still held: the game sees it as it is", told(held = true))
        assertFalse("Home, the Monitor or closing the game", told(toGame = false))
        assertFalse(told(onTop = false))
        assertFalse(told(g = MenuGame.NONE))
    }

    @Test fun lateIsWorseThanNever() {
        assertEquals(500L, InGameMenu.timeLeft(1_000, 1_000))
        assertEquals(350L, InGameMenu.timeLeft(1_000, 1_150))
        assertEquals(0L, InGameMenu.timeLeft(1_000, 1_500))
        assertEquals(0L, InGameMenu.timeLeft(1_000, 11_000))
    }

    @Test fun aGameOnTheBottomScreenHasItToo() {
        assertTrue("the game on top", InGameMenu.overGame(tandem = false, below = false, covered = false))
        assertTrue("the game below, Tandem still up on top", InGameMenu.overGame(tandem = true, below = true, covered = false))
        assertFalse("no game", InGameMenu.overGame(tandem = true, below = false, covered = false))
        assertFalse("no game, both screens Tandem's", InGameMenu.overGame(tandem = true, below = false, covered = true))
        assertFalse("the game left for Tandem's own bottom screen", InGameMenu.overGame(tandem = true, below = true, covered = true))
    }

    @Test fun aGameBelowIsKnownWithoutDeviceAccess() {
        assertTrue("device access says it runs", InGameMenu.below(alive = true, taken = true, home = false))
        assertFalse("device access says it has gone", InGameMenu.below(alive = false, taken = true, home = false))
        assertTrue("without device access: an app has that screen", InGameMenu.below(alive = null, taken = true, home = false))
        assertFalse("it has gone, Tandem's home is seen there", InGameMenu.below(alive = null, taken = true, home = true))
        assertFalse("Tandem's own bottom screen is up", InGameMenu.below(alive = null, taken = false, home = false))
    }

    @Test fun aTouchBesideTheSheetClosesIt() {
        fun t(x: Float, rtl: Boolean) = InGameMenu.pastSheet(x, 100f, w = 600, h = 1080, sheet = 400, rtl = rtl)
        // From right to left the window is wider than the sheet, which stands at its right.
        assertTrue(t(150f, rtl = true)); assertFalse(t(300f, rtl = true)); assertTrue(t(600f, rtl = true)); assertTrue(t(-5f, rtl = true))
        assertFalse(t(150f, rtl = false)); assertTrue(t(500f, rtl = false)); assertTrue(t(-5f, rtl = false))
    }

    @Test fun closingAsksFirst() {
        // Home leaves the game running; closing is its own row, there only when Tandem knows the app and may close it.
        assertFalse(MenuItem.Close in InGameMenu.items(shell = true, own = true, achievements = true))
        assertEquals(MenuItem.Close, InGameMenu.items(shell = true, own = true, achievements = true, close = true).last())
        // The two that leave the game come last.
        assertEquals(listOf(MenuItem.Home, MenuItem.Close), all.takeLast(2))
    }

    @Test fun aSwitchClipLeavesTheGameAlone() {
        assertFalse(InGameMenu.takesSound("switch"))
        assertTrue(InGameMenu.takesSound("psp")); assertTrue(InGameMenu.takesSound(null))
    }
}

/** With two screens the menu is a choice, on its own button; and nobody's button changes its meaning for it. */
class InGameMenuChoiceTest {
    private val fresh = io.github.zahakj.tandem.monitor.MonitorSettings()
    private val shortcuts = io.github.zahakj.tandem.monitor.Shortcuts
    private val panels = io.github.zahakj.tandem.monitor.PanelChoices
    private val tandem = io.github.zahakj.tandem.monitor.PanelChoice.Tandem

    @Test fun offUntilChosenAndOnlyWithAButton() {
        assertFalse(shortcuts.menu(fresh).keyActive)
        assertFalse(shortcuts.menu(fresh.copy(menu = true)).keyActive)
        assertFalse(shortcuts.menu(fresh.copy(menuKey = 106)).keyActive)
        assertTrue(shortcuts.menu(fresh.copy(menu = true, menuKey = 106)).keyActive)
    }

    @Test fun thePanelsButtonStaysAsItIs() {
        val on = fresh.copy(menu = true, menuKey = 106, menuGesture = "hold")
        for (k in DeviceKind.entries) {
            assertEquals(shortcuts.resolve(fresh, k), shortcuts.resolve(on, k))
            assertEquals(shortcuts.middle(fresh, k), shortcuts.middle(on, k))
            assertEquals(shortcuts.needsService(fresh, k), shortcuts.needsService(on, k))
        }
    }

    @Test fun thePanelsButtonCantBeTheMenusToo() {
        val picked = fresh.copy(shortcut = "key", shortcutKey = 106)
        assertTrue(shortcuts.panelHas(picked, DeviceKind.Other, 106, null))
        assertFalse(shortcuts.panelHas(picked, DeviceKind.Other, 107, null))
        assertTrue("the middle button", shortcuts.panelHas(fresh, DeviceKind.Thor, 600, 600))
        assertFalse(shortcuts.panelHas(fresh, DeviceKind.Thor, 106, 600))
        // The panel takes the menu's button: the menu is off, and says so in its row.
        val gave = panels.menuGivesUp(fresh.copy(menu = true, menuKey = 106), 106)
        assertFalse(gave.menu); assertEquals(null, gave.menuKey)
        assertEquals(106, panels.menuGivesUp(fresh.copy(menu = true, menuKey = 106), 107).menuKey)
    }

    @Test fun aButtonThatOpenedTheMonitorGoesOnDoingSo() {
        // As an older build left it: a picked button, nothing said of a menu.
        val old = fresh.copy(shortcut = "key", shortcutKey = 106)
        assertFalse(old.oneMenu)
        assertFalse("another button for the same thing", panels.pickedOnOne(old, tandem, 107).oneMenu)
        assertFalse("switched off and on again", panels.pickedOnOne(old.copy(shortcut = "off"), tandem, 107).oneMenu)
        assertFalse(panels.pickedOnOne(fresh.copy(shortcut = "device", ownButton = true), tandem, 107).oneMenu)
    }

    @Test fun theFirstButtonEverPickedOpensTheMenu() {
        assertTrue(panels.pickedOnOne(fresh, tandem, 106).oneMenu)
        assertTrue(panels.pickedOnOne(fresh, tandem, null).oneMenu)
        assertFalse("the player said the Monitor", panels.pickedOnOne(fresh.copy(oneOpens = "monitor"), tandem, 106).oneMenu)
    }

    @Test fun musicIsOneRowAndItsOwnRowsInTheMenusPlace() {
        assertFalse(MenuItem.Music in InGameMenu.items(true, true, true))
        val s = MenuState(InGameMenu.items(true, true, true, music = true))
        s.put(MenuItem.Music); s.openMusic()
        assertEquals(MenuState.Page.Music, s.page)
        assertNull("the level alone is set with left and right", s.slides(Pad.Right))
        repeat(9) { s.move(Pad.Down) }
        assertEquals(MusicDo.Level, MenuState.MUSIC[s.row])
        assertEquals(1, s.slides(Pad.Right)); assertEquals(-1, s.slides(Pad.Left))
        s.openMusic(game = true)
        repeat(9) { s.move(Pad.Down) }
        assertEquals(MusicDo.Only, s.tunes[s.row]); assertNull("it is on or off, by A", s.slides(Pad.Right))
        s.move(Pad.Up); assertEquals(MusicDo.Game, s.tunes[s.row]); assertEquals(1, s.slides(Pad.Right))
        s.open(MenuState.Page.Items)
        assertEquals("back on its row", MenuItem.Music, s.item)
    }
}
