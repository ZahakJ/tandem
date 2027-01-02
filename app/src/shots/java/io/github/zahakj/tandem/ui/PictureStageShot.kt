package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Every page of scripts/pictures.json as PictureStage puts it up, both screens side by side: what the handheld will be
 * asked for, looked over before it is. The pictures themselves come from a handheld (scripts/pictures.mjs). Only with
 * `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class PictureStageShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "stage").apply { mkdirs() } }
    private val raw by lazy { File(dir, "raw").apply { mkdirs() } }

    @After fun over() {
        rule.runOnUiThread { PictureStage.show(rule.activity, "settings-home", "en") }
        settle(1000)
        while (Nav.back()) Unit
        SettingsClarityShot.fresh()
    }

    private fun settle(ms: Int) {
        repeat(ms / 100) {
            Snapshot.sendApplyNotifications()
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10)
        }
    }

    /** What Tandem takes for installed: it reads the list once and then hears of changes, which a test has none of. */
    @Suppress("UNCHECKED_CAST")
    private fun known(apps: Set<String>) = rule.runOnUiThread {
        (io.github.zahakj.tandem.Emulators::class.java.getDeclaredField("installed\$delegate").apply { isAccessible = true }.get(io.github.zahakj.tandem.Emulators) as androidx.compose.runtime.MutableState<Set<String>>).value = apps
    }

    private fun install(pkg: String) {
        val pm = org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.content.Context>().packageManager)
        pm.installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; name = pkg } })
        val main = android.content.ComponentName(pkg, "$pkg.Main")
        // An icon of its own making: a plain tile, no app's real one.
        val icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(icon).drawRoundRect(android.graphics.RectF(6f, 6f, 90f, 90f), 22f, 22f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = if (pkg.startsWith("com.retro")) 0xFF6C7BD9.toInt() else 0xFF5BBF9A.toInt() })
        val own = ApplicationProvider.getApplicationContext<android.content.Context>()
        pm.setApplicationIcon(pkg, if (pkg.endsWith(".tandem")) own.getDrawable(io.github.zahakj.tandem.R.mipmap.ic_launcher) else android.graphics.drawable.BitmapDrawable(ApplicationProvider.getApplicationContext<android.content.Context>().resources, icon))
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
    }

    private fun list(): List<Triple<String, String, String>> = kotlinx.serialization.json.Json.parseToJsonElement(File("../scripts/pictures.json").readText()).let { it as kotlinx.serialization.json.JsonObject }
        .getValue("pictures").let { it as kotlinx.serialization.json.JsonArray }.filter { "from" !in (it as kotlinx.serialization.json.JsonObject) }.flatMap { p ->
            fun s(e: Any?) = (e as kotlinx.serialization.json.JsonPrimitive).content
            val o = p as kotlinx.serialization.json.JsonObject
            (o.getValue("lang") as kotlinx.serialization.json.JsonArray).map { Triple(s(o["page"]), s(it), s(o["screen"])) }
        }

    /** The Y menu alone: ten rows, and no arrow under the last. */
    @Test fun gameMenu() = draw(setOf("game-menu"))

    @Test fun everyPage() = draw(null)

    private fun draw(some: Set<String>?) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        PictureStage.prepare(ctx, roms = Library.romsDir)
        Libraries.all = Library.scan(Platforms.load(ctx))
        assertNull(PictureStage.wrongGames())
        assertEquals(PictureStage.titles.sorted(), PictureStage.titles.sorted().distinct())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) {
                        SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } }
                    }
                }
            }
        }
        settle(4000)
        // A few pages alone, for trying one out: their names in scripts/pictures.only, one to a line.
        val only = some ?: File("../scripts/pictures.only").takeIf { it.isFile }?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() }
        val pages = list().map { it.first to it.second }.distinct().filter { only == null || it.first in only }
        if (only == null) assertEquals("pages nobody asks for", emptySet<String>(), PictureStage.names - pages.map { it.first }.toSet())
        for ((page, tag) in pages) {
            // A system's page shows emulators that are there: two made-up installs, for that page alone.
            val there = if (page == "system-page" || page == "systems") listOf("me.magnum.melondualds", "com.retroarch.aarch64") else if (page == "system-memory") listOf("app.tidepool", "app.driftwood", "io.github.zahakj.tandem") else emptyList()
            there.forEach(::install)
            known(there.toSet())
            // System shows the handheld it is on: made-up figures instead.
            if (page.startsWith("system-m") || page.startsWith("system-s")) Libraries.games.first { it.title == "Coral Quest" }.let { g -> SystemShot().run { if (page == "system-memory") fakeMemory(g) else fakeStorage(g) } }
            rule.runOnUiThread { PictureStage.show(rule.activity, page, tag) }
            // Covers a home has not shown before stay away until it is put up again.
            // Covers this page has not shown before are there when it is put up again.
            if (page == "system-memory" || page == "folders" || page == "home-carousel" || page == "home-spotlight" || page == "home-coral" || page == "home-one-row" || page == "search") {
                settle(4000); repeat(10) { Thread.sleep(100); settle(100) }
                // A home of icons keeps the tiles it has: another page in between, so that they are made anew.
                if (page == "home-coral" || page == "home-one-row") { rule.runOnUiThread { PictureStage.show(rule.activity, "settings-home", tag) }; settle(2000) }
                rule.runOnUiThread { PictureStage.show(rule.activity, page, tag) }
            }
            settle(if (page == "art-set-system") 20000 else 6000)
            // Covers are read off the main thread, in their own time: two real seconds for the last of them.
            repeat(if (only != null) 150 else 20) { Thread.sleep(100); settle(100) }
            if (page == "art-set-system") println("ART-SETS " + File(ctx.cacheDir, "art-sets").walkTopDown().filter { it.isFile }.map { it.name }.toList())
            val b = SettingsClarityShot.picture(rule.activity)
            File(dir, "$page-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // Each screen by itself too, at the handheld's own size and under the names scripts/pictures.mjs converts.
            for ((screen, from, wide) in listOf(Triple("top", 0, 1920), Triple("bottom", 1920, 1240))) {
                val one = Bitmap.createBitmap(b, from, 0, wide, b.height)
                File(raw, "$page-$tag-$screen.png").outputStream().use { one.compress(Bitmap.CompressFormat.PNG, 100, it) }
                one.recycle()
            }
            b.recycle()
            assertNull("$page $tag", PictureStage.wrongGames())
            there.filter { it != ctx.packageName }.forEach { org.robolectric.Shadows.shadowOf(ctx.packageManager).deletePackage(it) }
            if (there.isNotEmpty()) known(emptySet())
        }
        Store.updateSettings { io.github.zahakj.tandem.data.Settings() }
    }
}
