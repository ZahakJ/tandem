package io.github.zahakj.tandem.ui

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.AppPrefs
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The dock at the end of a list, with more apps than fit one line with their names: square tiles in one line, and the
 * highlighted app's name in a line of its own under them, for every app in turn, with a name longer than the dock and
 * one that would run past its end, left to right and right to left. One picture per language, a strip per app.
 * Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ListDockShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "listdock").apply { mkdirs() }
    private val whole = "com.example.whole"
    private val end = "com.example.end"

    private fun settle(ms: Int = 800) { repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() } }

    private fun install(pkg: String, name: String) {
        val cn = ComponentName(pkg, "$pkg.Main")
        val pm = Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.content.Context>().packageManager)
        pm.addActivityIfNotPresent(cn)
        pm.addIntentFilterForActivity(cn, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        AppPrefs.update(pkg) { it.copy(name = name) }
    }

    private fun light(key: String) { FocusMemory.remember(Route.Home.key, key); Nav.focusTick++ }

    private fun shot(): Bitmap {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val done = java.util.concurrent.CountDownLatch(1)
        android.view.PixelCopy.request(rule.activity.window, bmp, { done.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
        return bmp
    }

    private fun open(lang: String, style: String): List<String> {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        Lang.choose(lang)
        while (Nav.back()) Unit
        Nav.route = Route.Home
        install(whole, "An app whose name is far longer than any dock in a list could ever hold in one single line of it")
        install(end, "Retro Achievements Companion")
        val apps = BuiltInApps.all.take(3).map { it.key } + whole + BuiltInApps.all.drop(3).take(3).map { it.key } + end
        HomeStore.updateSettings { it.copy(dock = apps, showDock = true) }
        Store.updateSettings { it.copy(welcomeDone = true, look = it.look.copy(dockStyle = style, dockCount = 8)) }
        assertEquals("the apps are all on the dock", apps, Dock.pinned(ctx))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                TandemTheme {
                    Box(Modifier.fillMaxSize().background(Palette.Night).padding(20.dp)) { Box(Modifier.width(440.dp)) { DockBar(inList = true) } }
                }
            }
        }
        settle()
        return apps
    }

    private fun run(lang: String, style: String) {
        val apps = open(lang, style)
        val strips = ArrayList<Bitmap>()
        val h = 200
        fun take() { val b = shot(); val w = 1000.coerceAtMost(b.width); strips += Bitmap.createBitmap(b, if (lang == "ar") b.width - w else 0, 0, w, h.coerceAtMost(b.height)); b.recycle() }
        take()
        for (k in apps.map { "app:$it" } + "app:*") { light(k); settle(); take() }
        val out = Bitmap.createBitmap(strips[0].width, strips.sumOf { it.height + 4 }, Bitmap.Config.ARGB_8888)
        out.eraseColor(android.graphics.Color.MAGENTA)
        val c = android.graphics.Canvas(out)
        var y = 0
        for (s in strips) { c.drawBitmap(s, 0f, y.toFloat(), null); y += s.height + 4; s.recycle() }
        File(dir, "$lang-$style.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.recycle()
    }

    /** The apps stand in the middle of the dock: as much room before the first as after the last. */
    @Test fun endsAreEqual() {
        val all = open("en", "bar")
        val wrong = ArrayList<String>()
        for (style in listOf("bar", "shelf", "minimal")) for (count in listOf(1, 3, 5, 8)) {
            HomeStore.updateSettings { it.copy(dock = all.take(count)) }
            Store.updateSettings { it.copy(look = it.look.copy(dockStyle = style)) }
            settle()
            val dock = rule.onNodeWithTag(DOCK_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val tiles = rule.onAllNodesWithTag(DOCK_APP_TAG, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            assertEquals("$style, $count apps and All apps", count + 1, tiles.size)
            if (tiles.map { it.top }.distinct().size != 1) wrong += "$style $count: more than one line"
            val before = tiles.minOf { it.left } - dock.left
            val after = dock.right - tiles.maxOf { it.right }
            if (kotlin.math.abs(before - after) > 1.01f) wrong += "$style $count: $before px before, $after px after"
        }
        assertEquals("the same room at both ends", emptyList<String>(), wrong)
    }

    @Test fun english() = run("en", "bar")
    @Test fun shelf() = run("en", "shelf")
    @Test fun french() = run("fr", "bar")
    @Test fun arabic() = run("ar", "bar")
}
