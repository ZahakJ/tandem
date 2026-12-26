package io.github.zahakj.tandem.saves

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Another save put in a save's place, with Tandem killed at every single step of it. */
class SaveSwapTest {
    private val old = ByteArray(8192) { (it * 7).toByte() }
    private val new = ByteArray(8192) { (it * 13 + 1).toByte() }
    private val clock = ByteArray(16) { it.toByte() }

    private class Mem(val snap: Snapshot, val bytes: Map<String, ByteArray>) { val content = Content(snap, 0) { f -> bytes.getValue(f.path).inputStream() } }
    private fun save(vararg files: Pair<String, ByteArray>) =
        Mem(Snapshot("test.plain", files.map { (p, b) -> SaveFile(p, b.size.toLong(), Hashes.of(b.inputStream()).first) }), files.toMap())

    private fun local(s: LocalStore, parts: List<SavePart>, tag: String): LocalSave {
        var n = 0
        return LocalSave(s, GameSave("game-one", "test.plain", parts, "tandem/saves/game-one")) { Hashes.sha("$tag ${n++}").take(16) }
    }

    /** Kills it after each call of the store in turn, in each way that call can end, and gives what is left to [look]. */
    private fun killed(parts: List<SavePart>, start: Map<String, ByteArray>, to: Mem, look: (FakeStore, String) -> Unit) {
        fun fresh() = FakeStore().also { s -> start.forEach { (p, b) -> s.put(p, b) } }
        fun go(s: FakeStore) = local(s, parts, "a").let { it.install(to.content, it.read()?.snapshot?.hash) }
        val calm = fresh(); assertTrue(go(calm)); val calls = calm.calls
        assertTrue("$calls", calls > 10)
        for (mode in listOf(FakeStore.Mode.Before, FakeStore.Mode.After, FakeStore.Mode.Cut)) for (at in 1..calls) {
            val s = fresh(); s.mode = mode; s.failAt = at; s.deadAfter = at
            try { go(s) } catch (e: IOException) { }
            look(s, "$mode at $at (${s.log.getOrNull(at - 1)})")
        }
    }

    private val one = listOf(SavePart("battery", "ROMs/nds/game.sav", false))

    @Test fun oneFileIsAlwaysThereWhole() = killed(one, mapOf("ROMs/nds/game.sav" to old), save("battery" to new)) { s, where ->
        val there = s.bytes("ROMs/nds/game.sav")
        assertTrue("$where: ${there?.size}", there != null && (there.contentEquals(old) || there.contentEquals(new)))
        if (there.contentEquals(new)) assertTrue("$where: the old one is kept", local(s.calm(), one, "b").backups().isNotEmpty())
        // Tandem starts again.
        val c = s.calm()
        val l = local(c, one, "c"); l.recover()
        val after = c.bytes("ROMs/nds/game.sav")!!
        assertTrue(where, after.contentEquals(old) || after.contentEquals(new))
        assertTrue(where, !l.swapping())
        // What was only staged takes no effect, and is no obstacle to the next try.
        if (after.contentEquals(old)) assertTrue(where, l.install(save("battery" to new).content, l.read()!!.snapshot.hash))
        assertArrayEquals(where, new, c.bytes("ROMs/nds/game.sav"))
        assertTrue(where, c.list("tandem/saves/game-one/stage").isEmpty())
        val (_, h) = l.backups().single()
        assertArrayEquals(where, old, l.backup(h)!!.let { b -> b.open(b.snapshot.files.single()).readBytes() })
    }

    @Test fun theFirstSaveOfAll() = killed(one, emptyMap(), save("battery" to new)) { s, where ->
        s.bytes("ROMs/nds/game.sav")?.let { assertArrayEquals(where, new, it) }
        val c = s.calm(); local(c, one, "c").recover()
        c.bytes("ROMs/nds/game.sav")?.let { assertArrayEquals(where, new, it) }
    }

