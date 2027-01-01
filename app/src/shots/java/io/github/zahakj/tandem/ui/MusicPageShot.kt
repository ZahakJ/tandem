package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.KeyEvent.KEYCODE_BUTTON_A
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import io.github.zahakj.tandem.data.MusicPrefs
import io.github.zahakj.tandem.data.MusicStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.music.Album
import io.github.zahakj.tandem.music.Deck
import io.github.zahakj.tandem.music.From
import io.github.zahakj.tandem.music.MusicLib
import io.github.zahakj.tandem.music.Piece
import io.github.zahakj.tandem.music.Shelf
import io.github.zahakj.tandem.music.Tags
import io.github.zahakj.tandem.audio.Tracks
import io.github.zahakj.tandem.music.Tune
import io.github.zahakj.tandem.music.TuneRef
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The music app with made-up albums: the wall, the room and its menu, on two screens and on the smallest one. */
class MusicPageShot : OneScreenPages() {
    private class Album4(val title: String, val artist: String, val back: Long, val shape: Long, val songs: List<String>)
    private val usual = Album.deckOf
    private val albums = listOf(
        Album4("Harbor Lights", "Mira Holt", 0xFF0B1026, 0xFF3A57B8, listOf("Night Ferry", "Low Tide", "The Longest Pier in the World, and the Even Longer Walk Back Home in the Rain After Midnight", "Buoys", "Signal Hill", "Fog Horn", "Morning Catch")),
        Album4("Small Weather", "The Quiet Rooms", 0xFFF3EEE4, 0xFFE9A48C, listOf("Paper Garden", "Drizzle", "Kettle", "Window Seat")),
        Album4("Copper Sun", "Ada Lindqvist", 0xFFB5522B, 0xFFF6C35B, listOf("Dust", "Red Road", "Cicadas")),
        Album4("Fern", "Oru", 0xFF1E4D3A, 0xFF9AD6A0, listOf("Moss", "Spore")),
        Album4("Long Way Round", "Oskar Lind", 0, 0, listOf("Slow Train Home", "Platform Nine", "Last Stop")),
    )

    /** Sounds like nothing and stands where it is told. */
    private class Still : Deck {
        override fun load(now: Piece, next: Piece?, ms: Long) { this.ms = ms }
        override fun next(next: Piece?) {}
        override fun run() {}
        override fun pause() {}
        override fun seek(ms: Long) { this.ms = ms }
        override fun volume(v: Float) {}
        override var ms = 0L
        override val length = 0L
        override fun release() {}
    }

