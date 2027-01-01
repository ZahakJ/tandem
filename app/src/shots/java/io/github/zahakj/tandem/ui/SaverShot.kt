package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.HomeSettings
import io.github.zahakj.tandem.data.HomeStore
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/** Every screensaver on the top screen, the bottom one and a device with one screen, on a made-up library. Only with `-Ptandem.shots[=folder]`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SaverShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val clock = WallClock.now

    @After fun over() { WallClock.now = clock; saverPlans = kotlinx.coroutines.Dispatchers.Default }

    /** [saver] [seconds] into its run at [hour] o'clock. */
    private fun shoot(name: String, saver: Saver, bottom: Boolean = false, alone: Boolean = false, hour: Int = 22, seconds: Int = 40, tag: String = "en", density: Float = if (bottom) 2.3f else 369f / 160f) {
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        WallClock.now = { Calendar.getInstance().apply { set(2025, Calendar.JUNE, 14, hour, 41, 0) }.timeInMillis }
        val run = SaverRun(saver, SaverRun.pick().sortedBy { it.title }, head = seconds * 1000L)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density), LocalInScreensaver provides true) {
                TandemTheme { SaverStage(run, bottom, alone) }
            }
        }
        repeat(14) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(80) }
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "savers").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * An hour of [saver], a picture every twenty seconds: `<name>-hour.png` is how much of it each place was bright (white:
     * all of it), `hour.txt` the longest any place stayed bright and the largest part of the hour. The veil is counted out.
     * Counted [from] that many dp down: the art of all made-up games has its sun in the same place above.
     */
    private fun hour(name: String, saver: Saver, bottom: Boolean = false, alone: Boolean = false, from: Int = 0) {
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        val w = if (bottom) 468 else 832; val h = if (bottom) 538 else 468
        val games = SaverRun.pick().sortedBy { it.title }
        val step = 20
        var at by androidx.compose.runtime.mutableIntStateOf(0)
        val evening = Calendar.getInstance().apply { set(2025, Calendar.JUNE, 14, 22, 0, 0) }.timeInMillis
        WallClock.now = { evening + at * step * 1000L }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            // Inside the theme, which sets a density of its own.
            TandemTheme { CompositionLocalProvider(LocalDensity provides Density(1f), LocalInScreensaver provides true) {
                // The window gives its own size to whatever comes first, so the small screen stands in a box.
                Box(Modifier.fillMaxSize()) { Box(Modifier.size(w.dp, h.dp)) { androidx.compose.runtime.key(at) { SaverStage(SaverRun(saver, games, head = at * step * 1000L), bottom, alone) } } }
            } }
        }
        // Every picture is a new run and takes no real time, so its ways are found at once.
        saverPlans = kotlinx.coroutines.Dispatchers.Unconfined
        repeat(10) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(80) }
        val n = 3600 / step
        val lit = IntArray(w * h); val now = IntArray(w * h); val most = IntArray(w * h); val px = IntArray(w * h)
        val view = rule.activity.window.decorView
        for (i in 0 until n) {
            rule.runOnUiThread { at = i }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            // And once more for the covers to have come up.
            for (step in longArrayOf(32, 32, 32, 1_000)) { rule.mainClock.advanceTimeBy(step); rule.waitForIdle() }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
            if (i == 60) File(System.getProperty("tandem.shots") ?: "build/shots", "savers").apply { mkdirs() }.let { File(it, "$name-minute20.png").outputStream().use { o -> bmp.compress(Bitmap.CompressFormat.PNG, 100, o) } }
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            val bright = 0.5f * 255 * (1f - SaverCare.veil(i * step * 1000L))
            for (k in px.indices) {
                val c = px[k]
                if (0.3f * (c shr 16 and 255) + 0.59f * (c shr 8 and 255) + 0.11f * (c and 255) >= bright) { lit[k]++; now[k]++; most[k] = maxOf(most[k], now[k]) } else now[k] = 0
            }
        }
        val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "savers").apply { mkdirs() }
        val map = Bitmap.createBitmap(IntArray(w * h) { val v = 255 * lit[it] / n; (255 shl 24) or (v shl 16) or (v shl 8) or v }, w, h, Bitmap.Config.ARGB_8888)
        File(dir, "$name-hour.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val stay = most.drop(from * w).max() * step; val part = 100 * lit.drop(from * w).max() / n
        File(dir, "hour.txt").appendText("$name: bright in one place for $stay s at most, $part % of the hour at most\n")
        org.junit.Assert.assertTrue("$name: $stay s, $part %", stay in 1..300 && part <= 50)
    }
    @Test fun hourCovers() = hour("covers", Saver.Covers)
    @Test fun hourCoversBottom() = hour("covers-bottom", Saver.Covers, bottom = true)
    @Test fun hourArt() = hour("art", Saver.Art, alone = true, from = 300)
    @Test fun hourArtBottom() = hour("art-bottom", Saver.Art, bottom = true)
    @Test fun hourLake() = hour("lake", Saver.Lake)
    @Test fun hourLakeAlone() = hour("lake-one", Saver.Lake, alone = true)
    @Test fun hourLakeBottom() = hour("lake-bottom", Saver.Lake, bottom = true)
    @Test fun hourWall() = hour("wall", Saver.Wall)
    @Test fun hourClock() = hour("clock", Saver.Clock)

    /** Every language's clock at its widest, whole on every screensaver, on the smallest handheld and on both of two screens. */
    @Test fun widestClock() {
        HomeLayoutsShot().apply { library(); loader() }
        WallClock.now = { Calendar.getInstance().apply { set(2025, Calendar.JUNE, 14, 12, 58, 0) }.timeInMillis }
        class On(val saver: Saver, val w: Int, val h: Int, val bottom: Boolean, val alone: Boolean, val font: Float)
        var on by androidx.compose.runtime.mutableStateOf<On?>(null)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.fillMaxSize()) { on?.let { o -> androidx.compose.runtime.key(o) {
                CompositionLocalProvider(LocalDensity provides Density(1f, o.font), LocalInScreensaver provides true) {
                    Box(Modifier.size(o.w.dp, o.h.dp).clipToBounds()) { TandemTheme { CompositionLocalProvider(LocalDensity provides Density(1f, o.font)) { SaverStage(SaverRun(o.saver, SaverRun.pick().sortedBy { it.title }, head = 40_000L), o.bottom, o.alone) } } }
                }
            } } }
        }
        val cut = ArrayList<String>(); var seen = 0
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (saver in Saver.entries) for ((w, h, how) in listOf(Triple(569, 427, "one"), Triple(832, 468, "top"), Triple(537, 468, "bottom"))) for (font in listOf(1f, 1.3f)) {
            rule.runOnUiThread { Lang.choose(tag); on = On(saver, w, h, how == "bottom", how == "one", font) }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            repeat(6) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            for (n in rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
                val said = n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString(" ")
                if (!Regex(".*(12|0):58.*").matches(said)) continue
                seen++
                val lines = ArrayList<androidx.compose.ui.text.TextLayoutResult>().also { l -> n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(l) }
                val short = lines.maxOfOrNull { it.multiParagraph.maxIntrinsicWidth - it.size.width } ?: 0f
                val off = n.size.width - n.boundsInRoot.width
                if (short > 1 || off > 1.5f) cut += "$tag ${saver.id} $how x$font: \"$said\" lacks ${maxOf(short, off)} dp"
            }
        }
        File(System.getProperty("tandem.shots") ?: "build/shots", "savers").apply { mkdirs() }.let { File(it, "clocks.txt").writeText("$seen clocks\n" + cut.joinToString("\n")) }
        org.junit.Assert.assertTrue("no clocks", seen > 0)
        org.junit.Assert.assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }

    /** The rows with their side pictures, switched off and on, and the cards to choose from. */
    private fun setting(tag: String) {
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        HomeStore.updateSettings { HomeSettings(screensaverMinutes = 0) }
        rule.mainClock.autoAdvance = false
        var rows = emptyList<SettingRow>()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    val all = saverRows().map { it.pictured() }
                    SideEffect { rows = all }
                    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) {
                        Row { for (r in all) Column(Modifier.width(206.dp).padding(8.dp)) { PanelBody(r) } }
                        ChoicePickerOverlay()
                    }
                }
            }
        }
        fun save(name: String) {
            repeat(14) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(80) }
            val dir = File(System.getProperty("tandem.shots") ?: "build/shots", "savers").apply { mkdirs() }
            File(dir, "$name-$tag.png").outputStream().use { SettingsClarityShot.picture(rule.activity).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        save("setting-off")
        rule.runOnUiThread { rows.first().onClick() }
        save("setting-on")
        rule.runOnUiThread { rows[1].onClick() }
        save("setting-cards")
        rule.runOnUiThread { ChoicePicker.close(); HomeStore.updateSettings { HomeSettings() } }
    }
    @Test fun settingEnglish() = setting("en")
    @Test fun settingArabic() = setting("ar")
    @Test fun settingFrench() = setting("fr")
    @Test fun settingSpanish() = setting("es")
    @Test fun settingPortuguese() = setting("pt-BR")
    @Test fun settingJapanese() = setting("ja")
    @Test fun settingChinese() = setting("zh-CN")

    /** Another run with far fewer games, or another size, while the covers drift: the old ways are gone with the old games. */
    @Test fun coversFewer() = fewer(Saver.Covers)
    @Test fun lakeFewer() = fewer(Saver.Lake)
    private fun fewer(saver: Saver) {
        HomeLayoutsShot().apply { library(); loader() }
        val some = SaverRun.pick().filter { it.cover != null }
        val many = List(40) { val g = some[it % some.size]; SaverGame("Game $it", g.line, g.cover, g.art, g.logo, g.color) }
        var run by androidx.compose.runtime.mutableStateOf(SaverRun(saver, many, head = 200_000L))
        var wide by androidx.compose.runtime.mutableIntStateOf(832)
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { CompositionLocalProvider(LocalDensity provides Density(1f), LocalInScreensaver provides true) {
            Box(Modifier.size(wide.dp, 468.dp)) { SaverStage(run, bottom = false, alone = false) }
        } } }
        fun settle() = repeat(8) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(60) }
        settle()
        for (n in intArrayOf(2, 40, 1, 0, 40)) {
            rule.runOnUiThread { run = SaverRun(saver, many.take(n), head = 200_000L) }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); settle()
            rule.runOnUiThread { wide = if (wide == 832) 624 else 832 }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); settle()
        }
    }

    /** The buttons of a page are gone from the lower screen while any screensaver runs, and back after it. */
    @Test fun lakeWithoutButtons() {
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { KeyHints.Scope(KeyHints.OVERLAY, fallback = { androidx.compose.material3.Text("Choose") }) {}; KeysFoot() } }
        fun rows(): Int { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); repeat(4) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            return rule.onAllNodes(androidx.compose.ui.test.hasTestTag("keys-foot"), useUnmergedTree = true).fetchSemanticsNodes().size }
        org.junit.Assert.assertEquals("a page says its buttons", 1, rows())
        try {
            rule.runOnUiThread { io.github.zahakj.tandem.Screensaver.start(dark = true) }
            org.junit.Assert.assertEquals("over the screensaver", 0, rows())
        } finally { rule.runOnUiThread { io.github.zahakj.tandem.Screensaver.wake() } }
        org.junit.Assert.assertEquals("back again", 1, rows())
    }

    @Test fun covers() = shoot("covers-top", Saver.Covers)
    // Pip in its other corner, and half faded: its z's whole.
    @Test fun coversLeft() = shoot("covers-top-left", Saver.Covers, seconds = 200)
    @Test fun coversFading() = shoot("covers-top-fading", Saver.Covers, seconds = 178)
    @Test fun art() = shoot("art-top", Saver.Art, seconds = 10)
    @Test fun artLater() = shoot("art-top-2", Saver.Art, seconds = 92)
    @Test fun lakeNight() = shoot("lake-top-night", Saver.Lake)
    @Test fun lakeDawn() = shoot("lake-top-dawn", Saver.Lake, hour = 6)
    @Test fun lakeDay() = shoot("lake-top-day", Saver.Lake, hour = 13)
    @Test fun lakeDusk() = shoot("lake-top-dusk", Saver.Lake, hour = 18)
    @Test fun lakeAlone() = shoot("lake-one-night", Saver.Lake, alone = true)
    @Test fun lakeAloneDusk() = shoot("lake-one-dusk", Saver.Lake, alone = true, hour = 18)
    // One screen: a wide one, a 4:3 one and a small 640 x 480 one.
    @Test fun artAlone() = shoot("one-wide-art", Saver.Art, alone = true, seconds = 10)
    @Test fun artAloneLater() = shoot("one-wide-art-2", Saver.Art, alone = true, seconds = 92)
    @Test @Config(qualifiers = FOUR) fun coversFour() = shoot("one-43-covers", Saver.Covers, alone = true, density = 1.9f)
    @Test @Config(qualifiers = FOUR) fun artFour() = shoot("one-43-art", Saver.Art, alone = true, seconds = 10, density = 1.9f)
    @Test @Config(qualifiers = FOUR) fun lakeFour() = shoot("one-43-lake", Saver.Lake, alone = true, hour = 18, density = 1.9f)
    @Test @Config(qualifiers = SMALL) fun coversSmall() = shoot("one-640-covers", Saver.Covers, alone = true, density = 1.5f)
    @Test @Config(qualifiers = SMALL) fun artSmall() = shoot("one-640-art", Saver.Art, alone = true, seconds = 36, density = 1.5f)
    @Test @Config(qualifiers = SMALL) fun lakeSmall() = shoot("one-640-lake", Saver.Lake, alone = true, density = 1.5f)
    @Test @Config(qualifiers = SMALL) fun clockSmall() = shoot("one-640-clock", Saver.Clock, alone = true, density = 1.5f)
    @Test @Config(qualifiers = SMALL) fun wallSmall() = shoot("one-640-wall", Saver.Wall, alone = true, density = 1.5f)
    @Test fun lakeArabic() = shoot("lake-top-ar", Saver.Lake, hour = 13, tag = "ar")
    @Test fun coversArabic() = shoot("covers-top-ar", Saver.Covers, tag = "ar")
    @Test fun lakeAloneDawn() = shoot("lake-one-dawn", Saver.Lake, alone = true, hour = 6)
    @Test fun lakeAloneDay() = shoot("lake-one-day", Saver.Lake, alone = true, hour = 13)
    @Test @Config(qualifiers = BOTTOM) fun lakeBottomDawn() = shoot("lake-bottom-dawn", Saver.Lake, bottom = true, hour = 6)
    @Test @Config(qualifiers = FOUR) fun lakeFourNight() = shoot("one-43-lake-night", Saver.Lake, alone = true, density = 1.9f)

    /** Lanterns with a dark cover, a white one, a busy one, a square one and none, lit and by day. */
    @Test fun lakeLanterns() {
        fun cover(h: Int, draw: (android.graphics.Canvas, android.graphics.Paint) -> Unit) = Bitmap.createBitmap(300, h, Bitmap.Config.ARGB_8888).also { draw(android.graphics.Canvas(it), android.graphics.Paint(1).apply { textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true }) }
        val r = kotlin.random.Random(5)
        // As wide as the cover: its first and last letters have to be there.
        fun say(c: android.graphics.Canvas, p: android.graphics.Paint, t: String, y: Float, size: Float, color: Int) { p.color = color; p.textSize = size; p.textSize = size * 286f / p.measureText(t); c.drawText(t, 150f, y, p) }
        val covers = listOf(
            cover(420) { c, p -> c.drawColor(0xFF0B0C12.toInt()); p.color = 0xFF5A2230.toInt(); c.drawCircle(150f, 250f, 100f, p); p.color = 0xFF050508.toInt(); c.drawCircle(150f, 240f, 60f, p); say(c, p, "GLOOM", 80f, 66f, 0xFFC9CCD8.toInt()) },
            cover(420) { c, p -> c.drawColor(0xFFFAFAFA.toInt()); p.color = 0xFFE23B4A.toInt(); c.drawCircle(150f, 240f, 78f, p); say(c, p, "PAPER", 90f, 66f, 0xFF222222.toInt()) },
            cover(420) { c, p -> c.drawColor(0xFF1B3F8F.toInt()); repeat(160) { p.color = Color.hsv(r.nextFloat() * 360f, 0.8f, 0.9f).toArgb(); c.drawCircle(r.nextFloat() * 300, 90 + r.nextFloat() * 420, 8 + r.nextFloat() * 26, p) }; p.color = 0xFFFFD21E.toInt(); c.drawRect(0f, 20f, 300f, 104f, p); say(c, p, "PARTY", 86f, 66f, 0xFFD01030.toInt()) },
            cover(300) { c, p -> c.drawColor(0xFF2AA7D8.toInt()); p.color = 0xFFFFF0A8.toInt(); c.drawCircle(150f, 170f, 70f, p); say(c, p, "LANTERN BAY", 60f, 60f, -1) },
            cover(210) { c, p -> c.drawColor(0xFF7A3FA8.toInt()); p.color = 0xFFFFC94A.toInt(); c.drawCircle(150f, 140f, 50f, p); say(c, p, "TINY TACTICS", 60f, 60f, -1) },
            cover(510) { c, p -> c.drawColor(0xFF1F6B4A.toInt()); p.color = 0xFFE9F5C8.toInt(); c.drawCircle(150f, 300f, 90f, p); say(c, p, "CORAL QUEST", 70f, 60f, -1) },
            null,
        )
        val out = Bitmap.createBitmap(1810, 860, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(out)
        c.drawColor(0xFF10183C.toInt()); c.drawRect(0f, 430f, 1810f, 860f, android.graphics.Paint().apply { color = 0xFF69A6DC.toInt() })
        covers.forEachIndexed { i, b -> for ((k, lit) in listOf(1f, 0f).withIndex()) c.drawBitmap(LakeArt.lantern(210, b, lit), 20f + i * 255, 20f + k * 430, null) }
        File(System.getProperty("tandem.shots") ?: "build/shots", "savers").apply { mkdirs() }.let { File(it, "lanterns.png").outputStream().use { o -> out.compress(Bitmap.CompressFormat.PNG, 100, o) } }
    }

    @Test fun wall() = shoot("wall-top", Saver.Wall)
    @Test fun clock() = shoot("clock-top", Saver.Clock)
    @Test fun clockAlone() = shoot("clock-later", Saver.Clock, seconds = 105)
    @Test @Config(qualifiers = BOTTOM) fun coversBottom() = shoot("covers-bottom", Saver.Covers, bottom = true)
    @Test @Config(qualifiers = BOTTOM) fun artBottom() = shoot("art-bottom", Saver.Art, bottom = true, seconds = 10)
    @Test @Config(qualifiers = BOTTOM) fun lakeBottom() = shoot("lake-bottom-night", Saver.Lake, bottom = true)
    @Test @Config(qualifiers = BOTTOM) fun lakeBottomDusk() = shoot("lake-bottom-dusk", Saver.Lake, bottom = true, hour = 18)
    @Test @Config(qualifiers = BOTTOM) fun lakeBottomDay() = shoot("lake-bottom-day", Saver.Lake, bottom = true, hour = 13)
    @Test @Config(qualifiers = BOTTOM) fun wallBottom() = shoot("wall-bottom", Saver.Wall, bottom = true)

    private companion object {
        const val BOTTOM = "w1240dp-h1080dp-land-mdpi"
        const val FOUR = "w1440dp-h1080dp-land-mdpi"
        const val SMALL = "w640dp-h480dp-land-mdpi"
    }
}
