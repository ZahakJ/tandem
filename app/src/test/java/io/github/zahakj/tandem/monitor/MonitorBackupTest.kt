package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Monitor's settings through a backup, onto the same handheld and onto others: the panel can always be opened after. */
class MonitorBackupTest {
    private val thor = "AYN Thor"; private val duo = "Retroid Pocket Duo"; private val other = "Maker Handheld"

    private fun restore(from: MonitorSettings, on: String, now: MonitorSettings, kind: DeviceKind, here: String, keys: Boolean = true, learned: Int? = null) =
        MonitorBackup.merge(MonitorBackup.read(MonitorBackup.write(from, on)), now, kind, here, keys, learned)

    private val picked = MonitorSettings(shortcut = "key", shortcutKey = 131, shortcutGesture = "hold")
    private val seen = MonitorSettings(ownButton = true, shortcut = "device")

    @Test fun whatTheMonitorShowsGoesToAnyHandheld() {
        val from = MonitorSettings(opens = "monitor", screen = "top", fpsPill = true, brightTogether = true, brightStep = 10, graph = false, gpu = false, cpu = false, temps = false, power = false, memory = false)
        for ((kind, here) in listOf(DeviceKind.Thor to thor, DeviceKind.Retroid to duo, DeviceKind.Other to other)) {
            assertEquals(here, from, restore(from, thor, MonitorSettings(), kind, here))
            // A backup with everything at its default puts the defaults back.
            assertEquals(here, MonitorSettings(), restore(MonitorSettings(), thor, from, kind, here))
        }
    }

    @Test fun anotherHandheldKeepsItsOwnButtons() {
        val theirs = listOf(
            MonitorSettings(), picked, MonitorSettings(shortcut = "off"), MonitorSettings(shortcut = "device", middle = "ayn", middleAway = true), MonitorSettings(shortcut = "device", middle = "split"),
            seen, picked.copy(menu = true, menuKey = 107, menuGesture = "press", oneOpens = "menu"),
        )
        val mine = listOf(MonitorSettings(), picked.copy(shortcutKey = 110), seen, seen.copy(middle = "split"), MonitorSettings(shortcut = "off"), MonitorSettings(oneOpens = "menu", shortcut = "key", shortcutKey = 106), seen.copy(menu = true, menuKey = 131))
        for (t in theirs) for (m in mine) for ((from, kind, here) in listOf(Triple(thor, DeviceKind.Retroid, duo), Triple(duo, DeviceKind.Thor, thor), Triple(thor, DeviceKind.Other, other), Triple("Retroid Pocket 5", DeviceKind.Retroid, duo), Triple("", DeviceKind.Retroid, ""))) for (keys in listOf(true, false))
            assertEquals("$from on $here", m, restore(t, from, m, kind, here, keys))
    }

    @Test fun theSameHandheldGetsItsButtonsBack() {
        val from = picked.copy(menu = true, menuKey = 107, menuGesture = "press", middle = "split", middleAway = true, oneOpens = "menu")
        assertEquals(from, restore(from, thor, MonitorSettings(), DeviceKind.Thor, thor))
        assertEquals(from.copy(ownButton = true), restore(from, duo, seen, DeviceKind.Retroid, duo))
        // Switched off, or left to the maker's panel, by the player: that comes back too.
        assertEquals("off", restore(MonitorSettings(shortcut = "off"), duo, seen, DeviceKind.Retroid, duo).shortcut)
        assertEquals(PanelChoice.Maker, PanelChoices.of(restore(MonitorSettings(middle = "ayn"), thor, picked, DeviceKind.Thor, thor), DeviceKind.Thor, Maker.Ayn))
        assertFalse(restore(MonitorSettings(), thor, MonitorSettings(menu = true, menuKey = 107), DeviceKind.Thor, thor).menu)
    }

