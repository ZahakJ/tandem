package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutTest {
    private val select = 109
    private val back = 4

    // ---- the gestures ----

    @Test fun pressOpensAtOnceAndKeepsTheWholePress() {
        val g = GestureKeys(Gesture.Press)
        assertEquals(KeyVerdict.OPEN, g.down(1_000, 0))
        assertEquals(KeyVerdict.KEEP, g.down(1_500, 1))
        assertEquals(KeyVerdict.KEEP, g.up(1_600))
        // Every press is the Monitor's.
        assertEquals(KeyVerdict.OPEN, g.down(2_000, 0))
        assertEquals(KeyVerdict.KEEP, g.up(2_050))
    }

    @Test fun aSinglePressOfADoublePressKeyReachesTheGameUntouched() {
        val g = GestureKeys(Gesture.Double)
        // Passed the moment it comes: no delay, nothing sent later.
        assertEquals(KeyVerdict.PASS, g.down(1_000, 0))
        assertEquals(KeyVerdict.PASS, g.up(1_080))
        // Nothing follows: the next press, long after, is a first press again.
        assertEquals(KeyVerdict.PASS, g.down(3_000, 0))
        assertEquals(KeyVerdict.PASS, g.up(3_090))
    }

    @Test fun aQuickSecondPressOpensAndIsKept() {
        val g = GestureKeys(Gesture.Double)
        assertEquals(KeyVerdict.PASS, g.down(1_000, 0))
        assertEquals(KeyVerdict.PASS, g.up(1_080))
        assertEquals(KeyVerdict.OPEN, g.down(1_250, 0))
        // Its repeats and release are kept too, so the game never sees half a press.
        assertEquals(KeyVerdict.KEEP, g.down(1_700, 1))
        assertEquals(KeyVerdict.KEEP, g.up(1_750))
        // A third quick press starts over: it goes to the game.
        assertEquals(KeyVerdict.PASS, g.down(1_850, 0))
        assertEquals(KeyVerdict.PASS, g.up(1_900))
        // ...and a fourth makes a pair with it.
        assertEquals(KeyVerdict.OPEN, g.down(2_000, 0))
        assertEquals(KeyVerdict.KEEP, g.up(2_050))
    }

    @Test fun aSlowSecondPressOrAHeldFirstOneIsNoDoublePress() {
        val g = GestureKeys(Gesture.Double, tapMs = 300, gapMs = 300)
        // Too long between the two.
        assertEquals(KeyVerdict.PASS, g.down(1_000, 0))
        assertEquals(KeyVerdict.PASS, g.up(1_100))
        assertEquals(KeyVerdict.PASS, g.down(1_450, 0))
        assertEquals(KeyVerdict.PASS, g.up(1_500))
        // The first press held (a hold in the game, not a tap): the next one is a first press.
        val h = GestureKeys(Gesture.Double, tapMs = 300, gapMs = 300)
        assertEquals(KeyVerdict.PASS, h.down(5_000, 0))
        assertEquals(KeyVerdict.PASS, h.down(5_400, 1))
        assertEquals(KeyVerdict.PASS, h.up(5_800))
        assertEquals(KeyVerdict.PASS, h.down(5_900, 0))
    }

    @Test fun holdPassesThePressAndOpensOnceHeld() {
        val g = GestureKeys(Gesture.Hold, holdMs = 600)
        assertEquals(KeyVerdict.PASS, g.down(1_000, 0))
        assertEquals(1_600L, g.holdDue())
        assertFalse(g.held(1_400))
        // The key's own repeats before then go to the game.
        assertEquals(KeyVerdict.PASS, g.down(1_450, 1))
        assertTrue(g.held(1_600))
        assertEquals(-1L, g.holdDue())
        // Once: later checks and repeats don't open again, and the repeats are kept.
        assertFalse(g.held(1_700))
        assertEquals(KeyVerdict.KEEP, g.down(1_700, 2))
        // The release always reaches the game: nothing stays stuck down.
        assertEquals(KeyVerdict.PASS, g.up(2_000))
    }

    @Test fun aShortPressOfAHoldKeyOnlyReachesTheGame() {
        val g = GestureKeys(Gesture.Hold, holdMs = 600)
        assertEquals(KeyVerdict.PASS, g.down(1_000, 0))
        assertEquals(KeyVerdict.PASS, g.up(1_200))
        // The timer that fires after the release finds nothing held.
        assertFalse(g.held(1_600))
        assertEquals(-1L, g.holdDue())
    }

    @Test fun aRepeatLateEnoughOpensAHoldWithoutTheTimer() {
        val g = GestureKeys(Gesture.Hold, holdMs = 600)
        g.down(1_000, 0)
        assertEquals(KeyVerdict.OPEN, g.down(1_650, 3))
        assertFalse(g.held(1_700))
    }

    // ---- which shortcut is in force ----

    @Test fun theThorKeepsItsMiddleButtonAndOthersStartWithNone() {
        val fresh = MonitorSettings()
        assertEquals(ShortcutSource.Device, Shortcuts.resolve(fresh, DeviceKind.Thor).source)
        assertEquals(ShortcutSource.Off, Shortcuts.resolve(fresh, DeviceKind.Retroid).source)
        assertEquals(ShortcutSource.Off, Shortcuts.resolve(fresh, DeviceKind.Other).source)
        // The middle button stays Tandem's on the Thor; elsewhere nothing waits, so the monitor's process isn't kept up.
        assertEquals(MiddleMode.Monitor, Shortcuts.middle(fresh, DeviceKind.Thor))
        assertTrue(Shortcuts.needsService(fresh, DeviceKind.Thor))
        assertFalse(Shortcuts.needsService(fresh, DeviceKind.Retroid))
        assertFalse(Shortcuts.needsService(fresh, DeviceKind.Other))
    }

    @Test fun aPickedButtonGivesTheMiddleButtonBackToAyn() {
        val s = MonitorSettings(shortcut = "key", shortcutKey = select, shortcutGesture = "hold")
        val sc = Shortcuts.resolve(s, DeviceKind.Thor)
        assertTrue(sc.keyActive)
        assertEquals(select, sc.key)
        assertEquals(Gesture.Hold, sc.gesture)
        assertEquals(MiddleMode.Ayn, Shortcuts.middle(s, DeviceKind.Thor))
        assertTrue(Shortcuts.needsService(s, DeviceKind.Thor))
        assertTrue(Shortcuts.needsService(s, DeviceKind.Other))
        // Off on the Thor: AYN's panel has the button, nothing of Tandem's waits.
        val off = MonitorSettings(shortcut = "off", shortcutKey = select)
        assertEquals(MiddleMode.Ayn, Shortcuts.middle(off, DeviceKind.Thor))
        assertFalse(Shortcuts.needsService(off, DeviceKind.Thor))
    }

    @Test fun aButtonChosenWithoutAKeyOrTheMiddleButtonOffAThorDoNothing() {
        assertFalse(Shortcuts.resolve(MonitorSettings(shortcut = "key"), DeviceKind.Other).keyActive)
        assertFalse(Shortcuts.needsService(MonitorSettings(shortcut = "key"), DeviceKind.Other))
        // Settings carried over from a Thor: no middle button here.
        assertEquals(ShortcutSource.Off, Shortcuts.resolve(MonitorSettings(shortcut = "device"), DeviceKind.Retroid).source)
        assertFalse(Shortcuts.needsService(MonitorSettings(shortcut = "device"), DeviceKind.Retroid))
        // An unknown gesture is a double press.
        assertEquals(Gesture.Double, Shortcuts.resolve(MonitorSettings(shortcut = "key", shortcutKey = back, shortcutGesture = "wiggle"), DeviceKind.Other).gesture)
    }

    // ---- saved ----

    @Test fun theShortcutIsSavedAndReadBack() {
        assertNull(MonitorPrefs.decode("{}").shortcut)
        assertNull(MonitorPrefs.decode("""{"middle":"ayn"}""").shortcutKey)
        val s = MonitorSettings(shortcut = "key", shortcutKey = back, shortcutGesture = "double", middle = "split")
        val back2 = MonitorPrefs.decode(MonitorPrefs.encode(s))
        assertEquals(s, back2)
        assertEquals(Shortcuts.resolve(s, DeviceKind.Retroid), Shortcuts.resolve(back2, DeviceKind.Retroid))
        // Defaults aren't written, so an untouched file stays empty and follows the device.
        assertEquals("{}", MonitorPrefs.encode(MonitorSettings()))
    }

    // ---- the handhelds ----

    @Test fun knowsTheHandhelds() {
        assertEquals(DeviceKind.Thor, DeviceKind.of("AYN", "AYN Thor", aynAssistant = true))
        assertEquals(DeviceKind.Thor, DeviceKind.of("AYN", "Thor", aynAssistant = false))
        assertEquals(DeviceKind.Retroid, DeviceKind.of("Moorechip", "Retroid Pocket Duo", aynAssistant = false))
        assertEquals(DeviceKind.Retroid, DeviceKind.of("Retroid", "Retroid Pocket 5", aynAssistant = false))
        assertEquals(DeviceKind.Retroid, DeviceKind.of("unknown", "Retroid Pocket Mini", aynAssistant = false))
        assertEquals(DeviceKind.Other, DeviceKind.of("Otter", "Otter Phone", aynAssistant = false))
        assertEquals(DeviceKind.Other, DeviceKind.of(null, null, aynAssistant = false))
    }

    @Test fun theRetroidSuggestionWaitsForItsKey() {
        // Not known yet: nothing to suggest.
        assertNull(ShortcutPresets.suggestion(DeviceKind.Retroid, retroidKey = 0))
        val p = ShortcutPresets.suggestion(DeviceKind.Retroid, retroidKey = 300)!!
        assertEquals(300, p.key)
        assertEquals(Gesture.Double, p.gesture)
        assertNull(ShortcutPresets.suggestion(DeviceKind.Thor, retroidKey = 300))
        assertNull(ShortcutPresets.suggestion(DeviceKind.Other, retroidKey = 300))
        // Already in use: the suggestion goes away.
        val used = Shortcuts.resolve(MonitorSettings(shortcut = "key", shortcutKey = 300, shortcutGesture = "double"), DeviceKind.Retroid)
        assertTrue(ShortcutPresets.inUse(used, p))
        assertFalse(ShortcutPresets.inUse(used.copy(gesture = Gesture.Hold), p))
    }

    // ---- picking a button ----

    @Test fun pickingTakesTheNextKeyAndItsRelease() {
        var got = -1
        KeyCapture.start { got = it }
        assertTrue(KeyCapture.listening)
        // A release of a key pressed before (the A that opened the popup) goes on.
        assertFalse(KeyCapture.offer(96, down = false, repeat = 0))
        // Power is never picked.
        assertFalse(KeyCapture.offer(26, down = true, repeat = 0))
        assertTrue(KeyCapture.offer(select, down = true, repeat = 0))
        assertEquals(select, got)
        assertFalse(KeyCapture.listening)
        // Its release is kept, then everything goes on as usual.
        assertTrue(KeyCapture.offer(select, down = false, repeat = 0))
        assertFalse(KeyCapture.offer(select, down = true, repeat = 0))
        assertFalse(KeyCapture.offer(select, down = false, repeat = 0))
    }

    @Test fun keyNames() {
        assertEquals("Select", KeyNames.printed(109))
        assertEquals("L3", KeyNames.printed(106))
        assertEquals("14", KeyNames.printed(201))
        assertNull(KeyNames.printed(4))
        assertEquals("F12", KeyNames.raw("KEYCODE_F12", 142))
        assertEquals("312", KeyNames.raw("312", 312))
        assertEquals("312", KeyNames.raw(null, 312))
    }
}
