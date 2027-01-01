package io.github.zahakj.tandem

import io.github.zahakj.tandem.monitor.Pad
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionNavTest {
    private val tools = listOf(CompanionTool.Screenshot, CompanionTool.Clip, CompanionTool.Notes)
    private val apps = listOf("org.ironfoxoss.ironfox", "com.discord")

    @Test fun rowsAreCloseThisGameAppsAndTheQuickButtons() {
        val rows = CompanionNav.rows(canClose = true, tools, apps)
        assertEquals(listOf(CompanionItem.CloseGame), rows[0])
        assertEquals(listOf(CompanionItem.Monitor) + tools.map { CompanionItem.Tool(it) }, rows[1])
        assertEquals(apps.map { CompanionItem.App(it) } + CompanionItem.AllApps + CompanionItem.EditApps, rows[2])
        assertEquals(listOf(CompanionItem.Level(0), CompanionItem.Level(1), CompanionItem.Wifi), rows[3])
        // No Shizuku: no Close game, and no empty row for it.
        assertEquals(CompanionItem.Monitor, CompanionNav.rows(canClose = false, tools, apps)[0][0])
    }

    @Test fun manyToolsShareTheirLinesEvenly() {
        assertEquals(listOf(4), CompanionNav.toolLines(tools).map { it.size })
        assertEquals(listOf(5), CompanionNav.toolLines(tools + CompanionTool.Manual).map { it.size })
        // The Monitor and seven tools: four and four, never five and three.
        assertEquals(listOf(4, 4), CompanionNav.toolLines(CompanionTool.entries.toList()).map { it.size })
        assertEquals(listOf(3, 3), CompanionNav.toolLines(CompanionTool.entries.take(5)).map { it.size })
    }

    @Test fun startsOnTheMonitorAndMovesByTheDpad() {
        val n = CompanionNav()
        n.show(CompanionNav.rows(true, tools, apps))
        n.home()
        assertEquals(CompanionItem.Monitor, n.at())
        n.move(Pad.Right, rtl = false)
        assertEquals(CompanionItem.Tool(CompanionTool.Screenshot), n.at())
        n.move(Pad.Down, rtl = false)
        assertEquals(CompanionItem.App("com.discord"), n.at())
        assertTrue(n.at()!!.onAppRow)
        n.move(Pad.Right, rtl = false); n.move(Pad.Right, rtl = false)
        assertEquals(CompanionItem.EditApps, n.at())
        n.move(Pad.Up, rtl = false); n.move(Pad.Up, rtl = false)
        assertEquals(CompanionItem.CloseGame, n.at())
        // Right to left, Left goes on.
        n.put(CompanionItem.Monitor)
        n.move(Pad.Left, rtl = true)
        assertEquals(CompanionItem.Tool(CompanionTool.Screenshot), n.at())
    }

    @Test fun theHighlightWaitsForTheRowsAndKeepsItsItem() {
        val n = CompanionNav()
        n.home()
        n.show(CompanionNav.rows(true, tools, apps))
        assertEquals(CompanionItem.Monitor, n.at())
        n.put(CompanionItem.AllApps)
        n.show(CompanionNav.rows(true, tools, listOf("org.example.music")))
        assertEquals(CompanionItem.AllApps, n.at())
    }

    @Test fun theGamesPageIsAListWithTheMonitorAbove() {
        val rows = CompanionNav.list(canClose = true, tools, apps + "org.example.a" + "org.example.b")
        assertEquals(listOf(CompanionItem.Monitor), rows[0])
        assertEquals(listOf(listOf(CompanionItem.Tool(CompanionTool.Screenshot), CompanionItem.Tool(CompanionTool.Clip)), listOf(CompanionItem.Tool(CompanionTool.Notes))), rows.subList(1, 3))
        assertEquals(listOf(CompanionItem.AllApps) + (apps + "org.example.a").map { CompanionItem.App(it) }, rows[3])
        assertEquals(listOf(CompanionItem.CloseGame), rows[4])
        assertEquals(listOf(listOf(CompanionItem.Level(0)), listOf(CompanionItem.Level(1)), listOf(CompanionItem.Wifi)), rows.subList(5, 8))
        // Its built-in page asks for just these.
        assertEquals(rows, CompanionNav.rows(io.github.zahakj.tandem.bottom.BuiltIn.play.pages!![0], true, tools, apps + "org.example.a" + "org.example.b"))
        // Its Monitor page: the switches, then what is under it; the shown readings are no stops.
        assertEquals(
            listOf(List(3) { CompanionItem.Chip(it) }, listOf(CompanionItem.Controls, CompanionItem.Screens)),
            CompanionNav.open(io.github.zahakj.tandem.bottom.BuiltIn.openMonitor, rows, true, tools, apps, chips = 3, screens = true),
        )
        // Turning between the two begins at the first thing to do on each.
        val turning = CompanionNav()
        turning.show(rows, list = true, page = "game"); turning.home()
        assertEquals(rows[1][0], turning.at())
        turning.show(CompanionNav.open(io.github.zahakj.tandem.bottom.BuiltIn.openMonitor, rows, true, tools, apps, chips = 3, screens = true), list = true, page = "monitor")
        assertEquals(CompanionItem.Chip(0), turning.at())
        turning.show(rows, list = true, page = "game")
        assertEquals(rows[1][0], turning.at())
        // No game: the Monitor, the apps and the levels.
        assertEquals(5, CompanionNav.list(canClose = false, emptyList(), apps).size)
    }

    @Test fun leftAndRightSetALevelOnTheListAndNothingElse() {
        val n = CompanionNav()
        n.home()
        n.show(CompanionNav.list(true, tools, apps), list = true)
        assertEquals(null, n.slides(Pad.Right, rtl = false))
        n.put(CompanionItem.Level(0))
        assertEquals(1, n.slides(Pad.Right, rtl = false))
        assertEquals(-1, n.slides(Pad.Left, rtl = false))
        // Right to left the line fills from the right.
        assertEquals(1, n.slides(Pad.Left, rtl = true))
        assertEquals(null, n.slides(Pad.Down, rtl = false))
        n.move(Pad.Down, rtl = false)
        assertEquals(CompanionItem.Level(1), n.at())
        n.move(Pad.Down, rtl = false)
        assertEquals(CompanionItem.Wifi, n.at())
        assertEquals(null, n.slides(Pad.Left, rtl = false))
        // On the companion as it was they move the highlight.
        n.show(CompanionNav.rows(true, tools, apps)); n.put(CompanionItem.Level(0))
        assertEquals(null, n.slides(Pad.Right, rtl = false))
    }

    @Test fun twoQuickPressesStartOneGame() {
        val s = StartOnce()
        assertEquals(listOf(true, false, false, true), listOf(100L, 180L, 1_500L, 1_700L).map(s::allows))
    }

    @Test fun onTheListEveryRowIsEnteredAtItsStart() {
        val n = CompanionNav()
        n.home()
        n.show(CompanionNav.list(true, tools, apps), list = true)
        // The first thing to do, not the Monitor in the corner.
        assertEquals(CompanionItem.Tool(CompanionTool.Screenshot), n.at())
        n.move(Pad.Up, rtl = false)
        assertEquals(CompanionItem.Monitor, n.at())
        n.put(CompanionItem.AllApps)
        n.move(Pad.Right, rtl = false); n.move(Pad.Right, rtl = false)
        assertEquals(CompanionItem.App("com.discord"), n.at())
        n.move(Pad.Down, rtl = false)
        assertEquals(CompanionItem.CloseGame, n.at())
        n.move(Pad.Down, rtl = false)
        assertEquals(CompanionItem.Level(0), n.at())
        n.move(Pad.Up, rtl = false); n.move(Pad.Up, rtl = false)
        assertEquals(CompanionItem.AllApps, n.at())
        // Back on the squares it moves as before.
        n.show(CompanionNav.rows(true, tools, apps)); n.home()
        assertEquals(CompanionItem.Monitor, n.at())
    }

    @Test fun theMusicLineStandsOverTheLevelsOnlyWithMusic() {
        fun music(d: MusicDo) = CompanionItem.Music(d)
        val none = CompanionNav.list(true, emptyList(), emptyList())
        assertTrue("nobody who has no music gains a line", none.flatten().none { it is CompanionItem.Music })
        assertEquals(none, CompanionNav.list(true, emptyList(), emptyList(), CompanionNav.musicLine(on = false, last = false)))
        assertEquals(listOf(music(MusicDo.Start)), CompanionNav.musicLine(on = false, last = true))
        val on = CompanionNav.list(true, emptyList(), emptyList(), CompanionNav.musicLine(on = true, last = true))
        val at = on.indexOf(listOf(music(MusicDo.Open), music(MusicDo.Toggle), music(MusicDo.Next)))
        assertEquals(listOf(CompanionItem.CloseGame), on[at - 1])
        assertEquals(listOf(CompanionItem.Level(0)), on[at + 1])
        // The same on the page made of pieces; where the music has a piece of its own, there is no second line.
        val page = io.github.zahakj.tandem.bottom.BuiltIn.openGame
        assertEquals(on, CompanionNav.rows(page, true, emptyList(), emptyList(), music = CompanionNav.musicLine(on = true, last = true)))
        val own = page.copy(pieces = page.pieces.filter { it.id != "plpict" } + io.github.zahakj.tandem.bottom.Piece("mine", io.github.zahakj.tandem.bottom.Kinds.MUSIC, 4, 2, 2, 2, "open"))
        assertTrue(CompanionNav.sings(page)); assertFalse(CompanionNav.sings(own))
        assertFalse("the music draws its own open style", io.github.zahakj.tandem.bottom.OpenStyle.has(own.pieces.last()))
    }

    @Test fun theGamesLevelIsAStepOfItsOwnWhereItCanBeSet() {
        assertEquals(listOf(MusicDo.Level), CompanionNav.levels(4, game = false))
        assertEquals("no room for the choice", listOf(MusicDo.Level, MusicDo.Game), CompanionNav.levels(3, game = true))
        assertEquals(listOf(MusicDo.Level, MusicDo.Game, MusicDo.Only), CompanionNav.levels(4, game = true))
        val n = CompanionNav()
        n.show(CompanionNav.levels(4, true).map { listOf(CompanionItem.Music(it)) })
        n.put(CompanionItem.Music(MusicDo.Game)); assertEquals(1, n.slides(Pad.Right, rtl = false))
        n.put(CompanionItem.Music(MusicDo.Only)); assertNull(n.slides(Pad.Right, rtl = false))
    }

    @Test fun thePlayersButtonsStandTheSameWayRoundInArabic() {
        val en = CompanionNav.musicLine(on = true, last = true, rtl = false)
        // From the right: the song, then next, then play; so left goes to what stands to the left.
        assertEquals(listOf(en[0], en[2], en[1]), CompanionNav.musicLine(on = true, last = true, rtl = true))
    }

    @Test fun leftAndRightSetTheMusicsLevelOnAPageOfPieces() {
        val n = CompanionNav()
        n.show(listOf(listOf(CompanionItem.Music(MusicDo.Open), CompanionItem.Music(MusicDo.Toggle)), listOf(CompanionItem.Music(MusicDo.Level))))
        n.put(CompanionItem.Music(MusicDo.Toggle))
        assertNull(n.slides(Pad.Right, rtl = false))
        n.move(Pad.Down, rtl = false)
        assertEquals(CompanionItem.Music(MusicDo.Level), n.at())
        assertEquals(1, n.slides(Pad.Right, rtl = false)); assertEquals(1, n.slides(Pad.Left, rtl = true))
    }
}
