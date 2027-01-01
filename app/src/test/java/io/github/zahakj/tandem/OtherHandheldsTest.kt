package io.github.zahakj.tandem

import android.view.Display
import io.github.zahakj.tandem.data.ArtScreen
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.Gesture
import io.github.zahakj.tandem.monitor.GestureKeys
import io.github.zahakj.tandem.monitor.MiddleMode
import io.github.zahakj.tandem.monitor.MonitorSettings
import io.github.zahakj.tandem.monitor.ShortcutSource
import io.github.zahakj.tandem.monitor.Shortcuts
import io.github.zahakj.tandem.ui.ScreenArtUi
import io.github.zahakj.tandem.ui.ScreenRoles
import io.github.zahakj.tandem.ui.SettingsPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.14 away from the Thor: handhelds with no middle button (Retroid Pocket Duo, AYANEO Pocket DS, Odin), handhelds and
 * phones with one display, and a second display Android numbers something other than the Thor's 4.
 */
class OtherHandheldsTest {
    private val own = "io.github.zahakj.tandem"
    private val pocketDs = DeviceKind.of("AYANEO", "Pocket DS", aynAssistant = false)
    private val duo = DeviceKind.of("Moorechip", "Retroid Pocket Duo", aynAssistant = false)
    private val odin = DeviceKind.of("AYN", "Odin3", aynAssistant = false)

    // ---- no middle button ----

    @Test fun onlyTheThorHasAMiddleButton() {
        assertEquals(DeviceKind.Other, pocketDs)
        assertEquals(DeviceKind.Retroid, duo)
        assertEquals(DeviceKind.Other, odin)
    }

    @Test fun withoutAMiddleButtonItNeverAnswersOne() {
        // Even settings carried over from a Thor (the middle button, Tandem's panel) leave it to nothing here.
        val fromThor = MonitorSettings(shortcut = "device", middle = "monitor")
        for (kind in listOf(pocketDs, duo, odin)) {
            assertEquals(ShortcutSource.Off, Shortcuts.resolve(fromThor, kind).source)
            assertEquals(MiddleMode.Ayn, Shortcuts.middle(fromThor, kind))
            assertFalse(Shortcuts.needsService(fromThor, kind))
        }
    }

    @Test fun aPickedButtonOpensTheCompanionThere() {
        val start = 108
        val s = MonitorSettings(shortcut = "key", shortcutKey = start, shortcutGesture = "press")
        for (kind in listOf(pocketDs, duo, odin)) {
            val sc = Shortcuts.resolve(s, kind)
            assertTrue(sc.keyActive)
            assertEquals(start, sc.key)
            assertTrue(Shortcuts.needsService(s, kind))
        }
        // A press of it opens (MonitorService.shortcut: the companion on two screens, the Monitor on one).
        assertTrue(GestureKeys(Gesture.Press).down(0, 0).open)
    }

    // ---- one display ----

    @Test fun oneDisplayHasNoBottomScreen() {
        assertNull(LaunchDisplay.firstNonDefault(listOf(Display.DEFAULT_DISPLAY)) { it })
        // Nothing to guard down there.
        val f = FocusGuard.parse(focus(2, "Window{1 u0 com.discord/.Main}", top = 0))
        assertEquals(FocusGuard.Fix.None, FocusGuard.decide(f, own, bottom = null, ownsBottom = true))
    }

    @Test fun oneDisplayChoosesArtForOneScreen() {
        assertEquals(listOf(ArtScreen.Top), ScreenArtUi.screens(twoScreens = false))
        assertEquals(listOf(ArtScreen.Top, ArtScreen.Bottom), ScreenArtUi.screens(twoScreens = true))
    }

