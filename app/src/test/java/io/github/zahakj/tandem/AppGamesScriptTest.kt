package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** What app-games.sh says of its copies (AppLibraries.kt), with stand-ins for the steps only root on Android can do. */
class AppGamesScriptTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun copy(vararg words: String): List<String> {
        val bin = tmp.root.resolve("bin").apply { mkdirs() }
        for ((name, does) in listOf("chown" to "exit 0", "chcon" to "exit 0", "stat" to "echo 0:0")) File(bin, name).apply { writeText("#!/bin/sh\n$does\n"); setExecutable(true) }
        val script = listOf("src/main/assets/app-games.sh", "app/src/main/assets/app-games.sh").map(::File).first { it.isFile }
        val p = ProcessBuilder(listOf("sh", script.path, "copy") + words).apply { environment()["PATH"] = "${bin.path}:${environment()["PATH"]}" }.start()
        return p.inputStream.bufferedReader().readLines()
    }

    @Test fun copiesSayHowTheyWent() {
        val d = tmp.newFolder("to"); val a = tmp.newFile("a").apply { writeText("one") }.path
        assertEquals(listOf("ok"), copy(d.path, d.path, a, "x", "${tmp.root}/none", "y"))
        assertEquals("one", File(d, "x").readText()); assertFalse(File(d, "y").exists())
        // One that can't be written: named, the others there, and never "ok".
        assertEquals(listOf("failed no/such", "failed"), copy(d.path, d.path, a, "no/such", a, "z"))
        assertTrue(File(d, "z").isFile)
        assertFalse("ok" in copy("${tmp.root}/nowhere", d.path, a, "x"))
    }
}
