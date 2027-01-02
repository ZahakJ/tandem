package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.InGameMenu
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.MenuState
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.monitor.Pad
import io.github.zahakj.tandem.ui.PipDoes
import io.github.zahakj.tandem.ui.PipTurns
import io.github.zahakj.tandem.ui.sleepyAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The player's own menu over a game: its rows, where the choice is carried, and the buttons in the bar. */
class OverGameTest {
    private val all = MenuItem.entries

    @Test fun theRowsAreThePlayers() {
        val o = OverGame().moved(MenuItem.Home, -5).toggled(MenuItem.Clip)
        assertEquals(listOf(MenuItem.Resume, MenuItem.Achievements, MenuItem.Home, MenuItem.Progress, MenuItem.Music, MenuItem.Screenshot, MenuItem.Monitor, MenuItem.Close), o.arrange(all))
        assertEquals("only what there is", listOf(MenuItem.Resume, MenuItem.Home, MenuItem.Monitor), o.arrange(InGameMenu.items(shell = false, own = false, achievements = false)))
        assertEquals("there and back is Tandem's order again", OverGame(), OverGame().moved(MenuItem.Home, -1).moved(MenuItem.Home, 1))
        assertEquals("at the end it stays", OverGame(), OverGame().moved(MenuItem.Close, 1))
    }

    @Test fun resumeAlwaysStays() {
        assertEquals(OverGame(), OverGame().toggled(MenuItem.Resume))
        val none = OverGame(hidden = all.map(OverGame::id))
        assertEquals(listOf(MenuItem.Resume), none.arrange(all))
    }

    /** An order kept from before a row existed: the row shows, after the one it follows in Tandem's order. */
    @Test fun aNewRowFindsItsPlace() {
        val o = OverGame(order = listOf("home", "resume", "achievements", "screenshot", "clip", "monitor", "close"))
        assertEquals(listOf("home", "resume", "achievements", "progress", "music", "screenshot", "clip", "monitor", "close"), o.all().map(OverGame::id))
        assertEquals(all.size, OverGame(order = listOf("close", "nothing", "close")).all().distinct().size)
    }

    @Test fun setupsBackupsAndSharedLooksCarryIt() {
        val mine = OverGame(OverGame.BAR, OverGame.LIGHT, pip = false, order = listOf("home", "resume"), hidden = listOf("clip"))
        val settings = Settings(look = Look(overGame = mine))
        val text = Store.json.encodeToString(Settings.serializer(), settings)
        assertEquals("backup", mine, Store.json.decodeFromString(Settings.serializer(), text).look.overGame)
        val setup = SetupRules.capture("a", "Mine", 1L, settings, HomeSettings(), WidgetConfig())
        assertEquals("setup", mine, SetupRules.restore(SetupRules.decode(SetupRules.encode(listOf(setup)))[0], Settings(), HomeSettings(), WidgetConfig()).first.look.overGame)
        val shared = SharedLook.of(settings.look, settings, ExtrasSettings(), "theme", "theme").sanitized()
        assertEquals("shared", mine, shared.applyTo(Look()).overGame)
        assertEquals("a look from before says nothing of it", mine, SharedLook().applyTo(settings.look).overGame)
        assertEquals("settings from before", OverGame(), Store.json.decodeFromString(Settings.serializer(), """{"look":{"theme":"mist"}}""").look.overGame)
    }

    @Test fun aFileCannotBringNonsense() {
        val bad = OverGame("x", "y", true, listOf("home", "home", "rm"), listOf("resume", "clip", "z"))
        assertEquals(OverGame(order = listOf("home"), hidden = listOf("clip")), bad.clean())
    }

    @Test fun theBarIsWalkedSideways() {
        for (rtl in listOf(false, true)) {
            val on = if (rtl) Pad.Left else Pad.Right; val back = if (rtl) Pad.Right else Pad.Left
            val s = MenuState(all, rtl, across = true)
            assertFalse(s.move(back)); assertFalse(s.move(Pad.Down)); assertTrue(s.move(on)); assertEquals(MenuItem.Achievements, s.item)
            s.openMusic(); repeat(MenuState.MUSIC.indexOf(MusicDo.Level)) { assertTrue(s.move(on)) }
            assertEquals(1, s.slides(Pad.Up)); assertEquals(-1, s.slides(Pad.Down)); assertNull(s.slides(on))
            val side = MenuState(all, rtl)
            assertFalse(side.move(on)); assertTrue(side.move(Pad.Down))
            side.openMusic(); repeat(MenuState.MUSIC.indexOf(MusicDo.Level)) { side.move(Pad.Down) }
            assertEquals(1, side.slides(on)); assertNull(side.slides(Pad.Up))
        }
    }

    @Test fun aTouchOverTheCardIsBesideIt() {
        fun past(y: Float) = InGameMenu.pastSheet(50f, y, 300, 800, 300, false, 200f, 600f)
        assertTrue(past(199f)); assertFalse(past(200f)); assertFalse(past(599f)); assertTrue(past(600f))
    }

    @Test fun pipNeverDoesItTheSameWayTwice() {
        for (what in 0..PipDoes.entries.size) {
            var last = -1; val seen = HashSet<Int>()
            repeat(200) { val n = PipTurns.next(what); assertNotEquals("the same twice in a row", last, n); assertTrue(n in 0 until PipTurns.WAYS); last = n; seen += n }
            assertEquals("every way is used", PipTurns.WAYS, seen.size)
        }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 23), (0..23).filter(::sleepyAt))
        assertEquals("each row has its own", all.size, all.map(PipDoes::at).distinct().size)
    }

    /** What another Tandem may have written is worn as the plain one, and the setting names the same. */
    @Test fun aLookNobodyKnowsIsThePlainOne() {
        assertEquals(OverGame.PLAIN, OverGame().worn)
        assertEquals(OverGame.PLAIN, OverGame("ribbon").worn)
        for (l in OverGame.LOOKS) assertEquals(l, OverGame(l).worn)
    }
}
