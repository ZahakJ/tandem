package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.EsDe
import io.github.zahakj.tandem.data.EsDePictures
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The test app's made-up ES-DE folder ([PictureStage.esde]) is still the one read after the systems were read anew, as every scan does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PictureEsDeTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val before = EsDe.storages

    @After fun gone() {
        Platforms::class.java.getDeclaredField("builtIn").apply { isAccessible = true }.set(Platforms, null)
        File(ctx.filesDir, "taken").deleteRecursively()
        EsDe.storages = before; EsDe.media = emptyList(); EsDePictures.reset(); ScanCache.remember("es-de:media", emptyList())
        Libraries.all = null; Store.updateSettings { Settings() }; FileChecks.clear()
    }

    @Test fun theMadeUpFolderOutlivesAScan() {
        PictureStage.prepare(ctx, roms = Library.romsDir)
        Libraries.all = Library.scan(Platforms.load(ctx))
        val made = Libraries.games.filter { it.meta.box?.startsWith(ctx.filesDir.path) == true }.map { it.key }
        assertTrue("made-up games with a box", made.isNotEmpty())
        val clip = File(ctx.filesDir, "clip.mp4").apply { writeBytes(ByteArray(64)) }
        assertEquals("ok", PictureStage.esde(ctx, clip.path))
        repeat(2) {
            FileChecks.clear()
            Libraries.all = Library.scan(Platforms.load(ctx))
            val home = File(ctx.filesDir, "taken/ES-DE").path
            assertEquals(listOf("$home/downloaded_media"), EsDe.media.map { it.path })
            val bare = made.filter { k -> Libraries.byKey(k)?.let { g -> Libraries.of(g)?.box(g) }?.path?.startsWith(home) != true }
            assertEquals("each has its cover from there", emptyList<String>(), bare)
            val still = made.filter { k -> Libraries.byKey(k)?.let(::videoSnapFor)?.path?.startsWith(home) != true }
            assertEquals("each has its clip from there", emptyList<String>(), still)
        }
    }
}
