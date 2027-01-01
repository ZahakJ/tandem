package io.github.zahakj.tandem.ui

import androidx.compose.ui.input.key.Key
import io.github.zahakj.tandem.ui.MusicPanel.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The ways through the music's small panel (MusicSign.kt): everything is reached, and every way leads back. */
class MusicPanelTest {
    @Test fun downReachesStop() {
        var at = Item.Toggle
        val passed = generateSequence { MusicPanel.way(at, Key.DirectionDown)?.also { at = it } }.toList()
        assertEquals(listOf(Item.Level, Item.Open, Item.Stop), passed)
        assertNull("nothing under it", MusicPanel.way(Item.Stop, Key.DirectionDown))
    }

    @Test fun upLeadsBackToPlay() {
        var at = Item.Stop
        generateSequence { MusicPanel.way(at, Key.DirectionUp)?.also { at = it } }.toList()
        assertEquals(Item.Toggle, at)
    }

    @Test fun theButtonsStandBesideEachOther() {
        assertEquals(Item.Previous, MusicPanel.way(Item.Toggle, Key.DirectionLeft))
        assertEquals(Item.Next, MusicPanel.way(Item.Toggle, Key.DirectionRight))
        assertNull(MusicPanel.way(Item.Next, Key.DirectionRight))
        assertNull(MusicPanel.way(Item.Stop, Key.DirectionLeft))
    }
}
