package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Finding a game's processes to pause in sleep (SleepFreeze.kt). */
class SleepFreezeTest {
    private val ps = """
          PID NAME
         2214 system_server
         8123 org.azahar_emu.azahar
         8190 org.azahar_emu.azahar:helper
         9001 org.azahar_emu.azahar.other
         9100 dev.eden.eden_emulator
    """.trimIndent()

    @Test fun findsThePackageAndItsSubProcessesOnly() {
        assertEquals(listOf(8123, 8190), SleepFreeze.pidsOf(ps, "org.azahar_emu.azahar"))
        assertEquals(listOf(9100), SleepFreeze.pidsOf(ps, "dev.eden.eden_emulator"))
        assertEquals(emptyList<Int>(), SleepFreeze.pidsOf(null, "x"))
    }

    /** Only those the helper names are forgotten; one that went on says nothing of the others. */
    @Test fun wentOn() {
        val pids = listOf(41, 42, 43)
        assertEquals(listOf(emptySet(), emptySet(), setOf(41, 43), setOf(41, 42, 43)), listOf(null, "none", "41 43 99\n", "\n").map { SleepFreeze.wentOn(it, pids) })
    }

    /** The service is there for as long as a game is open and may be paused, and a launch has a minute to show its game. */
    @Test fun keep() {
        assertEquals(true, SleepFreeze.keep(running = true, starting = false, on = false, wanted = true))
        assertNull(SleepFreeze.keep(running = true, starting = false, on = true, wanted = true))
        assertNull("still starting", SleepFreeze.keep(running = false, starting = true, on = true, wanted = true))
        assertEquals(false, SleepFreeze.keep(running = false, starting = false, on = true, wanted = true))
        assertEquals("switched off", false, SleepFreeze.keep(running = true, starting = true, on = true, wanted = false))
        assertNull(SleepFreeze.keep(running = false, starting = false, on = false, wanted = false))
    }

    private fun state(pid: Int) = java.io.File("/proc/$pid/stat").readText().substringAfterLast(')').trim().first()
    private fun until(pid: Int, paused: Boolean): Boolean { repeat(100) { if ((state(pid) == 'T') == paused) return true; Thread.sleep(50) }; return false }

    /** What the guard pauses goes on when its input ends, also after the shell that began it was killed. */
    @Test fun guard() {
        for (killed in listOf(false, true)) {
            val game = ProcessBuilder("sleep", "60").start()
            val pid = Regex("pid=(\\d+)").find(game.toString())!!.groupValues[1].toInt()
            try {
                val g = ProcessBuilder("sh", "-c", SleepFreeze.GUARD, "guard", "$pid").start()
                assertEquals("on", g.inputStream.bufferedReader().readLine())
                org.junit.Assert.assertTrue("paused", until(pid, true))
                if (killed) g.destroyForcibly().waitFor()
                g.outputStream.close()
                org.junit.Assert.assertTrue("goes on, killed: $killed", until(pid, false))
            } finally { game.destroyForcibly() }
        }
    }

    /** They stay on the list unless they are seen to be gone. */
    @Test fun gone() {
        val ps = "  PID NAME\n    1 init\n 4100 org.azahar_emu.azahar\n"
        assertEquals(listOf(4100), SleepFreeze.still(ps, listOf(4100, 4200)))
        assertEquals(emptyList<Int>(), SleepFreeze.still(ps, listOf(4200)))
        assertNull(SleepFreeze.still(null, listOf(4200)))
        assertNull("only its own processes to be seen", SleepFreeze.still("  PID NAME\n 4100 sh\n", listOf(4200)))
    }
}