    private fun shelf(): Shelf {
        val root = File(rule.activity.cacheDir, "songs").apply { deleteRecursively() }
        return Shelf(albums.flatMap { a ->
            val dir = File(root, a.title).apply { mkdirs() }
            if (a.back != 0L) File(dir, "cover.png").outputStream().use { o ->
                Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).also { b ->
                    val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    c.drawColor(a.back.toInt()); p.color = a.shape.toInt(); c.drawCircle(250f, 170f, 95f, p); c.drawRect(50f, 300f, 230f, 318f, p)
                }.compress(Bitmap.CompressFormat.PNG, 100, o)
            }
            a.songs.mapIndexed { i, s -> Tune(dir.path, "${i + 1} $s.mp3", 1, 1, Tags(s, a.artist, a.title, a.artist, i + 1, 1, 2020, 150_000L + 23_000 * i)) }
        })
    }

    private fun begin(prefs: (MusicPrefs) -> MusicPrefs = { it }) {
        Album.deckOf = { _, _ -> Still() }
        MusicLib.show(shelf())
        MusicStore.update { prefs(MusicPrefs(loved = listOf(TuneRef.of(MusicLib.shelf.tunes.first { it.title == "Low Tide" })))) }
    }

    private fun room(title: String, at: Int, ms: Long) {
        val r = MusicLib.shelf.records.first { it.title == title }
        val f = From.Album(r.key); val list = From.pieces(f, MusicLib.shelf, emptyList())
        Album.play(rule.activity, f, list, at, ms)
        MusicUi.open(rule.activity)
    }

    /** A real press, so the highlight is where the player's buttons put it. */
    private fun press(key: Int) { rule.runOnUiThread { for (a in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(a, key)) }; settle(900) }

    private val wall get() = MusicUi.route.key
    private fun lit(where: String, key: String) = assertEquals("$where: the highlight", key, FocusMemory.holder(wall))

    /** The wall always has a highlight: when the songs come in after it opened, and on a cover below what it shows. */
    private fun alwaysLit(where: String) {
        go("grid", "en") { begin(); Album.stop(); MusicLib.show(Shelf.EMPTY); FocusMemory.forget(wall); MusicUi.open(rule.activity) }
        lit("$where, no songs yet", "own:${Tracks.ids.first()}")
        press(KEYCODE_DPAD_RIGHT); press(KEYCODE_DPAD_RIGHT)
        lit("$where, moved on", "own:${Tracks.ids[2]}")
        rule.runOnUiThread { MusicLib.show(shelf()) }; settle(1500)
        lit("$where, songs came in", "songs")
        go("grid", "en") { begin(); FocusMemory.remember(wall, "own:${Tracks.ids.last()}"); MusicUi.open(rule.activity) }
        lit("$where, further down", "own:${Tracks.ids.last()}")
        // Into an album and back: on the same cover.
        val last = MusicLib.shelf.records.last().key
        go("grid", "en") { begin(); FocusMemory.remember(wall, last); MusicUi.open(rule.activity) }
        press(KEYCODE_BUTTON_A)
        assertEquals("$where: A opens it", From.Album(last), MusicUi.from)
        coversStay(where)
        rule.runOnUiThread { MusicUi.leave() }; settle(1500)
        lit("$where, back from an album", last)
    }

    /** In the room, what hung on the wall is still at hand, so it comes back with its covers and not empty for a moment. */
    private fun coversStay(where: String) {
        val r = MusicLib.shelf.records.last()
        val f = WallCovers.known["${r.key}@${r.tunes.first().changed}"]
        assertTrue("$where: the cover's file is known", f != null)
        assertTrue("$where: its picture is in memory", WallCovers.loader(rule.activity).memoryCache?.get(coil.memory.MemoryCache.Key(f!!.path)) != null)
    }

    private fun every(name: String, lang: String, theme: String? = null) {
        val look = { if (theme != null) Store.updateSettings { it.copy(look = it.look.copy(theme = theme)) } }
        val (on, back) = if (lang == "ar") KEYCODE_DPAD_LEFT to KEYCODE_DPAD_RIGHT else KEYCODE_DPAD_RIGHT to KEYCODE_DPAD_LEFT
        go("grid", lang, look) { begin(); Album.stop(); FocusMemory.remember(wall, "songs"); MusicUi.open(rule.activity) }
        lit(name, "songs")
        press(on); lit(name, "loved"); press(back); lit(name, "songs")
        shoot("$name wall")
        assertTrue("$name: the wall says B", rule.onAllNodesWithText(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.common_back), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        repeat(3) { press(on) }
        assertTrue("$name: three steps on is an album", MusicUi.chosen?.from is From.Album && FocusMemory.holder(wall) != null)
        shoot("$name wall album")
        go("grid", lang, look) { begin(); room("Harbor Lights", 1, 62_000) }
        shoot("$name room dark")
        go("grid", lang, look) { begin(); room("Harbor Lights", 2, 90_000) }
        shoot("$name room long")
        go("grid", lang, look) { begin(); room("Small Weather", 0, 40_000) }
        shoot("$name room pale")
        go("grid", lang, look) { begin(); room("Long Way Round", 2, 150_000) }
        shoot("$name room none")
        rule.runOnUiThread { MusicUi.menu() }; settle(700)
        shoot("$name menu")
        rule.runOnUiThread { ToolMenu.close() }; settle(300)
        go("grid", lang, look) { begin(); Album.stop(); MusicUi.open(rule.activity); MusicUi.enter(From.Own, From.pieces(From.Own, MusicLib.shelf, emptyList()), 2); MusicUi.press(rule.activity, 2) }
        shoot("$name room own")
    }

    @After fun away() { Album.stop(); MusicUi.leave(); Album.deckOf = usual; MusicStore.update { MusicPrefs() }; MusicLib.show(Shelf.EMPTY) }

    @Test fun oneScreen() {
        open()
        size = nova; alwaysLit("one screen")
        for (s in listOf(nova, Size(640, 480), Size(569, 427, 1.3f))) { size = s; every("$s", "en") }
        size = nova
        every("arabic", "ar"); every("paper", "en", "paper")
        sheetOut("music-one")
    }

    @Test @org.robolectric.annotation.Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun twoScreens() {
        size = Size(832, 468); other = Size(537, 468)
        open()
        alwaysLit("two screens")
        every("two", "en"); every("two arabic", "ar"); every("two paper", "en", "paper")
        other = null
        go("grid", "en", { Store.updateSettings { it.copy(look = it.look.copy(font = "racer")) } }) { begin(); Album.stop(); FocusMemory.remember(wall, "songs"); MusicUi.open(rule.activity) }
        shoot("two racer wall")
        sheetOut("music-two")
    }
}
