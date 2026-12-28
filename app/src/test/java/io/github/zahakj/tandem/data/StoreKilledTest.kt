package io.github.zahakj.tandem.data

import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/** A Tandem of its own that saves round after round, as a long scrape does, until it is killed ([StoreKilledTest]). */
internal object KilledStore {
    const val GAMES = 6_000

    @JvmStatic fun main(args: Array<String>) {
        Store.initIn(File(args[0]))
        if (args.size > 1) {
            if (args[1] == "change") Store.updateSettings { it.copy(showTitles = true) }
            Store.flush()
            println("saved 1")
            Thread.sleep(60_000)
        }
        var round = Store.meta.values.firstOrNull()?.playCount ?: 0
        while (true) {
            round++
            val n = round
            Store.updateAll((0 until GAMES).associate { i -> "ps2/Made Up Game $i.iso" to { m: GameMeta -> m.copy(playCount = n, description = "About the made-up game $i. ".repeat(12)) } })
            Store.flush()
            println("saved $n")
        }
    }
}

/** Killed at any moment of a save, Tandem still has everything the save before it wrote. */
class StoreKilledTest {
    /** Starts Tandem's store in [dir], waits until it saved [saves] times, and kills it [after] ms later. What it said. */
    private fun killed(dir: File, saves: Int, after: Long, vararg how: String): String {
        val log = File(dir, "out")
        val p = ProcessBuilder(listOf(File(System.getProperty("java.home"), "bin/java").path, "-Xmx256m", "-cp", System.getProperty("java.class.path"), KilledStore::class.java.name, dir.path) + how)
            .redirectErrorStream(true).redirectOutput(log).start()
        try {
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
            while (log.readLines().count { it.startsWith("saved ") } < saves) {
                assertTrue("it saves: ${log.readText().take(2_000)}", p.isAlive && System.nanoTime() < until)
                Thread.sleep(5)
            }
            Thread.sleep(after)
        } finally {
            p.destroyForcibly().waitFor()
        }
        return log.readText()
    }

    /** What a killed save left beside the settings, old or half-written, never takes their place: not at the next start, not at the next change. */
    @Test fun settingsStayWhenAKilledSaveLeftAFile() {
        val dir = Files.createTempDirectory("tandem-killed").toFile()
        val file = File(dir, "settings.json")
        val half = File(dir, "settings.json.tmp")
        try {
            for (left in listOf("""{"sort":"Name","welcomeDone":false}""", """{"sort":"Na""", null)) {
                // As a Tandem from before Cloud wrote it: the next start writes down what it kept.
                file.writeText("""{"sort":"Recent","welcomeDone":true}""")
                if (left != null) half.writeText(left) else half.delete()
                killed(dir, 1, 0, "read")
                val s = Store.json.decodeFromString<Settings>(file.readText())
                assertEquals(SortOrder.Recent, s.sort)
                assertTrue(s.welcomeDone)
                assertTrue("what the start made explicit is written down", s.calmDefault)

                if (left != null) half.writeText(left)
                killed(dir, 1, 0, "change")
                assertEquals(s.copy(showTitles = true), Store.json.decodeFromString<Settings>(file.readText()))
                assertTrue("nothing is left beside it", !half.exists())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun nothingSavedIsLostWhenKilledDuringASave() {
        val dir = Files.createTempDirectory("tandem-killed").toFile()
        val file = File(dir, "library.json")
        val half = File(dir, "library.json.tmp")
        var midway = 0
        var kills = 0
        var last = 0
        try {
            while (kills < 40 && (kills < 8 || midway < 3)) {
                // Two saves in, then at a moment that is another one each time.
                val log = killed(dir, 2, kills * 7L % 60)
                kills++
                if (half.exists()) midway++
                val said = Regex("saved (\\d+)\n").findAll(log).last().groupValues[1].toInt()
                val loaded = SafeJson.load<Map<String, GameMeta>>(file, Store.json)
                val games = loaded.value!!
                assertEquals("every game is there", KilledStore.GAMES, games.size)
                val round = games.values.map { it.playCount }.distinct().single()
                assertTrue("round $round is there, $said was saved", round >= said && said > last)
                last = said
            }
            assertTrue("killed in the middle of a save $midway times of $kills", midway >= 3)
            assertTrue("no file was found broken", dir.listFiles()!!.none { "broken" in it.name })
        } finally {
            dir.deleteRecursively()
        }
    }
}