    @Test fun oneScreenIsOfferedNoRowForAnother() {
        fun rows(oneScreen: Boolean, second: Boolean, single: Boolean) =
            SettingsPlan.pages.values.flatten().flatMap { it.main }.map { it.label }.filter { SettingsPlan.offered(it, oneScreen, second, single) }.toSet()
        val all = rows(oneScreen = false, second = true, single = false)
        assertTrue(all.containsAll(SettingsPlan.twoScreens + "Single screen"))
        // The bottom screen during a game is chosen on Screens, and only with such a screen.
        assertTrue("In game" in SettingsPlan.twoScreens && "In game" in all)
        // The menu over the game, and its captures, are there without another screen (InGameMenu.kt).
        assertEquals(all - SettingsPlan.twoScreens - "Single screen" + SettingsPlan.overGame.filter { it in all }, rows(oneScreen = true, second = false, single = false))
        // A display that takes only apps: where they start is still a question.
        assertEquals(all - SettingsPlan.twoScreens + SettingsPlan.startsOn, rows(oneScreen = true, second = true, single = false))
        // Single screen mode can be turned off again.
        assertEquals(all - SettingsPlan.twoScreens, rows(oneScreen = true, second = true, single = true))
    }

    @Test fun whatIsOfferedAndWhereTheButtonsGo() {
        try {
            ScreenRoles.hasBottom = true
            assertFalse(ScreenRoles.oneScreen); assertFalse(ScreenRoles.alone)
            assertEquals(2, ScreenRoles.words(2, 1))
            // An app has the other screen: its settings stay, the buttons come here.
            ScreenRoles.bottomTaken = true
            assertFalse(ScreenRoles.oneScreen); assertTrue(ScreenRoles.alone)
            ScreenRoles.bottomTaken = false; ScreenRoles.hasBottom = false
            assertTrue(ScreenRoles.oneScreen); assertTrue(ScreenRoles.alone)
            assertEquals(1, ScreenRoles.words(2, 1))
        } finally { ScreenRoles.hasBottom = true; ScreenRoles.bottomTaken = false }
    }

    // ---- a second display that isn't 4 ----

    @Test fun theSecondDisplayIsWhicheverIsntTheDefault() {
        assertEquals(2, LaunchDisplay.firstNonDefault(listOf(Display.DEFAULT_DISPLAY, 2)) { it })
        assertEquals(1, LaunchDisplay.firstNonDefault(listOf(1, Display.DEFAULT_DISPLAY)) { it })
    }

    @Test fun theFocusGuardWorksOnDisplayTwo() {
        val stray = FocusGuard.parse(focus(2, "Window{4f1a2b u0 com.discord/com.discord.main.MainActivity}", top = 2))!!
        assertEquals(2, stray.top)
        assertEquals("com.discord", stray.byDisplay[2])
        assertEquals(FocusGuard.Fix.CoverBottom, FocusGuard.decide(stray, own, bottom = 2, ownsBottom = true))
        val home = FocusGuard.parse(focus(2, "Window{6788ae8 u0 $own/$own.SecondaryHomeActivity}", top = 2))
        assertEquals(FocusGuard.Fix.None, FocusGuard.decide(home, own, bottom = 2, ownsBottom = true))
    }

    @Test fun anEmulatorsBottomScreenIsFoundOnDisplayTwo() {
        val dump = """
              Window #3 Window{1 u0 org.azahar_emu.azahar/org.citra.citra_emu.activities.EmulationActivity}:
                mDisplayId=0 rootTaskId=40 mSession=Session{1 1:u0a1}
              Window #5 Window{2 u0 org.azahar_emu.azahar}:
                mDisplayId=2 rootTaskId=41 mSession=Session{1 1:u0a1}
                mAttrs={(0,0)(fillxfill) ty=PRESENTATION}
        """.trimIndent()
        assertTrue(CompanionPanel.gameDrawsHere(dump, "org.azahar_emu.azahar", 2))
        assertFalse(CompanionPanel.gameDrawsHere(dump, "org.azahar_emu.azahar", 4))
    }

    private fun focus(bottom: Int, bottomFocus: String, top: Int) = """
          Display: mDisplayId=$bottom (organized)
          mCurrentFocus=$bottomFocus
          Display: mDisplayId=0 (organized)
          mCurrentFocus=Window{2 u0 $own/.MainActivity}
          mTopFocusedDisplayId=$top
    """.trimIndent()
}
