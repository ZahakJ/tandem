package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Three devices and a PC doing things in a made-up order from a fixed seed: playing, syncing, answering or not,
 * going offline for long, having Tandem's data wiped, with storage calls failing, the PC's drive vanishing, coming
 * back empty, coming back as an older copy of itself, losing power in the middle of a write, and listing one change
 * late. After every step, every distinct save any player made can still be read whole somewhere, unless it was
 * pruned past the limit after a later one replaced it, or the only copies of it were destroyed from outside (a wipe,
 * an older copy of the drive put back, the player deleting it).
 */
class SaveRandomTest {
    /** [often]: a device syncs right after most of its plays, so most saves made reach the PC and are held to account. */
    private fun run(seed: Long, steps: Int, often: Boolean = false): Pair<String, Int> {
        val keep = 4
        val w = World(keep, seed)
        val r = java.util.Random(seed * 31 + 1)
        val devs = listOf(w.device("Thor"), w.device("Deck"), w.device("Phone"))
        val offline = IntArray(3)
        val excused = HashSet<String>()
        /** Saves seen whole on the PC at some time: those may be pruned once enough newer ones are kept. */
        val everOnPc = HashSet<String>()
        val copies = ArrayList<Map<String, ByteArray>>()
        var pcBack = 0
        var asked = 0; var moved = 0; var failed = 0
        val trail = ArrayDeque<String>()
        /** Saves that were ever kept somewhere other than in play: from then on the engine answers for them. */
        val held = HashSet<String>()
        /** Saves an emulator made anew after a reset: almost nothing in them. Never sent unasked where more was agreed on. */
        val fresh = HashSet<String>()
        var resets = 0

        fun invariant(what: String) {
            val readable = w.readable()
            val view = RemoteSaves(w.pc.calm(), "game-one/shared", "00000000") { "x" }.view()
            val heads = view.heads.map { it.hash }.toSet()
            val pruned = { h: String -> h in everOnPc && h !in heads && view.claims.size >= keep }
            val lost = w.made.filter { it !in readable && it !in excused && !pruned(it) }
            everOnPc += w.onPc()
            held += w.onPc(); for (d in devs) held += d.backups()
            if (lost.isNotEmpty()) {
                fun short(h: String?) = h?.takeLast(8) ?: "none"
                val where = devs.joinToString("\n") { d -> "${d.name}: has ${short(runCatching { d.live() }.getOrNull())}, replaced ${d.backups().map(::short)}" }
                throw AssertionError("seed $seed, after $what: can't be read anywhere: ${lost.map(::short)}\n$where\nPC: ${w.onPc().map(::short)}, current ${heads.map(::short)}, ${view.claims.size} claims\n" + trail.joinToString("\n"))
            }
        }
        /** What only outside force destroyed is not the engine's to answer for. */
        fun excuseWhatIsGone() { val readable = w.readable(); excused += w.made.filter { it !in readable } }

        fun syncs(i: Int, d: World.Dev): String {
            val store = if (r.nextBoolean()) w.pc else d.disk
            if (r.nextInt(4) == 0) { store.failAt = store.calls + 1 + r.nextInt(40); store.mode = FakeStore.Mode.values()[r.nextInt(FakeStore.Mode.values().size)] }
            // Power lost in the middle of a write: the write is cut and the PC is away for a while.
            val power = r.nextInt(25) == 0
            if (power) { w.pc.failAt = w.pc.calls + 1 + r.nextInt(30); w.pc.mode = FakeStore.Mode.Cut; val at = w.pc.failAt; w.pc.during = { n -> if (n > at) w.pc.gone = true }; pcBack = 2 + r.nextInt(4) }
            val before = d.disk.bytes("tandem/saves/game-one/memory")?.let { String(it) }?.lines()?.firstOrNull { it.startsWith("agreed shared ") }?.split(' ')
            val agreedOnMore = before != null && before.size == 7 && (before[6].toLongOrNull() ?: 0) >= Holds.LEAST
            val had = d.live()
            var out: Any = try { d.sync() } catch (e: IOException) { failed++; "threw ${e.message}" }
            if (out is Outcome.Uploaded && had in fresh && agreedOnMore) throw AssertionError("seed $seed: a save made anew was sent unasked\n" + trail.joinToString("\n"))
            if (out is Outcome.Conflict && had in fresh && agreedOnMore) resets++
            invariant("$i syncs: $out")
            if (out is Outcome.Conflict && r.nextInt(if (often) 8 else 3) > 0) {
                asked++
                val answer = if (out.mine != null && (out.others.isEmpty() || r.nextBoolean())) Answer.KeepMine(out.id) else out.others.filter { it.readable }.randomOrNull(kotlin.random.Random(r.nextLong()))?.let { s -> Answer.KeepOther((out as Outcome.Conflict).id, s.claim!!) }
                if (answer != null) out = try { d.sync(answer) } catch (e: IOException) { failed++; "threw ${e.message}" }
            } else if (out is Outcome.HistoryMissing && r.nextBoolean()) {
                out = try { d.sync(Answer.PublishAgain(out.id)) } catch (e: IOException) { failed++; "threw ${e.message}" }
            }
            if (out is Outcome.Downloaded || out is Outcome.Uploaded) moved++
            if (out is Outcome.Unavailable || out is Outcome.Full) failed++
            w.pc.during = null
            return "$i syncs: $out"
        }

        for (step in 1..steps) {
            if (pcBack > 0 && --pcBack == 0) { w.pc.gone = false; w.pc.blank = false }
            w.pc.stale = r.nextInt(12) == 0
            val i = r.nextInt(3); val d = devs[i]
            val roll = r.nextInt(100)
            val what: String
            when {
                // Playing on writes over the save as it was: if that was never copied anywhere, it ends here by the player's hand.
                // Before a game starts, a swap stopped part way is finished; the game doesn't start on a half-moved save.
                roll < 30 -> {
                    val ready = try { d.disk.failAt = -1; d.engine.recover(d.game); true } catch (e: IOException) { false }
                    if (ready) {
                        val made = d.play(); excuseWhatIsGone()
                        val then = if (often && offline[i] == 0 && r.nextInt(6) > 0) "; " + syncs(i, d) else ""
                        what = "$i plays ${made.takeLast(8)}$then"
                    } else what = "$i can't start the game yet"
                }
                roll < 78 -> {
                    if (offline[i] > 0) { offline[i]--; what = "$i is offline" } else what = syncs(i, d)
                }
                roll < 82 -> { offline[i] = 5 + r.nextInt(40); what = "$i goes offline for ${offline[i]}" }
                roll < 85 -> {
                    // Tandem's data is wiped: a new device id, nothing remembered, no replaced saves; the game's save stays.
                    d.disk.drive.keys.filter { it.startsWith("tandem/") }.forEach { d.disk.drive.remove(it) }
                    d.id = "%08x".format(0xe0000000L + step)
                    excuseWhatIsGone(); what = "$i is wiped"
                }
                roll < 86 -> { d.disk.drive.keys.filter { it.startsWith("emu/") }.forEach { d.disk.drive.remove(it) }; excuseWhatIsGone(); what = "$i's save is deleted by the player" }
                roll < 87 -> {
                    // The emulator is reset and makes its save anew: a little structure and nothing else. Tandem's memory stays.
                    val made = d.write(ByteArray(400).also { b -> for (k in 0 until 6) b[k] = (1 + r.nextInt(200)).toByte() })
                    fresh += made; excuseWhatIsGone(); what = "$i's emulator is reset: ${made.takeLast(8)}"
                }
                roll < 90 -> { w.pc.gone = true; pcBack = 1 + r.nextInt(6); what = "the PC vanishes" }
                roll < 93 -> { w.pc.blank = true; pcBack = 1 + r.nextInt(6); what = "the PC's drive is unplugged, its folder answers empty" }
                roll < 96 -> { copies += w.pc.copy(); what = "the PC's drive is copied" }
                else -> {
                    if (copies.isNotEmpty()) { w.pc.restore(copies[r.nextInt(copies.size)]); excuseWhatIsGone(); what = "an older copy of the PC's drive is put back" } else what = "nothing"
                }
            }
            trail.addLast("$step: $what"); if (trail.size > 120) trail.removeFirst()
            invariant(what)
        }

        // Everything comes back and every question is answered: all three end on one save.
        w.pc.gone = false; w.pc.blank = false; w.pc.stale = false; w.pc.failAt = -1
        for (round in 0 until 12) for (d in devs) {
            d.disk.failAt = -1
            var out = d.sync()
            if (out is Outcome.Conflict) out = d.sync(if (out.mine != null) Answer.KeepMine(out.id) else Answer.KeepOther(out.id, out.others.first { it.readable }.claim!!))
            if (out is Outcome.HistoryMissing) d.sync(Answer.PublishAgain(out.id))
            invariant("settling")
        }
        assertEquals("seed $seed: all devices end on one save", 1, devs.map { it.live() }.toSet().size)
        assertTrue("seed $seed: questions were asked ($asked), saves moved ($moved), calls failed ($failed)", asked > 5 && moved > 15 && failed > 10)
        return "seed $seed: asked $asked, moved $moved, failed $failed, made ${w.made.size}, answered for ${held.size}, resets asked about $resets" to held.size
    }

