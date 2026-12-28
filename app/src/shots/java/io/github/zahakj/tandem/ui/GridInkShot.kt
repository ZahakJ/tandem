package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.BatteryShow
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The words in the icon grid's strip (the highlighted item's name, the battery and the clock; with one screen the zoom hint too) over wallpapers that
 * are close to the words' own colour: a light theme's dark words on a dark picture and on a dark video, a dark theme's
 * light words on a bright picture. Each is read from the picture taken: the ink of the words against what is around
 * them has to keep a contrast a person can read. The strips go to `gridink/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class GridInkShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "gridink").apply { mkdirs() }
    private val wrong = ArrayList<String>()
    private val read = ArrayList<String>()
    private val videos = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

    @After fun tidy() { ScreenRoles.hasBottom = true; Charge.sample = null; WallpaperSurfaces.standIn = null; WallClock.now = { System.currentTimeMillis() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(15) }
    }

    /** A wallpaper drawn here: [paint] fills a 960 x 540 picture. As a video it is a file nothing can play, stood in for by the picture. */
    private fun wallpaper(name: String, video: Boolean = false, paint: (Canvas, java.util.Random) -> Unit): String {
        val bmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        paint(Canvas(bmp), java.util.Random(7))
        val f = File(dir, if (video) "$name.mp4" else "$name-wall.png")
        if (video) { f.writeBytes(ByteArray(16)); videos[f.path] = bmp.asImageBitmap() }
        else f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.path
    }

    private fun slope(a: Int, b: Int): (Canvas, java.util.Random) -> Unit = { c, _ -> c.drawRect(0f, 0f, 960f, 540f, Paint().apply { shader = LinearGradient(0f, 0f, 960f, 540f, a, b, Shader.TileMode.CLAMP) }) }

    /** [n] soft-edged patches of [colours] over [ground]: leaves, shapes, blocks. */
    private fun patches(ground: Int, colours: IntArray, n: Int, size: Float, round: Boolean = true): (Canvas, java.util.Random) -> Unit = { c, r ->
        c.drawColor(ground)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(n) {
            p.color = colours[r.nextInt(colours.size)]
            val x = r.nextFloat() * 960f; val y = r.nextFloat() * 540f; val s = size * (0.4f + r.nextFloat())
            if (round) c.drawOval(x - s, y - s * 0.7f, x + s, y + s * 0.7f, p) else c.drawRect(x - s, y - s, x + s, y + s, p)
        }
    }

    private fun luma(p: Int): Float {
        fun ch(v: Int): Float { val c = v / 255f; return if (c <= 0.03928f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat() }
        return 0.2126f * ch(p shr 16 and 255) + 0.7152f * ch(p shr 8 and 255) + 0.0722f * ch(p and 255)
    }

    /** The contrast between the words' ink and what is around them in [r]: the ground is the middle of what is there, the ink whichever end is further from it. */
    private fun contrast(b: Bitmap, r: androidx.compose.ui.geometry.Rect): Float {
        val l = r.left.toInt().coerceIn(0, b.width - 1); val t = r.top.toInt().coerceIn(0, b.height - 1)
        val w = (r.width.toInt()).coerceIn(1, b.width - l); val h = (r.height.toInt()).coerceIn(1, b.height - t)
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, l, t, w, h)
        val v = FloatArray(px.size) { luma(px[it]) }.also { it.sort() }
        val lo = v[(v.size * 0.03f).toInt()]; val hi = v[(v.size * 0.97f).toInt().coerceAtMost(v.size - 1)]
        val mid = v[v.size / 2]
        return maxOf((hi + 0.05f) / (mid + 0.05f), (mid + 0.05f) / (lo + 0.05f))
    }

    private fun words(): List<Pair<String, androidx.compose.ui.geometry.Rect>> {
        val out = ArrayList<Pair<String, androidx.compose.ui.geometry.Rect>>()
        val high = 36f * 369f / 160f
        fun walk(n: SemanticsNode) {
            if (!n.layoutInfo.isPlaced) return
            val said = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            // A line of words is as wide as its place (the name's reaches to the readouts): only the words themselves count.
            val r = n.boundsInRoot.let { b ->
                val l = ArrayList<androidx.compose.ui.text.TextLayoutResult>().also { n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull()
                if (l == null || l.lineCount != 1) b else b.copy(left = b.left + l.getLineLeft(0), right = minOf(b.right, b.left + l.getLineRight(0)))
            }
            if (!said.isNullOrBlank() && r.width > 1f && r.height > 1f && r.bottom <= high + 2 && r.width < 900f) out += said to r
            n.children.forEach { walk(it) }
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    @Test fun wordsHoldOnEveryWallpaper() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        WallpaperSurfaces.standIn = { videos[it.path] }
        Charge.sample = Charge(64, false)
        // Always the same time: with every width the zoom hint before it stands on another spot of the wallpaper. This one had it at 4.4 to 1.
        val then = java.util.GregorianCalendar(2025, java.util.Calendar.JUNE, 14, 12, 39).timeInMillis
        WallClock.now = { then }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "grid", clock = "12", systemBar = false).withBattery(BatteryShow.PERCENT)) }
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                val d = LocalDensity.current
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size(with(d) { 1920.toDp() }, with(d) { 1080.toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                }
            }
        }
        settle(5000)
        // Name, theme, wallpaper (null: the theme's own drawn backdrop).
        val cases: List<Triple<String, String, String?>> = listOf(
            // A light theme's pack on a forest: mid and dark greens, busy.
            Triple("forest-light-theme", "paper", wallpaper("forest", paint = patches(0xFF2C5A30.toInt(), intArrayOf(0xFF1C3C22.toInt(), 0xFF3F7A3C.toInt(), 0xFF5E9A4A.toInt(), 0xFF24482A.toInt(), 0xFF86B860.toInt()), 900, 26f))),
            Triple("forest-video-light-theme", "paper", wallpaper("forest", video = true, paint = patches(0xFF2C5A30.toInt(), intArrayOf(0xFF1C3C22.toInt(), 0xFF3F7A3C.toInt(), 0xFF5E9A4A.toInt(), 0xFF24482A.toInt(), 0xFF86B860.toInt()), 900, 26f))),
            // Black with a few grey shapes afloat.
            Triple("shapes-on-black", "oled", wallpaper("shapes", paint = patches(0xFF000000.toInt(), intArrayOf(0xFF2A2A2A.toInt(), 0xFF3A3A3A.toInt(), 0xFF1C1C1C.toInt()), 26, 60f))),
            // Autumn: pale sky, orange leaves, dark trunks.
            Triple("autumn", "pastel-night", wallpaper("autumn", paint = patches(0xFFE6D6B4.toInt(), intArrayOf(0xFFE08A2A.toInt(), 0xFFC96A1E.toInt(), 0xFF5A3A28.toInt(), 0xFFF0C070.toInt()), 60, 80f))),
            Triple("bright-dark-theme", "oled", wallpaper("bright", paint = slope(0xFFF4F0DC.toInt(), 0xFFFFFFFF.toInt()))),
            Triple("bright-light-theme", "paper", wallpaper("pale", paint = slope(0xFFE8E4D0.toInt(), 0xFFF6F2E4.toInt()))),
            Triple("dark-light-theme", "paper", wallpaper("dark", paint = slope(0xFF12301A.toInt(), 0xFF2A5030.toInt()))),
            // Every colour from black to white in small blocks.
            Triple("busy", "pastel-night", wallpaper("busy", paint = patches(0xFF808080.toInt(), intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFE03030.toInt(), 0xFF30C060.toInt(), 0xFF3060E0.toInt(), 0xFFF0D030.toInt()), 500, 30f, round = false))),
            Triple("plain-light", "paper", null),
            Triple("plain-dark", "pastel-night", null),
            Triple("plain-oled", "oled", null),
        )
        val strips = ArrayList<Bitmap>()
        // With two screens the zoom hint is on the other one; with one it stands before the battery, read there on the hardest two.
        val hard = setOf("forest-light-theme", "busy")
        // The hint as it comes, a magnifier between its buttons, and in words.
        for ((case, one, words) in cases.map { Triple(it, false, false) } + cases.filter { it.first in hard }.flatMap { listOf(Triple(it, true, false), Triple(it, true, true)) }) {
            val (base, theme, wall) = case
            val name = if (one) "$base-one-screen" + (if (words) "-words" else "") else base
            ScreenRoles.hasBottom = !one
            Store.updateSettings { it.copy(look = it.look.copy(theme = theme, accent = null, hintStyle = if (words) "words" else "icons", wallTop = wall?.let { w -> "file:$w" } ?: "theme")) }
            settle(5000)
            val b = SettingsClarityShot.picture(rule.activity)
            val seen = words()
            val said = seen.map { it.first }
            val clock = said.filter { Regex("\\d+:\\d\\d.*").matches(it) }
            val due = listOf("Comet Courier") + (if (!one) emptyList() else if (words) listOf("L1", "Zoom", "R1") else listOf("L1", "R1")) + "64%"
            if (clock.size != 1 || (said - clock.toSet()).sorted() != due.sorted())
                wrong += "$name: $said in the strip, not the name, the battery and the clock" + if (one) " with the zoom hint" else ""
            // The magnifier is no word: it is what stands between the two buttons.
            val l1 = seen.firstOrNull { it.first == "L1" }?.second; val r1 = seen.firstOrNull { it.first == "R1" }?.second
            val sign = if (one && !words && l1 != null && r1 != null) listOf("the magnifier" to l1.copy(left = l1.right + 14f, right = r1.left - 14f)) else emptyList()
            if (one && !words && sign.none { it.second.width > 20f }) wrong += "$name: no magnifier between the buttons, $sign"
            for ((word, r) in seen + sign) {
                val c = contrast(b, r)
                read += "$name\t$word\t${"%.1f".format(c)}"
                // A picture needs 3 to 1 (WCAG 1.4.11), words 4.5 (1.4.3).
                if (c < if (word == "the magnifier") 3f else 4.5f) wrong += "$name: \"$word\" reads at ${"%.1f".format(c)} to 1"
            }
            File(dir, "$name.png").outputStream().use { o -> Bitmap.createBitmap(b, 0, 0, 1920, 1080).let { top -> top.compress(Bitmap.CompressFormat.PNG, 100, o); top.recycle() } }
            val s = Bitmap.createBitmap(1920, 110, Bitmap.Config.ARGB_8888)
            Canvas(s).drawBitmap(b, Rect(0, 0, 1920, 110), Rect(0, 0, 1920, 110), null)
            b.recycle()
            strips += s
        }
        val sheet = Bitmap.createBitmap(1920, strips.size * 116, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply { drawColor(android.graphics.Color.MAGENTA); strips.forEachIndexed { i, s -> drawBitmap(s, 0f, i * 116f, null) } }
        File(dir, "strips.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "strips.txt").writeText(wrong.joinToString("\n"))
        File(dir, "contrast.tsv").writeText(read.joinToString("\n"))
        assertEquals(emptyList<String>(), wrong)
    }
}
