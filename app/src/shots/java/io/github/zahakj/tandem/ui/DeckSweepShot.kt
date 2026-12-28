package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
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
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every tile and option card of Make it yours laid out and measured ([PictureFit]'s tags): on every tab and part, on
 * every kind of home, in the seven languages, at the usual and at the largest text size. A drawing closer to its box
 * than the clear space, off the middle, a box outside its tile, a text cut, covered or outside its tile fails; a box
 * marked as filled on purpose is not measured inside. Writes what it finds to `deck/sweep.tsv` and a contact sheet of
 * every tab. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class DeckSweepShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "deck").apply { mkdirs() }
    // The Thor's bottom screen: 1240 x 1080 px at 369 dpi.
    private val px = 369f / 160f
    private val deckW = 537
    private val deckH = 468
    /** The room the deck gets when it isn't the usual one, and whether it is the one that shares a screen with the home. */
    private var room by mutableStateOf<Pair<Int, Int>?>(null)
    private var slim by mutableStateOf(false)
    private var font by mutableFloatStateOf(1f)
    private val faults = ArrayList<String>()
    private val sheet = ArrayList<Pair<String, Bitmap>>()

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pfs = Platforms.all(ctx)
        Libraries.all = listOf("switch", "psp", "gba", "snes").mapNotNull { id ->
            val p = pfs.firstOrNull { it.id == id } ?: return@mapNotNull null
            PlatformLibrary(p, List(3) { i -> Game(p, File(Library.romsDir, "$id/Game $i.rom"), "Game ${i + 1}", null) }, ArtIndex(emptyList(), true, emptyList()))
        }
    }

    private fun settle() {
        repeat(3) { rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
    }

    private fun shoot(name: String) {
        val view = rule.activity.window.decorView
        val full = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(full))
        // The deck is at the start of the window: its right in Arabic.
        val w = (deckW * px).toInt()
        sheet += name to Bitmap.createBitmap(full, if (Lang.locale.language == "ar") full.width - w else 0, 0, w, (deckH * px).toInt())
        full.recycle()
    }

    private fun SemanticsNode.tag(): String? = config.getOrNull(SemanticsProperties.TestTag)
    private fun SemanticsNode.all(): List<SemanticsNode> = children.flatMap { listOf(it) + it.all() }

    /** Where [n] is drawn, whatever cuts it. */
    private fun whole(root: SemanticsNode, n: SemanticsNode): Rect = root.layoutInfo.coordinates.localBoundingBoxOf(n.layoutInfo.coordinates, clipBounds = false)

    /** Inside [o], by PictureFit's clear-space rule with no room asked. */
    private fun Rect.inside(o: Rect) = PictureFit.tight(o, this, 0.dp, px).isEmpty()

    /** The room [least] kept on every side of [o]. */
    private fun Rect.clearOf(o: Rect, least: androidx.compose.ui.unit.Dp = PictureFit.Clear) = PictureFit.tight(o, this, least, px).isEmpty()

    private fun Rect.meets(o: Rect, slack: Float = 0.75f) = left < o.right - slack && o.left < right - slack && top < o.bottom - slack && o.top < bottom - slack

    private fun f(r: Rect) = "%.0f,%.0f %.0fx%.0f".format(r.left / px, r.top / px, r.width / px, r.height / px)

    /** Measures every tile on show; [lazy]: tiles half out of a strip that scrolls are left for when they are in. */
    private fun check(where: String, lazy: Boolean) {
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        for (tile in root.all().filter { it.tag() == PictureFit.TILE }) {
            val t = whole(root, tile)
            val seen = tile.boundsInRoot
            // A tile under the highlight is drawn a little bigger than it is laid out: only a real cut counts.
            val cut = seen.width < t.width * 0.9f || seen.height < t.height * 0.9f
            if (cut) { if (!lazy) faults += "$where\ttile cut\t${f(t)}"; continue }
            val inner = tile.all()
            val name = inner.firstNotNullOfOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.takeIf { inner.none { b -> (b.tag() == PictureFit.BOX || b.tag() == PictureFit.BLEED) && b.all().any { it.id == n.id } } } } ?: "?"
            fun fault(what: String) { faults += "$where\t$what\t$name" }
            val boxes = inner.filter { it.tag() == PictureFit.BOX || it.tag() == PictureFit.BLEED }
            if (boxes.isEmpty()) fault("no picture box")
            val pictured = HashSet<Int>()
            for (box in boxes) {
                val b = whole(root, box)
                pictured += box.all().map { it.id }
                if (!b.inside(t)) fault("box outside its tile ${f(b)} in ${f(t)}")
                for (n in box.all()) {
                    val r = whole(root, n)
                    when (n.tag()) {
                        PictureFit.INK -> if (box.tag() == PictureFit.BOX) {
                            if (!r.clearOf(b)) fault("drawing closer than the clear space: ${f(r)} in ${f(b)}")
                            if (PictureFit.offMiddle(b, r, px).let { Math.abs(it.x) > PictureFit.Slack.value * 2 || Math.abs(it.y) > PictureFit.Slack.value * 2 }) fault("drawing off the middle: ${f(r)} in ${f(b)}")
                        }
                        PictureFit.MARK -> if (!r.clearOf(b)) fault("mark closer than the clear space: ${f(r)} in ${f(b)}")
                    }
                }
                if (box.tag() == PictureFit.BOX && box.all().none { it.tag() == PictureFit.INK } && box.all().isNotEmpty()) fault("picture not measured")
            }
            val texts = inner.filter { it.id !in pictured && it.config.getOrNull(SemanticsProperties.Text) != null }
            for (n in texts) {
                val r = whole(root, n)
                val said = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text.orEmpty()
                if (said.isBlank()) continue
                if (!r.inside(t)) fault("text outside its tile: \"$said\"")
                val shown = n.boundsInRoot
                if (shown.width < r.width * 0.95f || shown.height < r.height * 0.95f) fault("text cut by its box: \"$said\"")
                val res = ArrayList<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(res)
                if (res.firstOrNull()?.let { l -> (0 until l.lineCount).any { l.isLineEllipsized(it) } } == true) fault("text does not fit: \"$said\"")
                for (box in boxes) if (r.meets(whole(root, box))) fault("text over the picture: \"$said\"")
                for (o in texts) if (o !== n && o.id < n.id && r.meets(whole(root, o))) fault("text over text: \"$said\"")
            }
        }
    }

    private fun sheetOut(name: String) {
        if (sheet.isEmpty()) return
        val cols = 4
        val w = (deckW * 1.15f).toInt(); val h = (deckH * 1.15f).toInt(); val cap = 22
        val rows = (sheet.size + cols - 1) / cols
        val out = Bitmap.createBitmap(cols * (w + 8) + 8, rows * (h + cap + 8) + 8, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(0xFF101014.toInt())
        val text = android.graphics.Paint().apply { color = android.graphics.Color.WHITE; textSize = 16f; isAntiAlias = true }
        val smooth = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        sheet.forEachIndexed { i, (label, bmp) ->
            val x = 8 + (i % cols) * (w + 8); val y = 8 + (i / cols) * (h + cap + 8)
            c.drawBitmap(bmp, null, android.graphics.Rect(x, y, x + w, y + h), smooth)
            c.drawText(label, x.toFloat(), (y + h + 17).toFloat(), text)
            bmp.recycle()
        }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.clear()
    }

    /** One home: every tab, every part's pages, and (with [held]) every option strip. */
    private fun sweep(layout: String, lang: String, size: Float, shots: Boolean, held: Boolean, only: Studio.Tab? = null, part: String? = null) {
        Lang.choose(lang)
        font = size
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }
        settle()
        val at = "$layout\t$lang\t$size"
        fun see(label: String, lazy: Boolean) {
            settle()
            check("$at\t$label", lazy)
            if (shots) shoot("$layout $lang x$size $label")
        }
        fun board(label: String) {
            val rows = Studio.rows()
            rows.chunked(StudioPlan.COLUMNS * 2).forEachIndexed { p, page ->
                Studio.focusKnob(page.first().en)
                see("$label ${p + 1}", lazy = false)
            }
            if (!held) return
            for (r in rows) {
                if (r.en != DockPicker.ROW && r.en != BarPicker.ROW && r.en != RowPicker.ROW && (r.toggle != null || (r.options == null && r.slider == null))) continue
                Studio.tapKnob(r.en)
                settle()
                if (Studio.level != Studio.Level.Adjust) continue
                // On the one that may stand in the dock: it is the last, off the edge otherwise.
                if (r.en == BarPicker.ROW) { BarPicker.go("settings"); settle() }
                see("$label › ${r.en}", lazy = true)
                Studio.tapB()
                settle()
            }
        }
        for (tab in Studio.Tab.entries) {
            if (only != null && tab != only) continue
            when (tab) {
                Studio.Tab.Parts -> {
                    Studio.show()
                    settle()
                    for (spot in Studio.spots()) {
                        if (part != null && spot.id != part) continue
                        Studio.show(spot = spot.id)
                        settle()
                        board(spot.id)
                    }
                }
                Studio.Tab.Tune, Studio.Tab.Share -> { Studio.show(tab = tab); settle(); board(tab.name) }
                else -> { Studio.show(tab = tab); see(tab.name, lazy = true) }
            }
        }
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
    }

    private fun start() {
        Store.init(ApplicationProvider.getApplicationContext())
        Studio.ctx = ApplicationProvider.getApplicationContext()
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(dock = BuiltInApps.all.take(4).map { a -> a.key }) }
        Lang.choose("en")
        library()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(px, font)) {
                TandemTheme {
                    Themes.Driver()
                    settingsCatalog()
                    Box(Modifier.fillMaxSize().background(Palette.NightDeep)) { StudioDeck(Modifier.size((room?.first ?: deckW).dp, (room?.second ?: deckH).dp), slim = slim) }
                }
            }
        }
        settle()
    }

    private fun report(name: String) {
        File(dir, "$name.tsv").writeText("layout\tlanguage\ttext size\twhere\tfault\ttile\n" + faults.distinct().joinToString("\n"))
        assertTrue("${faults.distinct().size} faults, see ${File(dir, "$name.tsv")}:\n" + faults.distinct().take(40).joinToString("\n"), faults.isEmpty())
    }

    /** The Share board alone, as a picture. */
    @Test fun share() {
        start()
        sweep("grid", "en", 1f, shots = true, held = false, only = Studio.Tab.Share)
        sheetOut("share")
        report("share")
    }

    /** The top bar's part alone, two of the bar's icons put away and Settings in the dock, every strip held, in English and Arabic. */
    @Test fun topBar() {
        start()
        Store.updateSettings { it.copy(look = it.look.copy(barHidden = listOf("achievements", "gallery"))) }
        io.github.zahakj.tandem.data.HomeStore.updateSettings { it.copy(showDock = true, dock = listOf("tandem:handbook", "tandem:settings")) }
        for (lang in listOf("en", "ar")) sweep("grid", lang, 1f, shots = true, held = true, only = Studio.Tab.Parts, part = "topbar")
        sheetOut("topbar")
        report("topbar")
    }

    /** The icons' part alone, every strip held, in English and Arabic. */
    @Test fun icons() {
        start()
        for (lang in listOf("en", "ar")) sweep("grid", lang, 1f, shots = true, held = true, only = Studio.Tab.Parts, part = "tiles")
        sheetOut("icons")
        report("icons")
    }

    /** The Dock part alone, every strip held (the apps' own too), in English and Arabic. */
    @Test fun dock() {
        start()
        for (lang in listOf("en", "ar")) sweep("grid", lang, 1f, shots = true, held = true, only = Studio.Tab.Parts, part = "dock")
        sheetOut("dock")
        report("dock")
    }

    /** Every tab on every layout in English, as contact sheets, option strips too. */
    @Test fun everyLayout() {
        start()
        for (layout in StudioPlan.layouts) {
            sweep(layout, "en", 1f, shots = true, held = layout == "grid" || layout == "shelves")
            sheetOut("sheet-$layout")
        }
        report("sweep-layouts")
    }

    /** Every kind of home in every language, at the usual and the largest text size. */
    @Test fun everyLanguage() {
        start()
        for (layout in listOf("grid", "shelves", "orbit", "spotlight", "stage")) for (lang in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) for (size in listOf(1f, 1.3f)) {
            val picture = layout == "grid" && size > 1f && (lang == "ar" || lang == "ja")
            sweep(layout, lang, size, shots = picture, held = size > 1f)
            if (picture) sheetOut("sheet-$layout-$lang-large")
        }
        report("sweep-languages")
    }

    /**
     * With next to no room, as the deck has for a moment while it opens: every tab and part of [layout] is laid out
     * without an error (Android checks a shape's corners as it is placed, so nothing needs to be drawn).
     */
    private fun tight(layout: String) {
        start()
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = layout)) }
        fun all(what: String) {
            for (beside in listOf(true, false)) for ((w, h) in listOf(833 to 0, 833 to 60, 833 to 150, 833 to 175, 833 to 190, 833 to 232, 60 to 232, 0 to 0)) {
                slim = beside; room = w to h
                runCatching { rule.mainClock.advanceTimeBy(64); rule.waitForIdle() }.onFailure { throw AssertionError("$what, $w x $h, beside the home: $beside", it) }
            }
        }
        for (tab in Studio.Tab.entries) {
            Studio.show(tab = tab); settle(); all("$tab")
            if (tab == Studio.Tab.Parts) for (spot in Studio.spots()) {
                Studio.show(spot = spot.id); settle()
                Studio.rows().chunked(StudioPlan.COLUMNS).forEach { Studio.focusKnob(it.first().en); settle(); all("${spot.id}, ${it.first().en}") }
            }
        }
    }

    @Test fun noRoomCarousel() = tight("carousel")
    @Test fun noRoomGrid() = tight("grid")
    @Test fun noRoomStage() = tight("stage")

    /** The pictures that size themselves by the room they get, in boxes down to nothing. */
    @Test fun picturesWithoutRoom() {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose("en")
        library()
        var box by mutableStateOf(120 to 90)
        var which by mutableStateOf(0)
        val roms = java.nio.file.Files.createTempDirectory("roms").toFile()
        val p = Libraries.all!!.first().platform
        val game = Game(p, File(roms, "${p.id}/Made up.rom"), "Made up", null)
        val cover = File(roms, "downloaded_media/${p.id}/covers/Made up.png").apply { parentFile!!.mkdirs() }
        cover.outputStream().use { Bitmap.createBitmap(30, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        Libraries.all = listOf(PlatformLibrary(p, listOf(game), ArtIndex(listOf(p.id), false, listOf(roms), roms)))
        assertTrue("the made-up cover is found", Libraries.of(game)?.box(game) != null)
        val pictures: List<Pair<String, @androidx.compose.runtime.Composable () -> Unit>> = listOf(
            "icon style" to { IconStyleScene(Themes.live.iconStyle) },
            "drawn icon" to { DrawnIcon("GBA", Devices.of("gba"), Palette.Mint, (box.first - 32).dp / 3) },
            "theme" to { ThemeMiniature(Store.allSettings.look, Modifier.fillMaxSize(), tile = (box.second - 12).dp) },
            "glyph" to { GlyphChip(Glyph.Play, Palette.Mint, (box.second - 12).dp) },
            "covers" to { CoverWall(listOf(game), Palette.Mint, Modifier.fillMaxSize()) },
        )
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.size(box.first.dp, box.second.dp)) { pictures[which].second() } } }
        for (i in pictures.indices) for ((w, h) in listOf(120 to 90, 60 to 20, 40 to 12, 20 to 8, 8 to 40, 40 to 1, 40 to 0, 0 to 0)) {
            which = i; box = w to h
            runCatching { rule.mainClock.advanceTimeBy(64); rule.waitForIdle() }.onFailure { throw AssertionError("${pictures[i].first}, $w x $h", it) }
        }
    }
}
