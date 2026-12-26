package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saves of different kinds, and saves that can't travel: converted only by a converter, otherwise both kept. */
class SaveKindsTest {
    /** A made-up pair of kinds: the same bytes, each flipped. */
    private class Flip(override val from: String, override val to: String) : SaveConverter {
        override fun convert(files: Map<String, ByteArray>, accounts: AccountMap) = files.mapValues { (_, b) -> ByteArray(b.size) { (b[it].toInt() xor 0x55).toByte() } }
    }
    private class Picky(override val from: String, override val to: String) : SaveConverter {
        override fun convert(files: Map<String, ByteArray>, accounts: AccountMap): Map<String, ByteArray> = throw SaveRefusal(Refusal.NotConvertible, "a version it doesn't know")
    }

    @Test fun differentKindsWithoutAConverterKeepBoth() {
        val w = World(); val a = w.device("Thor"); val b = w.device("Deck")
        b.kind = "test.other"
        val sa = a.play(); a.sync()
        val sb = b.play()
        assertEquals(Outcome.KeptForThisDevice(Refusal.NoConverter, true), b.sync())
        assertEquals(sb, b.live()); assertEquals(sa, a.live())
        assertTrue("the save that can't travel is still on the PC for its own device", sb in w.onPc())
        assertTrue(w.pc.drive.keys.any { it.startsWith("game-one/only-${b.id}/claims/") })
        assertEquals("the shared saves are untouched", Outcome.Same(sa), a.sync())
        // Nothing here and a save it can't use on the PC: nothing is brought in.
        val c = w.device("Phone"); c.kind = "test.other"
        assertEquals(Outcome.KeptForThisDevice(Refusal.NoConverter, false), c.sync())
        assertEquals(null, c.live())
        // Unchanged, it isn't stored again.
        val claims = w.pc.drive.keys.count { "/claims/" in it }
        assertEquals(Outcome.KeptForThisDevice(Refusal.NoConverter, true), b.sync())
        assertEquals(claims, w.pc.drive.keys.count { "/claims/" in it })
    }

    @Test fun aConverterLetsTwoKindsShareOneSave() {
        val w = World(); val a = w.device("Thor"); val b = w.device("Deck")
        b.kind = "test.other"; b.shared = "test.plain"
        b.converters = Converters(listOf(Flip("test.other", "test.plain"), Flip("test.plain", "test.other")))
        val sa = a.play(); a.sync()
        assertTrue(b.sync() is Outcome.Downloaded)
        val mainA = a.disk.bytes("emu/save/${a.account}/0100/main.bin")!!
        val mainB = b.disk.bytes("emu/save/${b.account}/0100/main.bin")!!
        assertEquals(mainA.map { (it.toInt() xor 0x55).toByte() }, mainB.toList())
        assertEquals("nothing goes back and forth", Outcome.Same(sa), b.sync())
        assertEquals(Outcome.Same(sa), a.sync())
        b.play()
        assertTrue(b.sync() is Outcome.Uploaded)
        assertTrue(a.sync() is Outcome.Downloaded)
        assertEquals(b.disk.bytes("emu/save/${b.account}/0100/main.bin")!!.map { (it.toInt() xor 0x55).toByte() }, a.disk.bytes("emu/save/${a.account}/0100/main.bin")!!.toList())
        a.play(); b.play(); a.sync()
        assertTrue(b.sync() is Outcome.Conflict)
    }

    @Test fun aSaveTheConverterWillNotTouchIsStillKeptForItsDevice() {
        val w = World(); val a = w.device("Thor")
        a.kind = "test.bound"; a.shared = "test.plain"
        a.converters = Converters(listOf(Picky("test.bound", "test.plain")))
        val s = a.play()
        assertEquals(Outcome.KeptForThisDevice(Refusal.NotConvertible, true), a.sync())
        assertTrue(s in w.onPc())
        assertTrue(w.pc.drive.keys.none { it.startsWith("game-one/shared/") })
        val s2 = a.play()
        assertEquals(Outcome.KeptForThisDevice(Refusal.NotConvertible, true), a.sync())
        assertTrue(s in w.onPc() && s2 in w.onPc())
    }

    @Test fun aSaveTiedToAnAccountNeedsThatAccountHere() {
        val w = World(); val a = w.device("Thor"); val b = w.device("Deck")
        val s = a.play(); a.sync()
        // The other device has no account to put the save under.
        val game = GameSave("game-one", "test.plain", listOf(SavePart("user", "emu/save/none/0100", true), SavePart("device", "emu/device.sav", false)), "tandem/saves/game-one")
        assertEquals(Outcome.KeptForThisDevice(Refusal.NoAccount, false), b.engine.sync(game))
        assertTrue(b.disk.drive.keys.none { it.startsWith("emu/") })
        // And one with a part the save has nowhere for.
        val small = GameSave("game-one", "test.plain", listOf(SavePart("user", "emu/save/${b.account}/0100", true)), "tandem/saves/game-one", accounts = AccountMap(mapOf("account" to b.account)))
        assertEquals(Outcome.KeptForThisDevice(Refusal.UnknownPart, false), b.engine.sync(small))
        assertTrue(b.disk.drive.keys.none { it.startsWith("emu/") })
        assertTrue(s in w.onPc())
    }
}
