package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings › Playing › Monitor panel (PanelChoice.kt). */
class PanelChoiceTest {
    private val thor = DeviceKind.Thor
    private val retroid = DeviceKind.Retroid
    private fun thorIs(s: MonitorSettings) = PanelChoices.of(s, thor, Maker.Ayn)
    private fun duoIs(s: MonitorSettings) = PanelChoices.of(s, retroid, Maker.Retroid)

    // ---- setups that were there before ----

    @Test fun theThorsSetupsReadAsTheyAlwaysWorked() {
        assertEquals(PanelChoice.Tandem, thorIs(MonitorSettings()))
        assertEquals(PanelChoice.Maker, thorIs(MonitorSettings(middle = "ayn")))
        assertEquals(PanelChoice.Both, thorIs(MonitorSettings(middle = "split")))
        assertEquals(PanelChoice.Tandem, thorIs(MonitorSettings(shortcut = "key", shortcutKey = 109)))
        // Off on the Thor has always meant AYN's panel.
        assertEquals(PanelChoice.Maker, thorIs(MonitorSettings(shortcut = "off")))
    }

    @Test fun nothingNewReachesTheThor() {
        // Fields a Retroid uses change nothing there.
        val s = MonitorSettings(ownButton = true)
        assertEquals(Shortcuts.resolve(MonitorSettings(), thor), Shortcuts.resolve(s, thor))
        assertEquals(MiddleMode.Monitor, Shortcuts.middle(s, thor))
        // Away from Home the middle button is AYN's, as before.
        assertEquals(MiddleMode.Ayn, Shortcuts.middle(MonitorSettings(home = false), thor))
    }

    @Test fun aRetroidStartsWithItsOwnPanelAndNothingOfTandemsWaits() {
        for (s in listOf(MonitorSettings(), MonitorSettings(ownButton = true))) {
            assertEquals(PanelChoice.Maker, duoIs(s))
            assertFalse(Shortcuts.needsService(s, retroid))
        }
        assertEquals(PanelChoice.Off, PanelChoices.of(MonitorSettings(), DeviceKind.Other, null))
        assertEquals(PanelChoice.Off, PanelChoices.of(MonitorSettings(), retroid, null))
    }

    @Test fun onlyWhatTheHandheldCanDoIsOffered() {
        assertEquals(listOf(PanelChoice.Tandem, PanelChoice.Off), PanelChoices.offered(null, own = false))
        assertEquals(listOf(PanelChoice.Tandem, PanelChoice.Maker, PanelChoice.Both), PanelChoices.offered(Maker.Ayn, own = true))
        // Both take Retroid's own button: nothing else opens its panel.
        assertEquals(listOf(PanelChoice.Tandem, PanelChoice.Maker), PanelChoices.offered(Maker.Retroid, own = false))
        assertEquals(listOf(PanelChoice.Tandem, PanelChoice.Maker, PanelChoice.Both), PanelChoices.offered(Maker.Retroid, own = true))
    }

    // ---- choosing ----

    @Test fun everyChoiceOnTheThorReadsBackAsItself() {
        val starts = listOf(MonitorSettings(), MonitorSettings(middle = "split"), MonitorSettings(shortcut = "off"), MonitorSettings(shortcut = "key", shortcutKey = 109))
        for (s in starts) for (c in PanelChoices.offered(Maker.Ayn, own = true)) assertEquals("$c from $s", c, thorIs(PanelChoices.choose(s, c, thor)!!))
        // Tandem's panel keeps the button that opens it.
        assertEquals("key", PanelChoices.choose(starts.last(), PanelChoice.Tandem, thor)!!.shortcut)
    }

    @Test fun aRetroidsOwnButtonIsAChoiceOnlyOnceItWasHeard() {
        assertNull(PanelChoices.choose(MonitorSettings(), PanelChoice.Tandem, retroid))
        assertNull(PanelChoices.choose(MonitorSettings(), PanelChoice.Both, retroid))
        // Carried over from another handheld: still not its button.
        assertEquals(ShortcutSource.Off, Shortcuts.resolve(MonitorSettings(shortcut = "device"), retroid).source)
        val own = PanelChoices.choose(MonitorSettings(ownButton = true), PanelChoice.Tandem, retroid)!!
        assertEquals(ShortcutSource.Device, Shortcuts.resolve(own, retroid).source)
        assertEquals(PanelChoice.Tandem, duoIs(own))
        // The player said so, so it doesn't matter which app is Home.
        assertEquals(MiddleMode.Monitor, Shortcuts.middle(own.copy(home = false), retroid))
        assertTrue(Shortcuts.needsService(own, retroid))
    }

    @Test fun aRetroidsButtonIsNotGivenWhileItsPanelCouldNotBeClosed() {
        val s = MonitorSettings(ownButton = true)
        assertNull(PanelChoices.choose(s, PanelChoice.Tandem, retroid, own = false))
        assertEquals("key", PanelChoices.choose(s.copy(shortcutKey = 109), PanelChoice.Tandem, retroid, own = false)!!.shortcut)
        assertNull(PanelChoices.choose(s.copy(shortcutKey = 109), PanelChoice.Both, retroid, own = false))
    }

    @Test fun pickingAButtonMakesTheChoice() {
        for (c in listOf(PanelChoice.Tandem, PanelChoice.Both)) for (key in listOf(null, 109)) {
            val s = PanelChoices.picked(MonitorSettings(), c, key)
            // A picked button is Tandem's alone, whatever was asked for.
            assertEquals(if (key == null) c else PanelChoice.Tandem, duoIs(s))
            assertEquals(if (key == null) ShortcutSource.Device else ShortcutSource.Key, Shortcuts.resolve(s, retroid).source)
        }
    }

    @Test fun givingTheButtonBackLeavesNothingWaiting() {
        val s = PanelChoices.choose(PanelChoices.picked(MonitorSettings(), PanelChoice.Tandem, null), PanelChoice.Maker, retroid)!!
        assertEquals(PanelChoice.Maker, duoIs(s))
        assertFalse(Shortcuts.needsService(s, retroid))
        // And back again without picking once more.
        assertEquals(PanelChoice.Tandem, duoIs(PanelChoices.choose(s, PanelChoice.Tandem, retroid)!!))
    }

    @Test fun theChoiceIsSavedAndReadBack() {
        val s = MonitorSettings(shortcut = "key", shortcutKey = 109, ownButton = true, screen = "top")
        assertEquals(s, MonitorPrefs.decode(MonitorPrefs.encode(s)))
        assertTrue(s.onTop)
        assertFalse(MonitorPrefs.decode("{}").onTop)
    }
}