    /** Every life has a world of its own, so they are lived side by side; the answers come back in order. */
    private fun lives(seeds: List<Long>, live: (Long) -> Pair<String, Int>): List<Pair<String, Int>> =
        seeds.parallelStream().map(live).toList()

    @Test fun aLongMadeUpLifeLosesNoSave() {
        // What each life held is printed, so a run in which almost nothing happened shows.
        val seeds = System.getProperty("tandem.saves.seeds")?.split(",")?.map { it.trim().toLong() } ?: (1L..24L).toList()
        var checked = 0
        for ((said, n) in lives(seeds) { run(it, 1500) }) { println(said); checked += n }
        println("saves answered for in all: $checked")
    }

    @Test fun aLifeOfSyncingAfterMostPlaysLosesNoSave() {
        // The same life, but a device syncs right after most plays: most saves made reach the PC and must stay readable.
        val seeds = System.getProperty("tandem.saves.seeds")?.split(",")?.map { it.trim().toLong() } ?: (1L..24L).toList()
        var checked = 0
        for ((said, n) in lives(seeds) { run(it, 3000, often = true) }) { println("often, $said"); checked += n }
        println("often, saves answered for in all: $checked")
        assertTrue("most saves made must count: $checked", checked > 100L * seeds.size)
    }
}
