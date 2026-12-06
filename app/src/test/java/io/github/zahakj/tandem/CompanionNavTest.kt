package io.github.zahakj.tandem

import io.github.zahakj.tandem.monitor.Pad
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
}
