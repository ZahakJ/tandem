package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What waits for another app or root (Within.kt) goes on without an answer. */
class WithinTest {
    @Test fun anAnswerOrItsErrorComesThrough() {
        assertEquals("ok", Within.run(5_000) { "ok" })
        assertEquals(null, Within.run<String?>(5_000) { null })
        assertThrows(IOException::class.java) { Within.run(5_000) { throw IOException("no") } }
    }

    /** As `su` does when nobody answers its question. */
    @Test(timeout = 20_000) fun aCommandThatNeverEndsIsKilled() {
        var p: Process? = null
        val from = System.nanoTime()
        assertThrows(Within.Late::class.java) {
            Within.run(300, stop = { p?.destroy() }) { p = ProcessBuilder("sleep", "60").start(); p!!.inputStream.bufferedReader().readText() }
        }
        assertTrue((System.nanoTime() - from) / 1_000_000 < 5_000)
        assertTrue("killed", p!!.waitFor(5, TimeUnit.SECONDS))
    }

    /** Not even ending it returns: the wait is over all the same. */
    @Test(timeout = 20_000) fun nothingWakesIt() {
        val never = CountDownLatch(1)
        try { assertThrows(Within.Late::class.java) { Within.run(200, stop = { never.await() }) { never.await() } } } finally { never.countDown() }
    }
}
