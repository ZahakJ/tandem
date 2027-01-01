package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.CompanionItem
import io.github.zahakj.tandem.CompanionNav
import io.github.zahakj.tandem.CompanionTool
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.MenuGame
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.MenuState
import io.github.zahakj.tandem.MusicDo
import io.github.zahakj.tandem.bottom.Kinds
import io.github.zahakj.tandem.bottom.Piece
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.Deck
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.GameMix
import io.github.zahakj.tandem.music.MusicLib
import io.github.zahakj.tandem.music.Shelf
import io.github.zahakj.tandem.music.Tags
import io.github.zahakj.tandem.music.Tune
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The player's music while they play: the piece at its sizes and styles, the game page's line, the menu, the music page. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w620dp-h540dp-land-xhdpi")
class MusicPieceShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "musicpiece").apply { mkdirs() } }
    private val scene = mutableStateOf<@Composable () -> Unit>({})
    private val usual = Album.deckOf
    private val heard = Album.unheardOf
    private val could = GameMix.possible
    private val set = GameMix.ask
    private val at = GameMix.isAt
    private val level = HashMap<String, Float>()

    /** A game whose sound can be set, without a device to do it. */
    private fun game(on: Boolean) = rule.runOnUiThread { GameMix.possible = { on }; GameMix.ask = { _, g, l -> level[g] = l }; GameMix.isAt = { level[it] ?: 1f }; GameMix.play(rule.activity, GameMix.Beside("stand:in", "org.example.game")) }

    internal class Still : Deck {
        override fun load(now: io.github.zahakj.tandem.music.Piece, next: io.github.zahakj.tandem.music.Piece?, ms: Long) { this.ms = ms }
        override fun next(next: io.github.zahakj.tandem.music.Piece?) {}
        override fun run() {}
        override fun pause() {}
        override fun seek(ms: Long) { this.ms = ms }
        override fun volume(v: Float) {}
        override var ms = 0L
        override val length = 0L
        override fun release() {}
    }

    private fun shelf(): Shelf = Shelf(listOf(Triple("Harbor Lights", "Mira Holt", listOf(0xFF0B1026, 0xFF3A57B8)), Triple("Small Weather", "The Quiet Rooms", listOf(0xFFF3EEE4, 0xFFE9A48C)), Triple("Copper Sun", "Ada Lindqvist", listOf(0xFFB5522B, 0xFFF6C35B))).flatMap { (title, by, c) ->
        val d = File(rule.activity.cacheDir, "songs/$title").apply { mkdirs() }
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { val p = Paint(Paint.ANTI_ALIAS_FLAG); drawColor(c[0].toInt()); p.color = c[1].toInt(); drawCircle(250f, 170f, 95f, p); drawRect(50f, 300f, 230f, 318f, p) }
        File(d, "cover.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        listOf("Night Ferry", "The Longest Pier in the World, and the Even Longer Walk Back", "Buoys", "Signal Hill").mapIndexed { i, s -> Tune(d.path, "${i + 1} $s.mp3", 1, 1, Tags(s, by, title, by, i + 1, 1, 2020, 200_000L)) }
    })

    private fun settle(ms: Int = 1200) { Snapshot.sendApplyNotifications(); repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(12) } }
    private fun save(name: String) { settle(); val b = SettingsClarityShot.picture(rule.activity); File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
    private fun show(font: Float = 1f, content: @Composable () -> Unit) { rule.runOnUiThread { scene.value = { CompositionLocalProvider(LocalDensity provides Density(2f, font)) { TandemTheme { Box(Modifier.fillMaxSize().background(Palette.Night)) { content() } } } } }; settle() }

    private fun begin(album: String?, at: Int = 0) = rule.runOnUiThread {
        rule.activity.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 7, 0)
        Music.init(rule.activity)
        Album.deckOf = { _, _ -> Still() }
        Album.unheardOf = { false }
        MusicLib.show(shelf())
        if (album != null) { val r = MusicLib.shelf.records.first { it.title == album }; val f = From.Album(r.key); Album.play(rule.activity, f, From.pieces(f, MusicLib.shelf, emptyList()), at, 74_000, shuffle = false) }
    }

    @After fun away() { GameMix.over(); GameMix.possible = could; GameMix.ask = set; GameMix.isAt = at; Album.stop(); Album.unheardOf = heard; CompanionMusic.hide(); MusicUi.leave(); Album.deckOf = usual; MusicStore.update { MusicPrefs() }; MusicLib.show(Shelf.EMPTY); Lang.choose("en") }

    private val rows = CompanionNav.list(true, listOf(CompanionTool.Screenshot, CompanionTool.Clip, CompanionTool.Notes, CompanionTool.Achievements), emptyList())

    /**
     * In large words a title of two lines goes and one of one comes: on the cover it stands where it stays. In the usual ones the
     * list of what is next gets shorter. Nothing jumps in any of them.
     */
    @Test fun aSongChangesWithoutAJump() {
        /** Each place and for how many pictures: "324x38". */
        fun runs(at: List<Float>) = at.fold(ArrayList<Pair<Int, Int>>()) { l, y -> l.apply { if (lastOrNull()?.first == y.toInt()) add(removeAt(lastIndex).let { it.first to it.second + 1 }) else add(y.toInt() to 1) } }.joinToString(" ") { "${it.first}x${it.second}" }
        rule.mainClock.autoAdvance = false
        rule.setContent { androidx.compose.runtime.key(scene.value) { scene.value() } }
        val ctx = rule.activity
        for ((style, font) in listOf("cover" to 1.3f, "card" to 1.3f, "cover" to 1f, "card" to 1f)) {
            val name = "$style-${if (font > 1f) "large" else "usual"}"
            begin(album = "Harbor Lights", at = 1); game(true)
            show(font) {
                val env = madeUpEnv(ctx, { false }) { if (it is CompanionItem.Music) MusicControl.press(ctx, it.what) {} }
                Box(Modifier.offset(10.dp, 10.dp).size(592.dp, 392.dp)) { LookScope(env.look) { MusicPiece(Piece("m", Kinds.MUSIC, 0, 0, 6, 4, style), env) } }
            }
            settle(1500)
            fun button() = rule.onNodeWithContentDescription("Next song").fetchSemanticsNode().boundsInRoot.top
            fun top(words: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.top }.filter { it < button() }.minOrNull()
            val title = ArrayList<Float>(); val old = arrayListOf(top("The Longest Pier")!!); val under = arrayListOf(button())
            rule.onNodeWithContentDescription("Next song").performClick()
            repeat(40) { n ->
                Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(16)
                top("Buoys")?.let(title::add); top("The Longest Pier")?.let(old::add)
                under += button()
                if (n in listOf(0, 1, 6, 12, 18, 30)) { val b = SettingsClarityShot.picture(rule.activity); File(dir, "title-$name-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
            }
            org.junit.Assert.assertTrue("$name: the next title was seen coming: ${runs(title)}", title.size > 15)
            for ((what, at) in listOf("next" to title, "old" to old, "buttons" to under)) org.junit.Assert.assertTrue("$name: $what jumps; next ${runs(title)}, old ${runs(old)}, buttons ${runs(under)}", at.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) <= 12f })
            if (name == "cover-large") org.junit.Assert.assertTrue("it stands where it stays: ${runs(title)}", title.all { kotlin.math.abs(it - title.last()) <= 1f })
        }
    }

    @Test fun theyAllShowOneSong() {
        rule.mainClock.autoAdvance = false
        rule.setContent { androidx.compose.runtime.key(scene.value) { scene.value() } }
        begin(album = "Small Weather")
        val ctx = rule.activity
        val lit = mutableStateOf<CompanionItem?>(null)
        @Composable fun page(style: String?, vararg p: Piece) {
            val env = madeUpEnv(ctx, { it == lit.value }) { if (it is CompanionItem.Music) MusicControl.press(ctx, it.what) {} }
            for (x in p) Box(Modifier.offset((10 + x.x * 100).dp, (10 + x.y * 100).dp).size((x.w * 100 - 8).dp, (x.h * 100 - 8).dp)) { LookScope(env.look) { MusicPiece(x.copy(style = style), env) } }
        }
        fun p(x: Int, y: Int, w: Int, h: Int) = Piece("m$x$y", Kinds.MUSIC, x, y, w, h)
        for (style in listOf("card", "cover", "open")) {
            show { page(style, p(0, 0, 6, 1), p(0, 1, 4, 2), p(4, 1, 2, 1), p(4, 2, 2, 1), p(0, 3, 3, 2), p(3, 3, 3, 1)) }; save("sizes-$style")
            show { page(style, p(0, 0, 6, 4)) }; save("large-$style")
        }
        show(1.3f) { page("card", p(0, 0, 6, 1), p(0, 1, 4, 2), p(0, 3, 6, 2)) }; save("words-large")
        for (d in listOf(MusicDo.Open, MusicDo.Toggle, MusicDo.Level)) { lit.value = CompanionItem.Music(d); show { page("card", p(0, 0, 6, 4)) }; save("lit-$d") }
        lit.value = CompanionItem.Music(MusicDo.Previous); show { page("cover", p(0, 0, 6, 3), p(0, 3, 4, 2)) }; save("lit-Previous-cover")
        lit.value = null
        for (tag in listOf("ar", "ja", "fr")) { Lang.choose(tag); show { page("card", p(0, 0, 6, 4), p(0, 4, 6, 1)) }; save("large-$tag") }
        // With a game whose sound can be set.
        game(true); rule.runOnUiThread { GameMix.level(0.4f) }
        for (tag in listOf("ar", "fr", "es", "en")) { Lang.choose(tag); show { page("card", p(0, 0, 6, 4)) }; save("game-$tag") }
        for (style in listOf("card", "cover", "open")) { show { page(style, p(0, 0, 6, 3), p(0, 3, 3, 2)) }; save("game-three-$style") }
        show { page("cover", p(0, 0, 6, 4)) }; save("game-cover")
        show { page("card", p(0, 0, 3, 3), p(3, 0, 3, 4)) }; save("game-narrow")
        show(1.3f) { page("card", p(0, 0, 6, 4)) }; save("game-words-large")
        for (d in listOf(MusicDo.Game, MusicDo.Only)) { lit.value = CompanionItem.Music(d); show { page("card", p(0, 0, 6, 4)) }; save("game-lit-$d") }
        lit.value = null
        rule.runOnUiThread { GameMix.only(true) }; settle(300)
        assertEquals(0f, level["org.example.game"])
        show { page("card", p(0, 0, 6, 4)) }; save("game-only")
        Lang.choose("en")
        // One press here, and every other place says it.
        show { page("card", p(0, 0, 6, 1)) }
        rule.onNodeWithContentDescription("Pause").performClick(); settle(400)
        assertFalse(Album.now!!.playing)
        rule.onNodeWithContentDescription("Play").performClick(); settle(400)
        rule.onNodeWithContentDescription("Next song").performClick()
        for (i in 0..5) { rule.mainClock.advanceTimeBy(48); val b = SettingsClarityShot.picture(rule.activity); File(dir, "change-$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        save("long-title")
        // The game page: with music, with something to go on with, with nothing.
        val art = android.graphics.BitmapFactory.decodeFile(StandIn.info(ctx).hero)
        val ink = PlayInk.of(art)
        // As the companion has it: what the header needs on this art is read from its pieces.
        val cut = ArtPieces.of(art)
        val facts = SheetFacts(StandIn.TITLE, "42 min", art = art.asImageBitmap(), clock = "17:42", battery = "72%")
        val levels = listOf(PageLevel(CompanionItem.Level(0), Glyph.Dim, 0.6f, "60%"), PageLevel(CompanionItem.Level(1), Glyph.Volume, 0.4f, "40%"), PageLevel(CompanionItem.Wifi, Glyph.Wifi, null, "On"))
        fun game(music: List<CompanionItem>) = CompanionNav.list(true, listOf(CompanionTool.Screenshot, CompanionTool.Clip, CompanionTool.Notes, CompanionTool.Achievements), emptyList(), music)
        show { SheetType { GamePage(facts, ink, pageRows(game(CompanionNav.musicLine(true, true)), false, false, null), null, levels, music = Album.now, still = true, pieces = cut) } }; save("page-on")
        // The song's place begins and ends where the rows over it do, or the highlight jumps sideways on its way down.
        fun place(words: String) = rule.onNode(androidx.compose.ui.test.hasText(words, substring = true) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNode().boundsInRoot
        val row = place("All apps")
        assertEquals("the song begins with the rows", row.left, place("The Quiet Rooms").left, 1f)
        assertEquals("next ends with the rows", row.right, rule.onNodeWithContentDescription("Next song").fetchSemanticsNode().boundsInRoot.right, 1f)
        show { SheetType { GamePage(facts, ink, pageRows(game(CompanionNav.musicLine(true, true)), false, false, null), CompanionItem.Music(MusicDo.Toggle), levels, music = Album.now, still = true, pieces = cut) } }; save("page-lit")
        // Opened as a player opens it, the highlight comes to rest where it lies on the page at rest.
        fun foot() = SettingsClarityShot.picture(rule.activity).let { b -> Bitmap.createBitmap(b, 0, b.height - 260, b.width, 260) }
        for (d in listOf(MusicDo.Open, MusicDo.Toggle)) {
            val (rest, opened) = listOf(true, false).map { s ->
                show { SheetType { GamePage(facts, ink, pageRows(game(CompanionNav.musicLine(true, true)), false, false, null), CompanionItem.Music(d), levels, music = Album.now, still = s, pieces = cut) } }
                settle(1500); if (!s) save("page-opened-$d"); foot()
            }
            org.junit.Assert.assertTrue("the highlight on $d lies on it", rest.sameAs(opened))
        }
        show { SheetType { GamePage(facts, ink, pageRows(rows, false, false, null), null, levels, still = true, pieces = cut) } }; save("page-none")
        // The menu over the game.
        val state = MenuState(io.github.zahakj.tandem.InGameMenu.items(true, true, true, progress = true, close = true, music = true)).apply { put(MenuItem.Music) }
        show { InGameMenuSheet(state, MenuGame.NONE, true, {}, {}) { inGameMenuWidth(it, 620.dp, 1f) } }; save("menu")
        rule.runOnUiThread { state.openMusic() }; save("menu-music")
        rule.runOnUiThread { state.openMusic(game = true); repeat(5) { state.move(io.github.zahakj.tandem.monitor.Pad.Down) } }; save("menu-music-game")
        // The music page beside the game.
        rule.runOnUiThread { CompanionMusic.show(ctx) }; game(true)
        show { CompanionMusicPanel() }; save("music-page")
        rule.runOnUiThread { repeat(5) { CompanionMusic.onPad(ctx, io.github.zahakj.tandem.monitor.Pad.Down, false) } }; save("music-page-level")
        rule.runOnUiThread { CompanionMusic.toAlbums() }; save("music-albums")
        rule.runOnUiThread { CompanionMusic.pick(From.Own) }; settle(300)
        assertEquals("looking puts nothing on", "The Quiet Rooms", Album.now!!.artist)
        rule.runOnUiThread { CompanionMusic.hide() }
        rule.runOnUiThread { Album.stop() }
        show { page("card", p(0, 0, 6, 1), p(0, 1, 4, 2), p(4, 1, 2, 1)) }; save("start")
        show { SheetType { GamePage(facts, ink, pageRows(game(CompanionNav.musicLine(false, true)), false, false, null), null, levels, still = true, pieces = cut) } }; save("page-start")
    }
}

/** What a page draws from, with the player's real music in place of a drawing's. */
@Composable
private fun madeUpEnv(ctx: android.content.Context, lit: (CompanionItem) -> Boolean, tap: (CompanionItem) -> Unit): PieceEnv {
    val e = standInEnv(ctx, io.github.zahakj.tandem.bottom.Whole.of(io.github.zahakj.tandem.bottom.BuiltIn.classic), io.github.zahakj.tandem.bottom.BuiltIn.companion)
    return PieceEnv(e.info, e.ctx, e.look, e.now, e.snap, e.readout, e.face, e.steady, e.tools, e.apps, e.canClose, e.levels, lit, tap, null)
}
