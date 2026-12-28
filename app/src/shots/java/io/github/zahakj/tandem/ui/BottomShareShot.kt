package io.github.zahakj.tandem.ui

import org.junit.Assert.assertTrue
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.bottom.Background
import io.github.zahakj.tandem.bottom.BottomStore
import io.github.zahakj.tandem.bottom.BuiltIn
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.LookRef
import io.github.zahakj.tandem.bottom.Moves
import io.github.zahakj.tandem.bottom.OwnFace
import io.github.zahakj.tandem.bottom.OwnMake
import io.github.zahakj.tandem.bottom.OwnMove
import io.github.zahakj.tandem.bottom.OwnPiece
import io.github.zahakj.tandem.bottom.OwnSticker
import io.github.zahakj.tandem.bottom.OwnTheme
import io.github.zahakj.tandem.bottom.Page
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.bottom.Setup
import io.github.zahakj.tandem.data.GalleryEntry
import io.github.zahakj.tandem.data.LookFile
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Sharing what the bottom screen shows (ui/BottomShareScreens.kt): the Share panel, the card for somebody's file and
 * the picture that goes with one, in seven languages with no word cut. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class BottomShareShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private val m = OwnMake
    private fun o(vararg p: Pair<String, String>) = JsonObject(p.associate { (k, v) -> k to JsonPrimitive(v) })
    private lateinit var race: Setup
    private lateinit var laps: OwnPiece

    private fun shelf() {
        val ctx = rule.activity
        BottomStore.init(File(ctx.cacheDir, "share" + System.nanoTime()).apply { mkdirs() })
        BottomPictures.own(ctx, "pkite", false).apply { parentFile!!.mkdirs(); File(StandIn.info(ctx).hero!!).copyTo(this, true) }
        laps = m.tidy(m.words(OwnPiece(id = "plaps", name = "Lap counter"), listOf("Lap {trophies}", "{run}")))!!
        BottomStore.keep(laps)
        BottomStore.keep(m.tidy(m.face(OwnPiece(id = "pbar"), OwnFace("battery", "bar", 8, "sky")))!!)
        BottomStore.keep(OwnTheme(id = "mysunset", name = "Sunset arcade", values = o("base" to "tandem/pastel-night", "background" to "#2B1055", "card" to "#1D1038", "accent" to "#FF5FA2", "corner" to "14")))
        race = Setup(
            id = "myrace", name = "Race night", look = LookRef("mysunset"), background = Background("gradient", colours = listOf("#2B1055", "#FF7F50"), angle = 90),
            pages = listOf(
                Page("p1", "Race", pieces = listOf(
                    // A calm page, as somebody's own should look at first sight: one large picture, three small things beside it, the game along the foot.
                    Piece("a", Kinds.PICTURE, 0, 0, 4, 4, dials = o("of" to "pkite")), Piece("b", m.kindId("plaps"), 4, 0, 2, 1), Piece("c", m.kindId("pbar"), 4, 1, 2, 1),
                    Piece("f", Kinds.CLOCK, 4, 2, 2, 2, "hands"), Piece("g", Kinds.TITLE, 0, 4, 6, 1, dials = o("close" to "off")),
                )),
                Page("p2", pieces = listOf(Piece("a", Kinds.TROPHIES, 0, 0, 4, 4), Piece("b", Kinds.NOTES, 4, 0, 2, 4), Piece("c", Kinds.MUSIC, 0, 4, 6, 1))),
            ),
        )
        BottomStore.keep(race)
    }

    private val scene = androidx.compose.runtime.mutableStateOf(0)
    private var draw: @androidx.compose.runtime.Composable () -> Unit = {}
    private var w = 960
    private var h = 540
    private val cut = mutableListOf<String>()

    private fun shoot(name: String, wide: Int = 960, high: Int = 540, check: Boolean = true, again: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) {
        val first = scene.value == 0
        if (!again) { draw = content; w = wide; h = high; scene.value++ }
        if (first) {
            rule.mainClock.autoAdvance = false
            rule.setContent {
                androidx.compose.runtime.key(scene.value) {
                    CompositionLocalProvider(LocalDensity provides Density(2f, 1f)) {
                        TandemTheme { Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(w.dp, h.dp).background(androidx.compose.ui.graphics.Color(0xFF14161F))) { draw() } }
                    }
                }
            }
        }
        repeat(8) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(25) }
        if (check) for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()) {
            val out = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            val r = out.firstOrNull() ?: continue
            var inPage = false; var up = n.parent
            while (up != null) { if (up.config.contains(SemanticsProperties.TestTag) && up.config[SemanticsProperties.TestTag] == "piece") inPage = true; up = up.parent }
            if (inPage) continue
            if ((0 until r.lineCount).any { r.isLineEllipsized(it) } || r.size.width == 0 || r.multiParagraph.height > r.size.height * 1.35f) cut += "$name: ${r.layoutInput.text.text}"
        }
        val all = SettingsClarityShot.picture(rule.activity)
        val rtl = Lang.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        val pw = minOf(wide * 2, all.width); val ph = minOf(high * 2, all.height)
        val bmp = Bitmap.createBitmap(all, if (rtl) all.width - pw else 0, 0, pw, ph)
        File(dir, "share-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun staged(e: LookShare.Exported, source: LookShare.Source, change: (JsonObject) -> JsonObject = { it }): LookShare.Staged {
        // What a later Tandem would have written: the same file with something this one doesn't know.
        val from = java.util.zip.ZipFile(e.file)
        val f = File(rule.activity.cacheDir, "s${System.nanoTime()}.tandem")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z -> for (x in from.entries()) { z.putNextEntry(java.util.zip.ZipEntry(x.name)); val b = from.getInputStream(x).readBytes(); z.write(if (x.name == ".bottom.json") change(kotlinx.serialization.json.Json.parseToJsonElement(String(b)) as JsonObject).toString().toByteArray() else b); z.closeEntry() } }
        val u = LookFile.read(f.inputStream(), File(rule.activity.cacheDir, "u${System.nanoTime()}"))
        return LookShare.Staged(u, source, BottomSharing.arrival(u), f.length())
    }

    @Test fun panels() {
        shelf()
        val ctx = rule.activity
        LookShare.saveDraft(ctx, LookShare.Draft(author = "Mossfern"))
        val whole = BottomSharing.export(ctx, BottomSharing.setup(race), "Race night", "Mossfern", null)
        val piece = BottomSharing.export(ctx, BottomSharing.piece(laps, race), "Lap counter", "Mossfern", Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)).let { LookShare.Exported(it.file.copyTo(File(ctx.cacheDir, "p.tandem"), true), it.manifest, false, false) }
        val hop = Moves.own(OwnMove(id = "hop", name = "Paper fold"), Moves.builtIn.getValue(Moves.CLAMSHELL)).also { BottomStore.keep(it) }
        fun sent(t: BottomSharing.Thing, file: String) = BottomSharing.export(ctx, t, t.name, "Mossfern", Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)).let { LookShare.Exported(it.file.copyTo(File(ctx.cacheDir, file), true), it.manifest, false, false) }
        val move = sent(BottomSharing.move(hop, race), "m.tandem")
        val look = sent(BottomSharing.setup(race).look, "l.tandem")
        val whole2 = BottomSharing.export(ctx, BottomSharing.setup(race), "Race night", "Mossfern", Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888))
        assertEquals(whole.manifest, whole2.manifest)
        // For the gallery's own checks (tools/gallery-template/scripts/gallery.py check).
        whole2.file.copyTo(File(dir, "race-night.tandem"), true); piece.file.copyTo(File(dir, "lap-counter.tandem"), true)
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            Lang.choose(tag)
            BottomSharing.open(BottomSharing.setup(race))
            shoot("out-setup-$tag") { BottomSharePanel() }
            BottomSharing.close()
            val s = staged(whole2, LookShare.Source.Gallery(GalleryEntry(id = "race-night", name = "Race night", file = "looks/race-night/race-night.tandem", sha256 = "0".repeat(64), size = 1))) { j ->
                JsonObject(j + ("version" to JsonPrimitive(2)) + ("weather" to JsonPrimitive(1)) + ("pages" to kotlinx.serialization.json.JsonArray((j["pages"] as kotlinx.serialization.json.JsonArray).mapIndexed { i, p -> if (i == 0) p else kotlinx.serialization.json.Json.parseToJsonElement(p.toString().replace("tandem/music", "tandem/weather")) })))
            }
            LookShare.show(s)
            shoot("in-setup-$tag") { BottomArrivalPanel() }
            if (tag == "en" || tag == "ar") {
                shoot("bottom-setup-$tag", 620, 540, check = false) { ArrivalBottom(); Box(Modifier.offset(x = 2000.dp).requiredSize(960.dp, 540.dp)) { BottomArrivalPanel() }; KeysFoot() }
                LookShare.discard()
                LookShare.show(staged(piece, LookShare.Source.Picked))
                shoot("in-piece-$tag") { BottomArrivalPanel() }
                shoot("bottom-piece-$tag", 620, 540, check = false) { ArrivalBottom() }
            }
            LookShare.discard()
            // A look with its background, and a move alone, both ways.
            BottomSharing.open(BottomSharing.move(hop, race))
            shoot("out-move-$tag") { BottomSharePanel() }
            BottomSharing.close()
            LookShare.show(staged(move, LookShare.Source.Picked))
            shoot("in-move-$tag") { BottomArrivalPanel() }
            if (tag == "en") shoot("bottom-move-$tag", 620, 540, check = false) { ArrivalBottom() }
            LookShare.discard()
            LookShare.show(staged(look, LookShare.Source.Picked))
            shoot("in-look-$tag") { BottomArrivalPanel() }
            LookShare.discard()
            LookShare.show(staged(look, LookShare.Source.Picked).also { s -> s.arrival!!.had = s.arrival!!.content })
            shoot("in-had-$tag") { BottomArrivalPanel() }
            LookShare.discard()
        }
        Lang.choose("en")
        // The cards that go with files: a setup, a look and a piece.
        shoot("card-setup", 640, 360, check = false) { ShareCard(race, null) }
        shoot("card-look", 640, 360, check = false) { ShareCard(BottomSharing.setup(race).look.setup, null) }
        shoot("card-piece", 640, 360, check = false) { ShareCard(race, laps) }
        shoot("card-move", 640, 360, check = false) { ShareCard(race, null, move = "own/hop") }
        shoot("card-classic", 640, 360, check = false) { ShareCard(BuiltIn.classic, null) }
        // The shelf with its way to more, and the tab's row in the longest language.
        for (tag in listOf("en", "fr", "ar")) { Lang.choose(tag); InGameStudio.backAt = 4; InGameStudio.shelf = "all"; shoot("shelf-$tag") { InGameScreen() }; InGameStudio.open = false; InGameStudio.backAt = 4; shoot("shelf-low-$tag", 700, 393, check = false) { InGameScreen() }; InGameStudio.open = false }
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    /** Five pages, names and words of the player's, and a moving picture that goes whole: all of it said, all of it to be looked at. */
    @Test fun aLongOne() {
        shelf()
        val ctx = rule.activity
        val still = BottomPictures.own(ctx, "pkite", false)
        val gif = File(ctx.cacheDir, "kite.gif").apply { outputStream().use { o -> BottomShareShot::class.java.getResourceAsStream("/gif/kite.gif")!!.copyTo(o) } }
        assertTrue(BottomSharing.moving(gif, BottomPictures.own(ctx, "pgot", true)))
        BottomStore.keep(m.tidy(m.picture(OwnPiece(id = "pfilm", name = "Kites"), "pgot", true, listOf(0.5f, 0.5f, 3f)))!!)
        assertTrue(still.isFile)
        val names = listOf("Race", "Map", "Notes for Sunday", "Music", "Last")
        val long = race.copy(id = "mylong", pages = race.pages!!.map { it.copy(name = "Race") }.take(1) + names.drop(1).mapIndexed { i, n -> Page("q$i", n, pieces = listOf(Piece("a", m.kindId("pfilm"), 0, 0, 3, 3), Piece("b", Kinds.CLOCK, 3, 0, 3, 2, "hands"), Piece("c", if (i % 2 == 0) Kinds.NOTES else Kinds.TROPHIES, 3, 2, 3, 3))) })
        BottomStore.keep(long)
        for (tag in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) { Lang.choose(tag); BottomSharing.open(BottomSharing.setup(long)); shoot("out-long-$tag") { BottomSharePanel() }; if (tag != "en") BottomSharing.close() else {
            for (n in 2..3) { rule.onNodeWithText("Look at pages").performClick(); shoot("out-long-pages-$n", again = true) { BottomSharePanel() } }
            BottomSharing.close()
        } }
        SystemPrefs.update { it.copy(singleScreen = true) }
        Lang.choose("fr"); BottomSharing.open(BottomSharing.setup(long)); shoot("one-out-long", 640, 480) { BottomSharePanel() }; BottomSharing.close()
        SystemPrefs.update { it.copy(singleScreen = false) }
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    /** The guide's two pictures (scripts/pictures.json). */
    @Test fun guidePictures() {
        shelf()
        Lang.choose("en")
        BottomStore.choose("myrace")
        InGameStudio.backAt = 0
        shoot("guide-setups") { InGameScreen() }
        rule.runOnUiThread { FocusMemory.remember(InGameStudio.ROUTE, "setup:myrace"); Nav.focusTick++ }
        shoot("guide-setups", again = true) { InGameScreen() }
        assertEquals("setup:myrace", FocusMemory.get(InGameStudio.ROUTE))
        InGameStudio.open = false
        val sent = BottomSharing.export(rule.activity, BottomSharing.setup(race), "Race night", "Mossfern", null)
        LookShare.show(staged(sent, LookShare.Source.Gallery(GalleryEntry(id = "race-night", name = "Race night", file = "looks/race-night/race-night.tandem", sha256 = "0".repeat(64), size = 1))))
        shoot("guide-arriving") { BottomArrivalPanel() }
        LookShare.discard()
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    /** Save pressed twice is one file; one under another name is a second. */
    @Test fun savedOnce() {
        shelf()
        Lang.choose("en")
        val dir = io.github.zahakj.tandem.Library.romsDir.resolve("tandem/looks").apply { deleteRecursively() }
        fun files() = dir.listFiles().orEmpty().count { it.name.endsWith(".tandem") }
        BottomSharing.open(BottomSharing.setup(race))
        shoot("saved-once") { BottomSharePanel() }
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(20_000) { files() == 1 }
        rule.waitForIdle()
        repeat(2) { rule.onNodeWithText("Save").performClick(); rule.waitForIdle(); Thread.sleep(400) }
        assertEquals(1, files())
        BottomSharing.close()
    }

    /** A handheld with one narrow screen: the picture over the words, the tiles two by two. */
    @Test @Config(sdk = [34], qualifiers = "w640dp-h480dp-land-xhdpi") fun oneScreen() {
        shelf()
        SystemPrefs.update { it.copy(singleScreen = true) }
        for (tag in listOf("en", "fr", "ar")) {
            Lang.choose(tag)
            BottomSharing.open(BottomSharing.setup(race))
            shoot("one-out-$tag", 640, 480) { BottomSharePanel() }
            LookQr.link = "https://example.org/looks/race-night/"
            shoot("one-qr-$tag", 640, 480) { BottomSharePanel() }
            BottomSharing.close()
            LookShare.show(staged(BottomSharing.export(rule.activity, BottomSharing.setup(race), "Race night", "Mossfern", null), LookShare.Source.Picked))
            shoot("one-in-$tag", 640, 480) { BottomArrivalPanel() }
            LookShare.discard()
        }
        SystemPrefs.update { it.copy(singleScreen = false) }
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    /** Two screens, the top one wide and low, as many handhelds have it: everything in view without moving the words. */
    @Test @Config(sdk = [34], qualifiers = "w700dp-h393dp-land-xhdpi") fun lowTop() {
        shelf()
        val sent = BottomSharing.export(rule.activity, BottomSharing.setup(race), "Race night", "Mossfern", null)
        for (tag in listOf("en", "fr", "ar")) {
            Lang.choose(tag)
            BottomSharing.open(BottomSharing.setup(race)); shoot("low-out-$tag", 700, 393) { BottomSharePanel() }; BottomSharing.close()
            LookShare.show(staged(sent, LookShare.Source.Picked)); shoot("low-in-$tag", 700, 393) { BottomArrivalPanel() }; LookShare.discard()
        }
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    /** Sharing on the smallest screen: every word and tile there, and down and up reach both rows and all the words. */
    @Test @Config(sdk = [34], qualifiers = "w427dp-h320dp-land-xhdpi") fun oneScreenSmallOut() {
        shelf()
        SystemPrefs.update { it.copy(singleScreen = true) }
        for (tag in listOf("en", "fr", "ar")) { Lang.choose(tag); BottomSharing.open(BottomSharing.setup(race)); shoot("small-out-$tag", 427, 320) { BottomSharePanel() }; BottomSharing.close() }
        SystemPrefs.update { it.copy(singleScreen = false) }
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    /** Every card there is where there is one screen, [wide] by [high]: something for two screens, and a look of the home from two and from one. */
    private fun cards(size: String, wide: Int, high: Int) {
        shelf()
        SystemPrefs.update { it.copy(singleScreen = true) }
        val home = LookShare.export(rule.activity, LookShare.Draft("Sunset arcade", "Mossfern", ""))
        fun look(two: Boolean): LookShare.Staged {
            val u = LookFile.read(home.file.inputStream(), File(rule.activity.cacheDir, "h${System.nanoTime()}"))
            val l = if (two) u.manifest.look.copy(bottomMode = "art") else u.manifest.look.ofOneScreen()
            return LookShare.Staged(LookFile.Unpacked(u.dir, u.manifest.copy(look = l), u.theme), LookShare.Source.Picked)
        }
        fun of(t: BottomSharing.Thing, name: String) = staged(BottomSharing.export(rule.activity, t, name, "Mossfern", null), LookShare.Source.Picked)
        try {
            for (tag in listOf("en", "fr", "ar")) {
                Lang.choose(tag)
                fun card(name: String, s: LookShare.Staged) { LookShare.show(s); shoot("$size-$name-$tag", wide, high) { LookPreviewPanel() }; LookShare.discard() }
                card("setup", of(BottomSharing.setup(race), "Race night"))
                // A handheld with no second screen at all: keeping it would be for nothing.
                ScreenRoles.hasBottom = false
                card("setup-alone", of(BottomSharing.setup(race), "Race night"))
                card("piece-alone", of(BottomSharing.piece(laps, race), "Lap counter"))
                ScreenRoles.hasBottom = true
                card("home", look(true))
                SystemPrefs.update { it.copy(singleScreen = false) }
                card("home-on-two", look(false))
                SystemPrefs.update { it.copy(singleScreen = true) }
            }
        } finally { ScreenRoles.hasBottom = true; SystemPrefs.update { it.copy(singleScreen = false) } }
        assertEquals("words cut", "", cut.distinct().joinToString(" | "))
    }

    @Test fun oneScreenWide() = cards("wide", 960, 540)
    @Test @Config(sdk = [34], qualifiers = "w800dp-h600dp-land-xhdpi") fun oneScreenSquarish() = cards("square", 800, 600)
    @Test @Config(sdk = [34], qualifiers = "w427dp-h320dp-land-xhdpi") fun oneScreenSmall() = cards("small", 427, 320)
}
