package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Selected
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
import kotlin.math.abs

/**
 * A game's card on the lower screen over made-up art, at rest and while the highlight steps: its words read on any art,
 * nothing with an edge shows while it comes and goes, and no dark comes over a game that needs none. Pictures in `card/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CardWordsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "card").apply { mkdirs() } }
    private val story = "Pip finds a warm lamp under the old bridge and carries it home through the reeds. Every light on the way has a small story of its own, and the night is longer than it looks."
    private var at by mutableStateOf(0)
    private val said = StringBuilder()

    private fun art(kind: String): File {
        val w = 1240; val h = 1080
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun disc(x: Float, y: Float, r: Float, color: Long) { p.color = color.toInt(); c.drawCircle(x, y, r, p) }
        when (kind) {
            "flames" -> {
                c.drawColor(0xFFF08A1E.toInt())
                for (i in 0 until 9) { val x = i * 155f; p.color = (if (i % 2 == 0) 0xFFFFE23A else 0xFFFFF6B8).toInt()
                    c.drawPath(android.graphics.Path().apply { moveTo(x - 110, h.toFloat()); quadTo(x - 60, 520f, x + 20, 240f + i % 3 * 120); quadTo(x + 70, 640f, x + 120, h.toFloat()); close() }, p) }
                for (i in 0 until 4) disc(170f + i * 300, 760f + i % 2 * 130, 105f, 0xFFFCE6D8)
            }
            "pale" -> c.drawColor(0xFFF7F3EC.toInt())
            "dim" -> { c.drawColor(0xFF4A5570.toInt()); for (i in 0 until 6) disc(i * 230f, 380f + i % 3 * 220, 120f, 0xFF38425C) }
            else -> { c.drawColor(0xFF10131F.toInt()); for (i in 0 until 6) disc(i * 230f, 380f + i % 3 * 220, 120f, 0xFF1C2440) }
        }
        return File(dir, "art-$kind.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun open(kinds: List<String>, tag: String = "en", theme: String? = null, slot: ScreenSlot = ScreenSlot.Bottom, lettered: Boolean = false) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        ArtLights.clear()
        val some = Libraries.all.orEmpty().flatMap { it.games }.filter { it.meta.logo != null }.take(kinds.size)
        Store.updateAll(some.mapIndexed { i, g -> g.key to { m: io.github.zahakj.tandem.data.GameMeta ->
            m.copy(hero = art(kinds[i]).path, box = null, screenshot = null, logo = m.logo.takeIf { !lettered }, description = story, playSeconds = 0, playCount = 0, lastPlayed = 0, year = 2021)
        } }.toMap())
        Store.updateSettings { it.copy(welcomeDone = true, reduceMotion = false, look = it.look.copy(kenBurns = false).let { l -> if (theme != null) l.copy(theme = theme) else l }) }
        val games = some.map { g -> Libraries.all.orEmpty().flatMap { it.games }.first { it.key == g.key } }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Themes.Driver()
            CompositionLocalProvider(LocalLayoutDirection provides Lang.layoutDirection) {
                SwapStage(slot) { TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { SpotlightView(Selected.GameItem(games[at])) } } }
            }
        }
        step(50, 60)
    }

    private fun step(ms: Long, times: Int) = repeat(times) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); Thread.sleep(15) }
    private fun shot() = SettingsClarityShot.picture(rule.activity)
    private fun save(b: Bitmap, name: String) = File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun say(s: String) { println(s); said.append(s).append('\n') }

    private fun square(b: Bitmap, x0: Int, y0: Int, side: Int): Color {
        var r = 0f; var g = 0f; var bl = 0f
        for (j in 0 until side) for (i in 0 until side) { val p = b.getPixel((x0 + i).coerceIn(0, b.width - 1), (y0 + j).coerceIn(0, b.height - 1)); r += p shr 16 and 255; g += p shr 8 and 255; bl += p and 255 }
        val n = side * side * 255f
        return Color(r / n, g / n, bl / n)
    }

    /** The least contrast of the words' white (0.9) on the ground right beside them: before the first letter and past the last. */
    private fun contrast(b: Bitmap, words: String, rtl: Boolean, wide: Boolean): Float {
        val r = rule.onNode(hasText(words, substring = true), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val d = rule.density.density
        val side = (4 * d).toInt()
        val near = 22 * d
        val far = if (wide) minOf(b.width * 0.58f, 540 * d) + near else b.width - near
        val xs = listOf(near - side - 1, far + 1).map { if (rtl) b.width - it - side else it }
        var least = 99f
        var y = r.top.toInt().coerceAtLeast(0)
        while (y + side <= minOf(r.bottom.toInt(), b.height)) { for (x in xs) { val u = square(b, x.toInt(), y, side); least = minOf(least, Contrast.ratio(Contrast.over(Color.White.copy(alpha = 0.9f), u), u)) }; y += side }
        return least
    }

    private fun rest(kind: String, name: String, tag: String = "en", theme: String? = null, slot: ScreenSlot = ScreenSlot.Bottom, wide: Boolean = false, lettered: Boolean = false) {
        open(listOf(kind), tag, theme, slot, lettered)
        val b = shot(); save(b, "rest-$name")
        val facts = contrast(b, "2021", tag == "ar", wide); val tale = contrast(b, story.take(20), tag == "ar", wide)
        say("card at rest: $name facts %.2f, story %.2f".format(facts, tale))
        File(dir, "said-rest-$name.txt").writeText(said.toString())
        assertEquals("$name: facts $facts, story $tale", true, facts >= 4.5f && tale >= 4.5f)
    }

    /** The ground beside the words, between the edge and their first letter. */
    private fun ground(b: Bitmap): Float { var s = 0f; var n = 0; for (y in (b.height * 0.66f).toInt() until (b.height * 0.84f).toInt() step 6) for (x in 6 until 40 step 4) { s += light(b.getPixel(x, y)); n++ }; return s / n }
    private fun light(p: Int) = (p shr 16 and 255) * 0.2126f + (p shr 8 and 255) * 0.7152f + (p and 255) * 0.0722f
    /** The sharpest step in light across the line where the words' layer begins. */
    private fun edge(b: Bitmap): Float { val x = (22 * rule.density.density).toInt(); return (b.height * 0.55f).toInt().until((b.height * 0.86f).toInt()).step(5).maxOf { y -> abs(light(b.getPixel(x - 9, y)) - light(b.getPixel(x - 2, y))) } }

    @OptIn(InternalComposeTracingApi::class)
    private fun composed(what: () -> Unit): Int {
        var n = 0
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { n++ }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = true
        })
        try { what() } finally {
            Composer.setTracer(object : CompositionTracer { override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}; override fun traceEventEnd() {}; override fun isTraceInProgress() = false })
        }
        return n
    }

    private fun strip(name: String, frames: List<Pair<Int, Bitmap>>) {
        val w = 413; val h = 360; val across = 5
        val out = Bitmap.createBitmap(w * across, h * ((frames.size + across - 1) / across), Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 20f; setShadowLayer(4f, 0f, 0f, 0xFF000000.toInt()) }
        frames.forEachIndexed { i, (ms, b) -> val x = i % across * w; val y = i / across * h; c.drawBitmap(b, null, android.graphics.Rect(x, y, x + w - 3, y + h - 3), p); c.drawText("$ms ms", x + 8f, y + 24f, p) }
        save(out, name)
    }

    /** One step to [to] (measured before), filmed: what is under the words the whole way, and the sharpest edge beside them. */
    private fun film(name: String, to: Int, from: Float, rests: Float, wrong: ArrayList<String>) {
        at = to
        val seen = ArrayList<String>(); val frames = ArrayList<Pair<Int, Bitmap>>()
        var low = 999f; var high = 0f; var sharp = 0f
        for (i in 1..45) {
            step(33, 1)
            val b = shot(); val g = ground(b)
            low = minOf(low, g); high = maxOf(high, g); sharp = maxOf(sharp, edge(b))
            seen += "%d:%.0f".format(i * 33, g)
            if (i <= 12 || i % 11 == 0) frames += i * 33 to b
        }
        strip("strip-$name", frames)
        say("card $name: edge %.1f, ground %s".format(sharp, seen.joinToString(" ")))
        if (low < minOf(from, rests) - 4f) wrong += "$name: as dark as $low, between $from and $rests"
        // One frame of the change-over is a little lighter, as with no shade (146 over 141): the art is still a little larger.
        if (high > maxOf(from, rests) + 8f) wrong += "$name: as bright as $high, between $from and $rests"
        // The art itself slides in past the line: 11 and 17 with no shade at all.
        if (sharp > 12f) wrong += "$name: an edge of $sharp beside the words"
    }

    @Test fun steps() {
        open(listOf("pale", "dim", "flames", "dark"))
        val rests = ArrayList<Float>()
        for (i in 0..3) { at = i; step(50, 50); rests += ground(shot()) }
        say("card rests: " + rests.joinToString(" ") { "%.0f".format(it) })
        val wrong = ArrayList<String>()
        at = 0; step(50, 50); film("bright-to-dim", 1, rests[0], rests[1], wrong)
        step(50, 30); film("dim-to-bright", 0, rests[1], rests[0], wrong)
        // A run past all of them, a step every 130 ms.
        step(50, 30)
        val run = ArrayList<Pair<Int, Bitmap>>()
        var ms = 0; var sharp = 0f
        for (to in listOf(1, 2, 3, 0, 1)) { at = to; repeat(4) { step(33, 1); ms += 33; val b = shot(); sharp = maxOf(sharp, edge(b)); run += ms to b } }
        repeat(5) { step(99, 1); ms += 99; run += ms to shot() }
        strip("strip-run", run)
        say("card run: edge %.1f".format(sharp))
        step(50, 50)
        for ((a, to) in listOf(0 to 1, 1 to 0, 0 to 3, 3 to 2)) { at = a; step(50, 50); say("card composed per step $a to $to: " + composed { at = to; step(33, 60) }) }
        File(dir, "said-steps.txt").writeText(said.toString())
        assertEquals(emptyList<String>(), wrong)
    }

    /** Seen for the first time the shade comes in by itself, once, and never goes past where it rests. */
    @Test fun firstSight() {
        open(listOf("dark", "pale"))
        at = 1
        val seen = (1..50).map { step(33, 1); ground(shot()) }
        say("card first sight: " + seen.joinToString(" ") { "%.0f".format(it) })
        File(dir, "said-first.txt").writeText(said.toString())
        assertEquals("darker than at rest on the way", true, seen.drop(12).min() >= seen.last() - 4f)
    }

    @After fun tidy() = Lang.choose("en")

    @Test fun flames() = rest("flames", "flames")
    @Test fun flamesArabic() = rest("flames", "flames-ar", "ar")
    @Test fun named() = rest("flames", "named", lettered = true)
    @Test fun pale() = rest("pale", "pale")
    @Test fun dim() = rest("dim", "dim")
    @Test fun dark() = rest("dark", "dark")
    @Test fun lightTheme() = rest("dark", "light-theme", theme = BuiltInThemes.list.first { !it.dark }.id)
    @Config(qualifiers = "w960dp-h540dp-land-320dpi") @Test fun wide() = rest("flames", "wide", slot = ScreenSlot.Top, wide = true)
    @Config(qualifiers = "w960dp-h540dp-land-320dpi") @Test fun wideArabic() = rest("flames", "wide-ar", "ar", slot = ScreenSlot.Top, wide = true)
    @Config(qualifiers = "w640dp-h480dp-land-mdpi") @Test fun small() = rest("flames", "small", wide = true)
}
