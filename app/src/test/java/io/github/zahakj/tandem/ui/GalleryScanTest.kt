package io.github.zahakj.tandem.ui

import android.os.Environment
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What the Gallery finds: every picture, newest first, whichever folder it is in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class GalleryScanTest {
    private fun picture(path: String, minute: Int) = File(Environment.getExternalStorageDirectory(), path).apply {
        parentFile!!.mkdirs(); writeText("x"); setLastModified(1_700_000_000_000L + minute * 60_000L)
    }

    /** The first folder alone fills what used to be the limit; the newest picture is in a later one. */
    @Test
    fun everyPictureTheNewestFirst() {
        for (i in 1..3100) picture("ROMs/screenshots/old $i.png", i)
        picture("Pictures/Screenshots/new.png", 5000)
        val all = Gallery.scan()
        assertEquals(3101, all.size)
        assertEquals("new.png", all.first().file.name)
        assertEquals(all.map { it.time }.sortedDescending(), all.map { it.time })
        assertEquals(listOf("new.png", "old 3100.png", "old 3099.png"), Gallery.scan(3).map { it.file.name })
    }
}