    /** An empty file in the save's place is no save and nobody's play: the one coming in takes its place, after a kill too. */
    @Test fun anEmptyFileInItsPlace() = killed(one, mapOf("ROMs/nds/game.sav" to ByteArray(0)), save("battery" to new)) { s, where ->
        val c = s.calm(); val l = local(c, one, "c"); val half = l.swapping(); l.recover()
        val after = c.bytes("ROMs/nds/game.sav")!!
        assertTrue(where, after.contentEquals(new) || after.isEmpty() && !half)
    }

    /** Two files (a battery and its clock) are two steps: each is whole at every moment, and they match once Tandem has started. */
    @Test fun twoFiles() {
        val two = listOf(SavePart("battery", "ROMs/gbc/game.srm", false), SavePart("clock", "ROMs/gbc/game.rtc", false))
        val was = mapOf("ROMs/gbc/game.srm" to old, "ROMs/gbc/game.rtc" to clock)
        killed(two, was, save("battery" to new, "clock" to clock.reversedArray())) { s, where ->
            assertTrue(where, s.bytes("ROMs/gbc/game.srm").let { it.contentEquals(old) || it.contentEquals(new) })
            assertTrue(where, s.bytes("ROMs/gbc/game.rtc").let { it.contentEquals(clock) || it.contentEquals(clock.reversedArray()) })
            val c = s.calm(); local(c, two, "c").recover()
            assertEquals(where, c.bytes("ROMs/gbc/game.srm").contentEquals(new), c.bytes("ROMs/gbc/game.rtc").contentEquals(clock.reversedArray()))
        }
    }

    /** A folder needs two moves; the start after a kill ends them, and the old one is kept. */
    @Test fun aFolder() {
        val dir = listOf(SavePart("user", "emu/save/0100", true))
        killed(dir, mapOf("emu/save/0100/a" to old, "emu/save/0100/b" to clock), save("user/a" to new)) { s, where ->
            val c = s.calm(); val l = local(c, dir, "c"); l.recover()
            val a = c.bytes("emu/save/0100/a"); val b = c.bytes("emu/save/0100/b")
            assertTrue(where, a.contentEquals(old) && b.contentEquals(clock) || a.contentEquals(new) && b == null)
            if (a.contentEquals(new)) assertEquals(where, 1, l.backups().size)
        }
    }

    /**
     * Killed anywhere, the one file that came in still gets its time once Tandem has started. A folder whose swap is only
     * ended then keeps the time it came with: between two apps the newer time wins, and one may have been played since.
     */
    @Test fun theTimeAfterAKill() {
        val dir = listOf(SavePart("user", "emu/save/0100", true))
        for ((parts, was, name) in listOf(Triple(one, "ROMs/nds/game.sav", "battery"), Triple(dir, "emu/save/0100/a", "user/a"))) {
            var ended = 0
            killed(parts, mapOf(was to old), save(name to new)) { s, where ->
                val c = s.calm(); val l = local(c, parts, "c"); val half = l.swapping(); l.recover()
                if (!half || !c.bytes(was).contentEquals(new)) return@killed
                ended++; assertEquals(where, if (parts === one) listOf(was) else emptyList<String>(), c.touched)
            }
            assertTrue("$ended", ended > 3)
        }
    }

    /** A swap is only finished in the places it was begun in; anything else is left as it is, for the player to be told. */
    @Test fun neverSomewhereElse() {
        val dir = listOf(SavePart("save", "emu/one/0100", true)); val other = listOf(SavePart("save", "emu/two/0100", true))
        val s = FakeStore().also { it.put("emu/one/0100/a", old); it.put("emu/two/0100/a", clock) }
        s.during = { if (s.log.last().startsWith("rename emu/one/0100 ")) s.deadAfter = s.calls }
        runCatching { local(s, dir, "a").let { it.install(save("save/a" to new).content, it.read()!!.snapshot.hash) } }
        val c = s.calm(); val was = c.copy()
        assertTrue(runCatching { local(c, other, "b").recover() }.exceptionOrNull() is SaveDamaged)
        assertEquals(was.keys, c.drive.keys)
        local(c, dir, "c").recover(); assertArrayEquals(new, c.bytes("emu/one/0100/a")); assertArrayEquals(clock, c.bytes("emu/two/0100/a"))
    }

