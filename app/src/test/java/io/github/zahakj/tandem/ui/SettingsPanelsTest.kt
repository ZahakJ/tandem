package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the panel beside a Settings list shows (SettingsPanels.kt), and how Music steps. */
class SettingsPanelsTest {
    private fun row(en: String = "x", toggle: Boolean? = null, options: List<Pair<String, String>>? = null, slider: Float? = null, inside: (() -> List<Pair<String, String>>)? = null) =
        SettingRow("x", "", Color.White, en = en, toggle = toggle, options = options, slider = slider, inside = inside) {}

    @Test fun eachKindOfRowHasItsPanel() {
        assertEquals(PanelKind.Picture, panelKind(row(en = "GPU card", toggle = true)))
        assertEquals(PanelKind.Options, panelKind(row(options = listOf("a" to "A", "b" to "B"))))
        assertEquals(PanelKind.Inside, panelKind(row(inside = { emptyList() })))
        assertEquals(PanelKind.Track, panelKind(row(slider = 0.5f)))
        // A switch with nothing to see, and one that can't be switched now (no Shizuku), have their words.
        assertEquals(PanelKind.Words, panelKind(row(toggle = true)))
        assertEquals(PanelKind.Words, panelKind(row(en = "Immersion mode")))
    }

    @Test fun switchesThatWorkOutOfSightHaveAPictureToo() {
        for (en in listOf("Watch game folders", "Also when Tandem isn't Home", "Emulators from ES-DE", "Pictures from ES-DE", "Videos from ES-DE", "Details from ES-DE", "Art from Cocoon", "Details from Cocoon", "Check automatically", "Voice in clips", "Monitor's own cost"))
            assertEquals(en, PanelKind.Picture, panelKind(row(en = en, toggle = true)))
    }

    @Test fun aLongChoiceShowsTheOptionsAroundTheOneInUse() {
        assertEquals(0..2, optionsShown(3, 1, 5))
        assertEquals(0..4, optionsShown(9, 0, 5))
        assertEquals(2..6, optionsShown(9, 4, 5))
        assertEquals(4..8, optionsShown(9, 8, 5))
        assertEquals(0..4, optionsShown(9, -1, 5))
    }

    @Test fun musicStepsOverAnEmptyFolder() {
        val ids = listOf("off", "folder", "plaza", "terrace")
        assertEquals("plaza", musicStep(ids, "off", 1, songs = 0))
        assertEquals("off", musicStep(ids, "plaza", -1, songs = 0))
        assertEquals("folder", musicStep(ids, "off", 1, songs = 3))
        assertNull(musicStep(ids, "off", -1, songs = 0))
        assertNull(musicStep(ids, "terrace", 1, songs = 0))
    }
}
