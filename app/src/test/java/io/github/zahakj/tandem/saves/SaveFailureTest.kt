package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * One story of two devices (uploads, downloads, both conflicts answered both ways) played again and again, each
 * time with one storage call going wrong: every call of the PC and of each device in turn, in every way a call can
 * go wrong. After the failure and at the end, every save anyone made can still be read whole somewhere, and the
 * story ends where it ends when nothing goes wrong.
 */
class SaveFailureTest {
    private class Story(val w: World = World(seed = 21)) {
        val a = w.device("Thor"); val b = w.device("Deck")
        var failures = 0

        fun check(where: String) {
            val lost = w.made - w.readable()
            assertTrue("$where: lost ${lost.size} of ${w.made.size}", lost.isEmpty())
        }

        /** Syncs until it comes to rest, answering a question the way this step of the story says. */
        fun rest(d: World.Dev, step: String, keep: String? = null) {
            var answer: Answer? = null
            for (i in 0 until 12) {
                val out = try { d.sync(answer) } catch (e: IOException) { failures++; check("$step, after ${e.message}"); answer = null; continue }
                check("$step, after $out")
                when (out) {
                    is Outcome.Conflict -> {
                        if (keep == null) fail("$step: asked where nothing should be asked: $out")
                        answer = if (keep == "mine") Answer.KeepMine(out.id) else Answer.KeepOther(out.id, out.others.first().claim!!)
                    }
                    is Outcome.Unavailable, is Outcome.Full -> { failures++; answer = null }
                    is Outcome.Same, is Outcome.Uploaded, is Outcome.Downloaded, Outcome.Nothing -> return
                    else -> fail("$step: $out")
                }
            }
            fail("$step: never came to rest")
        }

        fun play() {
            a.play(); rest(a, "first upload")
            rest(b, "first download")
            b.play(); rest(b, "upload back")
            rest(a, "download back")
            a.play(); b.play(); rest(a, "upload before a question")
            rest(b, "keep the other", keep = "other")
            rest(a, "after keep the other")
            a.play(); b.play(); rest(a, "upload before a second question")
            rest(b, "keep mine", keep = "mine")
            rest(a, "after keep mine", keep = "other")
            rest(b, "the end")
            // An earlier save is brought back on one device, from the PC; then one from this device's own replaced saves.
            val first = w.made.first()
            back(a, first, "restore from the PC")
            rest(b, "after the restore", keep = "other")
            b.play(); rest(b, "upload after the restore"); rest(a, "download after the restore", keep = "other")
            back(a, w.made.elementAt(1), "a second restore")
            rest(b, "the very end", keep = "other")
        }

        /** Restores until it is done: the save asked for is in place and both sides agree. */
        fun back(d: World.Dev, hash: String, step: String) {
            for (i in 0 until 12) {
                if (d.live() != hash) {
                    val out = try { d.history().firstOrNull { it.hash == hash }?.let { d.engine.restore(d.game, it.id) } } catch (e: IOException) { failures++; check("$step, after ${e.message}"); continue }
                    check("$step, after $out")
                    if (out == null || out is Outcome.Unavailable || out is Outcome.Full) { failures++; continue }
                }
                if (d.live() == hash) { rest(d, "$step, settling", keep = "mine"); if (d.live() == hash) return }
            }
            fail("$step: never came to rest")
        }
    }

    @Test fun everySingleCallCanFailAndNoSaveIsLost() {
        val calm = Story().also { it.play() }
        assertEquals(0, calm.failures)
        val end = calm.a.live()
        assertEquals(end, calm.b.live())
        val counts = listOf(calm.w.pc.calls, calm.a.disk.calls, calm.b.disk.calls)
        val cases = (0..2).flatMap { which -> FakeStore.Mode.values().flatMap { mode -> (1..counts[which]).map { Triple(which, mode, it) } } }
        // Every story has a world of its own, so they are played side by side.
        cases.parallelStream().forEach { (which, mode, at) ->
            val s = Story()
            val store = listOf(s.w.pc, s.a.disk, s.b.disk)[which]
            store.failAt = at; store.mode = mode
            try { s.play() } catch (e: AssertionError) { throw AssertionError("store $which, $mode at call $at (${store.log.getOrNull(at - 1)}): ${e.message}", e) }
            assertEquals("store $which, $mode at $at: both end on one save", s.a.live(), s.b.live())
            assertEquals("store $which, $mode at $at: the story ends as it does undisturbed", calm.w.made.toList().indexOf(end), s.w.made.toList().indexOf(s.a.live()))
        }
        assertTrue("played ${cases.size} times", cases.size > 1000)
    }
}
