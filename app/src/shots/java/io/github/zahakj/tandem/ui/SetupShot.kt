package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.EmulatorGets
import io.github.zahakj.tandem.EmulatorPicks
import io.github.zahakj.tandem.Emulators
import io.github.zahakj.tandem.Handheld
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.setup.Setup
import io.github.zahakj.tandem.ui.setup.ShelfLike
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Every question of the first setup, as each kind of handheld shows it. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class SetupShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "setup").apply { mkdirs() } }

    /** Its (top) screen in pixels and its density; [two]: with a Thor's lower screen. */
    private enum class On(val w: Int, val h: Int, val density: Float, val two: Boolean = false, val font: Float = 1f) {
        Two(1920, 1080, 369f / 160f, true), Wide(1920, 1080, 2.5f), Four(1280, 960, 2f), Small(640, 480, 1.2f), Low(1280, 720, 1.67f),
        /** Small ones with large text. */
        Large(1138, 854, 2f, font = 1.3f), Large4(1280, 960, 2f, font = 1.3f)
    }

    private fun settle(ms: Int) = repeat(ms / 100) {
        Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(6)
    }

    private fun put(of: Any, name: String, value: Any?) {
        val f = of.javaClass.getDeclaredField("$name\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(null) as MutableState<Any?>).value = value
    }

    @After fun over() {
        if (Setup.open) { Store.updateSettings { it.copy(reduceMotion = true) }; Setup.later() }
        Setup.like = null
        ShelfLike.systems = null; ShelfLike.counts = emptyMap(); ShelfLike.last = null; ShelfLike.reading = null
        EmulatorGets.show(); EmulatorSetup.reset(); EmulatorSetup.like = null; put(Emulators, "installed", emptySet<String>())
        ScreenRoles.hasBottom = true
        Lang.choose("en")
        SettingsClarityShot.fresh()
    }

    @Composable
    private fun Screen(w: Int, h: Int, d: Float, font: Float = 1f, content: @Composable () -> Unit) {
        val here = android.content.res.Configuration(LocalConfiguration.current).apply { screenWidthDp = (w / d).toInt(); screenHeightDp = (h / d).toInt(); densityDpi = (d * 160).toInt(); fontScale = font }
        CompositionLocalProvider(LocalConfiguration provides here, LocalDensity provides Density(d, font), LocalLibraryGuest provides true) {
            Box(Modifier.size((w / d).dp, (h / d).dp).clipToBounds()) { content() }
        }
    }

    /** [found]: how many systems the shelf has found, for the questions about the games. */
    private fun shoot(name: String, step: Setup.Step, on: On, lang: String = "en", found: Int = 0, reading: Boolean = false, installed: Set<String> = emptySet(), like: Setup.Like = Setup.Like(), half: Int = 0, every: Int = 0, calm: Boolean = false, then: () -> Unit = {}) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        val libs = Libraries.all
        Store.updateSettings { it.copy(welcomeDone = false, whatsNew = false, autoImportDone = true, cocoonSetupDone = true, reduceMotion = calm) }
        Lang.choose(lang)
        ScreenRoles.hasBottom = on.two; ScreenRoles.plainSecond = false
        put(Emulators, "installed", installed + "com.android.vending")
        EmulatorGets.show(); EmulatorSetup.reset(); EmulatorSetup.like = Handheld(34, 16, true, on.two)
        if (step <= Setup.Step.Folder) {
            val all = Platforms.all(ctx).filter { it.source == null }
            val order = EmulatorPicks.load(ctx).popular
            val some = (order.mapNotNull { id -> all.firstOrNull { it.id == id } } + all.filter { it.id !in order && !it.isApps }).take(found)
            ShelfLike.systems = all to order
            ShelfLike.counts = some.mapIndexed { i, p -> p.id to (i * 7) % 31 + 1 }.toMap()
            ShelfLike.last = File("/storage/emulated/0/ROMs/gb/Paper Lantern.gb")
            ShelfLike.reading = reading
        }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.activity.setContent {
            Row(Modifier.fillMaxSize().background(Color.Black)) {
                Screen(on.w, on.h, on.density, on.font) {
                    Themes.Driver()
                    SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                }
                if (on.two) Screen(1240, 1080, on.density) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
            }
        }
        settle(1500)
        rule.runOnUiThread { Libraries.all = libs; Setup.like = like; Setup.begin(ctx, step) }
        if (every > 0) return sheet("${on.name.lowercase()}-$name-motion", on, every)
        settle(2500)
        rule.runOnUiThread { then() }
        // Halfway into the next question: nothing of it may be cut while it fades in.
        settle(if (half > 0) half else 1500)
        // The guide shows the layout that is highlighted, not the home on its way there.
        if (name == "guide") {
            var n = 0
            while (Store.settings.look.homeLayout != "grid" && n++ < 20) { Thread.sleep(100); settle(500) }
            org.junit.Assert.assertEquals("grid", Store.settings.look.homeLayout)
            settle(3000)
        }
        if (half == 0) org.junit.Assert.assertEquals(step, Setup.step)
        val full = SettingsClarityShot.picture(rule.activity)
        val w = on.w + if (on.two) 1240 else 0
        val x = if (rule.activity.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) full.width - w else 0
        File(dir, "${on.name.lowercase()}-$name-$lang.png").outputStream().use { Bitmap.createBitmap(full, x, 0, w, on.h).compress(Bitmap.CompressFormat.PNG, 100, it) }
        // For the guide, each screen on its own.
        if (name.startsWith("guide")) for ((n, from, wide) in if (on.two) listOf(Triple("setup-layout", 0, on.w), Triple("setup-layout-bottom", on.w, 1240)) else listOf(Triple("setup-layout-one", 0, on.w)))
            File(dir, "guide").apply { mkdirs() }.resolve("$n-$lang.png").outputStream().use { Bitmap.createBitmap(full, x + from, 0, wide, on.h).compress(Bitmap.CompressFormat.PNG, 100, it) }
        full.recycle()
    }

    /** Twelve moments of what moves, [every] ms apart, four in a row. */
    private fun sheet(name: String, on: On, every: Int) {
        settle(600)
        val w = on.w + if (on.two) 1240 else 0
        val cell = android.graphics.Rect(0, 0, w * 300 / on.h, 300)
        val all = Bitmap.createBitmap(cell.width() * 4, 900, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(all)
        val smooth = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        for (i in 0 until 12) {
            val full = SettingsClarityShot.picture(rule.activity)
            val small = Bitmap.createScaledBitmap(Bitmap.createBitmap(full, 0, 0, w, on.h), cell.width(), cell.height(), true)
            canvas.drawBitmap(small, (i % 4 * cell.width()).toFloat(), (i / 4 * 300).toFloat(), smooth)
            full.recycle(); small.recycle()
            settle(every)
        }
        File(dir, "$name.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
        all.recycle()
    }

    private val backup by lazy { File(System.getProperty("java.io.tmpdir"), "cocoon_backup_2026-03-12_09-01-59").apply { mkdirs() } }
    private val withCocoon get() = Setup.Like(cocoon = Setup.Cocoon(backup, null))

    private fun files(on: On, lang: String = "en") = shoot("1-files", Setup.Step.Files, on, lang, like = Setup.Like(files = false, folder = false))
    private fun folder(on: On, lang: String = "en", found: Int = 6, reading: Boolean = true) = shoot("2-folder-$found" + if (reading) "" else "-done", Setup.Step.Folder, on, lang, found, reading, like = Setup.Like(folder = false))
    private fun cocoon(on: On, lang: String = "en") = shoot("3-cocoon", Setup.Step.Cocoon, on, lang, like = withCocoon)
    private fun home(on: On, lang: String = "en") = shoot("4-home", Setup.Step.Home, on, lang)
    private fun covers(on: On, lang: String = "en") = shoot("5-covers", Setup.Step.Covers, on, lang)
    private fun emus(on: On, lang: String = "en", installed: Set<String> = emptySet(), name: String = "6-emus", then: () -> Unit = {}) = shoot(name, Setup.Step.Emulators, on, lang, installed = installed, then = then)
    private fun resume(on: On, lang: String = "en") = shoot("7-resume", Setup.Step.Resume, on, lang)
    private fun panel(on: On, lang: String = "en") = shoot("8-panel", Setup.Step.Panel, on, lang)
    private fun homescreen(on: On, lang: String = "en") = shoot("9-homescreen", Setup.Step.HomeScreen, on, lang)

    /** The guide's pictures (scripts/pictures.json). */
    private fun guide(on: On, lang: String) = shoot("guide", Setup.Step.Home, on, lang) { Setup.pick(0, 0) }
    @Test fun guideTwo() = guide(On.Two, "en")
    @Test fun guideTwoAr() = guide(On.Two, "ar")
    @Test fun guideOne() = guide(On.Wide, "en")
    @Test fun guideOneAr() = guide(On.Wide, "ar")

    /** Back from the covers to the layouts and themes, while they fade in: the rings are whole. */
    private fun half(on: On, lang: String = "en") = shoot("half", Setup.Step.Covers, on, lang, half = 300) { Setup.back() }
    @Test fun half2() = half(On.Two)
    @Test fun halfW() = half(On.Wide)
    @Test fun half4() = half(On.Four)
    @Test fun halfAr() = half(On.Two, "ar")

    /** The game of the questions about playing, as it goes on: paused and taken up again, left with the Home button. */
    private fun game(step: Setup.Step, on: On, every: Int) = shoot(step.name.lowercase(), step, on, every = every)
    @Test fun gamePauses2() = game(Setup.Step.Resume, On.Two, 500)
    @Test fun gamePausesW() = game(Setup.Step.Resume, On.Wide, 500)
    @Test fun gamePauses4() = game(Setup.Step.Resume, On.Four, 500)
    @Test fun gameGoesHome2() = game(Setup.Step.HomeScreen, On.Two, 400)
    @Test fun gameHops2() = game(Setup.Step.Panel, On.Two, 100)
    @Test fun gameStill2() = shoot("still-resume", Setup.Step.Resume, On.Two, calm = true)
    @Test fun gameStillW() = shoot("still-resume", Setup.Step.Resume, On.Wide, calm = true)
    @Test fun gameStillLow() = shoot("still-resume", Setup.Step.Resume, On.Low, calm = true)
    @Test fun gameStill4() = shoot("still-resume", Setup.Step.Resume, On.Four, calm = true)
    @Test fun gameStillPlays2() = shoot("still-panel", Setup.Step.Panel, On.Two, calm = true)
    @Test fun resumeLow() = resume(On.Low)
    @Test fun homescreenLow() = homescreen(On.Low)
    @Test fun homescreen4() = homescreen(On.Four)
    @Test fun homescreenS() = homescreen(On.Small)

    @Test fun files2() = files(On.Two)
    @Test fun folder2() = folder(On.Two)
    @Test fun folder2None() = folder(On.Two, found = 0, reading = false)
    @Test fun folder2One() = folder(On.Two, found = 1, reading = false)
    @Test fun folder2Four() = folder(On.Two, found = 4, reading = false)
    @Test fun folder2Eleven() = folder(On.Two, found = 11, reading = false)
    @Test fun folder2Thirty() = folder(On.Two, found = 30, reading = false)
    @Test fun cocoon2() = cocoon(On.Two)
    @Test fun home2() = home(On.Two)
    @Test fun covers2() = covers(On.Two)
    @Test fun emus2() = emus(On.Two)
    @Test fun emus2Which() = emus(On.Two, name = "6-emus-which") { Setup.take(rule.activity, 0) }
    @Test fun resume2() = resume(On.Two)
    @Test fun panel2() = panel(On.Two)
    @Test fun homescreen2() = homescreen(On.Two)

    @Test fun filesW() = files(On.Wide)
    @Test fun folderW() = folder(On.Wide)
    @Test fun cocoonW() = cocoon(On.Wide)
    @Test fun homeW() = home(On.Wide)
    @Test fun coversW() = covers(On.Wide)
    @Test fun emusW() = emus(On.Wide)
    @Test fun emusWWhich() = emus(On.Wide, name = "6-emus-which") { Setup.take(rule.activity, 0) }
    @Test fun resumeW() = resume(On.Wide)
    @Test fun homescreenW() = homescreen(On.Wide)

    @Test fun files4() = files(On.Four)
    @Test fun folder4() = folder(On.Four)
    @Test fun home4() = home(On.Four)
    @Test fun covers4() = covers(On.Four)
    @Test fun emus4() = emus(On.Four)
    @Test fun resume4() = resume(On.Four)

    @Test fun filesS() = files(On.Small)
    @Test fun folderS() = folder(On.Small)
    @Test fun homeS() = home(On.Small)
    @Test fun coversS() = covers(On.Small)
    @Test fun emusS() = emus(On.Small)
    @Test fun resumeS() = resume(On.Small)

    @Test fun emusL() = emus(On.Large)
    @Test fun emusArL() = emus(On.Large, "ar")
    @Test fun emusArL4() = emus(On.Large4, "ar")
    @Test fun homeArL() = home(On.Large, "ar")
    @Test fun coversArL() = covers(On.Large, "ar")
    @Test fun resumeArL() = resume(On.Large, "ar")

    @Test fun filesAr() = files(On.Two, "ar")
    @Test fun homeAr() = home(On.Two, "ar")
    @Test fun emusAr() = emus(On.Two, "ar")
    @Test fun coversArW() = covers(On.Wide, "ar")
    @Test fun emusArW() = emus(On.Wide, "ar")
    @Test fun resumeFr() = resume(On.Two, "fr")
    @Test fun resumeFrW() = resume(On.Wide, "fr")
    @Test fun resumeEsS() = resume(On.Small, "es")
    @Test fun emusJa() = emus(On.Two, "ja")
}
