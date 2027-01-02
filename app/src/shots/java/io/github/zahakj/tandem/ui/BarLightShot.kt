package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onNodeWithTag
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** The highlight of the top bar's round icons: on every ground, and moving, frame by frame. Pictures in `barlight/`. */
class BarLightShot : OneScreenPages() {
    private val out by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "barlight").apply { mkdirs() } }
    private val full = listOf("shop", "plaza", "achievements", "journal", "gallery", "upnext", "settings")
    private val marks = mapOf("achievements" to BarLive("3 new", badge = 3), "gallery" to BarLive("12 new", badge = 12), "journal" to BarLive("25m today"), "settings" to BarLive(null, dot = true))

    private fun frame() {
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(16); rule.waitForIdle()
    }

    private fun take(name: String, high: Int) {
        val b = SettingsClarityShot.picture(rule.activity)
        val cut = Bitmap.createBitmap(b, 0, 0, (size.w * dot).toInt(), (minOf(high, size.h) * dot).toInt())
        File(out, "$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cut.recycle(); b.recycle()
    }

    private fun home(layout: String, theme: String, wall: String = "theme", lang: String = "en", ids: List<String> = full, on: String? = "achievements", more: (io.github.zahakj.tandem.data.Look) -> io.github.zahakj.tandem.data.Look = { it }) {
        go(layout, lang, then = {
            barSample = marks
            val w = if (wall == "theme") wall else "file:" + WordsOnArt.art(out, wall).path
            Store.updateSettings { it.copy(look = more(it.look.copy(theme = theme, homeLayout = layout, barIcons = ids, wallTop = w))) }
        }) { if (on != null) light(on) }
        settle(1500)
    }

    private fun light(id: String) { Selection.current = Selected.Bar(id); TopBarFocus.returnTo = id; Nav.focusTick++ }

    private fun key(code: Int, action: Int, repeat: Int = 0) = rule.runOnUiThread {
        val now = android.os.SystemClock.uptimeMillis()
        Selection.holding(action == KeyEvent.ACTION_DOWN && repeat > 0)
        rule.activity.dispatchKeyEvent(KeyEvent(now, now, action, code, repeat))
    }

    @org.junit.After fun plain() { barSample = null }

    private fun place(id: String) = rule.onNodeWithTag("bar:$id", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun Bitmap.at(x: Float, y: Float): Color = Color(getPixel(x.toInt().coerceIn(0, width - 1), y.toInt().coerceIn(0, height - 1)))

    private val dark by lazy { Themes.all.first { it.dark }.id }

    /** The homes the bar stands on and the walls behind it. */
    private val grounds by lazy { listOf(
        Triple("carousel", dark, "theme"), Triple("carousel", "paper", "theme"), Triple("carousel", dark, "flames"), Triple("carousel", dark, "pale"), Triple("grid", dark, "theme"), Triple("grid", dark, "flames"),
        Triple("grid", dark, "pale"), Triple("grid", "paper", "theme"), Triple("grid", "paper", "flames"), Triple("grid", "paper", "night"), Triple("prism", dark, "flames"), Triple("prism", "paper", "pale"),
    ) }

    /**
     * Lit, the disc stands out 3 to 1 from what is beside its light, or its glyph from it; its light only ever fades on the way out
     * (a line round the icon would come back brighter), and all of it is inside the screen.
     */
    private fun measure(name: String, id: String, wrong: ArrayList<String>, said: ArrayList<String>) {
        val b = SettingsClarityShot.picture(rule.activity)
        val box = place(id); val r = box.width / 2
        val c = box.center
        if (box.top < 0.5f) wrong += "$name: cut, its top is at ${box.top}"
        // Down and to both sides, off the corner where the count of new things is.
        val rays = listOf(115, 135, 155, 200, 225).map { Math.toRadians(it.toDouble()) }.map { a -> { k: Float -> b.at(c.x + r * k * kotlin.math.cos(a).toFloat(), c.y + r * k * kotlin.math.sin(a).toFloat()) } }
        fun mean(k: Float) = rays.map { it(k) }.let { l -> Color(l.sumOf { it.red.toDouble() }.toFloat() / l.size, l.sumOf { it.green.toDouble() }.toFloat() / l.size, l.sumOf { it.blue.toDouble() }.toFloat() / l.size) }
        val fill = mean(0.86f); val ground = mean(1.62f)
        val apart = contrast(fill, ground)
        said += "%s: disc to ground %.1f".format(name, apart)
        // The counts lie clear of the icon beside them, and whole on the screen.
        for ((a, next) in listOf("achievements" to "journal", "gallery" to "upnext")) {
            val n = rule.onNodeWithTag("bar-new:$a", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot; val o = place(next)
            val gap = kotlin.math.hypot(maxOf(0f, o.center.x - (n.right - n.height / 2)), o.center.y - n.center.y) - n.height / 2 - o.width / 2
            said += "%s: %s's count %.1f dp from the next".format(name, a, gap / dot)
            if (gap < dot || n.top < 0f) wrong += "$name: $a's count at $n, the next at $o"
        }
        if (apart < 3f) wrong += "$name: the disc stands out %.2f".format(apart)
        fun far(a: Color, z: Color) = kotlin.math.abs(a.red - z.red) + kotlin.math.abs(a.green - z.green) + kotlin.math.abs(a.blue - z.blue)
        val way = (0..14).map { far(mean(1.06f + it * 0.035f), fill) }
        // Back towards the disc's own colour on the way out: something stands round it there.
        val back = way.indices.drop(1).maxOf { i -> way.take(i).max() - way[i] }
        said += "%s: back %.2f".format(name, back)
        if (back > 0.45f) wrong += "$name: something stands round it (%.2f), $way".format(back)
        b.recycle()
    }

    private fun every(s: Size, tag: String) {
        size = s
        open()
        val wrong = ArrayList<String>(); val said = ArrayList<String>()
        for ((layout, theme, wall) in grounds) {
            home(layout, theme, wall)
            val name = "$tag $layout $theme $wall"
            take(name.replace(' ', '-'), 130)
            measure(name, "achievements", wrong, said)
        }
        File(out, "$tag.txt").writeText((said + "---" + wrong).joinToString("\n"))
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun everyGround() = every(Size(832, 468), "wide")
    @Test fun everyGroundSmall() = every(Size(640, 480), "small")

    /** What the player can choose: each highlight style, its thickness and zoom, one colour for all, quiet icons; large words, Arabic, two screens' small ones. */
    @Test fun everyChoice() {
        size = Size(832, 468)
        open()
        for (theme in listOf(dark, "paper")) {
            for (h in HighlightStyle.entries) { home("carousel", theme) { it.copy(highlight = h.id) }; take("style-$theme-${h.id}", 110) }
            home("carousel", theme) { it.copy(highlight = "outline", highlightThickness = 8f) }; take("style-$theme-outline-thick", 110)
            home("carousel", theme) { it.copy(highlight = "glow", highlightThickness = 8f) }; take("style-$theme-glow-thick", 110)
            home("carousel", theme) { it.copy(focusScale = 1f) }; take("style-$theme-nozoom", 110)
            home("carousel", theme) { it.copy(highlightColor = "accent") }; take("style-$theme-accent", 110)
            home("carousel", theme) { it.copy(barButtons = "muted") }; take("style-$theme-muted", 110)
        }
        home("carousel", dark, lang = "ar") ; take("arabic-carousel", 130)
        home("grid", dark, lang = "ar"); take("arabic-grid", 130)
        size = Size(832, 468, 1.3f); settle(500); home("carousel", dark); take("large-carousel", 130); home("grid", dark); take("large-grid", 130)
        size = Size(640, 480, 1.3f); settle(500); home("carousel", dark); take("large-small", 130)
        size = nova; settle(500); home("carousel", dark); take("nova-carousel", 130); home("grid", "paper"); take("nova-grid", 130)
    }

    /** Along the bar: the rows under it stay as they are, and the one the highlight left is as it was. */
    @Test fun along() {
        size = Size(832, 468)
        open()
        for ((n, c) in listOf("carousel" to "en", "grid" to "en", "carousel" to "ar").withIndex()) {
            home(c.first, dark, lang = c.second, on = null)
            val count = rule.onNodeWithTag("bar-new:achievements", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center.x - place("achievements").center.x
            assertTrue("$c: the count is at $count of the icon", if (c.second == "ar") count < -8 * dot else count > 8 * dot)
            val dir = "along-$n"
            var i = 0
            fun run(frames: Int, press: () -> Unit = {}) { press(); repeat(frames) { frame(); take("$dir/%03d".format(i++), 130) } }
            val go = if (c.second == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            val back = if (c.second == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            run(20) { rule.runOnUiThread { light("plaza") } }
            settle(800)
            fun under(): IntArray { val b = SettingsClarityShot.picture(rule.activity); val y = (54 * dot).toInt(); val w = (size.w * dot).toInt(); val h = (110 * dot).toInt(); return IntArray(w * h).also { b.getPixels(it, 0, w, 0, y, w, h); b.recycle() } }
            val before = under()
            run(3) { key(go, KeyEvent.ACTION_DOWN) }; run(15) { key(go, KeyEvent.ACTION_UP) }
            settle(600)
            assertEquals("one step", Selected.Bar("achievements"), Selection.current)
            val after = under()
            val moved = before.indices.count { i -> listOf(0, 8, 16).any { kotlin.math.abs((before[i] shr it and 255) - (after[i] shr it and 255)) > 12 } } // what drifts behind the home changes by less
            // Held, and back.
            key(go, KeyEvent.ACTION_DOWN)
            run(6)
            for (k in 1..6) run(4) { key(go, KeyEvent.ACTION_DOWN, k) }
            run(18) { key(go, KeyEvent.ACTION_UP) }
            settle(600)
            assertEquals("to the end", Selected.Bar("settings"), Selection.current)
            key(back, KeyEvent.ACTION_DOWN); run(5); for (k in 1..4) run(4) { key(back, KeyEvent.ACTION_DOWN, k) }; run(15) { key(back, KeyEvent.ACTION_UP) }
            // A held, then away from it, so that nothing opens; and down to the page.
            run(8) { key(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_DOWN) }
            run(16) { key(go, KeyEvent.ACTION_DOWN); key(go, KeyEvent.ACTION_UP) }
            run(24) { key(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN); key(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_UP) }
            assertTrue("$c: $moved points under the bar changed", moved < 400)
            assertTrue("$c: it let go", !TopBarFocus.held)
        }
    }

    /** Its Y menu open, the icon it is about stays lit; on a neighbor's turn it is at rest. */
    @Test fun litBesideItsMenu() {
        size = Size(832, 468)
        open()
        home("grid", dark, on = "upnext")
        fun disc(): Color { val b = SettingsClarityShot.picture(rule.activity); val r = place("upnext"); return b.at(r.center.x, r.center.y + r.height * 0.42f).also { b.recycle() } }
        val lit = disc()
        rule.runOnUiThread { Panels.openAppMenu("tandem:upnext") }
        for (i in 0 until 12) { frame(); take("menu/%03d".format(i), 300) }
        settle(1000); take("menu/end", 468)
        val beside = disc()
        rule.runOnUiThread { Panels.close() }
        settle(1200)
        key(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN); key(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_UP); settle(800)
        val rest = disc()
        assertTrue("lit $lit, at rest $rest", contrast(lit, rest) > 3f)
        assertTrue("beside its menu $beside, lit $lit", contrast(beside, lit) < 1.6f)
    }

    /** With Reduce motion everything is there in the first frame after the press. */
    @Test fun still() {
        size = Size(832, 468)
        open()
        home("carousel", dark, on = "plaza") { it }
        Store.updateSettings { it.copy(reduceMotion = true) }
        settle(500)
        val x = place("plaza").left.toInt() - 20; val w = (place("plaza").width * 6).toInt()
        fun bar(): IntArray { val b = SettingsClarityShot.picture(rule.activity); return IntArray(w * (52 * dot).toInt()).also { b.getPixels(it, 0, w, x, 0, w, (52 * dot).toInt()); b.recycle() } }
        key(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN); key(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_UP)
        frame(); frame()
        val first = bar(); settle(800); val end = bar()
        Store.updateSettings { it.copy(reduceMotion = false) }
        assertEquals("nothing still moves", 0, first.indices.count { first[it] != end[it] })
    }
}
