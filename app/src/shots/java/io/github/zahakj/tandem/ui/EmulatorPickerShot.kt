package io.github.zahakj.tandem.ui

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The emulator picker (EmulatorPicker.kt) at the Thor's top screen, on a Switch library with Eden Duo, Eden, Thor
 * Reaper and both Peanuts apps installed and Cocoon's switch.json (an "Eden (Resume)" and an "Eden" profile) in
 * ROMs/platforms: a Switch game, the same with Cocoon's resume profile picked, a Switch 2 game, and the lift card.
 * Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class EmulatorPickerShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    private lateinit var one: Game
    private lateinit var two: Game

    private fun install(pkg: String, launcher: Boolean = true) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pm = shadowOf(ctx.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = ApplicationInfo().apply { packageName = pkg; name = pkg } })
        if (launcher) {
            val main = ComponentName(pkg, "$pkg.Main")
            pm.addActivityIfNotPresent(main)
            pm.addIntentFilterForActivity(main, android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf("io.github.zahakj.edenduo", "dev.eden.eden_emulator", "dev.thorreaper", "dev.nxnative.android.peanuts", "dev.nxnative.android.peanuts.plus")
            .forEach { install(it) }
        // The owner's Cocoon file for Switch, as Cocoon writes it (trimmed to the players).
        File(Library.romsDir, "platforms").mkdirs()
        File(Library.romsDir, "platforms/switch.json").writeText(
            """{"platform":{"name":"Nintendo Switch","uniqueId":"switch","shortname":"switch","acceptedFilenameRegex":"^(?!(?:\\._|\\.).*).*${'$'}"},
            "playerList":[
              {"name":"Eden (Resume)","acceptedFilenameRegex":"^(.*)\\.(?:nro|nso|nca|xci|nsp)${'$'}",
               "amStartArguments":"-n dev.thorreaper/.ResumeActivity\n  -a android.nfc.action.TECH_DISCOVERED\n  -d {file.uri}\n  --es path {file.path}\n  --es target dev.eden.eden_emulator/org.yuzu.yuzu_emu.activities.EmulationActivity\n"},
              {"name":"Eden","acceptedFilenameRegex":"^(.*)\\.(?:nro|nso|nca|xci|nsp)${'$'}",
               "amStartArguments":"-n dev.eden.eden_emulator/org.yuzu.yuzu_emu.activities.EmulationActivity\n  -a android.nfc.action.TECH_DISCOVERED\n  -d {file.uri}"}
            ]}""",
        )
        Store.init(ctx)
        val sw = Platforms.all(ctx).first { it.id == "switch" }
        one = Game(sw, File("/sdcard/ROMs/switch/Puddle Patrol [0100ABCD12340000][v0].nsp"), "Puddle Patrol", null)
        two = Game(sw, File("/sdcard/ROMs/switch/Sky Relay [0400AA0011220000].xci"), "Sky Relay", null)
        Libraries.all = listOf(PlatformLibrary(sw, listOf(one, two), ArtIndex(emptyList(), true, emptyList())))
    }

    private fun settle(ms: Long = 3000) {
        repeat((ms / 250).toInt()) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            Thread.sleep(150)
        }
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(tag: String, name: String, lift: Boolean = false, open: () -> Unit) {
        library()
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        open()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    Box(Modifier.fillMaxSize()) {
                        if (lift) LiftCard(one) else EmulatorPickerOverlay()
                    }
                }
            }
        }
        settle()
        save(name)
    }

    @Test fun switchGame() = shoot("en", "emupicker-switch-en") { Store.update(one.key) { it.copy(emulator = null) }; EmulatorPicker.open(one) }
    @Test fun switchGameArabic() = shoot("ar", "emupicker-switch-ar") { Store.update(one.key) { it.copy(emulator = null) }; EmulatorPicker.open(one) }
    @Test fun switchGameJapanese() = shoot("ja", "emupicker-switch-ja") { Store.update(one.key) { it.copy(emulator = null) }; EmulatorPicker.open(one) }
    @Test fun resumePicked() = shoot("en", "emupicker-resume-picked-en") { Store.update(one.key) { it.copy(emulator = "Eden (Resume)") }; EmulatorPicker.open(one) }
    @Test fun switch2() = shoot("en", "emupicker-switch2-en") { EmulatorPicker.open(two) }
    @Test fun liftCard() = shoot("en", "emupicker-lift-en", lift = true) { Store.update(one.key) { it.copy(emulator = "Eden (Resume)") } }
    @Test fun liftCardArabic() = shoot("ar", "emupicker-lift-ar", lift = true) { Store.update(one.key) { it.copy(emulator = "Eden (Resume)") } }

    @androidx.compose.runtime.Composable
    private fun LiftCard(g: Game) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val item = GridItem(
            "game:${g.key}", TileKind.Game, g.title, g.platform.name, g.platform.name, SystemColors.of(g.platform.id), TileArt.GameBox(g), listOf(g),
            io.github.zahakj.tandem.Selected.GameItem(g), default = false, open = {}, game = g,
        )
        ActionMenuHost(true, onClose = {}) { liftSpec(TileMenuTarget(item.key, null), item, ctx) }
    }
}
