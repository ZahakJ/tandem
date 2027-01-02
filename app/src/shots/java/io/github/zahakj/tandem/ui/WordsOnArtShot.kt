package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.CompanionActivity
import io.github.zahakj.tandem.CompanionInfo
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Made-up art and how the words on it are measured: the least contrast of their white ([ALPHA]: where it is less it is made more until it reads) on the ground beside them. */
internal object WordsOnArt {
    private const val ALPHA = 1f
    val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "words-on-art").apply { mkdirs() } }

    fun art(dir: File, kind: String): File {
        val w = 1240; val h = 1080
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun disc(x: Float, y: Float, r: Float, color: Long) { p.color = color.toInt(); c.drawCircle(x, y, r, p) }
        when (kind) {
            "flames" -> {
                c.drawColor(0xFFF08A1E.toInt())
                for (i in 0 until 9) { val x = i * 155f; p.color = (if (i % 2 == 0) 0xFFFFE23A else 0xFFFFF6B8).toInt()
                    c.drawPath(android.graphics.Path().apply { moveTo(x - 110, h.toFloat()); quadTo(x - 60, 520f, x + 20, 240f + i % 3 * 120); quadTo(x + 70, 640f, x + 120, h.toFloat()); close() }, p) }
                for (i in 0 until 4) { disc(170f + i * 300, 760f + i % 2 * 130, 105f, 0xFFFCE6D8); disc(140f + i * 300, 745f + i % 2 * 130, 10f, 0xFF2A2030); disc(200f + i * 300, 745f + i % 2 * 130, 10f, 0xFF2A2030) }
            }
            "pale" -> { c.drawColor(0xFFF7F3EC.toInt()); for (i in 0 until 7) disc(i * 200f, 300f + i % 3 * 260, 150f, if (i % 2 == 0) 0xFFFFFFFF else 0xFFE4EEF8) }
            else -> { c.drawColor(0xFF10131F.toInt()); for (i in 0 until 6) disc(i * 230f, 380f + i % 3 * 220, 120f, if (i % 2 == 0) 0xFF1C2440 else 0xFF2A1F3A) }
        }
        return File(dir, "art-$kind.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    /** For every place that says [words], from its top to [under] dp below it: the line there counts too. */
    fun contrast(b: Bitmap, on: SemanticsNodeInteractionsProvider, words: String, density: Float, rtl: Boolean = false, under: Int = 0): List<Float> =
        on.onAllNodes(hasText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { n ->
            n.boundsInRoot.let { it.copy(bottom = it.bottom + under * density) }.let { minOf(least(b, it, density, rtl), least(b, it, density, !rtl)) }
        }

    private fun least(b: Bitmap, r: androidx.compose.ui.geometry.Rect, density: Float, rtl: Boolean): Float {
        val side = (4 * density).toInt()
        val x0 = (if (rtl) r.right + 1 else r.left - side - 1).toInt().coerceIn(0, b.width - side)
        var least = 99f
        var y = r.top.toInt().coerceAtLeast(0)
        while (y + side <= minOf(r.bottom.toInt(), b.height)) {
            var rr = 0f; var g = 0f; var bl = 0f
            for (j in 0 until side) for (i in 0 until side) { val px = b.getPixel(x0 + i, y + j); rr += px shr 16 and 255; g += px shr 8 and 255; bl += px and 255 }
            val n = side * side * 255f
            val under = Color(rr / n, g / n, bl / n)
            least = minOf(least, Contrast.ratio(Contrast.over(Color.White.copy(alpha = ALPHA), under), under))
            y += side
        }
        return least
    }

    fun say(name: String, where: String, c: Float) = println("words on art: $name $where %.2f".format(c))
}

/** The Continue card and One Row's banner over made-up art, very bright and dark, in English and Arabic. Pictures in `words-on-art/`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-320dpi")
class WordsOnArtShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun step(ms: Long, times: Int) = repeat(times) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); Thread.sleep(40) }

    private fun shoot(kind: String, tag: String = "en") {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext<android.content.Context>())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        val g = Libraries.all.orEmpty().flatMap { it.games }.first { it.meta.logo != null }
        val file = WordsOnArt.art(WordsOnArt.dir, kind).path
        ArtLights.clear()
        Store.updateAll(mapOf(g.key to { m: io.github.zahakj.tandem.data.GameMeta ->
            m.copy(hero = file, box = null, screenshot = null, logo = null, playSeconds = 0, playCount = 0, lastPlayed = 0, year = 2021)
        }))
        Store.updateSettings { it.copy(welcomeDone = true, reduceMotion = true) }
        val game = Libraries.all.orEmpty().flatMap { it.games }.first { it.key == g.key }
        val item = GridItem("g:${game.key}", TileKind.Game, game.title, "", "", SystemColors.of(game.platform.id), TileArt.Monogram(game.title, SystemColors.of(game.platform.id)), listOf(game), Selected.GameItem(game), true, {}, game = game)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Themes.Driver()
            CompositionLocalProvider(LocalLayoutDirection provides Lang.layoutDirection) {
                TandemTheme { Column(Modifier.fillMaxSize().background(Palette.Night).padding(20.dp)) {
                    ResumePage(game, null, listOf(game), "home", null, Modifier.size(460.dp, 230.dp))
                    Box(Modifier.padding(top = 24.dp)) { RowBanner(item, 200.dp, io.github.zahakj.tandem.data.OneRow.SHOWCASE, false, true) }
                } }
            }
        }
        step(100, 30)
        val b = SettingsClarityShot.picture(rule.activity)
        File(WordsOnArt.dir, "cards-$kind-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val rtl = tag == "ar"
        val d = rule.density.density
        val seen = WordsOnArt.contrast(b, rule, game.title, d, rtl, under = 26)
        seen.forEachIndexed { at, c -> WordsOnArt.say("$kind-$tag", if (at == 0) "continue" else "banner", c) }
        assertTrue("$kind-$tag: $seen", seen.size == 2 && seen.all { it >= 4.5f })
    }

    @After fun tidy() = Lang.choose("en")

    @Test fun flames() = shoot("flames")
    @Test fun flamesArabic() = shoot("flames", "ar")
    @Test fun pale() = shoot("pale")
    @Test fun dark() = shoot("dark")
}

/**
 * From a bright game to a dim one and back, on One Row's banner and on the Continue card, frame by frame: the shade comes and
 * goes with its own game's picture. Never darker than the darker of the two at rest, and nothing changes any more once it is there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-320dpi")
class WordsOnArtMoveShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var at by androidx.compose.runtime.mutableIntStateOf(0)
    private lateinit var games: List<io.github.zahakj.tandem.Game>

    private fun frame(ms: Long = 33) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); Thread.sleep(25) }

    private fun item(g: io.github.zahakj.tandem.Game) = SystemColors.of(g.platform.id).let { c -> GridItem("g:${g.key}", TileKind.Game, g.title, "", "", c, TileArt.Monogram(g.title, c), listOf(g), Selected.GameItem(g), true, {}, game = g) }

    private fun open(content: @androidx.compose.runtime.Composable (io.github.zahakj.tandem.Game) -> Unit) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext<android.content.Context>())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        val two = Libraries.all.orEmpty().flatMap { it.games }.filter { it.meta.logo != null }.take(2)
        // Plain, so that only the shade moves what is measured.
        val files = listOf(0xFFF7F3EC, 0xFF4A5570).mapIndexed { i, c ->
            File(WordsOnArt.dir, "plain-$i.png").also { f -> Bitmap.createBitmap(1240, 700, Bitmap.Config.ARGB_8888).apply { eraseColor(c.toInt()) }.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }.path
        }
        ArtLights.clear()
        Store.updateAll(two.mapIndexed { i, g -> g.key to { m: io.github.zahakj.tandem.data.GameMeta -> m.copy(hero = files[i], box = null, screenshot = null, logo = null, playSeconds = 0, playCount = 0, lastPlayed = 0, year = 2021) } }.toMap())
        Store.updateSettings { it.copy(welcomeDone = true, reduceMotion = false, look = it.look.copy(kenBurns = false)) }
        games = two.map { g -> Libraries.all.orEmpty().flatMap { it.games }.first { it.key == g.key } }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Themes.Driver()
            TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { content(games[at]) } }
        }
        repeat(60) { frame(50) }
    }

    /** How light it is between the card's edge and its words. */
    private fun ground(b: Bitmap, x: IntRange, y: IntRange): Float {
        var s = 0f; var n = 0
        for (j in y step 4) for (i in x step 2) { val p = b.getPixel(i, j); s += (p shr 16 and 255) * 0.2126f + (p shr 8 and 255) * 0.7152f + (p and 255) * 0.0722f; n++ }
        return s / n
    }

    private fun run(name: String, x: IntRange, y: IntRange, /** Ms it takes at most to be there. */ there: Int, /** One slides in beside the other, over the ground under both, which is darker. */ slides: Boolean = false) {
        fun look() = SettingsClarityShot.picture(rule.activity)
        val wrong = ArrayList<String>()
        var rest = ground(look(), x, y)
        // The first time, when the next one was never measured, and the next times.
        for ((turn, to) in listOf(1, 0, 1).withIndex()) {
            at = to
            val seen = ArrayList<Float>()
            val sheet = ArrayList<Bitmap>()
            for (i in 1..36) { frame(); val b = look(); seen += ground(b, x, y); if (i % 3 == 0) sheet += Bitmap.createScaledBitmap(b, b.width / 4, b.height / 4, true) }
            repeat(30) { frame(50) }
            val after = ground(look(), x, y)
            println("words on art moving: $name $turn: %.0f to %.0f: ".format(rest, after) + seen.joinToString(" ") { "%.0f".format(it) })
            val all = Bitmap.createBitmap(sheet[0].width * 4, sheet[0].height * 3, Bitmap.Config.ARGB_8888)
            sheet.forEachIndexed { i, b -> Canvas(all).drawBitmap(b, (i % 4 * b.width).toFloat(), (i / 4 * b.height).toFloat(), null) }
            File(WordsOnArt.dir, "move-$name-$turn.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!slides && seen.min() < minOf(rest, after) - 5f) wrong += "$name $turn: ${seen.min()} under $rest and $after"
            seen.drop(there / 33).firstOrNull { kotlin.math.abs(it - after) > 4f }?.let { wrong += "$name $turn: still $it when it is there, $after at rest" }
            rest = after
        }
        assertTrue("$wrong", wrong.isEmpty())
    }

    @Test fun banner() {
        open { g -> Box(Modifier.padding(top = 40.dp)) { BannerHold(BannerOf(item(g), io.github.zahakj.tandem.data.OneRow.MARQUEE, 200.dp, 200.dp, true, false), true, false) } }
        val edge = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(BannerLayerKey), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val words = rule.onAllNodes(hasText(games[0].title), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        run("banner", (words.left - 34).toInt()..(words.left - 8).toInt(), words.top.toInt()..minOf(words.bottom, edge.bottom).toInt(), 800)
    }

    @Test fun continueCard() {
        open { g -> ResumePage(g, null, games, "home", null, Modifier.padding(20.dp).size(460.dp, 230.dp)) }
        val words = rule.onAllNodes(hasText(games[0].title), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        run("continue", (words.left - 34).toInt()..(words.left - 8).toInt(), words.top.toInt()..words.bottom.toInt(), 400, slides = true)
    }
}

/** The companion over the same art: its name in letters and the line at the foot. */
abstract class WordsOnCompanionShot(private val kind: String) {
    private val info by lazy {
        CompanionInfo(
            key = "switch:puddle-hop", title = "Puddle Hop", system = "Switch", systemId = "switch", hero = WordsOnArt.art(WordsOnArt.dir, kind).path, box = null, logo = null,
            mode = GameCompanion.ART, pkg = "dev.eden.eden_emulator", start = CompanionStage.start,
        )
    }

    private fun intent(): android.content.Intent {
        Lang.choose("en")
        CompanionStage.set()
        return info.putInto(android.content.Intent(ApplicationProvider.getApplicationContext<android.content.Context>(), CompanionActivity::class.java))
    }

    @get:Rule val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }

    @After fun tidy() = CompanionStage.tidy()

    @Test fun shoot() {
        CompanionStage.onTestClock(rule, info)
        CompanionStage.settle(rule, 20)
        rule.activity.wake()
        CompanionStage.settle(rule, 10)
        // The picture comes from a file, on threads of its own.
        repeat(20) { Thread.sleep(60); CompanionStage.settle(rule, 2) }
        val b = SettingsClarityShot.picture(rule.activity)
        File(WordsOnArt.dir, "companion-$kind.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (kind == "flames") assertTrue("its art shows", b.getPixel(620, 200) shr 16 and 255 > 150)
        // The name, the pills under it and the line at the foot.
        val seen = WordsOnArt.contrast(b, rule, "Puddle Hop", rule.density.density, under = 62)
        seen.forEach { WordsOnArt.say(kind, "companion", it) }
        assertTrue("$kind: $seen", seen.isNotEmpty() && seen.all { it >= 4.5f })
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class WordsOnCompanionBrightShot : WordsOnCompanionShot("flames")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class WordsOnCompanionDarkShot : WordsOnCompanionShot("dark")

/**
 * The name on the companion over a bright picture, frame by frame as it pops in and sways: its shadow
 * goes out softly on every side and never ends at the edge of the letters' box. Sheets in `words-on-art/name-*.png`.
 */
abstract class CompanionNameShot(private val tag: String, private val title: String) {
    private val info by lazy {
        CompanionInfo(
            key = "switch:name-$tag", title = title, system = "Switch", systemId = "switch", hero = plain().path, box = null, logo = null,
            mode = GameCompanion.ART, pkg = "dev.eden.eden_emulator", start = CompanionStage.start,
        )
    }

    /** One bright color, so that only the shadow makes a difference between two points side by side. */
    private fun plain() = File(WordsOnArt.dir, "plain-name.png").also { f ->
        Bitmap.createBitmap(1240, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFF2D7A0.toInt()) }.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun intent(): android.content.Intent {
        Lang.choose(tag)
        CompanionStage.set()
        return info.putInto(android.content.Intent(ApplicationProvider.getApplicationContext<android.content.Context>(), CompanionActivity::class.java))
    }

    @get:Rule val rule = AndroidComposeTestRule(ActivityScenarioRule<CompanionActivity>(intent())) { r ->
        var a: CompanionActivity? = null
        r.scenario.onActivity { a = it }
        a!!
    }

    @After fun tidy() { CompanionStage.tidy(); Lang.choose("en") }

    private fun frame(ms: Long = 16) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle(); Thread.sleep(12) }
    private fun name() = rule.onAllNodes(hasText(title), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot

    /** The mean light of a column or a row of the picture. */
    private fun light(b: Bitmap, x: IntRange, y: IntRange): Float {
        var s = 0f; var n = 0
        for (j in y) for (i in x) { val p = b.getPixel(i.coerceIn(0, b.width - 1), j.coerceIn(0, b.height - 1)); s += (p shr 16 and 255) * 0.2126f + (p shr 8 and 255) * 0.7152f + (p and 255) * 0.0722f; n++ }
        return s / n
    }

    @Test fun film() {
        CompanionStage.onTestClock(rule, info)
        val out = ArrayList<Bitmap>()
        var sheet = 0
        fun keep(b: Bitmap) {
            // The name's corner of the screen, and what is round it.
            val x = if (tag == "ar") b.width - 760 else 0
            out += Bitmap.createScaledBitmap(Bitmap.createBitmap(b, x, 700, 760, 260), 380, 130, true)
        }
        fun print() {
            val all = Bitmap.createBitmap(4 * 388, (out.size + 3) / 4 * 138, Bitmap.Config.ARGB_8888)
            val c = Canvas(all)
            out.forEachIndexed { i, p -> c.drawBitmap(p, i % 4 * 388f, i / 4 * 138f, null) }
            File(WordsOnArt.dir, "name-$tag-${sheet++}.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
            out.clear()
        }
        // From the picture's first frames on: the name pops in.
        for (i in 0 until 300) { if (name() != null) break; frame() }
        repeat(96) { i -> frame(); if (i % 2 == 0) keep(SettingsClarityShot.picture(rule.activity)) }
        print()
        // At rest, swaying.
        val wrong = ArrayList<String>()
        for (i in 0 until 440) {
            frame(33)
            if (i % 8 != 0) continue
            val b = SettingsClarityShot.picture(rule.activity)
            val r = name()!!
            val y = (r.top + r.height * 0.3f).toInt()..(r.bottom - r.height * 0.3f).toInt()
            // Out from the edge the words begin at: a shadow that is cut ends from one point to the next.
            val edge = (if (tag == "ar") r.right else r.left).toInt(); val out1 = if (tag == "ar") 1 else -1
            fun column(d: Int) = (edge + out1 * d).let { light(b, it..it, y) }
            val cols = (0..40).map { column(it) }
            val step = (1..14).maxOf { cols[it] - cols[it - 1] }
            val reach = cols.last() - cols[4]
            if (i % 80 == 0) println("words on art: name-$tag step $step, its shadow past the edge $reach")
            if (step > 6f || reach < 1.5f) wrong += "frame $i: step $step, reach $reach"
            if (i >= 200 && out.size < 48) keep(b)
        }
        print()
        assertTrue("$wrong", wrong.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionNameEnShot : CompanionNameShot("en", "Puddle Hop")

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w538dp-h468dp-land-369dpi")
class CompanionNameArShot : CompanionNameShot("ar", "بركة القفز")