    /** What the game wrote in the very last moment stays in place, and the caller decides again. */
    @Test fun aLastMomentIsKept() {
        val s = FakeStore().also { it.put("ROMs/nds/game.sav", old) }; val late = ByteArray(8192) { 5 }
        s.during = { if (s.log.last().startsWith("write tandem/saves/game-one/journal")) s.put("ROMs/nds/game.sav", late) }
        val l = local(s, one, "a"); assertTrue(!l.install(save("battery" to new).content, l.read()!!.snapshot.hash))
        assertArrayEquals(late, s.bytes("ROMs/nds/game.sav")); assertTrue(!l.swapping())
        // The same for a folder, written to just before it is moved out.
        val dir = listOf(SavePart("user", "emu/save/0100", true))
        val f = FakeStore().also { it.put("emu/save/0100/a", old) }
        f.during = { if (f.log.last().startsWith("rename emu/save/0100 ")) f.put("emu/save/0100/a", late) }
        val g = local(f, dir, "b"); assertTrue(!g.install(save("user/a" to new).content, g.read()!!.snapshot.hash))
        assertArrayEquals(late, f.bytes("emu/save/0100/a")); assertTrue(!g.swapping())
    }

    /**
     * Tandem is killed at every step of bringing a newer save in, and the game is then played from outside Tandem. What
     * was played stays as it is, nothing is lost, and the player is asked which save to go on with.
     */
    @Test fun playedFromOutsideMeanwhile() {
        fun story(): Pair<World, World.Dev> { val w = World(); val a = w.device("Thor"); val b = w.device("Deck"); a.play(); a.sync(); b.sync(); a.play(); a.sync(); return w to b }
        val (_, calm) = story(); val from = calm.disk.calls; assertTrue(calm.sync() is Outcome.Downloaded)
        var pending = 0
        for (at in 1..calm.disk.calls - from) {
            val (w, b) = story()
            b.disk.deadAfter = b.disk.calls + at; try { b.sync() } catch (e: IOException) { }
            b.disk.deadAfter = Int.MAX_VALUE
            val half = b.calmGame.swapping()
            val played = b.play()
            val out = b.sync()
            assertEquals("at $at: what was played stays", played, b.live())
            if (half) { pending++; assertTrue("at $at: $out", out is Outcome.Conflict) }
            assertTrue("at $at", !b.calmGame.swapping() && (w.made - w.readable()).isEmpty())
        }
        assertTrue("$pending", pending > 5)
    }

    @Test fun onARealDrive() {
        val d = Files.createTempDirectory("swap").toFile()
        try {
            val p = PlainStore(); val a = File(d, "a/new").path; val b = File(d, "b/save.sav")
            p.write(a, new.inputStream()); p.swap(a, b.path); assertArrayEquals(new, b.readBytes())
            p.write(a, old.inputStream()); p.swap(a, b.path); assertArrayEquals(old, b.readBytes()); assertTrue(!File(a).exists())
            assertNull(d.walk().firstOrNull { it.isFile && it != b })
            assertTrue(runCatching { p.swap(a, b.path) }.exceptionOrNull() is SaveMissing); assertArrayEquals(old, b.readBytes())
            p.write(a, new.inputStream())
            assertTrue(runCatching { p.swap(a, File(d, "b").path) }.exceptionOrNull() is IOException); assertArrayEquals(old, b.readBytes())
        } finally { d.deleteRecursively() }
    }
}
