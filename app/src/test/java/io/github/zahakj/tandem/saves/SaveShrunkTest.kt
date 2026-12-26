package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A device that remembers its agreement and whose emulator was reset has a card or a folder made anew, in a format
 * nobody here reads. It is told by how much less it holds than the save agreed on, and the player is asked before
 * it is sent. Ordinary changes to a save must never raise that question.
 */
class SaveShrunkTest {
    /** A made-up card of a larger console: mostly unused space, a little structure at the front, and [data] bytes of saves. */
    private fun card(data: Int, tag: Int): ByteArray = ByteArray(8 * 1024 * 1024) { 0xFF.toByte() }.also { c ->
        for (i in 0 until 3000) c[i] = (i * 31 + 7).toByte()
        val r = java.util.Random(tag.toLong())
        val body = ByteArray(data).also { r.nextBytes(it) }
        body.copyInto(c, 16384)
    }
    private fun bytes(n: Int, tag: Int) = ByteArray(n).also { java.util.Random(tag.toLong()).nextBytes(it) }

    private fun agreed(first: (World.Dev) -> String): Triple<World, World.Dev, World.Dev> {
        val w = World(); val a = w.device("Thor"); val b = w.device("Deck")
        val s = first(a)
        assertEquals(Outcome.Uploaded(s), a.sync()); assertEquals(Outcome.Downloaded(s, null), b.sync())
        return Triple(w, a, b)
    }

    /** The reset is asked about, the real save stays everywhere, and taking it back loses nothing. */
    private fun askedNotSent(w: World, a: World.Dev, b: World.Dev, fresh: String) {
        val real = a.live()!!
        val q = b.sync()
        assertTrue("asked, not sent: $q", q is Outcome.Conflict)
        assertFalse(fresh in w.onPc())
        assertEquals(Outcome.Same(real), a.sync())
        q as Outcome.Conflict
        assertEquals(Outcome.Downloaded(real, fresh), b.sync(Answer.KeepOther(q.id, q.others[0].claim!!)))
        assertEquals(real, b.live()); assertTrue("the one given up is kept too", fresh in b.backups() && fresh in w.onPc())
        assertEquals(Outcome.Same(real), a.sync())
    }

    @Test fun aLargeCardMadeAnewIsAskedAbout() {
        val (w, a, b) = agreed { it.write(card(300_000, 1)) }
        askedNotSent(w, a, b, b.write(card(0, 2)))
    }

    @Test fun aFolderSaveMadeAnewIsAskedAbout() {
        val (w, a, b) = agreed { it.folder(12, 4000) }
        askedNotSent(w, a, b, b.folder(2, 300))
    }

    @Test fun mostFilesGoneIsAskedAboutEvenWhenWhatIsLeftIsLarge() {
        val (w, a, b) = agreed { it.folder(9, 2000) }
        askedNotSent(w, a, b, b.folder(2, 9000))
    }

    @Test fun askedWronglyNothingIsLost() {
        // The player really did start over: they say so once, and the old save is still kept on both sides.
        val (w, a, b) = agreed { it.folder(12, 4000) }
        val real = a.live()!!
        val fresh = b.folder(1, 500)
        val q = b.sync() as Outcome.Conflict
        assertEquals(Outcome.Uploaded(fresh), b.sync(Answer.KeepMine(q.id)))
        assertTrue(real in w.onPc())
        assertEquals(Outcome.Downloaded(fresh, real), a.sync())
        assertTrue(real in a.backups())
        // From here the small save is the agreed one, and playing on from it is ordinary again.
        val next = b.folder(2, 600)
        assertEquals(Outcome.Uploaded(next), b.sync())
    }

    @Test fun ordinaryChangesStaySilent() {
        fun silent(what: String, first: (World.Dev) -> String, then: (World.Dev) -> String) {
            val (_, a, b) = agreed(first)
            val s = then(b)
            assertEquals(what, Outcome.Uploaded(s), b.sync())
            assertEquals(what, s, a.sync().let { a.live() })
        }
        silent("playing on", { it.write(bytes(8192, 1)) }, { it.write(bytes(8192, 2)) })
        silent("a card gains a save", { it.write(card(60_000, 1)) }, { it.write(card(130_000, 2)) })
        silent("one of three saves on a card is deleted", { it.write(card(300_000, 1)) }, { it.write(card(200_000, 1)) })
        silent("half the card is cleared", { it.write(card(300_000, 1)) }, { it.write(card(150_000, 3)) })
        silent("one slot of five is deleted", { it.folder(5, 3000) }, { it.folder(4, 3000) })
        silent("two slots of five are deleted", { it.folder(5, 3000) }, { it.folder(3, 3000) })
        silent("the game packs its save smaller", { it.write(bytes(100_000, 1)) }, { it.write(bytes(40_000, 2)) })
        silent("the game writes one file where there were two", { it.folder(2, 5000) }, { it.folder(1, 9000) })
        silent("a tiny save changes", { it.write(bytes(64, 1)) }, { it.write(bytes(10, 2)) })
        silent("a save grows", { it.folder(1, 500) }, { it.folder(12, 4000) })
    }

    @Test fun whatASaveHoldsIsCounted() {
        val w = World(); val a = w.device("Thor")
        a.write(card(1000, 1))
        val h = Holds.of(a.calmGame.read()!!)
        assertEquals(1, h.files)
        assertTrue("about the structure and the save, not the eight megabytes: ${h.solid}", h.solid in 3500L..4100L)
        assertTrue(Holds(12, 48_000).mostlyGoneIn(Holds(2, 600)))
        assertFalse(Holds(12, 48_000).mostlyGoneIn(Holds(8, 30_000)))
        assertFalse("too little to compare with", Holds(1, 100).mostlyGoneIn(Holds(1, 3)))
    }
}