    /** Whatever a backup says, a way to open the panel that works now is not swapped for one that doesn't. */
    @Test fun aButtonThatWorksIsNotLostToOneThatDoesNot() {
        // Tandem was set up again: picked buttons aren't heard yet. The middle button goes on, and the picked one is there to choose.
        val after = restore(picked, thor, MonitorSettings(), DeviceKind.Thor, thor, keys = false)
        assertEquals(ShortcutSource.Device, Shortcuts.resolve(after, DeviceKind.Thor).source)
        assertEquals(131 to "hold", after.shortcutKey to after.shortcutGesture)
        // Retroid's own button, not heard here yet.
        assertEquals(picked, restore(seen, duo, picked, DeviceKind.Retroid, duo))
        // No button was ever picked there, or its code is gone.
        for (none in listOf(MonitorSettings(), MonitorSettings(shortcut = "key"), MonitorSettings(shortcut = "key", shortcutKey = 26), MonitorSettings(shortcut = "key", shortcutKey = -4), MonitorSettings(shortcut = "sideways"))) for (keys in listOf(true, false)) {
            assertEquals(picked, restore(none, duo, picked, DeviceKind.Retroid, duo, keys))
            assertEquals(seen, restore(none, duo, seen, DeviceKind.Retroid, duo, keys))
        }
        // Nothing opens it here either: the backup's choice, and Settings says what it still needs.
        assertEquals(picked, restore(picked, duo, MonitorSettings(), DeviceKind.Retroid, duo, keys = false))
        val waiting = restore(seen, duo, MonitorSettings(), DeviceKind.Retroid, duo)
        assertFalse(waiting.ownButton); assertEquals(ShortcutSource.Device, Shortcuts.resolve(waiting.copy(ownButton = true), DeviceKind.Retroid).source)
    }

    /** With another app as Home the middle button is the maker's, unless the player keeps it for Tandem: it opens no Monitor. */
    @Test fun theMiddleButtonCountsOnlyWhileItIsTandems() {
        val away = picked.copy(home = false)
        // The backup's middle button would open AYN's panel here: the picked one that works stays.
        for (b in listOf(MonitorSettings(), MonitorSettings(shortcut = "device"), MonitorSettings(shortcut = "device", middle = "split")))
            assertEquals(away, restore(b, thor, away, DeviceKind.Thor, thor))
        // Kept for Tandem away from Home it works, and comes back; so it does when Tandem is Home.
        val kept = restore(MonitorSettings(middleAway = true), thor, away, DeviceKind.Thor, thor)
        assertEquals(MiddleMode.Monitor, Shortcuts.middle(kept, DeviceKind.Thor))
        assertEquals(MiddleMode.Monitor, Shortcuts.middle(restore(MonitorSettings(), thor, picked, DeviceKind.Thor, thor), DeviceKind.Thor))
        // AYN's panel was the player's choice.
        assertEquals(PanelChoice.Maker, PanelChoices.of(restore(MonitorSettings(middle = "ayn"), thor, away, DeviceKind.Thor, thor), DeviceKind.Thor, Maker.Ayn))
        // The one here doesn't open the Monitor either: the backup's picked button, heard or not.
        for (keys in listOf(true, false)) assertEquals(away, restore(picked, thor, MonitorSettings(home = false), DeviceKind.Thor, thor, keys))
        // A Retroid's own button is Tandem's whoever is Home.
        assertEquals(ShortcutSource.Device, Shortcuts.resolve(restore(seen, duo, picked.copy(ownButton = true, home = false), DeviceKind.Retroid, duo), DeviceKind.Retroid).source)
    }

    /** The backup's menu button is what opens the panel here: this handheld's own menu button stays, if it is free. */
    @Test fun aMenuButtonOfItsOwnOutlivesAClash() {
        val mine = picked.copy(menu = true, menuKey = 107, menuGesture = "press")
        assertEquals(mine, restore(MonitorSettings(menu = true, menuKey = 131, menuGesture = "hold"), duo, mine, DeviceKind.Retroid, duo))
        assertEquals(mine.copy(menu = false), restore(MonitorSettings(menuKey = 131), duo, mine, DeviceKind.Retroid, duo))
        // Its own is the panel's now as well: none.
        restore(picked.copy(shortcutKey = 107, menu = true, menuKey = 107), duo, mine, DeviceKind.Retroid, duo).let { assertFalse(it.menu); assertEquals(null, it.menuKey) }
    }

