package io.github.zahakj.tandem.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A draft of the look (Draft): nothing reaches a file until it is committed, and a discard puts everything back. */
class DraftTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before
    fun start() {
        IconGridStore.useDir(tmp.root)
        IconGridStore.update { it.copy(order = listOf("game:a"), added = listOf("game:a"), lanes = 2) }
        IconGridStore.flush()
    }

    @After
    fun end() {
        Draft.end()
        IconGridStore.useDir(null)
    }

    private fun file() = File(tmp.root, "icon-grid.json").readText()

    @Test
    fun nothingIsWrittenUntilCommit() {
        val saved = file()
        Draft.begin()
        assertFalse(Draft.dirty)
        IconGridStore.setSlots(listOf("game:b"), 2)
        IconGridStore.flush()
        assertTrue(Draft.dirty)
        assertEquals(listOf("game:b"), IconGridStore.config.order)
        assertEquals("the file still holds what was saved", saved, file())
        Draft.commit()
        IconGridStore.flush()
        assertFalse(Draft.dirty)
        assertTrue(file() != saved)
        assertTrue(Draft.on)
    }

    @Test
    fun discardPutsEveryStoreBack() {
        val grid = IconGridStore.config
        val settings = Store.allSettings
        val extras = ExtrasStore.settings
        val home = HomeStore.settings
        val widgets = WidgetStore.config
        val saved = file()
        Draft.begin()
        IconGridStore.setSlots(listOf("game:z"), 3)
        Store.updateSettings { it.copy(look = it.look.copy(gridAcross = if (it.look.gridAcross == 5) 6 else 5)) }
        ExtrasStore.update { it.copy(animatedArt = "never-" + it.animatedArt) }
        HomeStore.updateSettings { it.copy(dock = listOf("one.app")) }
        WidgetStore.update { it.copy(homeEnabled = !it.homeEnabled) }
        val tools = ToolsStore.state
        ToolsStore.update(ToolPlans.PlayNext) { it.withLayout(ToolPlans.PlayNext, ToolPlans.LIST) }
        val kept = PlayNextStore.state
        PlayNextStore.update { it.copy(notNow = mapOf("a/b" to 5L)) }
        assertTrue(Draft.dirty)
        Draft.discard()
        assertFalse(Draft.dirty)
        assertEquals("a game set aside is no part of the look", kept.copy(notNow = mapOf("a/b" to 5L)), PlayNextStore.state)
        PlayNextStore.update { kept }
        assertEquals(tools, ToolsStore.state)
        assertEquals(grid, IconGridStore.config)
        assertEquals(settings, Store.allSettings)
        assertEquals(extras, ExtrasStore.settings)
        assertEquals(home, HomeStore.settings)
        assertEquals(widgets, WidgetStore.config)
        IconGridStore.flush()
        assertEquals(saved, file())
    }

    @Test
    fun undoStepsMadeInADiscardedDraftGo() {
        Draft.begin()
        assertTrue(IconGridStore.undoable("Moved") { IconGridStore.setSlots(listOf("game:q"), 2) })
        assertTrue(IconGridStore.canUndo)
        Draft.discard()
        assertFalse(IconGridStore.canUndo)
    }

    @Test
    fun afterTheDraftEndsChangesAreWrittenAgain() {
        Draft.begin()
        Draft.end()
        val saved = file()
        IconGridStore.setSlots(listOf("game:c"), 2)
        IconGridStore.flush()
        assertTrue(file() != saved)
    }
}
