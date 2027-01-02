package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.SemanticsMatcher
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** The banner frame by frame, over a thousand full pictures: a class of its own, or one process would need more memory than it gets. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class BannerFramesShot : BannerHome() {
    private var taken = 0

    /** A picture's memory lies outside of Java, so nothing clears it away by itself before there are gigabytes of it. */
    private fun picture(): Bitmap {
        if (++taken % 24 == 0) { System.gc(); System.runFinalization() }
        return shot()
    }

    /** How clearly the banner's edge stands on what is behind it, 0 to 255: next to nothing where there is none. */
    private fun edge(b: Bitmap): Float {
        val (l, t, r, e) = listOf(379, 97, 1541, 361)
        fun far(x: Int, y: Int, u: Int, v: Int): Int {
            val a = b.getPixel(x, y); val c = b.getPixel(u, v)
            return listOf(16, 8, 0).sumOf { kotlin.math.abs((a shr it and 255) - (c shr it and 255)) }
        }
        val all = ArrayList<Int>()
        for (y in t + 60..e - 60 step 6) { all += far(l + 9, y, l - 9, y); all += far(r - 9, y, r + 9, y) }
        for (x in l + 60..r - 60 step 12) { all += far(x, t + 9, x, t - 9); all += far(x, e - 9, x, e + 9) }
        return all.average().toFloat() / 3f
    }

    /** Every frame of a step has a banner: the one before until the next one is drawn. */
    @Test fun noFrameWithoutABanner() {
        open()
        val order = IconGridStore.config.order.filter { it.isNotEmpty() }
        rule.runOnUiThread { IconGridStore.update { it.copy(order = listOf("s:snes", "s:gba") + it.order) } }
        settle(2500)
        val log = StringBuilder()
        val bad = ArrayList<String>()
        val steps = listOf("s:snes", widget("clock"), widget("battery"), widget("greeting"), widget("continue"), widget("upnext"), order.first { it in tools }, tools.last(), "tandem:upnext")
        for (from in steps) for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT)) {
            go(from); settle(800)
            val at = ArrayList<Float>()
            picture().let { at += edge(it); it.recycle() }
            press(code)
            repeat(40) {
                rule.mainClock.advanceTimeByFrame(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle()
                picture().let { at += edge(it); it.recycle() }
            }
            settle(900)
            val rest = picture().let { b -> edge(b).also { b.recycle() } }
            val to = FocusMemory.get(home)
            val name = "$from to $to"
            log.appendLine("$name: ${at.joinToString(" ") { "%.0f".format(java.util.Locale.ROOT, it) }}, at rest %.0f".format(java.util.Locale.ROOT, rest))
            val least = minOf(at.first(), rest) * 0.4f
            assertTrue("$name: no banner to look at: ${at.first()}, $rest", least > 1.2f)
            at.indexOfFirst { it < least }.takeIf { it >= 0 }?.let { bad += "$name: none in frame $it" }
        }
        File(dir, "frames.txt").writeText(log.toString())
        assertEquals(emptyList<String>(), bad)
    }

    private fun frame() { rule.mainClock.advanceTimeByFrame(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle() }

    private fun layers(): List<BannerLayer> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(BannerLayerKey), useUnmergedTree = true).fetchSemanticsNodes().map { it.config[BannerLayerKey] }

    /** Steps close after each other, also into a fade: two banners at most, each that began to come in goes on to its end, and always one there. */
    @Test fun stepsIntoAFade() {
        open()
        val bad = ArrayList<String>()
        val log = StringBuilder()
        val right = KeyEvent.KEYCODE_DPAD_RIGHT; val left = KeyEvent.KEYCODE_DPAD_LEFT
        // Frames between two presses; 0: 80 ms into each fade.
        for (gap in listOf(0, 10, 14, 19, 25)) for (from in listOf("clock", "greeting")) {
            go(widget(from)); settle(900)
            var before = emptyMap<BannerLayer, Float>()
            var n = 0
            fun look() {
                frame(); n++
                val now = layers().associateWith { it.alpha.value }
                val at = "gap $gap from $from, frame $n"
                log.appendLine("$at: ${now.entries.joinToString { "${it.key.item.key} %.2f".format(java.util.Locale.ROOT, it.value) }}")
                if (now.size > 2) bad += "$at: ${now.size} layers"
                if (now.values.none { it > 0.999f }) bad += "$at: none whole"
                for ((l, a) in now) if (a > 0f && a < 1f && before[l].let { it != null && it > 0f && a <= it }) bad += "$at: ${l.item.key} stands at $a"
                before = now
                val b = picture(); val e = edge(b); b.recycle()
                if (e < 6f) bad += "$at: no banner, $e"
            }
            for (code in listOf(right, right, right, left, right, left, left)) {
                press(code)
                if (gap > 0) repeat(gap) { look() } else {
                    var waited = 0
                    while (layers().none { it.alpha.value > 0f && it.alpha.value < 1f } && waited++ < 60) look()
                    repeat(5) { look() }
                }
            }
            repeat(60) { look() }
            val last = layers()
            if (last.size != 1 || last[0].item.key != FocusMemory.get(home)) bad += "gap $gap from $from: at rest ${last.map { it.item.key }}"
        }
        File(dir, "layers.txt").writeText(log.toString())
        assertEquals(emptyList<String>(), bad.take(20))
    }

    /** Of the banner, how much is [color]. */
    private fun onBanner(color: Int): Int {
        val b = picture()
        var n = 0
        for (y in 97 until 361 step 2) for (x in 379 until 1541 step 2) { val p = b.getPixel(x, y); if (listOf(16, 8, 0).all { kotlin.math.abs((p shr it and 255) - (color shr it and 255)) < 14 }) n++ }
        b.recycle()
        return n
    }

    /** The game on the banner is hidden while it is highlighted: a game's own tile, and a widget's game. */
    @Test fun aHiddenGameLeavesTheBanner() {
        open()
        val pink = 0xFFFF10C0.toInt()
        val art = File(rule.activity.cacheDir, "pink-hero.png")
        art.outputStream().use { Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).apply { eraseColor(pink) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val own = Libraries.games.last()
        val played = Collections.continuePlaying().first()
        assertTrue(own.key != played.key)
        rule.runOnUiThread {
            for (g in listOf(own, played)) Store.update(g.key) { it.copy(hero = art.path, screenshot = null, titleScreen = null) }
            IconGridStore.update { it.copy(order = listOf("game:${own.key}") + it.order, added = it.added + "game:${own.key}") }
        }
        settle(2500)
        for ((key, g) in listOf("game:${own.key}" to own, widget("continue") to played)) {
            go(key); settle(2500)
            val n = onBanner(pink)
            assertTrue("$key: its picture is there first: $n", n > 5000)
            rule.runOnUiThread { Store.update(g.key) { it.copy(hidden = true) } }
            Snapshot.sendApplyNotifications()
            for (i in 1..70) { frame(); assertEquals("$key: frame $i after it was hidden", 0, onBanner(pink)) }
        }
    }
}
