package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Reading what a command prints (Launcher.kt). */
class ShellOutputTest {
    /** A pipe holds 64 KB: errors nobody reads would keep the command, and whoever waits for it, for ever. */
    @Test fun manyErrorsDontHoldItUp() {
        val p = ProcessBuilder("sh", "-c", "head -c 300000 /dev/zero >&2; echo done").start()
        try { assertEquals("done", CompletableFuture.supplyAsync { Shell.printed(p) }.get(20, TimeUnit.SECONDS).trim()) } finally { p.destroy() }
    }
}
