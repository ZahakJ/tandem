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

    private fun list(): List<Triple<String, String, String>> = kotlinx.serialization.json.Json.parseToJsonElement(File("../scripts/pictures.json").readText()).let { it as kotlinx.serialization.json.JsonObject }
        .getValue("pictures").let { it as kotlinx.serialization.json.JsonArray }.flatMap { p ->
            fun s(e: Any?) = (e as kotlinx.serialization.json.JsonPrimitive).content
            val o = p as kotlinx.serialization.json.JsonObject
            (o.getValue("lang") as kotlinx.serialization.json.JsonArray).map { Triple(s(o["page"]), s(it), s(o["screen"])) }
        }

    @Test fun everyPage() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        PictureStage.prepare(ctx)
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
        val pages = list().map { it.first to it.second }.distinct()
        assertEquals("pages nobody asks for", emptySet<String>(), PictureStage.names - pages.map { it.first }.toSet())
        for ((page, tag) in pages) {
            rule.runOnUiThread { PictureStage.show(rule.activity, page, tag) }
            settle(6000)
            val b = SettingsClarityShot.picture(rule.activity)
            File(dir, "$page-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            b.recycle()
            assertNull("$page $tag", PictureStage.wrongGames())
        }
        Store.updateSettings { io.github.zahakj.tandem.data.Settings() }
    }
}
