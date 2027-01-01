package io.github.zahakj.tandem.data

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** A backup brings a handheld's controllers along, but not that root was given to Tandem there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ControllerRestoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val field = ControllerStore.javaClass.getDeclaredField("dir").apply { isAccessible = true }
    private var was: Any? = null
    private val before = ControllerStore.settings

    @Before fun here() { was = field.get(ControllerStore); field.set(ControllerStore, tmp.root) }
    @After fun back() { field.set(ControllerStore, null); ControllerStore.update { before }; field.set(ControllerStore, was) }

    /** Favorite stays without a button too: a backup is a setup from before. */
    @Test fun aRestoredBackupHasNoRootYet() {
        val file = File(tmp.root, "controllers.json")
        file.writeText("""{"nintendo":["x"],"names":{"x":"Pad"},"usePads":true,"rootPads":true}""")
        ControllerStore.reload()
        assertEquals(ControllerSettings(nintendo = setOf("x"), names = mapOf("x" to "Pad"), usePads = true, bindings = mapOf("Favourite" to ""), favouriteSettled = true), ControllerStore.settings)
        // And it is so in the file, for the next start.
        val until = System.nanoTime() + 5_000_000_000
        while ("rootPads" in file.readText() && System.nanoTime() < until) Thread.sleep(20)
        assertFalse("rootPads" in file.readText())
        assertTrue("usePads" in file.readText())
    }
}