    /** Settings that can't be read are in no backup, rather than the defaults as if they were chosen. */
    @Test fun settingsThatCantBeReadStayOut() {
        val f = java.io.File.createTempFile("prefs", ".json")
        try {
            for (bad in listOf("", "not json", "[]", """{"graph":false,"gp""")) { f.writeText(bad); assertEquals(bad, null, MonitorPrefs.saved(f)) }
            f.writeText("""{"graph":false}"""); assertEquals(MonitorSettings(graph = false), MonitorPrefs.saved(f))
        } finally { f.delete() }
        assertEquals("never changed", MonitorSettings(), MonitorPrefs.saved(f))
    }

    @Test fun theMenusButtonIsNeverThePanels() {
        val both = picked.copy(menu = true, menuKey = 131)
        restore(both, thor, MonitorSettings(), DeviceKind.Thor, thor).let { assertFalse(it.menu); assertEquals(null, it.menuKey); assertEquals(131, it.shortcutKey) }
        assertFalse(restore(MonitorSettings(menu = true, menuKey = 300), thor, MonitorSettings(), DeviceKind.Thor, thor, learned = 300).menu)
        // The panel keeps its own button, which is the one the backup gives the menu.
        assertFalse(restore(MonitorSettings(menu = true, menuKey = 131), duo, picked, DeviceKind.Retroid, duo).menu)
        // A menu without a button that can be used leaves this one's.
        val mine = MonitorSettings(menu = true, menuKey = 107)
        for (code in listOf(null, 0, 26)) assertEquals(mine, restore(MonitorSettings(menu = true, menuKey = code), thor, mine, DeviceKind.Thor, thor))
    }

    /** What was seen or agreed to on one handheld is in no backup, and a restore never changes this one's. */
    @Test fun whatBelongsToOneHandheldStaysThere() {
        val own = MonitorSettings(ownButton = true, savedFocus = 1, savedFocusKeys = 2, aynOff = true, aynChecked = true, debug = true)
        val text = MonitorBackup.write(own, thor)
        for (word in listOf("ownButton", "savedFocus", "ayn", "debug")) assertFalse(word, word in text)
        assertEquals(MonitorSettings(), restore(own, thor, MonitorSettings(), DeviceKind.Thor, thor))
        assertEquals(own, restore(MonitorSettings(), thor, own, DeviceKind.Thor, thor))
        // Written into the file by somebody else, it counts for nothing.
        val forged = MonitorBackup.read("""{"handheld":"$thor","settings":{"aynOff":true,"aynChecked":true,"debug":true,"savedFocus":3}}""")
        assertEquals(MonitorSettings(), MonitorBackup.merge(forged, MonitorSettings(), DeviceKind.Thor, thor, true))
    }

    @Test fun valuesThatMakeNoSenseLeaveWhatIsThere() {
        val now = MonitorSettings(opens = "monitor", screen = "top", brightStep = 10, middle = "split")
        val odd = MonitorBackup.read("""{"handheld":"$thor","settings":{"opens":"door","screen":"side","brightStep":-900,"middle":"left","graph":"maybe","gpu":false,"new":1}}""")
        assertEquals(now.copy(gpu = false), MonitorBackup.merge(odd, now, DeviceKind.Thor, thor, true))
    }

    @Test fun aFileThatIsNotTheMonitorsIsRefused() {
        for (bad in listOf("", "{", "[]", "{}", """{"handheld":"$thor"}""", """{"handheld":"$thor","settings":7}""", "[".repeat(50_000), """{"settings":{}}""" + " ".repeat(MonitorBackup.BYTES.toInt())))
            assertTrue(bad.take(40), runCatching { MonitorBackup.read(bad) }.isFailure)
        assertEquals("", MonitorBackup.read("""{"handheld":{"a":1},"settings":{}}""").handheld)
    }
}
