package io.github.zahakj.tandem.saves

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.savecheck.SaveCheckActivity
import io.github.zahakj.tandem.savecheck.SaveCheckSteps
import io.github.zahakj.tandem.ui.FakeSaveDesk
import io.github.zahakj.tandem.ui.FocusMemory
import io.github.zahakj.tandem.ui.Nav
import io.github.zahakj.tandem.ui.SaveUi
import io.github.zahakj.tandem.ui.SettingsClarityShot
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** The build for trying save sync on a handheld (src/savecheck), here on this computer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class SaveCheckShot {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    /** Before either test: which apps are installed is read a single time. */
    @Before fun apps() {
        // SaveLinkShot's too, whichever class is first.
        for (p in listOf("com.retroarch.aarch64", "io.github.zahakj.edenduo")) shadowOf(ctx.packageManager).installPackage(PackageInfo().apply { packageName = p; applicationInfo = ApplicationInfo().apply { packageName = p; name = p } })
        Emulators.refresh(ctx)
    }

    /** Answers the check's own script in the handheld's place: TANDEM_SAVE_CHECK is a folder with an `ask` file, answered in `answer`, until `end`. */
    @Test fun serve() {
        val dir = File(System.getenv("TANDEM_SAVE_CHECK").orEmpty()); assumeTrue(dir.path.isNotEmpty() && dir.isDirectory)
        File(dir, "ready").writeText("")
        val end = System.nanoTime() + 10 * 60_000_000_000L
        while (!File(dir, "end").exists() && System.nanoTime() < end) {
            val ask = File(dir, "ask")
            if (!ask.exists()) { ShadowLooper.idleMainLooper(); Thread.sleep(20); continue }
            val args = ask.readLines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            ask.delete()
            var said = ""
            val t = Thread { said = try { SaveCheckSteps(ctx).run(args) } catch (e: Throwable) { "error=$e".replace(' ', '_') } }.apply { start() }
            while (t.isAlive) { ShadowLooper.idleMainLooper(); Thread.sleep(3) }
            File(dir, "answer.part").writeText(said); File(dir, "answer.part").renameTo(File(dir, "answer"))
        }
        SaveLink.only = null
    }

    /** The Thor's top screen between Android's bars. */
    @Config(sdk = [34], qualifiers = "w832dp-h396dp-land-xhdpi")
    @Test fun thePagesAlone() {
        Store.init(ctx)
        shadowOf(ctx.packageManager).addActivityIfNotPresent(ComponentName(ctx, SaveCheckActivity::class.java))
        val gba = Platforms.all(ctx).first { it.id == "gba" }
        val g = Game(gba, File(Library.romsDir, "gba/Coral Quest.gba"), "Coral Quest", null)
        Libraries.all = listOf(PlatformLibrary(gba, listOf(g), ArtIndex(listOf("gba"), true, emptyList())))
        val desk = FakeSaveDesk(on = true, place = "Check PC")
        desk.states[g.key] = SaveState(SaveStatus.NeedsChoice, 0, SaveCard("mine", "AYN Thor", 1_797_000_000_000L, 32_768, "3F2A"), listOf(SaveCard("c", "AYN Thor", 1_797_000_021_000L, 32_768, "91BC")))
        SaveUi.desk = desk; SaveUi.open(g)
        val a = Robolectric.buildActivity(SaveCheckActivity::class.java).setup().get()
        repeat(40) { ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }
        // As the check's own step does: Android gives the first card the focus as a window opens.
        FocusMemory.forget(SaveUi.ROUTE); Nav.focusTick++
        repeat(40) { ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val b = SettingsClarityShot.picture(a)
        File(System.getProperty("tandem.shots") ?: "build/shots", "saves").apply { mkdirs() }.resolve("check-question.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(SaveUi.page == SaveUi.Page.Question)
        SaveUi.close(); a.finish()
    }
}
