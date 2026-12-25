package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import androidx.compose.ui.graphics.asImageBitmap
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * One wallpaper picture changed for another, frame by frame: every frame is the old picture, the new one, or the one
 * fading into the other. The ground under a wallpaper is dark and both pictures are bright, so a frame that shows the
 * ground (the new wallpaper put on before its picture is read) falls out of the range between the two and fails.
 * The frames go to `wallpaper/` as one strip.
 *
 * With a theme changed in the same step (a theme pack's wallpaper): the two themes' grounds differ and the wallpaper
 * is veiled with the ground, so the old picture under the new theme's veil is neither picture and fails the same way.
 * A video on either side is stood in for by a picture (nothing here decodes one).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w480dp-h270dp-land-mdpi")
class WallpaperHoldShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "wallpaper").apply { mkdirs() } }

    private fun picture(name: String, a: Int, b: Int): String {
        // Big enough that reading it takes longer than a frame.
        val bmp = Bitmap.createBitmap(3840, 2160, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, 3840f, 2160f, Paint().apply { shader = LinearGradient(0f, 0f, 3840f, 2160f, a, b, Shader.TileMode.CLAMP) })
        val f = File(dir, "$name.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f.path
    }

    private fun frame(): Bitmap {
        val bmp = SettingsClarityShot.picture(rule.activity)
        return bmp
    }

    private fun samples(b: Bitmap): IntArray = IntArray(40) { i -> b.getPixel(b.width * (1 + i % 8) / 9, b.height * (1 + i / 8) / 6) }

    private fun settle() = repeat(30) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(40) }

    /** A video file that can't be played, and the picture shown for it. */
    private fun video(name: String, a: Int, b: Int): String {
        val bmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(0f, 0f, 960f, 540f, Paint().apply { shader = LinearGradient(0f, 0f, 960f, 540f, a, b, Shader.TileMode.CLAMP) })
        val f = File(dir, "$name.mp4")
        f.writeBytes(ByteArray(16))
        videos[f.path] = bmp.asImageBitmap()
        return f.path
    }

    private val videos = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

    @After fun done() { WallpaperSurfaces.standIn = null; WallpaperSurfaces.standInWait = 0L }

    private fun luma(c: androidx.compose.ui.graphics.Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

    /**
     * A theme pack changed for another, wallpaper and all, with the icon grid's strip over it (StripInk): the new
     * wallpaper is slow to come, and until its own fade starts the strip's inks, its shade and the colour of its words
     * are what they were. Then each goes to its new value one way, never back and forth. [dark]: from a dark theme
     * on a dark wallpaper to a light one on a bright wallpaper; the other way round otherwise.
     */
    private fun strip(tag: String, dark: Boolean, videoBefore: Boolean = false, videoAfter: Boolean = false) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        WallpaperSurfaces.standIn = { videos[it.path] }
        WallpaperSurfaces.standInWait = 500L
        val deep = intArrayOf(0xFF101820.toInt(), 0xFF203040.toInt()); val pale = intArrayOf(0xFFF4F0DC.toInt(), 0xFFFFFFFF.toInt())
        fun make(name: String, c: IntArray, video: Boolean) = if (video) video(name, c[0], c[1]) else picture(name, c[0], c[1])
        val one = make("$tag-one", if (dark) deep else pale, videoBefore)
        val two = make("$tag-two", if (dark) pale else deep, videoAfter)
        fun put(path: String, theme: String) = Store.updateSettings { it.copy(reduceMotion = false, look = it.look.copy(theme = theme, accent = null, wallTop = "file:$path", wallDim = 0.35f)) }
        put(one, if (dark) "oled" else "paper")
        var inks: StripInks? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TandemTheme {
                Themes.Driver()
                androidx.compose.runtime.CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Top) {
                    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
                        Wallpaper(ScreenSlot.Top, Palette.Lavender)
                        val now = rememberStripInks()
                        inks = now
                        StripShade(now, Modifier.fillMaxSize(0.3f))
                        androidx.compose.material3.Text("Comet Courier  64%  10:10", Modifier.padding(12.dp), color = now.start, style = now.style(androidx.compose.material3.MaterialTheme.typography.titleMedium, atEnd = false))
                    }
                }
            }
        }
        settle()
        fun wall(b: Bitmap) = b.getPixel(b.width / 2, b.height * 4 / 5)
        val first = frame()
        val before = wall(first)
        first.recycle()
        class Seen(val start: Float, val end: Float, val shade: Float, val shadow: Float, val wall: Int)
        fun seen(b: Bitmap) = inks!!.let { Seen(luma(it.start), luma(it.end), it.shade, it.shadow(false)?.let { s -> luma(s.color) * s.color.alpha } ?: -1f, wall(b)) }
        val was = frame().let { b -> seen(b).also { b.recycle() } }
        put(two, if (dark) "paper" else "oled")
        val frames = ArrayList<Bitmap>()
        val all = ArrayList<Seen>()
        repeat(120) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            if (it % 6 == 5) Thread.sleep(30)
            val b = frame()
            all += rule.runOnUiThread<Seen> { seen(b) }
            if (it % 2 == 0) frames += b else b.recycle()
        }
        settle()
        val faults = ArrayList<String>()
        fun far(a: Int, b: Int) = intArrayOf(16, 8, 0).any { Math.abs((a shr it and 255) - (b shr it and 255)) > 1 }
        val starts = all.indexOfFirst { far(it.wall, before) }
        if (starts < 4) faults += "the wallpaper was not slow to come (its fade began at frame $starts)"
        if (Math.abs(all.last().start - was.start) < 0.3f) faults += "the ink did not change (${was.start} to ${all.last().start})"
        val names = listOf("the name's ink", "the readout's ink", "the shade", "the words' shadow")
        fun of(s: Seen) = floatArrayOf(s.start, s.end, s.shade, s.shadow)
        for (k in names.indices) {
            val v = all.map { of(it)[k] }
            val early = (0 until (starts - 3).coerceAtLeast(0)).firstOrNull { Math.abs(v[it] - of(was)[k]) > 0.01f }
            if (early != null) faults += "${names[k]} changed at frame $early, before the wallpaper's fade at $starts (${of(was)[k]} to ${v[early]})"
            val steps = v.zipWithNext { a, b -> b - a }.filter { Math.abs(it) > 0.004f }
            if (steps.any { it > 0 } && steps.any { it < 0 }) faults += "${names[k]} went back and forth (${v.joinToString(" ") { "%.2f".format(it) }})"
        }
        File(dir, "$tag-strip.tsv").writeText("frame\tname\treadout\tshade\tshadow\twall\n" + all.mapIndexed { i, s -> "$i\t${s.start}\t${s.end}\t${s.shade}\t${s.shadow}\t${Integer.toHexString(s.wall)}" }.joinToString("\n"))
        val film = Bitmap.createBitmap(240 * 15, 135 * 4, Bitmap.Config.ARGB_8888)
        Canvas(film).apply { frames.forEachIndexed { n, f -> drawBitmap(f, null, android.graphics.Rect(240 * (n % 15), 135 * (n / 15), 240 * (n % 15 + 1), 135 * (n / 15 + 1)), null); f.recycle() } }
        File(dir, "$tag-strip.png").outputStream().use { film.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(faults.joinToString("\n"), faults.isEmpty())
    }

    @Test fun stripDarkToLight() = strip("strip-dark-to-light", dark = true)

    @Test fun stripLightToDark() = strip("strip-light-to-dark", dark = false)

    @Test fun stripToVideo() = strip("strip-to-video", dark = true, videoAfter = true)

    @Test fun stripFromVideo() = strip("strip-from-video", dark = false, videoBefore = true)

    private fun change(tag: String, slot: ScreenSlot, themes: Boolean = false, videoBefore: Boolean = false, videoAfter: Boolean = false) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        WallpaperSurfaces.standIn = { videos[it.path] }
        val one = if (videoBefore) video("$tag-one", 0xFFFFC878.toInt(), 0xFFFF8CC8.toInt()) else picture("$tag-one", 0xFFFFC878.toInt(), 0xFFFF8CC8.toInt())
        val two = if (videoAfter) video("$tag-two", 0xFF78C8FF.toInt(), 0xFFC8FF8C.toInt()) else picture("$tag-two", 0xFF78C8FF.toInt(), 0xFFC8FF8C.toInt())
        val dim = if (themes) 0.35f else 0f
        fun put(path: String, theme: String) = Store.updateSettings {
            val look = if (themes) it.look.copy(theme = theme, accent = null) else it.look
            it.copy(reduceMotion = false, look = if (slot == ScreenSlot.Top) look.copy(wallTop = "file:$path", wallDim = dim) else look.copy(wallBottom = "file:$path", wallDim = dim))
        }
        put(one, "oled")
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Themes.Driver(); Box(Modifier.fillMaxSize().background(Palette.NightDeep)) { Wallpaper(slot, Palette.Lavender) } } }
        settle()
        val before = samples(frame())
        put(two, "paper")
        val frames = ArrayList<Bitmap>()
        repeat(90) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
            if (it % 6 == 5) Thread.sleep(30)
            frames += frame()
        }
        settle()
        val after = samples(frame())
        assertTrue("the wallpaper did not change", (0 until 40).any { before[it] != after[it] })
        val faults = ArrayList<String>()
        frames.forEachIndexed { n, f ->
            val s = samples(f)
            for (i in 0 until 40) for (shift in intArrayOf(16, 8, 0)) {
                val a = before[i] shr shift and 255; val b = after[i] shr shift and 255; val c = s[i] shr shift and 255
                if (c < minOf(a, b) - 14 || c > maxOf(a, b) + 14) { faults += "frame $n: neither wallpaper at sample $i ($c, between $a and $b)"; break }
            }
        }
        val strip = Bitmap.createBitmap(240 * 15, 135 * 6, Bitmap.Config.ARGB_8888)
        Canvas(strip).apply { frames.forEachIndexed { n, f -> drawBitmap(f, null, android.graphics.Rect(240 * (n % 15), 135 * (n / 15), 240 * (n % 15 + 1), 135 * (n / 15 + 1)), null) } }
        File(dir, "$tag-frames.png").outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(faults.distinct().take(12).joinToString("\n"), faults.isEmpty())
    }

    @Test fun topScreen() = change("top", ScreenSlot.Top)

    @Test fun bottomScreen() = change("bottom", ScreenSlot.Bottom)

    @Test fun themeTop() = change("theme-top", ScreenSlot.Top, themes = true)

    @Test fun themeBottom() = change("theme-bottom", ScreenSlot.Bottom, themes = true)

    @Test fun themeFromVideo() = change("theme-from-video", ScreenSlot.Top, themes = true, videoBefore = true)

    @Test fun themeToVideo() = change("theme-to-video", ScreenSlot.Top, themes = true, videoAfter = true)
}
