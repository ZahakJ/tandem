package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SizeNotesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun theLastTenStayThroughARestart() {
        val file = folder.root.resolve("sizes.txt")
        assertEquals(emptyList<String>(), SizeNotes(file).read())
        repeat(13) { SizeNotes(file).add("note $it\n  second line") }
        val kept = SizeNotes(file).read()
        assertEquals(SizeNotes.KEEP, kept.size)
        assertEquals("note 3\n  second line", kept.first())
        assertEquals("note 12\n  second line", kept.last())
        SizeNotes(file).add("x".repeat(9000))
        assertEquals(SizeNotes.LONGEST, SizeNotes(file).read().last().length)
    }

    /** Two copies of the home each tell of the same thing. */
    @Test fun oneThingToldTwiceIsOneStep() {
        var now = 1000L
        val steps = SizeSteps { now }
        steps.add("rows changed"); now += 5; steps.add("rows changed"); now += 300; steps.add("rows changed"); now += 200
        assertEquals("rows changed, 0.3 s, rows changed, 0.2 s", steps.text())
    }

    @Test fun stepsSayHowLongEachWasBeforeTheNext() {
        var now = 1000L
        val steps = SizeSteps { now }
        assertEquals("", steps.text())
        steps.add("an app opens above"); now += 400
        steps.add("library covered"); now += 12_000
        assertEquals("an app opens above, 0.4 s, library covered, 12.0 s", steps.text())
        repeat(30) { steps.add("step $it") }
        val said = steps.text()
        assertEquals(SizeSteps.KEEP, Regex("step \\d+").findAll(said).count())
        assertTrue(said, said.startsWith("step 10, ") && "covered" !in said)
    }
}
