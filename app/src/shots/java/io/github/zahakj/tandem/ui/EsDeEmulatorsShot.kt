package io.github.zahakj.tandem.ui

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.EsDeEmulators
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.LaunchIntents
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.PlayerChoices
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The emulators in a person's ES-DE lists (EsDeEmulators.kt) with made-up lists, apps and games: the Switch page and a
 * game's picker with them off (before) and on (after), a chosen one that is gone, and the settings rows. Also the whole
 * way from the files to the intent. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class EsDeEmulatorsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val lists by lazy { File(android.os.Environment.getExternalStorageDirectory(), "ES-DE/custom_systems").apply { mkdirs() } }

    private fun install(pkg: String, name: String, cls: String, open: Boolean = true) {
        val pm = shadowOf(ctx.packageManager)
        val app = ApplicationInfo().apply { packageName = pkg; this.name = name; nonLocalizedLabel = name; flags = ApplicationInfo.FLAG_INSTALLED }
        pm.installPackage(PackageInfo().apply {
            packageName = pkg; applicationInfo = app
            activities = arrayOf(ActivityInfo().apply { packageName = pkg; this.name = cls; exported = open; enabled = true; applicationInfo = app })
        })
        val main = ComponentName(pkg, "$pkg.Icon")
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    private fun write(systems: String) {
        File(lists, "es_find_rules.xml").writeText(
            """<ruleList><emulator name="MANGO"><rule type="androidpackage"><entry>org.example.mango/.Play</entry></rule></emulator>
            <emulator name="PLUM"><rule type="androidpackage"><entry>org.example.plum/.Play</entry></rule></emulator>
            <emulator name="SHY"><rule type="androidpackage"><entry>org.example.shy/.Play</entry></rule></emulator></ruleList>""",
        )
        File(lists, "es_systems.xml").writeText("<systemList>$systems</systemList>")
        EsDeEmulators.readAgain()
    }

    private val switch = """<system><name>switch</name><fullname>Nintendo Switch</fullname><path>%ROMPATH%/switch</path><extension>.nsp .xci</extension>
        <command label="Mango (Standalone)">%EMULATOR_MANGO% %ACTION%=android.intent.action.VIEW %DATA%=%ROMPROVIDER% %EXTRA_path%=%ROM%</command>
        <command label="Plum (Standalone)">%EMULATOR_PLUM% %DATA%=%ROMSAF%</command>
        <command label="Shy (Standalone)">%EMULATOR_SHY% %DATA%=%ROMSAF%</command>
        <command label="Pear">%EMULATOR_PEAR% %DATA%=%ROMSAF%</command></system>"""
    private val kites = """<system><name>kites</name><fullname>Kite Box</fullname><path>%ROMPATH%/kites</path><extension>.kt</extension>
        <command label="Mango">%EMULATOR_MANGO% %EXTRAINTEGER_id%=%INJECT%=%ROM%</command></system>"""

    private fun platforms(on: Boolean = true): List<Platform> {
        install("dev.eden.eden_emulator", "Eden", "org.yuzu.yuzu_emu.activities.EmulationActivity")
        install("org.example.mango", "Mango", "org.example.mango.Play")
        install("org.example.plum", "Plum", "org.example.plum.Play")
        install("org.example.shy", "Shy", "org.example.shy.Play", open = false)
        Store.init(ctx)
        SystemPrefs.init(ctx)
        SystemPrefs.update { it.copy(esDeEmulators = on) }
        return Platforms.all(ctx)
    }

    private fun game(p: Platform) = Game(p, File(Library.romsDir, "switch/Puddle Patrol.nsp"), "Puddle Patrol", null)

    @Test fun fromTheFilesToTheIntent() {
        write(switch + kites)
        val all = platforms()
        val sw = all.first { it.id == "switch" }
        assertEquals("Eden", PlayerChoices.label(sw.players.first()))
        assertEquals(listOf("Mango", "Plum"), sw.players.filter(EsDeEmulators::isFrom).map(PlayerChoices::label))
        assertEquals("Eden", sw.playerFor(game(sw))?.name)
        val mango = sw.players.first(EsDeEmulators::isFrom)
        val shared = android.net.Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/x")
        val i = LaunchIntents.build(mango, game(sw), shared)
        assertEquals(ComponentName("org.example.mango", "org.example.mango.Play"), i.component)
        assertEquals(shared, i.data); assertEquals(game(sw).file.path, i.getStringExtra("path"))
        // A new system, its game's file read for the number it holds.
        val k = all.first { it.id == "kites" }
        val f = File(Library.romsDir, "kites/Red Kite.kt").apply { parentFile!!.mkdirs(); writeText("4120\n") }
        val found = Library.find(all).games.getValue("kites").single()
        assertEquals(f, found.file)
        assertEquals(4120, LaunchIntents.build(k.playerFor(found)!!, found, shared).getIntExtra("id", 0))
        assertEquals(2, EsDeEmulators.report.emulators)
        // Off, or no lists: nothing of it.
        assertFalse(platforms(on = false).any { p -> p.origin != null || p.allPlayers.any(EsDeEmulators::isFrom) })
        lists.deleteRecursively()
        assertFalse(platforms().any { it.origin != null }); assertFalse(EsDeEmulators.report.found)
    }

    @Test fun aChoiceOutlivesTheFiles() {
        write(switch)
        var sw = platforms().first { it.id == "switch" }
        val plum = sw.players.first { it.title == "Plum" }
        SystemPrefs.updateSystem("switch") { it.copy(player = plum.name) }
        assertEquals("Plum", sw.players.first().title); assertEquals("Plum", sw.playerFor(game(sw))?.title)
        write(kites)
        sw = platforms().first { it.id == "switch" }
        assertEquals("Eden", sw.playerFor(game(sw))?.name)
        val said = EsDeText.goneOnce(game(sw), sw.playerFor(game(sw))!!)
        assertTrue(said, said!!.contains("Plum") && said.contains("Eden"))
        assertNull(EsDeText.goneOnce(game(sw), sw.playerFor(game(sw))!!))
        write(switch)
        assertEquals("Plum", platforms().first { it.id == "switch" }.players.first().title)
        SystemPrefs.updateSystem("switch") { it.copy(player = null) }
    }

    private fun settle(ms: Long = 2500) = repeat((ms / 250).toInt()) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(120) }

    private fun save(name: String) {
        rule.waitForIdle()
        val bmp = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(tag: String, name: String, on: Boolean, choice: String? = null, picker: Boolean = false) {
        write(switch)
        SystemPrefs.init(ctx)
        SystemPrefs.updateSystem("switch") { it.copy(player = choice) }
        val sw = platforms(on).first { it.id == "switch" }
        val g = game(sw)
        Libraries.all = listOf(PlatformLibrary(sw, listOf(g), ArtIndex(emptyList(), true, emptyList())))
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        if (picker) EmulatorPicker.open(g)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                        if (picker) EmulatorPickerOverlay()
                        else SystemPage(SystemEntry(sw, listOf(g), null, null, "Nintendo"), maxWidth, maxHeight, {}, {})
                    }
                }
            }
        }
        settle()
        save(name)
        SystemPrefs.updateSystem("switch") { it.copy(player = null) }
        if (picker) EmulatorPicker.close()
    }

    @Test fun pageBefore() = shoot("en", "esde-page-before", on = false)
    @Test fun pageAfter() = shoot("en", "esde-page-after", on = true)
    @Test fun pageArabic() = shoot("ar", "esde-page-after-ar", on = true)
    @Test fun pageJapanese() = shoot("ja", "esde-page-after-ja", on = true)
    @Test fun pageGone() = shoot("en", "esde-page-gone", on = true, choice = "esde:org.example.fig/org.example.fig.Play|Fig")
    @Test fun pickerBefore() = shoot("en", "esde-picker-before", on = false, picker = true)
    @Test fun pickerAfter() = shoot("en", "esde-picker-after", on = true, picker = true)
}
