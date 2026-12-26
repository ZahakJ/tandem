package io.github.zahakj.tandem.saves

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How long a game waits for the PC, over a clock that only moves when told. */
class SavePatienceTest {
    private var t = 0L
    private val now = { t }

    /** Every call takes [takes], a read of the stream [reads]. */
    private inner class Slow(var takes: Long, var reads: Long = 0, var fails: Boolean = false) : SaveStore {
        override fun list(dir: String): List<SaveStore.Entry> { t += takes; if (fails) throw IOException("gone"); return emptyList() }
        override fun read(path: String): InputStream { t += takes; return object : ByteArrayInputStream(ByteArray(100)) { override fun read(b: ByteArray, off: Int, len: Int): Int { t += reads; return super.read(b, off, len) } } }
        override fun write(path: String, data: InputStream) { t += takes }
        override fun delete(path: String) { t += takes }
    }

    @Test fun onlyThePcsOwnTimeCounts() {
        val c = PcClock(Slow(30, 5), now)
        assertEquals(-1, c.heardAt)
        c.list(""); assertEquals(30, c.heardAt); assertEquals(30, c.spent())
        t += 5_000 // The save here is read meanwhile.
        assertEquals(30, c.spent()); assertEquals(0, c.quiet())
        c.read("x").use { it.readBytes() }
        assertEquals(100, c.got); assertTrue(c.spent() in 65..80)
    }

    @Test fun aFailureIsNoAnswer() {
        val c = PcClock(Slow(40, fails = true), now)
        runCatching { c.list("") }
        assertEquals(-1, c.heardAt); assertEquals(40, c.spent())
    }

    @Test fun theWaitUnderWayCounts() {
        var seen = 0L; var quiet = 0L
        lateinit var c: PcClock
        c = PcClock(object : SaveStore {
            override fun list(dir: String): List<SaveStore.Entry> { t += 700; seen = c.spent(); quiet = c.quiet(); return emptyList() }
            override fun read(path: String) = throw SaveMissing(path)
            override fun write(path: String, data: InputStream) {}
            override fun delete(path: String) {}
        }, now)
        c.list(""); assertEquals(700, seen); assertEquals(700, quiet)
        val none = PcClock(object : SaveStore by FakeStore() { override fun read(path: String) = throw SaveMissing(path) }, now)
        runCatching { none.read("x") }; assertEquals("nothing there is an answer", 0, none.heardAt)
    }

    @Test fun theCheckIsOverInASecond() {
        // Never a word: a first packet lost and sent again after a second still gets through.
        assertFalse(Patience.enough(1_100, -1, false)); assertTrue(Patience.enough(1_500, -1, false))
        // Answers, but slowly.
        assertFalse(Patience.enough(900, 200, false)); assertTrue(Patience.enough(1_000, 200, false))
        // Its first word came late: the rest still gets a moment.
        assertFalse(Patience.enough(1_200, 1_100, false)); assertTrue(Patience.enough(1_700, 1_100, false))
        // Late a moment ago.
        assertTrue(Patience.enough(300, -1, true)); assertTrue(Patience.enough(500, 100, true)); assertFalse(Patience.enough(250, 100, true))
    }

    @Test fun aLongDownloadIsAskedAboutEarly() {
        val mb = 1_000_000L
        assertFalse("not judged yet", Patience.ask(700, 400, 0, 6 * mb, 0.0))
        assertTrue("1 MB in a second, 5 to go", Patience.ask(1_300, 1_000, mb, 6 * mb, 0.0))
        assertFalse("done by then", Patience.ask(1_300, 1_000, 4 * mb, 6 * mb, 0.0))
        assertTrue("nothing at all came", Patience.ask(1_300, 1_000, 0, 6 * mb, 0.0))
        assertTrue("three seconds are over", Patience.ask(3_000, 2_700, 59 * mb / 10, 6 * mb, 0.0))
        // The last save's speed is known: asked at once, or not at all.
        assertTrue(Patience.ask(150, 10, 0, 6 * mb, 150.0)); assertFalse(Patience.ask(150, 10, 0, 6 * mb, 20_000.0))
    }

    @Test fun aLatePcIsRememberedForAWhile() {
        val p = PcPace(now)
        assertFalse(p.tired); p.late(); assertTrue(p.tired)
        t += PcPace.KEEP_MS; assertFalse(p.tired)
        p.late(); p.answered(); assertFalse(p.tired)
        p.came(2_000, 10); assertEquals("too little to tell", 0.0, p.rate, 0.0)
        p.came(1_000_000, 2_000); assertEquals(500.0, p.rate, 0.01)
        t += PcPace.KEEP_MS; assertEquals(0.0, p.rate, 0.0)
        p.late(); p.came(1_000_000, 2_000); p.forget(); assertFalse(p.tired); assertEquals(0.0, p.rate, 0.0)
    }

    @Test fun thePressThatStartedTheGameIsNoAnswer() {
        val h = SaveHold(now)
        h.answer(SaveHold.Answer.Play); assertNull(h.answer)
        t += 400; h.answer(SaveHold.Answer.Play); assertEquals(SaveHold.Answer.Play, h.answer)
        h.answer(SaveHold.Answer.Back); assertEquals("the first counts", SaveHold.Answer.Play, h.answer)
        val back = SaveHold(now); back.answer(SaveHold.Answer.Back); assertEquals(SaveHold.Answer.Back, back.answer)
    }
}
