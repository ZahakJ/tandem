package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The memory card or save file an emulator makes for itself on a new or reset device holds nothing. It must never
 * take the place of a real save, on the PC or on another device, and a real one is never replaced by it unasked.
 * Told for a save file of one game (filled with one byte) and for a shared card (formatted, with no block in use).
 */
class SaveBlankTest {
    /** A made-up card image: the header, fifteen directory frames, and whatever the blocks hold. */
    private fun card(used: Int, fill: Int = 0): ByteArray = ByteArray(Ps1Card.SIZE).also { c ->
        c[0] = 'M'.code.toByte(); c[1] = 'C'.code.toByte(); c[127] = 0x0E
        for (i in 1..15) c[i * 128] = (if (i <= used) 0x51 else 0xA0).toByte()
        for (i in 0 until used * 64) c[8192 + i] = (fill + i).toByte()
    }
    private fun file(fill: Int) = ByteArray(8192) { fill.toByte() }
    private fun played(tag: Int) = ByteArray(8192) { (it * 7 + tag).toByte() }

    private val cards = Blanks(mapOf("test.plain" to { _, b -> Ps1Card.blank(b) }))

    /** Every case twice: [blank] and [real] make the two saves, as a game's own file or as a shared card. */
    private fun both(test: (w: World, a: World.Dev, b: World.Dev, blank: () -> ByteArray, real: (Int) -> ByteArray) -> Unit) {
        for (fill in listOf(0x00, 0xFF)) World().let { w -> test(w, w.device("Thor"), w.device("Deck"), { file(fill) }, ::played) }
        World().let { w ->
            val a = w.device("Thor").also { it.blanks = cards }; val b = w.device("Deck").also { it.blanks = cards }
            test(w, a, b, { card(0) }, { tag -> card(2, tag) })
        }
    }

    @Test fun whatIsBlankAndWhatIsNot() {
        assertTrue(Ps1Card.blank(card(0)))
        assertFalse(Ps1Card.blank(card(1)))
        assertFalse("not a card at all", Ps1Card.blank(ByteArray(Ps1Card.SIZE)))
        assertFalse(Ps1Card.blank(card(0).copyOf(1000)))
        val w = World(); val a = w.device("Thor")
        fun blank(d: World.Dev) = d.blanks.blank(d.calmGame.read()!!)
        a.write(file(0)); assertTrue(blank(a))
        a.write(file(0xFF)); assertTrue(blank(a))
        a.write(file(0).also { it[4000] = 1 }); assertFalse("one byte of progress is a save", blank(a))
        a.write(card(0)); assertFalse("a formatted card is not known to be blank unless its kind says how", blank(a))
        a.blanks = cards; assertTrue(blank(a))
        a.write(card(1)); assertFalse(blank(a))
    }

    @Test fun aNewDevicesBlankSaveNeverReplacesTheRealOneOnThePc() = both { w, a, b, blank, real ->
        val s1 = a.write(real(1)); assertEquals(Outcome.Uploaded(s1), a.sync())
        // The other device is new: its emulator has made a blank save before Tandem ever synced.
        val nothing = b.write(blank())
        assertEquals("the PC's save comes in, unasked: there is nothing here to lose", Outcome.Downloaded(s1, nothing), b.sync())
        assertEquals(s1, b.live())
        assertTrue("and what was here is kept all the same", nothing in b.backups())
        assertFalse("the blank one never reached the PC", nothing in w.onPc())
        assertEquals(Outcome.Same(s1), a.sync())
        assertEquals(s1, a.live())
    }

    @Test fun aResetDevicesBlankSaveIsNotSentAsProgress() = both { w, a, b, blank, real ->
        val s1 = a.write(real(1)); a.sync(); assertEquals(Outcome.Downloaded(s1, null), b.sync())
        // b's emulator is reset: the save it agreed on is a blank one now. Tandem still remembers the agreement.
        val nothing = b.write(blank())
        val q = b.sync()
        assertTrue("asked, not uploaded: $q", q is Outcome.Conflict)
        assertFalse(nothing in w.onPc())
        assertEquals("nothing changes for the other device meanwhile", Outcome.Same(s1), a.sync())
        // The player takes the real one back; the blank one is kept as a replaced save.
        q as Outcome.Conflict
        assertEquals(Outcome.Downloaded(s1, nothing), b.sync(Answer.KeepOther(q.id, q.others[0].claim!!)))
        assertEquals(s1, b.live()); assertEquals(s1, a.live())
        assertEquals(Outcome.Same(s1), a.sync())
    }

    @Test fun aWipedDeviceWithABlankSaveTakesThePcsSave() = both { w, a, b, blank, real ->
        val s1 = a.write(real(1)); a.sync(); b.sync()
        // Everything of Tandem's and the emulator's is gone from b, and the emulator has made a blank save again.
        b.disk.drive.keys.filter { it.startsWith("tandem/") }.forEach { b.disk.drive.remove(it) }
        b.id = "e0000001"
        val nothing = b.write(blank())
        assertEquals(Outcome.Downloaded(s1, nothing), b.sync())
        assertEquals(s1, b.live()); assertFalse(nothing in w.onPc())
    }

    @Test fun aBlankSaveOnThePcNeverReplacesARealOneUnasked() = both { w, a, b, blank, real ->
        val s1 = a.write(real(1)); a.sync(); b.sync()
        // The player really did choose the blank one on a: it is the PC's current save now.
        val nothing = a.write(blank())
        val q = a.sync() as Outcome.Conflict
        assertEquals(Outcome.Uploaded(nothing), a.sync(Answer.KeepMine(q.id)))
        // b still has the real save, unchanged since it was agreed on. By the ordinary rule it would simply download.
        val asked = b.sync()
        assertTrue("asked first: $asked", asked is Outcome.Conflict)
        assertEquals(s1, b.live())
        asked as Outcome.Conflict
        assertEquals(Outcome.Uploaded(s1), b.sync(Answer.KeepMine(asked.id)))
        assertTrue("both are kept on the PC", w.onPc().containsAll(listOf(s1, nothing)))
    }

    @Test fun aBlankSaveIsNotKeptWhenThereIsNothingElse() = both { w, a, b, blank, real ->
        a.write(blank())
        assertEquals(Outcome.Nothing, a.sync())
        assertTrue(w.onPc().isEmpty())
        // The first real save goes up as the first save; the other device's blank one gives way to it.
        val s1 = a.write(real(1)); assertEquals(Outcome.Uploaded(s1), a.sync())
        val nothing = b.write(blank())
        assertEquals(Outcome.Downloaded(s1, nothing), b.sync())
    }

    @Test fun twoRealSavesOnANewDeviceAreStillAQuestion() = both { w, a, b, blank, real ->
        val s1 = a.write(real(1)); a.sync()
        val s2 = b.write(real(2))
        assertTrue(b.sync() is Outcome.Conflict)
        assertEquals(s2, b.live()); assertEquals(s1, a.live())
        check(blank().isNotEmpty())
    }
}
