package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** One press of a direction is one tick at most, and a highlight that moves by itself is silent (Feel.kt's StepGate). */
class StepGateTest {
    @Test fun aPageThatClosesIsSilentHoweverManyRowsItPasses() {
        val g = StepGate()
        g.press(1000); assertTrue(g.spend(1010))
        g.drop()   // B
        for (i in 0 until 20) assertFalse(g.spend(1100L + i * 45))
    }

    @Test fun onePressTicksOnce() {
        val g = StepGate()
        g.press(1000)
        assertTrue(g.spend(1005))
        assertFalse(g.spend(1060))
        g.press(1100)
        assertTrue(g.spend(1180))
    }

    @Test fun aPressAtTheEndOfARowLeavesNothingForB() {
        val g = StepGate()
        g.press(1000)
        g.drop()
        assertFalse(g.spend(1200))
    }

    @Test fun aPressIsNotRememberedForLong() {
        val g = StepGate()
        g.press(1000)
        assertFalse(g.spend(1700))
    }

    @Test fun theShouldersMoveTooAndNothingElseDoes() {
        for (k in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R2)) assertTrue(StepGate.moves(k))
        for (k in listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_START)) assertFalse(StepGate.moves(k))
    }

    @Test fun nothingPressedYet() = assertFalse(StepGate().spend(5))

    /** What a row does as the highlight comes to it is [Sounds.landed]: [Sounds.move] there rattles when a page closes. */
    @Test fun noRowTicksByItself() {
        val root = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
        val wrong = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            val t = f.readText()
            Regex("""onFocus(Changed|Event)?\s*(=\s*)?\{""").findAll(t).mapNotNull { m ->
                var depth = 1; var i = m.range.last + 1
                while (i < t.length && depth > 0) { if (t[i] == '{') depth++ else if (t[i] == '}') depth--; i++ }
                "${f.name}:${t.take(m.range.first).count { it == '\n' } + 1}".takeIf { "Sounds.move()" in t.substring(m.range.first, i) }
            }
        }.toList()
        assertEquals("use Sounds.landed()", emptyList<String>(), wrong)
    }

    /** Without a word of each key no row would tick at all. */
    @Test fun everyWindowTellsOfItsKeys() {
        val root = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }.resolve("io/github/zahakj/tandem")
        for (f in listOf("MainActivity.kt", "CompanionPanel.kt", "GameCompanion.kt")) assertTrue(f, "Sounds.pressed(" in root.resolve(f).readText())
    }
}
