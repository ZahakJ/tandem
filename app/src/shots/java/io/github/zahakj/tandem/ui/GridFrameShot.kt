package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.TileFrame
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The icon grid with its frames: none, thin and thick, big icons, a picture without a tile, in light and dark. Only with `-Ptandem.shots`. */
class GridFrameShot : OneScreenPages() {
    private fun look(f: (Look) -> Look) = rule.runOnUiThread { Store.updateSettings { it.copy(look = f(it.look)) } }

    /** A drawing with a see-through ground. */
    private fun kite(): String = File(rule.activity.filesDir, "kite.png").apply {
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        fun side(color: Int, vararg at: Float) { p.color = color; c.drawPath(android.graphics.Path().apply { moveTo(at[0], at[1]); for (i in 2 until at.size step 2) lineTo(at[i], at[i + 1]); close() }, p) }
        side(0xFF8E7CF0.toInt(), 200f, 20f, 60f, 170f, 200f, 360f); side(0xFF5E4BC4.toInt(), 200f, 20f, 340f, 170f, 200f, 360f)
        outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle()
    }.path

    /** Systems, two big icons, games and a folder on the grid. */
    private fun fill() = rule.runOnUiThread {
        val games = listOf("Comet Courier", "Coral Quest").map { "game:" + game(it).key } + sys("snes").games.drop(2).take(4).map { "game:" + it.key }
        IconGridStore.update {
            it.copy(
                folders = listOf(HomeFolder("mine", "Mine", games.take(4))), added = games.distinct(),
                // The wide icon lies over the third place too.
                order = listOf("s:snes", games[0], io.github.zahakj.tandem.data.GridSlots.EMPTY, "folder:mine", games[1], "s:gba") + games.drop(2),
                spans = mapOf("s:snes" to GridSpan(2, 1)),
                styles = mapOf("s:gba" to FolderStyle(icon = FolderStyle.ICON_FILE, iconFile = kite(), shape = FolderStyle.SHAPE_FREE)),
            )
        }
    }

    private fun round(tag: String, lang: String, vararg frames: String) {
        for (f in frames) {
            look { it.copy(tileFrame = f) }; settle(1200)
            shoot("$lang $f")
        }
        // And with the highlight on a wide icon and on a game.
        pressed(KeyEvent.KEYCODE_DPAD_RIGHT, 4); settle(900); shoot("$lang wide lit")
        pressed(KeyEvent.KEYCODE_DPAD_DOWN, 4); settle(900); shoot("$lang game lit")
        sheetOut("frames-$tag")
    }

    @Test(timeout = 600_000) @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        for (theme in listOf("pastel-night", "paper")) {
            go("grid", "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = theme, gridAcross = 6, gridRoundness = 0.26f)) } }) { }
            fill(); settle(1500)
            round("two-$theme", "en", TileFrame.NONE, TileFrame.THIN, TileFrame.THICK)
        }
        look { it.copy(tileFrame = TileFrame.NONE, theme = "pastel-night") }
    }

