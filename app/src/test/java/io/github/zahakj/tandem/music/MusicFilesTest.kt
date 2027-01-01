package io.github.zahakj.tandem.music

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.ui.WidgetKinds
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.Deflater

/** Files the music app didn't make: covers of any shape, and a music.json out of a backup. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MusicFilesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** The store keeps the folder of the first test that asked it, and every test here has a folder of its own. */
    private fun home(to: File?) = MusicStore::class.java.getDeclaredField("dir").apply { isAccessible = true }.set(MusicStore, to)
    @Before fun here() = home(null)
    @After fun away() { File(app.filesDir, MusicStore.FILE).delete(); MusicStore.update { MusicPrefs() } }

    /** A black PNG of [w] x [h]: a few KB, however large. */
    private fun png(w: Int, h: Int): File {
        val out = ByteArrayOutputStream(); val d = DataOutputStream(out)
        fun part(name: String, b: ByteArray) {
            val n = name.toByteArray(); d.writeInt(b.size); d.write(n); d.write(b)
            d.writeInt(CRC32().apply { update(n); update(b) }.value.toInt())
        }
        d.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        part("IHDR", ByteArrayOutputStream().also { o -> DataOutputStream(o).run { writeInt(w); writeInt(h); write(byteArrayOf(1, 0, 0, 0, 0)) } }.toByteArray())
        val z = Deflater(9).apply { setInput(ByteArray((1 + (w + 7) / 8) * h) /* no filter, all black */); finish() }
        val body = ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (!z.finished()) body.write(buf, 0, z.deflate(buf))
        part("IDAT", body.toByteArray()); part("IEND", ByteArray(0))
        return tmp.newFile("$w-$h.png").apply { writeBytes(out.toByteArray()) }
    }

    @Test fun aCoverIsShrunkByAllItsPixels() {
        // As ever for the usual shapes: the short side stays 512 or more.
        assertEquals(listOf(1, 1, 1, 2, 8), listOf(300 to 300, 1_000 to 1_000, 1_400 to 1_000, 1_500 to 1_500, 5_000 to 5_000).map { (w, h) -> MusicCovers.sample(w, h) })
        for ((w, h) in listOf(1_023 to 39_000, 39_000 to 1_023, 1 to 39_000_000, 6_300 to 6_300)) {
            val n = MusicCovers.sample(w, h)!!
            assertTrue("$w x $h by $n", maxOf(1L, w.toLong() / n) * maxOf(1, h / n) <= 4L * 1024 * 1024)
        }
        for ((w, h) in listOf(1_023 to 100_000, 100_000 to 1_023, 65_535 to 65_535, Int.MAX_VALUE to Int.MAX_VALUE, 0 to 5, -1 to -1)) assertNull("$w x $h", MusicCovers.sample(w, h))
    }

    @Test fun aLongStripIsReadSmall() {
        val b = MusicCovers.large(png(1_023, 30_000))!!
        assertTrue("${b.width} x ${b.height}", b.width.toLong() * b.height <= 4L * 1024 * 1024)
        assertNull("more than any cover has", MusicCovers.large(png(1_023, 100_000)))
        assertEquals(512, MusicCovers.large(png(1_200, 1_200))!!.width)
    }

    @Test fun levelsOutOfABackupAreFrom0To1() {
        MusicStore.init(app)
        File(app.filesDir, MusicStore.FILE).writeText("""{"level":40.0,"gameLevel":-3.0,"sounds":{"a":{"level":9.0},"b":{"level":-1.0,"only":true},"c":{"level":0.4}}}""")
        MusicStore.reload()
        val p = MusicStore.prefs
        assertEquals(listOf(1f, 0f), listOf(p.level, p.gameLevel))
        assertEquals(mapOf("a" to Mixed(1f), "b" to Mixed(0f, only = true), "c" to Mixed(0.4f)), p.sounds)
    }

    /** The controller has the home's tile as a whole; its options have what a finger finds on it. */
    @Test fun theTilesOptionsHaveTheNextSong() {
        val kind = WidgetKinds.all.first { it.id == "music" }
        val tile = io.github.zahakj.tandem.data.Widget(id = "w", type = "music")
        assertTrue("nothing is on", kind.actions(tile).isEmpty())
        val songs = listOf("one", "two").map { Piece(Tune("/m/a", "$it.mp3", 1, 1, Tags(title = it, album = "A", ms = 200_000))) }
        val usual = Album.deckOf
        try {
            io.github.zahakj.tandem.ui.Music.init(app)
            Album.deckOf = { _, _ -> Still() }
            Album.play(app, From.Album("f:/m/a\na"), songs, 0, shuffle = false)
            kind.actions(tile).single().run()
            assertEquals("two", Album.now?.title)
        } finally { Album.stop(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Album.deckOf = usual }
    }

    private class Still : Deck {
        override fun load(now: Piece, next: Piece?, ms: Long) = Unit
        override fun next(next: Piece?) = Unit
        override fun run() = Unit
        override fun pause() = Unit
        override fun seek(ms: Long) = Unit
        override fun volume(v: Float) = Unit
        override fun stopAtEnd(on: Boolean) = Unit
        override val ms = 0L
        override val length = 0L
        override fun release() = Unit
    }
}
