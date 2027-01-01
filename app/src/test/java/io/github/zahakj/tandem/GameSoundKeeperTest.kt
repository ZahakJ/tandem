package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A game is never forgotten turned down: the note is there first and goes last. */
class GameSoundKeeperTest {
    @get:Rule val dir = TemporaryFolder()
    private val note by lazy { File(dir.root, "game-sound") }
    private val low = HashMap<String, Float>()
    private var answers = true
    private fun keeper() = GameSoundKeeper(note) { g, l -> if (l < 1f) assertEquals(g, note.readText()); if (!answers) false else { if (l < 1f) low[g] = l else low.remove(g); true } }

    @Test fun afterAKillTheNextStartGivesItBack() {
        assertTrue(keeper().put("a.game", 0f)); assertEquals(mapOf("a.game" to 0f), low)
        assertTrue(keeper().give()); assertTrue(low.isEmpty()); assertFalse(note.exists())
    }

    @Test fun withoutTheHelperTheNoteStays() {
        keeper().put("a.game", 0.5f); answers = false
        assertFalse(keeper().give()); assertFalse(keeper().put("a.game", 1f)); assertFalse(keeper().put("b.game", 0f)); assertEquals("a.game", keeper().noted())
        answers = true
        assertTrue(keeper().give()); assertNull(keeper().noted()); assertTrue(low.isEmpty())
    }

    @Test fun oneAtATime() { val k = keeper(); k.put("a.game", 0f); k.put("b.game", 0.2f); assertEquals(mapOf("b.game" to 0.2f), low); k.put("b.game", 1f); assertTrue(low.isEmpty()); assertNull(k.noted()) }

    @Test fun noNoteNoLevel() {
        val nowhere = GameSoundKeeper(File(dir.root, "no/such/note")) { g, l -> if (l < 1f) low[g] = l; true }
        assertFalse(nowhere.put("a.game", 0f)); assertTrue(low.isEmpty())
    }
}
