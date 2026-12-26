package io.github.zahakj.tandem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Telling the picture counters among the shell's processes, so that only one runs (ShellTool.kt). */
class ShellToolTest {
    @Test fun counters() {
        val name = ShellTool::class.java.name
        assertTrue(ShellTool.isCounter("app_process\u0000/\u0000$name\u0000content\u00004630946\u0000600\u0000"))
        assertFalse("another of its calls", ShellTool.isCounter("app_process\u0000/\u0000$name\u0000focus\u000012\u0000"))
        assertFalse("the shell that starts one", ShellTool.isCounter("sh\u0000-c\u0000exec env CLASSPATH='x' app_process / $name content 1 600\u0000"))
        assertFalse(ShellTool.isCounter(""))
    }
}
