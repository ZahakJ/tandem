package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/** A Tandem of its own that saves 15,000 games over and over while its main thread asks for memory as a screen does ([SaveInLittleMemoryTest]). */
internal object LittleMemory {
    const val SAVES = 6

    /** Arguments: the folder, and how many MB everything else in Tandem holds. */
    @JvmStatic fun main(args: Array<String>) {
        val file = File(args[0], "library.json")
        Store.initIn(File(args[0]))
        // A curly quote, as most real descriptions have one: such a text takes twice the memory.
        val about = "It isn’t what it was, and somebody has to walk the long road to put it right. "
        Store.updateAll((0 until 15_000).associate { i -> "snes/Made Up Game $i.sfc" to { _: GameMeta ->
            GameMeta(title = "Made Up Game $i", description = "$i: " + about.repeat(15), box = "/storage/emulated/0/ROMs/downloaded_media/snes/covers/Made Up Game $i.png")
        } })
        Store.flush()
        val held = List(args[1].toInt()) { ByteArray(1 shl 20) }
        var arrived = 0
        val saver = Thread {
            repeat(SAVES) { n ->
                file.setLastModified(1_000)
                Store.updateAll(mapOf("snes/Made Up Game 0.sfc" to { m: GameMeta -> m.copy(playCount = n + 1) }))
                Store.flush()
                if (file.lastModified() != 1_000L) arrived++
            }
        }.apply { start() }
        val screen = arrayOfNulls<ByteArray>(128)
        var i = 0
        while (saver.isAlive) { screen[i++ % 128] = ByteArray(32 shl 10); if (i % 64 == 0) Thread.sleep(1) }
        println("file ${file.length() shr 20} MB, ${held.size} MB held, arrived $arrived")
        System.out.flush()
        // The writer's thread would keep it alive.
        Runtime.getRuntime().halt(0)
    }
}

/** An app gets 256 MB on the handhelds: with most of it in use, every save of a large library still arrives. */
class SaveInLittleMemoryTest {
    @Test fun everySaveArrives() {
        val dir = Files.createTempDirectory("tandem-little").toFile()
        val log = File(dir, "out")
        try {
            val p = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "-Xmx256m", "-XX:+UseSerialGC", "-cp", System.getProperty("java.class.path"), LittleMemory::class.java.name, dir.path, "128")
                .redirectErrorStream(true).redirectOutput(log).start()
            val ended = p.waitFor(120, TimeUnit.SECONDS)
            if (!ended) p.destroyForcibly().waitFor()
            val said = log.readText()
            assertTrue("it ends: ${said.take(2_000)}", ended)
            val arrived = Regex("arrived (\\d+)").find(said)?.groupValues?.get(1)?.toInt()
            assertEquals(said.take(2_000), LittleMemory.SAVES, arrived)
        } finally {
            dir.deleteRecursively()
        }
    }
}