    /** The frame is the icon's own place: what is on the grid stands where it stood, and its edge has the frame's colour. */
    @Test(timeout = 600_000) fun oneScreen() {
        size = Size(854, 480)
        open()
        go("grid", "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night", gridAcross = 6, gridRoundness = 0.26f)) } }) { }
        fill(); settle(1500)
        fun at(key: String) = SwapFx.tiles[key]!!.boxInRoot()
        val before = at("folder:mine")
        fun edge(): Int { var c = 0; shoot("edge") { b -> c = b.getPixel((before.left + before.width * 0.03f).toInt(), before.center.y.toInt()) }; return c }
        val bare = edge()
        look { it.copy(tileFrame = TileFrame.THICK) }; settle(1200)
        assertEquals("the icon stays where it was", before, at("folder:mine"))
        val item = IconGrid.menuData!!.first.item("folder:mine")!!
        val want = TileFaces.tone(item.color, 0f, true, Palette.Night.copy(alpha = 1f))
        val now = androidx.compose.ui.graphics.Color(edge())
        assertTrue("the frame's colour at its edge: $now, wanted $want", kotlin.math.abs(now.red - want.red) + kotlin.math.abs(now.green - want.green) + kotlin.math.abs(now.blue - want.blue) < 0.06f)
        assertTrue("another look than without", androidx.compose.ui.graphics.Color(bare) != now)
        for (lang in listOf("en", "ar")) for (s in listOf(Size(854, 480), Size(640, 480), Size(569, 427, 1.3f))) {
            size = s
            go("grid", lang) { }
            fill(); look { it.copy(tileFrame = TileFrame.THICK) }; settle(1500)
            pressed(if (lang == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT, 4); settle(900)
            shoot("$lang $s thick")
        }
        // Where it is chosen, and the shape of one icon.
        size = Size(854, 480)
        go("grid", "en") { Studio.show(spot = "tiles", knob = "Icon frame") }
        shoot("studio")
        rule.runOnUiThread { Studio.tapKnob("Icon frame") }; settle(2000); shoot("studio choices")
        rule.runOnUiThread { Studio.close() }; settle(800)
        go("grid", "en") { }
        fill(); settle(1000); rule.runOnUiThread { TileEditor.open("s:gba", null) }; settle(2000); shoot("no tile, edited")
        sheetOut("frames-one")
        look { it.copy(tileFrame = TileFrame.NONE) }
    }

    /** No tile is for an icon that shows a picture: a game without a box keeps its tile, and so does a symbol put over a picture. */
    @Test(timeout = 600_000) fun noTile() {
        size = Size(854, 480)
        open()
        go("grid", "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night", gridAcross = 6, gridRoundness = 0.26f)) } }) { }
        val games = Libraries.all.orEmpty().flatMap { it.games }
        rule.runOnUiThread { games.forEach { CoverArts.of(it) } }; settle(2500)
        // One of them loses every picture it had.
        rule.runOnUiThread { val g = games.last(); CoverArts.of(g).orEmpty().forEach { it.file.delete(); CoverArts.forget(g.key, it.file.path) } }; settle(300)
        rule.runOnUiThread { games.forEach { CoverArts.of(it) } }; settle(2500)
        fun box(g: io.github.zahakj.tandem.Game) = CoverArts.of(g)?.let { CoverArts.boxOf(it) }
        val with = games.first { box(it) != null }
        val bare = games.first { CoverArts.of(it) != null && box(it) == null }
        val keys = listOf(with, bare).map { "game:" + it.key }
        fun put(shape: String) = rule.runOnUiThread { IconGridStore.update { it.copy(added = keys, order = keys, styles = keys.associateWith { FolderStyle(shape = shape) }) } }
        put(FolderStyle.SHAPE_THEME); settle(1500); shoot("with tiles")
        put(FolderStyle.SHAPE_FREE); settle(1500); shoot("no tile")
        val items = keys.map { IconGrid.menuData!!.first.item(it)!! }
        assertTrue("a box can stand free", FolderStyle.SHAPE_FREE in shapesOf(items[0]) && TileFaces.isFree(items[0]))
        assertTrue("no box keeps its tile", FolderStyle.SHAPE_FREE !in shapesOf(items[1]) && !TileFaces.isFree(items[1]))
        val symbol = FolderLooks.restyle(items[0].plain!!, FolderStyle(icon = FolderStyle.ICON_GLYPH, glyph = "Star", shape = FolderStyle.SHAPE_FREE))
        assertTrue("a symbol over a picture", FolderStyle.SHAPE_FREE !in shapesOf(symbol))
        assertEquals(FolderStyle.SHAPE_THEME, shapeOf(symbol, symbol.style!!))
        sheetOut("no-tile")
    }

    /** The highlight on its way over thick frames, and what a step costs with them and without: both on this computer, so only beside each other. */
    @Test(timeout = 600_000) fun moving() {
        size = Size(854, 480)
        open()
        // Round and back to where it began, so that every round is the same walk.
        val keys = with(KeyEvent.KEYCODE_DPAD_RIGHT to KeyEvent.KEYCODE_DPAD_LEFT) { listOf(first, first, KeyEvent.KEYCODE_DPAD_DOWN, second, second, KeyEvent.KEYCODE_DPAD_UP, second) }
        go("grid", "en", then = { Store.updateSettings { it.copy(look = it.look.copy(theme = "pastel-night", gridAcross = 6, gridRoundness = 0.26f)) } }) { }
        fill(); settle(1500)
        val took = HashMap<String, MutableList<Long>>()
        // Warm first; then the two in turn, so neither has the better half.
        for (round in 0 until 7) for (f in listOf(TileFrame.NONE, TileFrame.THICK)) {
            look { it.copy(tileFrame = f) }; settle(600)
            val from = System.nanoTime()
            for (k in keys) pressed(k, 12)
            if (round > 1) took.getOrPut(f) { ArrayList() } += (System.nanoTime() - from) / 1000 / (keys.size * 12)
        }
        note("frames-cost", took.map { (f, l) -> "$f: ${l.sorted()[l.size / 2]} us a frame (${l.sorted()})" })
        look { it.copy(tileFrame = TileFrame.THICK) }; settle(800)
        var n = 0
        val been = LinkedHashSet<String?>()
        for (k in keys) { pressed(k, 18) { keep("frames/film/%03d".format(n++)) }; been += FocusMemory.get(Route.Home.key) }
        assertTrue("the highlight went from icon to icon: $been", been.size >= 5)
        look { it.copy(tileFrame = TileFrame.NONE) }
    }
}
