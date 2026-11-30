package io.github.zahakj.tandem.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AynPanelTest {
    // `dumpsys window windows | grep 'Window #'`, shortened, as Android 13 prints it.
    private val closed = """
          Window #0 Window{4e1c2a1 u0 primaryScreenTopLayout}:
          Window #1 Window{9a0b5c3 u0 Tandem Monitor}:
          Window #2 Window{1f2e3d4 u0 io.github.zahakj.tandem/io.github.zahakj.tandem.CompanionActivity}:
          Window #3 Window{7c6b5a4 u0 org.yuzu.yuzu_emu/org.yuzu.yuzu_emu.activities.EmulationActivity}:
    """.trimIndent()

    private val open = """
          Window #0 Window{2b3c4d5 u0 com.odin.dualscreen.assistant}:
          Window #1 Window{9a0b5c3 u0 Tandem Monitor}:
          Window #2 Window{7c6b5a4 u0 org.yuzu.yuzu_emu/org.yuzu.yuzu_emu.activities.EmulationActivity}:
    """.trimIndent()

    @Test fun seesAynsPanelByItsUntitledWindow() {
        assertTrue(AynPanel.open(open))
        assertFalse(AynPanel.open(closed))
        assertFalse(AynPanel.open(null))
        assertFalse(AynPanel.open(""))
    }

    @Test fun anActivityOfAynsIsNotThePanel() {
        // AYN's settings activity, or a titled cover window, isn't the panel.
        assertFalse(AynPanel.open("  Window #4 Window{1 u0 com.odin.dualscreen.assistant/com.odin.dualscreen.assistant.activities.MainActivity}:"))
        assertFalse(AynPanel.open("  Window #4 Window{1 u0 com.odin.dualscreen.assistant.something}:"))
    }

    @Test fun aynHasTheButtonOnlyWhenItShould() {
        assertFalse(AynPanel.aynWanted(MiddleMode.Monitor, tandemAnswers = true))
        assertFalse(AynPanel.aynWanted(MiddleMode.Split, tandemAnswers = true))
        assertTrue(AynPanel.aynWanted(MiddleMode.Ayn, tandemAnswers = true))
        assertTrue(AynPanel.aynWanted(MiddleMode.Monitor, tandemAnswers = false))
    }

    @Test fun theRootLineTurnsOnlyThePanelServiceAndRestartsTheAssistant() {
        val off = AynPanel.script(false)
        assertTrue(off.startsWith("pm disable com.odin.dualscreen.assistant/com.odin.dualscreen.assistant.services.TccServices"))
        assertTrue("kill" in off && "pidof com.odin.dualscreen.assistant" in off)
        val on = AynPanel.script(true)
        assertTrue(on.startsWith("pm default-state com.odin.dualscreen.assistant/com.odin.dualscreen.assistant.services.TccServices"))
        assertTrue("pm enable" in on)
    }
}
