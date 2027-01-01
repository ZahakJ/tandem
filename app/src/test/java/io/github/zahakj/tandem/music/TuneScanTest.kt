package io.github.zahakj.tandem.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class TuneScanTest {
    @get:Rule val tmp = TemporaryFolder()
    private val root get() = tmp.root
    private val scan = TuneScan({ f -> Tags(title = f.nameWithoutExtension.uppercase(), artist = "Ann", ms = f.length()) })
    private fun put(path: String, text: String = "x"): File = File(root, path).apply { parentFile!!.mkdirs(); writeText(text) }
    /** Files made in one moment look like one time: say when. */
    private fun at(f: File, s: Long) { f.setLastModified(s * 1000) }
    private fun TuneIndex.titles() = tunes(listOf(root.path)).map { it.title }.sorted()

    @Test fun findsSongsAndNothingElse() {
        put("a.mp3"); put("x/b.FLAC"); put("x/y/c.opus"); put("x/cover.jpg"); put(".hidden/d.mp3"); put("x/._b.mp3"); put("notes.txt")
        assertEquals(listOf("A", "B", "C"), scan.run(listOf(root), TuneIndex.EMPTY)!!.titles())
    }

    @Test fun nothingChangedOpensNothing() {
        put("a.mp3"); put("x/b.mp3")
        val first = scan.run(listOf(root), TuneIndex.EMPTY)!!
        assertEquals(2, scan.opened)
        assertEquals(first.titles(), scan.run(listOf(root), first)!!.titles())
        assertEquals(0, scan.opened)
    }

    @Test fun onlyTheNewOneIsOpened() {
        put("x/a.mp3"); at(File(root, "x"), 100)
        val first = scan.run(listOf(root), TuneIndex.EMPTY)!!
        put("x/b.mp3"); at(File(root, "x"), 200)
        val second = scan.run(listOf(root), first)!!
        assertEquals(listOf("A", "B"), second.titles())
        assertEquals(1, scan.opened)
        File(root, "x/a.mp3").delete(); at(File(root, "x"), 300)
        assertEquals(listOf("B"), scan.run(listOf(root), second)!!.titles())
        assertEquals(0, scan.opened)
    }

    @Test fun lookAgainSeesAFileWrittenInPlace() {
        val f = put("a.mp3"); at(f, 100); at(root, 100)
        val first = scan.run(listOf(root), TuneIndex.EMPTY)!!
        f.writeText("longer"); at(f, 200); at(root, 100)
        assertEquals(6L, scan.run(listOf(root), first, all = true)!!.tunes(listOf(root.path)).single().ms)
    }

    @Test fun aCardTakenOutKeepsItsSongs() {
        put("card/x/a.mp3")
        val card = File(root, "card")
        val first = scan.run(listOf(card), TuneIndex.EMPTY)!!
        card.deleteRecursively()
        assertEquals(1, scan.run(listOf(card), first)!!.tunes(listOf(card.path)).size)
    }

    @Test fun aFolderInsideAnotherCountsOnce() {
        put("x/a.mp3")
        val roots = listOf(root, File(root, "x"))
        assertEquals(1, scan.run(roots, TuneIndex.EMPTY)!!.tunes(roots.map { it.path }).size)
    }

    @Test fun songsAreThereWhileTheyAreFound() {
        put("x/a.mp3"); put("x/b.mp3"); put("y/c.mp3")
        val seen = ArrayList<TuneIndex>()
        val whole = scan.run(listOf(root), TuneIndex.EMPTY) { _, sofar -> seen += sofar() }!!
        assertEquals(listOf(emptyList(), listOf("A"), listOf("A", "B")), seen.map { it.titles() })
        // Cut short inside a folder: the next look goes on, and opens only what wasn't.
        assertEquals(whole.titles(), scan.run(listOf(root), seen[1])!!.titles())
        assertEquals(2, scan.opened)
    }

    @Test fun aLookThatFindsNewSongsKeepsTheKnownOnes() {
        put("a.mp3"); put("z.mp3"); at(root, 100)
        val first = scan.run(listOf(root), TuneIndex.EMPTY)!!
        put("m.mp3"); at(root, 200)
        scan.run(listOf(root), first) { _, sofar -> assertEquals(listOf("A", "Z"), sofar().titles()) }
        assertEquals(1, scan.opened)
    }

    @Test fun calledOffSaysSo() { put("a.mp3"); assertNull(TuneScan({ Tags() }, stop = { true }).run(listOf(root), TuneIndex.EMPTY)) }

    @Test fun theFileGivesBackWhatWentIn() {
        put("Été/ليل.mp3"); put("a.mp3")
        val one = scan.run(listOf(root), TuneIndex.EMPTY)!!
        val bytes = ByteArrayOutputStream().also(one::write).toByteArray()
        val two = TuneIndex.read(ByteArrayInputStream(bytes))!!
        assertEquals(one.tunes(listOf(root.path)).map { it.path to it.tags }, two.tunes(listOf(root.path)).map { it.path to it.tags })
        for (n in listOf(0, 3, 9, bytes.size / 2, bytes.size - 1)) assertNull("cut at $n", TuneIndex.read(ByteArrayInputStream(bytes, 0, n)))
    }

    /** The target is a tenth of a second on a handheld, measured there; this only catches something grossly slow. */
    @Test fun fiveThousandAreReadQuickly() {
        val folders = (0 until 400).associate { a ->
            val dir = "/m/artist ${a / 4}/album $a"
            dir to Shelved(dir, 1, emptyList(), List(13) { Tune(dir, "$it song.flac", 1, 1, Tags("Song $it of $a", "Artist ${a / 4}", "Album $a", null, it + 1, 1, 2020, 200_000)) })
        }
        val bytes = ByteArrayOutputStream().also(TuneIndex(folders)::write).toByteArray()
        var best = Long.MAX_VALUE
        repeat(5) {
            val t = System.nanoTime()
            val s = Shelf(TuneIndex.read(ByteArrayInputStream(bytes))!!.folders.values.flatMap { it.tunes })
            best = minOf(best, System.nanoTime() - t)
            assertEquals(5200, s.tunes.size); assertEquals(400, s.records.size)
        }
        println("5200 songs: ${bytes.size / 1024} KB, ${best / 1_000_000} ms")
        assertTrue("${best / 1_000_000} ms", best < 1_000_000_000)
    }

    @Test fun whatAFileSaysIsCutAt300() {
        put("a.mp3")
        val long = "x".repeat(1_000_000)
        val t = TuneScan({ Tags(long, "b".repeat(300), "y".repeat(299) + "\uD83C\uDFB5", long) }).run(listOf(root), TuneIndex.EMPTY)!!.tunes(listOf(root.path)).single().tags
        // Never half a sign.
        assertEquals(listOf("x".repeat(300), "b".repeat(300), "y".repeat(299), "x".repeat(300)), listOf(t.title, t.artist, t.album, t.albumArtist))
    }

    @Test fun numbersAsPeopleWriteThem() = assertEquals(listOf(3, 3, 3, 0, 0), listOf("3", "3/12", "03", null, "x").map(TuneScan::number))
}
