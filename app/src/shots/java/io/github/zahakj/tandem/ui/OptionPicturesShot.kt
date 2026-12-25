package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every option of every row of Make it yours, as the card draws it: each value's picture is drawn at the card's size
 * and every two values of a row are compared, pixel by pixel. A pair that barely differs is flagged: that option does
 * not explain itself. Run at a morning and an evening time, with no games and with some, moving and with Reduce
 * motion, on every home layout. Writes options/<run>.tsv and a strip of pictures per row. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The Thor's top screen in dp, so what depends on its width (columns of games) is as it is there.
@Config(sdk = [34], qualifiers = "w832dp-h468dp-land-xhdpi")
class OptionPicturesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "options").apply { mkdirs() }

    // The card's picture on the Thor: 174 by 62 dp at twice the density.
    private val scale = 2f
    private val w = 174
    private val h = 62

    /** Its theme, clock and games are app-wide: none of them stays for the next shot. */
    @org.junit.After fun tidy() {
        Store.updateSettings { Settings() }
        SettingsClarityShot.fresh()
    }

    private var picture by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var turn by mutableIntStateOf(0)

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pfs = Platforms.all(ctx)
        val names = listOf("switch" to "Tears of the Kingdom", "psp" to "Crisis Core", "gba" to "Minish Cap", "n3ds" to "A Link Between Worlds", "snes" to "Super Metroid", "psx" to "Final Fantasy IX")
        Libraries.all = names.mapNotNull { (id, title) ->
            val p = pfs.firstOrNull { it.id == id } ?: return@mapNotNull null
            PlatformLibrary(p, List(4) { i -> Game(p, File(Library.romsDir, "$id/$title $i.rom"), if (i == 0) title else "$title ${i + 1}", null) }, ArtIndex(emptyList(), true, emptyList()))
        }
    }

    private fun shoot(): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val full = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(full))
        return Bitmap.createBitmap(full, 0, 0, (w * scale).toInt(), (h * scale).toInt()).also { full.recycle() }
    }

    /** [draw] at the card's size, at two moments (a picture that moves is caught moving), one beside the other. */
    private fun render(draw: @Composable () -> Unit): Bitmap {
        picture = draw; turn++
        // The first frame after a change still holds what was drawn before it.
        rule.mainClock.advanceTimeBy(100); shoot().recycle()
        rule.mainClock.advanceTimeBy(800)
        val a = shoot()
        rule.mainClock.advanceTimeBy(1300)
        val b = shoot()
        val out = Bitmap.createBitmap(a.width * 2, a.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).apply { drawBitmap(a, 0f, 0f, null); drawBitmap(b, a.width.toFloat(), 0f, null) }
        return out
    }

    /** The share of pixels that differ plainly between [a] and [b]. */
    private fun differ(a: Bitmap, b: Bitmap): Float {
        val n = a.width * a.height
        val pa = IntArray(n).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val pb = IntArray(n).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        var d = 0
        for (i in 0 until n) {
            val x = pa[i]; val y = pb[i]
            val m = maxOf(Math.abs((x shr 16 and 255) - (y shr 16 and 255)), Math.abs((x shr 8 and 255) - (y shr 8 and 255)), Math.abs((x and 255) - (y and 255)))
            if (m > 24) d++
        }
        return d.toFloat() / n
    }

    private fun rows(): List<SettingRow> = StudioCatalog.parts.values.flatten().distinctBy { it.en }
    private fun row(en: String): SettingRow? = rows().firstOrNull { it.en == en }

    private class Value(val id: String, val bmp: Bitmap)

    /** Every value of the row [en] as a picture: a choice's options, a switch off and on, a number at its two ends and its middle. */
    private fun values(en: String): Pair<String, List<Value>> {
        val r = row(en) ?: return "gone" to emptyList()
        val look = r.optionLook
        val art = r.optionArt
        val flip = Pictures.toggles[en]
        return when {
            r.options != null && look != null -> "choice" to r.options.map { (id, _) -> Value(id, render { look(id) }) }
            r.options != null && art != null -> "choice-art" to r.options.map { (id, _) -> Value(id, render { Box(Modifier.size(40.dp)) { art(id, Palette.Text) } }) }
            r.options != null -> "choice-none" to emptyList()
            r.toggle != null && flip != null -> "switch" to listOf(false, true).map { on -> Value(if (on) "on" else "off", render { flip(on) }) }
            r.toggle != null -> "switch-none" to emptyList()
            r.slider != null && r.preview != null -> {
                val saved = Store.allSettings
                fun step(right: Boolean, times: Int) { repeat(times) { (if (right) row(en)?.onRight else row(en)?.onLeft)?.invoke(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }; rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
                fun shot(name: String) = Value(name, render { row(en)?.preview?.invoke() })
                step(false, 60)
                val low = shot("least")
                val n = Dials.of[en]?.count ?: 12
                step(true, n / 2)
                val mid = shot("middle")
                step(true, 60)
                val high = shot("most")
                Store.updateSettings { saved }
                rule.waitForIdle()
                "number" to listOf(low, mid, high)
            }
            r.slider != null -> "number-none" to emptyList()
            else -> "door" to emptyList()
        }
    }

    private fun strip(name: String, values: List<Value>) {
        if (values.isEmpty()) return
        val pad = 8; val cap = 26
        val cw = values[0].bmp.width; val ch = values[0].bmp.height
        val out = Bitmap.createBitmap(pad + values.size * (cw + pad), ch + cap + pad * 2, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(0xFF202028.toInt())
        val text = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 18f; isAntiAlias = true }
        values.forEachIndexed { i, v ->
            val x = pad + i * (cw + pad)
            c.drawBitmap(v.bmp, x.toFloat(), pad.toFloat(), null)
            c.drawText(v.id.take(40), x.toFloat(), (pad + ch + 20).toFloat(), text)
        }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun run(name: String, hour: Int, games: Boolean, change: (Settings) -> Settings, layouts: List<String> = StudioPlan.layouts) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        WallClock.now = { java.util.GregorianCalendar(2025, java.util.Calendar.MARCH, 3, hour, 5).timeInMillis }
        if (games) library() else Libraries.all = emptyList()
        Store.updateSettings { change(it.copy(reduceMotion = false, look = io.github.zahakj.tandem.data.Look())) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
                TandemTheme {
                    Themes.Driver()
                    settingsCatalog()
                    Box(Modifier.fillMaxSize().background(Palette.Night)) {
                        Box(Modifier.size(w.dp, h.dp).background(Palette.NightDeep), contentAlignment = Alignment.Center) {
                            key(turn) { picture?.invoke() }
                        }
                    }
                }
            }
        }
        val out = StringBuilder("run\tlayout\trow\tkind\tvalues\tleast\tpair\tflag\n")
        val seen = HashSet<String>()
        for (layout in layouts) {
            Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }
            rule.mainClock.advanceTimeBy(1200)
            rule.waitForIdle()
            // The home as the harness has it: no picture for a wallpaper, motion held or not.
            val s = StudioPlan.State(layout, picture = false, still = Store.allSettings.reduceMotion)
            for (en in rows().map { it.en }) {
                if (!StudioPlan.offers(en, s) || en in StudioPlan.heard) continue
                val (kind, vs) = values(en)
                var least = 1f
                var pair = ""
                // "As the theme has it" is one of the other values by design: not a pair to tell apart.
                fun own(v: Value) = v.id.isEmpty() || v.id == "theme"
                for (i in vs.indices) for (j in i + 1 until vs.size) {
                    if (own(vs[i]) || own(vs[j])) continue
                    val d = differ(vs[i].bmp, vs[j].bmp)
                    if (d < least) { least = d; pair = vs[i].id + " = " + vs[j].id }
                }
                val flag = when {
                    vs.isEmpty() -> if (kind.endsWith("none")) "NO-PICTURE" else ""
                    least < 0.01f -> "SAME"
                    least < 0.03f -> "close"
                    else -> ""
                }
                out.append("$name\t$layout\t$en\t$kind\t${vs.joinToString(",") { it.id }}\t${"%.4f".format(least)}\t$pair\t$flag\n")
                val file = en.replace(Regex("[^A-Za-z0-9]+"), "-")
                if (flag == "SAME" || flag == "close") strip("$name-$layout-$file-$flag", vs)
                else if (seen.add(en)) strip("$name-$layout-$file", vs)
                vs.forEach { it.bmp.recycle() }
            }
        }
        File(dir, "$name.tsv").writeText(out.toString())
    }

    @Test fun morningNoGames() = run("morning-empty", 9, games = false, change = { it })

    @Test fun eveningGamesStill() = run("evening-games-still", 21, games = true, change = { it.copy(reduceMotion = true, look = it.look.copy(theme = "paper")) })

    @Test fun eveningGamesMoving() = run("evening-games", 21, games = true, change = { it }, layouts = listOf("grid", "shelves"))
}
