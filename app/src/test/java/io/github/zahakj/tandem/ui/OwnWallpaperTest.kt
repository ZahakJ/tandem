package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** A wallpaper of your own: what is taken, under what name, and what a copy leaves behind when it can't finish. */
class OwnWallpaperTest {
    @get:Rule val tmp = TemporaryFolder()

    private val mimes = mapOf("image/jpeg" to "jpg", "image/gif" to "gif", "video/mp4" to "mp4", "image/heic" to "heic", "video/quicktime" to "mov")
    private fun name(n: String, mime: String? = null) = OwnWallpaper.safeName(n, mime) { mimes[it] }

    private val plenty = { 1L shl 40 }

    @Test fun picturesGifsAndVideosAreTaken() {
        for (n in listOf("a.png", "b.JPG", "c.gif", "d.webp", "clip.mp4", "clip.WEBM", "clip.mkv")) assertEquals(n, name(n))
    }

    @Test fun whatCannotBeShownIsNotTaken() {
        assertNull(name("photo.heic", "image/heic"))
        assertNull(name("clip.mov", "video/quicktime"))
        assertNull(name("notes.txt", "text/plain"))
        assertNull(name("nothing"))
    }

    @Test fun aNameWithoutAnExtensionTakesItsKinds() {
        assertEquals("IMG_0001.jpg", name("IMG_0001", "image/jpeg"))
        assertEquals("1000023.mp4", name("1000023", "video/mp4"))
    }

    @Test fun unsafeLettersGo() {
        assertEquals("a_b_c.gif", name("a/b:c.gif"))
        assertEquals("hidden.png", name(".hidden.png"))
    }

    @Test fun theBrowserOffersWhatAWallpaperCanBe() {
        val d = tmp.newFolder("pick")
        for (n in listOf("a.png", "b.gif", "c.mp4", "d.webm", "e.mov", "f.heic", "g.txt")) File(d, n).writeBytes(ByteArray(4))
        File(d, "sub").mkdirs()
        assertEquals(listOf("sub", "a.png", "b.gif", "c.mp4", "d.webm"), PictureBrowser.list(d, video = false, newest = false, wallpaper = true).map { it.name })
        // The other choosers offer what they did.
        assertEquals(listOf("sub", "a.png", "b.gif", "f.heic"), PictureBrowser.list(d, video = false, newest = false).map { it.name })
        assertEquals(listOf("sub", "c.mp4", "d.webm", "e.mov"), PictureBrowser.list(d, video = true, newest = false).map { it.name })
        assertTrue(PictureBrowser.isVideo(File(d, "c.mp4")))
        assertFalse(PictureBrowser.isVideo(File(d, "b.gif")))
    }

    @Test fun aCopyArrivesWholeAndLeavesNoPart() {
        val d = tmp.newFolder("walls")
        val bytes = ByteArray(700_000) { (it % 251).toByte() }
        val made = OwnWallpaper.copy(d, "clip.mp4", bytes.size.toLong(), plenty) { ByteArrayInputStream(bytes) }
        assertTrue(made is WallpaperCopy.Done)
        assertEquals(listOf("clip.mp4"), d.list()!!.toList())
        assertTrue(bytes.contentEquals(File(d, "clip.mp4").readBytes()))
    }

    @Test fun aTakenNameGetsANumber() {
        val d = tmp.newFolder("walls")
        File(d, "clip.mp4").writeBytes(ByteArray(3))
        val made = OwnWallpaper.copy(d, "clip.mp4", 2, plenty) { ByteArrayInputStream(ByteArray(2)) } as WallpaperCopy.Done
        assertEquals("clip (2).mp4", made.file.name)
        assertEquals(3, File(d, "clip.mp4").length())
    }

    @Test fun noRoomIsSaidBeforeAnythingIsWritten() {
        val d = tmp.newFolder("walls")
        var opened = false
        val made = OwnWallpaper.copy(d, "big.mp4", 500L * 1024 * 1024, free = { 100L * 1024 * 1024 }) { opened = true; ByteArrayInputStream(ByteArray(1)) }
        assertTrue(made === WallpaperCopy.NoRoom)
        assertFalse(opened)
        assertEquals(0, d.list()!!.size)
    }

    /** A stream that gives [good] bytes and then breaks. */
    private fun breaking(good: Int) = object : InputStream() {
        var n = 0
        override fun read(): Int = if (n++ < good) 7 else throw IOException("gone")
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (n >= good) throw IOException("gone")
            val k = minOf(len, good - n); n += k
            return k
        }
    }

    @Test fun aCopyThatBreaksLeavesNothing() {
        val d = tmp.newFolder("walls")
        val made = OwnWallpaper.copy(d, "clip.mp4", null, plenty) { breaking(300_000) }
        assertTrue(made === WallpaperCopy.Failed)
        assertEquals(0, d.list()!!.size)
    }

    @Test fun aDiskThatFillsUpIsNoRoom() {
        val d = tmp.newFolder("walls")
        var free = 1L shl 40
        val made = OwnWallpaper.copy(d, "clip.mp4", null, free = { free }) { free = 1000; breaking(300_000) }
        assertTrue(made === WallpaperCopy.NoRoom)
        assertEquals(0, d.list()!!.size)
    }

    @Test fun aShortCopyIsNotKept() {
        val d = tmp.newFolder("walls")
        val made = OwnWallpaper.copy(d, "clip.mp4", 10, plenty) { ByteArrayInputStream(ByteArray(5)) }
        assertTrue(made === WallpaperCopy.Failed)
        assertEquals(0, d.list()!!.size)
    }

    @Test fun nothingToReadIsAFailure() {
        val d = tmp.newFolder("walls")
        assertTrue(OwnWallpaper.copy(d, "a.png", null, plenty) { null } === WallpaperCopy.Failed)
        assertEquals(0, d.list()!!.size)
    }

    /** A large file goes through a buffer: the stream is never asked for more than a piece of it at a time. */
    @Test fun aLargeFileIsCopiedInPieces() {
        val d = tmp.newFolder("walls")
        val total = 64L * 1024 * 1024
        var most = 0
        val stream = object : InputStream() {
            var left = total
            override fun read(): Int = if (left-- > 0) 1 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (left <= 0) return -1
                most = maxOf(most, len)
                val k = minOf(len.toLong(), left).toInt(); left -= k
                return k
            }
        }
        val made = OwnWallpaper.copy(d, "long.mkv", total, plenty) { stream }
        assertTrue(made is WallpaperCopy.Done)
        assertEquals(total, File(d, "long.mkv").length())
        assertTrue("read in pieces of $most bytes", most <= 1024 * 1024)
    }

    @Test fun whichPicturesMove() {
        val d = tmp.newFolder("kinds")
        fun file(n: String, bytes: ByteArray) = File(d, n).apply { writeBytes(bytes) }
        fun webp(flags: Int, kind: String = "VP8X") = "RIFF".toByteArray() + ByteArray(4) + "WEBP".toByteArray() + kind.toByteArray() + byteArrayOf(10, 0, 0, 0, flags.toByte()) + ByteArray(9)
        assertTrue(OwnWallpaper.moves(file("a.gif", ByteArray(8))))
        assertFalse(OwnWallpaper.moves(file("a.png", ByteArray(8))))
        assertTrue(OwnWallpaper.moves(file("moving.webp", webp(0x02))))
        assertFalse(OwnWallpaper.moves(file("still.webp", webp(0x10))))
        assertFalse(OwnWallpaper.moves(file("plain.webp", webp(0, "VP8 "))))
        assertFalse(OwnWallpaper.moves(file("short.webp", ByteArray(6))))
    }
}
