package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.AcnhSave
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The account swap on a made-up save: random bytes laid out and hashed the way AcnhSave expects, nobody's island. */
class AcnhPortableTest {
    private val regions = listOf(
        0x000110 to 0x1e339c, 0x1e34b0 to 0x3d089c, 0x5b3e60 to 0x037acc, 0x5eb930 to 0x03ce5c,
        0x6288a0 to 0x037acc, 0x660370 to 0x03ce5c, 0x69d2e0 to 0x037acc, 0x6d4db0 to 0x03ce5c,
        0x711d20 to 0x037acc, 0x7497f0 to 0x03ce5c, 0x786760 to 0x037acc, 0x7be230 to 0x03ce5c,
        0x7fb1a0 to 0x037acc, 0x832c70 to 0x03ce5c, 0x86fbe0 to 0x037acc, 0x8a76b0 to 0x03ce5c,
        0x8e4620 to 0x037acc, 0x91c0f0 to 0x03ce5c, 0x958f50 to 0x057f3c,
    )
    private val a = "000102030405060708090A0B0C0D0E0F"
    private val b = "F0E1D2C3B4A5968778695A4B3C2D1E0F"
    private val at = 0x2000

    private fun header(rev: Int = 32): ByteArray {
        val h = ByteArray(0x300).also { java.util.Random(3).nextBytes(it) }
        fun le(i: Int, v: Int) { for (k in 0 until 4) h[i + k] = (v ushr (8 * k)).toByte() }
        le(0, 0xA0002); le(4, 0xA0028); h[14] = rev.toByte(); h[15] = 0
        return h
    }

    private fun save(account: String, residents: Int = 1, rev: Int = 32): Map<String, ByteArray> {
        val plain = ByteArray(0x9B0E90).also { java.util.Random(11).nextBytes(it) }
        AcnhSave.uid(account).copyInto(plain, at)
        for ((h, n) in regions) { val m = AcnhSave.murmur3(plain, h + 4, n); for (k in 0 until 4) plain[h + k] = (m ushr (8 * k)).toByte() }
        val head = header(rev)
        val out = HashMap<String, ByteArray>()
        out["user/main.dat"] = AcnhSave.crypt(head, plain)
        out["user/mainHeader.dat"] = head
        repeat(residents) { out["user/Villager$it/personal.dat"] = ByteArray(16) { 7 } }
        return out
    }

    private fun plain(files: Map<String, ByteArray>) = AcnhSave.crypt(files.getValue("user/mainHeader.dat"), files.getValue("user/main.dat"))
    private fun count(hay: ByteArray, hex: String): Int {
        val n = AcnhSave.uid(hex); var c = 0
        outer@ for (i in 0..hay.size - n.size) { for (j in n.indices) if (hay[i + j] != n[j]) continue@outer; c++ }
        return c
    }
    private fun map(id: String) = AccountMap(mapOf("account" to id))
    private val up = AcnhPortable("switch.acnh", toPc = true)
    private val down = AcnhPortable("switch.acnh", toPc = false)

    @Test fun oneResidentGoesToThePcWithoutAnAccountAndComesBackWithTheOther() {
        val mine = save(a)
        val pc = up.convert(mine, map(a))
        assertEquals(0, count(plain(pc), a)); assertEquals(1, count(plain(pc), AcnhPortable.NEUTRAL))
        val theirs = down.convert(pc, map(b))
        assertEquals(1, count(plain(theirs), b)); assertEquals(0, count(plain(theirs), AcnhPortable.NEUTRAL)); assertEquals(0, count(plain(theirs), a))
        // Nothing but the account differs, and the hashes were made right again: it converts once more.
        assertArrayEquals(pc.getValue("user/main.dat"), up.convert(theirs, map(b)).getValue("user/main.dat"))
        assertArrayEquals(mine.getValue("user/main.dat"), down.convert(pc, map(a)).getValue("user/main.dat"))
        assertEquals(mine.keys, theirs.keys)
        assertArrayEquals(mine.getValue("user/Villager0/personal.dat"), theirs.getValue("user/Villager0/personal.dat"))
    }

    @Test fun moreThanOneResidentIsRefusedWhole() {
        for (n in listOf(0, 2, 3)) {
            val e = runCatching { up.convert(save(a, residents = n), map(a)) }.exceptionOrNull()
            assertTrue("$n residents: $e", e is SaveRefusal && e.why == Refusal.NotConvertible)
        }
    }

    @Test fun anUnknownVersionOrADamagedSaveIsRefused() {
        fun refused(files: Map<String, ByteArray>, id: String = a) = (runCatching { up.convert(files, map(id)) }.exceptionOrNull() as? SaveRefusal)?.why
        assertEquals(Refusal.NotConvertible, refused(save(a, rev = 40)))
        assertEquals(Refusal.NotConvertible, refused(save(a).let { it + ("user/main.dat" to it.getValue("user/main.dat").copyOf().also { m -> m[0x3000] = (m[0x3000] + 1).toByte() }) }))
        assertEquals(Refusal.NotConvertible, refused(save(a) - "user/mainHeader.dat"))
        assertEquals("another account's save", Refusal.NotConvertible, refused(save(a), b))
        assertEquals(Refusal.NoAccount, (runCatching { up.convert(save(a), AccountMap()) }.exceptionOrNull() as SaveRefusal).why)
        assertEquals("the neutral id is never put into a save that has it", Refusal.NotConvertible, refused(up.convert(save(a), map(a)), a))
    }

    @Test fun twoDevicesWithDifferentAccountsShareOneIsland() {
        val w = World(); val x = w.device("Thor"); val y = w.device("Deck")
        val accounts = mapOf(x to a.lowercase(), y to b.lowercase())
        fun game(d: World.Dev) = GameSave("island", "switch.acnh", listOf(SavePart("user", "emu/${accounts[d]}/island", true)), "tandem/saves/island", AcnhPortable.PORTABLE, map(accounts.getValue(d)))
        fun engine(d: World.Dev) = SaveEngine(w.pc, d.disk, Device(d.id, d.name), w.marker, Converters(listOf(up, down)), { Hashes.sha("${d.id} ${w.rng.nextLong()}").take(16) })
        for ((p, bytes) in save(a)) x.disk.put("emu/${accounts[x]}/island/${p.removePrefix("user/")}", bytes)
        assertTrue(engine(x).sync(game(x)) is Outcome.Uploaded)
        assertTrue(engine(y).sync(game(y)) is Outcome.Downloaded)
        val got = y.disk.drive.filterKeys { it.startsWith("emu/") }.mapKeys { "user/" + it.key.substringAfter("/island/") }
        assertEquals(1, count(plain(got), b)); assertEquals(0, count(plain(got), a)); assertEquals(0, count(plain(got), AcnhPortable.NEUTRAL))
        assertTrue(engine(y).sync(game(y)) is Outcome.Same); assertTrue(engine(x).sync(game(x)) is Outcome.Same)
        assertFalse("neither account is on the PC in the clear path names", w.pc.drive.keys.any { a.lowercase() in it || b.lowercase() in it })
        // A second resident moves in: the island no longer travels, but it is still kept on the PC for this device.
        x.disk.put("emu/${accounts[x]}/island/Villager1/personal.dat", ByteArray(16) { 9 })
        assertEquals(Outcome.KeptForThisDevice(Refusal.NotConvertible, true), engine(x).sync(game(x)))
        assertTrue(w.pc.drive.keys.any { it.startsWith("island/only-${x.id}/claims/") })
        assertTrue(engine(y).sync(game(y)) is Outcome.Same)
    }
}
