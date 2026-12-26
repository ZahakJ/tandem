package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Whether a program Shizuku started still runs ([Shell.alive]), and what waits on that. */
class ProcessEndsTest {
    private fun sh(line: String) = ShizukuLike(ProcessBuilder("sh", "-c", line).start())

    @Test(timeout = 30_000) fun runsAndEnds() {
        val p = sh("read x")
        assertThrows("the reason for all this", IllegalArgumentException::class.java) { p.isAlive }
        assertTrue(Shell.alive(p)); assertFalse(Shell.ends(p, 50))
        p.outputStream.close()
        assertTrue(Shell.ends(p, 5_000)); assertFalse(Shell.alive(p))
        // Shizuku itself gone: nothing runs that Tandem could still talk to.
        assertFalse(Shell.alive(object : Process() {
            override fun getOutputStream() = p.outputStream
            override fun getInputStream() = p.inputStream
            override fun getErrorStream() = p.errorStream
            override fun waitFor() = 0
            override fun exitValue(): Int = throw RuntimeException(java.io.IOException())
            override fun destroy() {}
        }))
    }

    /** A linked pad: the helper has its time to put the buttons back before it is ended. */
    @Test(timeout = 30_000) fun theHelperPutsTheButtonsBackFirst() {
        val said = File.createTempFile("padlink", "")
        try {
            val p = sh("c=\$(head -c 1); [ \"\$c\" = q ] || exit 1; sleep 0.2; echo back > '${said.path}'")
            assertTrue(letGoOfPad(p, 5_000))
            assertEquals("back", said.readText().trim()); assertFalse("not cut short", p.destroyed)
            // One that hangs is ended all the same.
            val stuck = sh("exec sleep 100"); assertFalse(letGoOfPad(stuck, 100))
            assertTrue(stuck.destroyed); assertTrue(stuck.p.waitFor(5, TimeUnit.SECONDS))
        } finally { said.delete() }
    }
}
