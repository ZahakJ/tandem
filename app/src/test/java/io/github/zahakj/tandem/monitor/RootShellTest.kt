package io.github.zahakj.tandem.monitor

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Root is asked for once: a refusal holds until the player turns on something that uses it. */
class RootShellTest {
    private val there = RootShell.there
    private val ask = RootShell.ask
    private var asked = 0

    private fun answers(yes: Boolean) { RootShell.ask = { asked++; yes } }

    @Before fun rooted() { RootShell.there = { true }; RootShell.askAgain(null as File?) }
    @After fun back() { RootShell.there = there; RootShell.ask = ask; RootShell.askAgain(null as File?) }

    /** One test, in order: what was granted stays granted while the process runs. */
    @Test fun oneRefusalIsEnough() {
        answers(false)
        assertFalse("nobody asked yet", RootShell.wasRefused())
        repeat(5) { assertFalse(RootShell.allowed()) }
        assertEquals("asked once", 1, asked)
        assertTrue(RootShell.wasRefused())
        assertFalse(RootShell.worthTrying())

        RootShell.askAgain(null as File?)
        assertTrue(RootShell.worthTrying())
        assertFalse(RootShell.allowed())
        assertEquals("asked again only after something was turned on", 2, asked)

        RootShell.askAgain(null as File?)
        answers(true)
        repeat(5) { assertTrue(RootShell.allowed()) }
        assertEquals("the yes is kept too", 3, asked)
        assertFalse(RootShell.wasRefused())
    }

    @Test fun nothingIsAskedWithoutSu() {
        RootShell.there = { false }
        answers(true)
        assertFalse(RootShell.allowed())
        assertEquals(0, asked)
        assertFalse("no su is no refusal", RootShell.wasRefused())
    }

    /** Whatever starts `su` itself goes through the one place that remembers. */
    @Test fun everySuAsksFirst() {
        val loose = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "RootShell.kt" }.filter { f ->
            val lines = f.readLines()
            lines.indices.any { i -> "ProcessBuilder(\"su\"" in lines[i] && (maxOf(0, i - 6)..i).none { "RootShell.allowed()" in lines[it] } }
        }.map { it.name }.toList()
        assertEquals(emptyList<String>(), loose)
    }

    @Test fun onlyTurningSomethingOnAsks() {
        val s = MonitorSettings()
        assertTrue(s.copy(fpsPill = true).turnsOnSince(s))
        assertFalse(s.copy(gpu = false).turnsOnSince(s))
        assertFalse(s.copy(home = false).turnsOnSince(s))
        assertFalse(s.copy(shortcut = ShortcutSource.Off.id).turnsOnSince(s))
        assertTrue(s.turnsOnSince(s.copy(shortcut = ShortcutSource.Off.id)))
    }
}
