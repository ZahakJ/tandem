package io.github.zahakj.tandem.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors

/** [SafeSave]: whole or not at all, again by itself, the newest wins, and the player hears only of what goes on. */
class SafeSaveTest {
    @get:Rule val tmp = TemporaryFolder()
    private val writer = Executors.newSingleThreadExecutor()
    private val waits = SafeSave.waits
    private val patience = SafeSave.patience
    private lateinit var f: File

    @Before fun file() { f = File(tmp.root, "made-up.json").apply { writeText("good") }; SafeSave.waits = listOf(20L); SafeSave.patience = 0L }
    @After fun back() { free(); SafeSave.instead(f) {}; SafeSave.waits = waits; SafeSave.patience = patience; writer.shutdown() }

    private val beside get() = File(f.path + ".tmp")
    /** Full for as long as the folder keeps the link to /dev/full. */
    private fun full() { Files.createSymbolicLink(beside.toPath(), File("/dev/full").toPath()); assumeTrue(tmp.root.setWritable(false) && !Files.isWritable(tmp.root.toPath())) }
    /** Something else holds the place the file is written at. */
    private fun busy() { File(beside, "held").mkdirs() }
    private fun free() { tmp.root.setWritable(true); if (Files.isSymbolicLink(beside.toPath())) beside.delete() else beside.deleteRecursively() }
    private fun save(t: String): Boolean = writer.submit<Boolean> { SafeSave.text(f, writer) { t } }.get()
    private fun until(what: String, ok: () -> Boolean) { val end = System.nanoTime() + 5_000_000_000; while (!ok()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(5) } }

    @Test fun aFullStorageIsSaidAndGoneOnceSaved() {
        full()
        assertFalse(save("new"))
        assertEquals("good", f.readText())
        assertEquals(SafeSave.Trouble.Full, SafeSave.trouble)
        Thread.sleep(100)
        assertEquals("still the good one", "good", f.readText())
        free()
        until("saved") { f.readText() == "new" }
        until("no longer said") { SafeSave.trouble == null }
        assertFalse(beside.exists())
    }

    @Test fun aFileThatCannotBeWrittenIsSaidAsThat() {
        busy()
        assertFalse(save("new"))
        assertEquals(SafeSave.Trouble.Other, SafeSave.trouble)
        free()
        until("saved") { f.readText() == "new" }
    }

    @Test fun aShortTroubleIsNotSaid() {
        SafeSave.patience = 60_000L
        busy(); save("new"); Thread.sleep(80)
        assertNull(SafeSave.trouble)
    }

    @Test fun theNewestWins() {
        SafeSave.waits = listOf(150L)
        busy(); save("older"); free()
        assertTrue(save("newest"))
        Thread.sleep(300)
        assertEquals("newest", f.readText())
    }

    @Test fun whatABackupPutsBackIsNotWrittenOver() {
        SafeSave.waits = listOf(150L)
        busy(); save("older"); free()
        SafeSave.instead(f) { f.writeText("from the backup") }
        Thread.sleep(300)
        assertEquals("from the backup", f.readText())
        assertNull(SafeSave.trouble)
    }

    @Test fun goingToTheBackgroundTriesAtOnce() {
        SafeSave.waits = listOf(60_000L)
        busy(); save("new"); free()
        SafeSave.flush()
        until("saved") { f.readText() == "new" }
    }

    @Test fun anEmptyFileNeverReplacesAGoodOne() {
        assertFalse(save(""))
        assertEquals("good", f.readText())
        assertFalse(beside.exists())
    }
}
