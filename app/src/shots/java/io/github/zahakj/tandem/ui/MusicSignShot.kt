package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_BUTTON_A
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import io.github.zahakj.tandem.RunningGame
import io.github.zahakj.tandem.RunningGames
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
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
import io.github.zahakj.tandem.music.Tune
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** The music outside the music app: its small cover on every home, clear of everything, and the panel by touch and by the controller. */
@Config(qualifiers = "w2740dp-h1100dp-land-mdpi")
class MusicSignShot : OneScreenPages() {
    private val usual = Album.deckOf

    private class Still : Deck {
        override fun load(now: Piece, next: Piece?, ms: Long) { this.ms = ms }
        override fun next(next: Piece?) {}
        override fun run() {}
        override fun pause() {}
        override fun seek(ms: Long) { this.ms = ms }
        override fun volume(v: Float) {}
        override var ms = 0L
        override val length = 200_000L
        override fun release() {}
    }

    private fun play(at: Int = 0) {
        Album.deckOf = { _, _ -> Still() }
        // Heard: a silent device holds the music back, and the cover would only ever show its pause.
        rule.activity.getSystemService(android.media.AudioManager::class.java).let { it.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, it.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC), 0) }
        Music.init(rule.activity)
        Album.listen()
        MusicStore.update { MusicPrefs() }
        val dir = File(rule.activity.cacheDir, "signsongs/Harbor Lights").apply { mkdirs() }
        val cover = File(dir, "cover.png")
        if (!cover.isFile) cover.outputStream().use { o ->
            Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).also { b ->
                val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
                c.drawColor(0xFF7A2E3C.toInt()); p.color = 0xFFF6C35B.toInt(); c.drawCircle(230f, 170f, 95f, p); p.color = 0xFF1C2A4A.toInt(); c.drawRect(0f, 270f, 400f, 400f, p)
            }.compress(Bitmap.CompressFormat.PNG, 100, o)
        }
        val songs = listOf("Night Ferry", "The Longest Pier in the World, and the Even Longer Walk Back Home", "Low Tide")
        MusicLib.show(Shelf(songs.mapIndexed { i, s -> Tune(dir.path, "${i + 1} $s.mp3", 1, 1, Tags(s, "Mira Holt", "Harbor Lights", "Mira Holt", i + 1, 1, 2020, 200_000)) }))
        val f = From.Album(MusicLib.shelf.records.first().key)
        Album.play(rule.activity, f, From.pieces(f, MusicLib.shelf, emptyList()), at, 70_000, shuffle = false)
    }

    @After fun quiet() { running(); rule.runOnUiThread { MusicPanel.close(); Album.stop() }; settle(300); Album.deckOf = usual; MusicStore.update { MusicPrefs() } }

    private fun press(key: Int) { rule.runOnUiThread { for (a in 0..1) rule.activity.dispatchKeyEvent(android.view.KeyEvent(a, key)) }; settle(500) }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(500) }
    private fun signs() = rule.onAllNodesWithTag("music-sign", useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
    private fun panels() = rule.onAllNodesWithTag("music-panel", useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }

    private fun running(vararg g: io.github.zahakj.tandem.Game) {
        val f = RunningGames::class.java.getDeclaredField("list\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(RunningGames) as androidx.compose.runtime.MutableState<List<RunningGame>>).value = g.mapIndexed { i, it -> RunningGame("one.player$i", "Player", it, System.currentTimeMillis() - 600_000) }
    }

    private val wrong = ArrayList<String>()

    /** The cover is there once, whole on its screen, and no word and no button lies under it. */
    private fun clear(name: String) {
        val all = signs()
        if (all.size != 1) { wrong += "$name: ${all.size} covers"; return }
        val side = (if (other != null) MusicSign.Corner else MusicSign.Bar).value * dot
        val c = all[0].boundsInRoot.center
        val r = Rect(c, side / 2)
        val edge = if (other != null && !swap) size.w * dot else 0f
        val wide = (if (swap) size.w else other?.w ?: size.w) * dot; val high = size.h * dot
        if (r.left < edge || r.top < 0 || r.right > edge + wide) wrong += "$name: the cover stands at $r"
        fun within(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.TestTag) == "music-sign" || n.parent?.let(::within) == true
        val things = rule.onAllNodes(SemanticsMatcher("words or a button") { n -> n.config.contains(SemanticsProperties.Text) || n.config.contains(SemanticsActions.OnClick) }, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && !within(it) && it.boundsInRoot.let { b -> b.width * b.height < wide * high / 4 && b.width > 1 && b.height > 1 } }
        for (n in things) if (n.boundsInRoot.overlaps(r)) wrong += "$name: over ${n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: n.config.getOrNull(SemanticsProperties.ContentDescription) ?: "a button"} at ${n.boundsInRoot}, the cover at $r"
    }

    private fun look(name: String) { clear(name); shoot(name) }

    private fun homes(lang: String) { for ((id, _) in HomeLayouts) { go(id, lang) { play() }; look("$lang home $id") } }

    private fun done(sheet: String) { sheetOut(sheet); assertTrue(wrong.joinToString("\n"), wrong.isEmpty()) }

    private fun two(s: Size, o: Size) {
        size = s; other = o
        open()
        homes("en")
        val plays = { play(1) }
        for ((name, go) in listOf<Pair<String, () -> Unit>>(
            "system page" to { Nav.goNow(Route.System("snes")) }, "settings" to { Nav.goNow(Route.Settings) },
            "settings sound" to { Nav.goNow(Route.Settings); Nav.goNow(SettingsCategories.route("sound")) }, "systems" to { Nav.goNow(Route.Systems) },
        )) { go("carousel", "en") { plays(); go() }; look(name) }
        go("grid", "en") { plays(); FolderPopup.open(Route.System("snes")) }; look("folder popup")
        for (l in listOf("carousel", "grid")) {
            go(l, "en") { plays() }; rule.runOnUiThread { Selection.current = Selected.Home }; settle(900); look("nothing chosen $l")
            go(l, "en") { plays() }; rule.runOnUiThread { Selection.current = Selected.Bar("journal") }; settle(900); look("bar $l")
            go(l, "en") { plays(); running(game("Midnight Harbour")) }; rule.runOnUiThread { Selection.current = Selected.System(sys("gba")) }; settle(900); look("game open $l"); running()
        }
        Store.updateSettings { it.copy(bottomMode = "both") }; go("carousel", "en") { plays() }; look("both")
        Store.updateSettings { it.copy(bottomMode = "art") }; go("carousel", "en") { plays() }; look("art")
        Store.updateSettings { it.copy(bottomMode = "clock") }; go("carousel", "en") { plays() }; look("clock")
        Store.updateSettings { it.copy(bottomMode = "details") }
        go("carousel", "ar") { play() }; look("ar home carousel")
        done("sign-two-$s-$o")
    }

    @Test fun onTwoScreensItIsClearOfEverything() = two(Size(832, 468), Size(538, 468))
    @Test fun onTwoSquarerScreensToo() = two(Size(569, 427), Size(569, 427))

    private fun one(s: Size) {
        size = s; other = null
        open()
        homes("en")
        go("carousel", "en") { play(); Nav.goNow(Route.System("snes")) }; look("system page")
        go("carousel", "en") { play(); Nav.goNow(Route.Settings) }; look("settings")
        for (l in listOf("carousel", "grid", "prism")) { go(l, "ar") { play() }; look("ar home $l") }
        done("sign-one-$s")
    }

    @Test fun onOneScreenItStandsByTheClock() = one(Size(960, 540))
    @Test fun onTheSmallestScreenToo() = one(nova)
    @Test fun onAWideSmallScreenToo() = one(Size(640, 360))
    @Test fun on640By480Too() = one(Size(640, 480))

    /** Nothing without music, nor in the music app, nor with the option off. */
    @Test fun onlyWhileMusicIsOn() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        go("carousel", "en") { Album.stop() }
        assertEquals("no music", 0, signs().size)
        rule.runOnUiThread { StartMenu.show() }; settle(1200)
        assertTrue("Start opens as ever", FocusMemory.get("start:main") != StartMenu.MUSIC)
        go("carousel", "en") { play() }
        assertEquals("music", 1, signs().size)
        assertTrue("it plays, held by ${Album.holds()}", Album.now!!.playing)
        rule.runOnUiThread { Album.pause() }; settle(600)
        assertEquals("paused", 1, signs().size)
        rule.runOnUiThread { MusicUi.open(rule.activity) }; settle(1500)
        assertEquals("in the music app", 0, signs().size)
        go("carousel", "en") { play(); MusicStore.update { it.copy(sign = false) } }
        assertEquals("switched off", 0, signs().size)
        go("carousel", "en") { play(); Album.gameStarting() }
        assertEquals("a game", 0, signs().size)
        rule.runOnUiThread { Album.gameOver() }
    }

    /** At rest the cover costs no recomposition: its ring and its bars are only drawn. */
    @OptIn(androidx.compose.runtime.ExperimentalComposeApi::class)
    @Test fun atRestItIsOnlyDrawn() {
        for (o in listOf(Size(538, 468), null)) {
            size = if (o == null) nova else Size(832, 468); other = o
            if (o != null) open() else settle(600)
            fun changes(): Long { settle(3000); val a = androidx.compose.runtime.Recomposer.runningRecomposers.value.sumOf { it.changeCount }; settle(10_000); return androidx.compose.runtime.Recomposer.runningRecomposers.value.sumOf { it.changeCount } - a }
            go("carousel", "en") { Album.stop() }
            val without = changes()
            go("carousel", "en") { play() }
            assertTrue("it plays", Album.now!!.playing); assertEquals(1, signs().size)
            val with = changes()
            println("MusicSign: recompositions in ten seconds at rest, ${if (o == null) "one screen" else "two screens"}: $without without music, $with with it")
            assertTrue("$with with the cover, $without without", with <= without + 2)
        }
    }

    @Test fun aFingerOpensItAndStopEndsIt() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        go("carousel", "en") { play() }
        rule.onNodeWithTag("music-sign", useUnmergedTree = true).performTouchInput { click() }; settle(900)
        assertEquals("the panel", 1, panels().size); assertEquals("the cover steps aside", 0, signs().size)
        assertTrue("on the lower screen", panels()[0].boundsInRoot.left >= size.w * dot)
        shoot("touch panel")
        // The controller has it too, wherever it was opened from.
        press(KEYCODE_DPAD_RIGHT)
        assertEquals(MusicPanel.Item.Next, MusicPanel.at)
        press(KEYCODE_BUTTON_A)
        assertTrue("the next song", Album.now!!.title.startsWith("The Longest"))
        shoot("touch panel long")
        back()
        assertEquals("B closes it", 0, panels().size); assertEquals("the cover is back", 1, signs().size); assertTrue("the music goes on", Album.on)
        rule.onNodeWithTag("music-sign", useUnmergedTree = true).performTouchInput { click() }; settle(900)
        repeat(3) { press(KEYCODE_DPAD_DOWN) }
        assertEquals(MusicPanel.Item.Stop, MusicPanel.at)
        shoot("touch panel stop")
        press(KEYCODE_BUTTON_A); settle(600)
        assertFalse("it is off", Album.on)
        assertEquals("the cover left", 0, signs().size); assertEquals("and the panel", 0, panels().size)
        shoot("after stop")
        sheetOut("sign-touch")
    }

    /** Start, A: two presses from the home, on two screens and on one. */
    @Test fun startAndAOpenIt() {
        for (o in listOf(Size(538, 468), null)) {
            size = if (o == null) nova else Size(832, 468); other = o
            if (o != null) open() else settle(600)
            val where = if (o == null) "one" else "two"
            go("carousel", "en") { play(1) }
            rule.runOnUiThread { StartMenu.show() }; settle(1500)
            assertEquals("$where: Start is on the song", StartMenu.MUSIC, FocusMemory.get("start:main"))
            shoot("$where start")
            press(KEYCODE_BUTTON_A); settle(900)
            assertEquals("$where: the panel", 1, panels().size)
            shoot("$where panel")
            press(KEYCODE_DPAD_DOWN)
            val was = Album.loud
            press(KEYCODE_DPAD_RIGHT)
            assertTrue("$where: louder", Album.loud > was)
            shoot("$where level")
            press(KEYCODE_DPAD_DOWN); press(KEYCODE_BUTTON_A); settle(1500)
            assertTrue("$where: the music app", MusicUi.active)
        }
        sheetOut("sign-start")
    }

    /** The row of Start that really has the highlight, not the one it was asked for. */
    private fun lit(): String? = FocusMemory.holder("start:main")?.takeIf { Layers.focusInPopup }

    private fun start(name: String, row: String) {
        rule.runOnUiThread { StartMenu.show() }; settle(1500)
        if (lit() != row) wrong += "$name: on ${lit()}, not $row"
    }

    /**
     * As on the handheld, where Start is composed ahead while it is closed ([guest]): the first press of A counts, however the
     * song and Start came after each other.
     */
    private fun firstPress(o: Size?) {
        guest = false
        size = if (o == null) nova else Size(832, 468); other = o
        val hands = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        hands.setInTouchMode(false)
        open()
        fun quietly() { go("carousel", "en") { Album.stop() }; settle(9000) }
        fun acts(name: String) {
            press(KEYCODE_BUTTON_A); settle(900)
            if (!MusicPanel.showing) wrong += "$name: the first A did nothing"
            rule.runOnUiThread { MusicPanel.close(); StartMenu.close() }; settle(900)
        }
        // Never opened yet, only composed ahead.
        quietly(); rule.runOnUiThread { play() }; settle(1500)
        start("first ever", StartMenu.MUSIC); acts("first ever")
        start("again", StartMenu.MUSIC); acts("again")
        // Opened without a song before, closed, and a song put on since.
        quietly(); start("no song", "apps"); rule.runOnUiThread { StartMenu.close() }; settle(900)
        rule.runOnUiThread { play() }; settle(1500)
        start("opened before", StartMenu.MUSIC); acts("opened before")
        // Put on and opened in the same moment.
        quietly(); rule.runOnUiThread { play() }
        start("at once", StartMenu.MUSIC); acts("at once")
        // In the music app, itself opened from Start.
        quietly(); rule.runOnUiThread { StartMenu.show() }; settle(1500); rule.runOnUiThread { StartMenu.page = "tools" }; settle(900)
        rule.runOnUiThread { StartMenu.goTool(MusicUi.ID) { MusicUi.open(rule.activity) } }; settle(2000)
        rule.runOnUiThread { play() }; settle(1500)
        start("in the music app", StartMenu.MUSIC); acts("in the music app")
        // Start opened again by itself on the tool B came back from, closed there, and a song put on since.
        quietly(); rule.runOnUiThread { StartMenu.show(); StartMenu.page = "tools" }; settle(1500)
        rule.runOnUiThread { StartMenu.goTool("files") { Nav.go(Route.Tool("files")) } }; settle(2000)
        rule.runOnUiThread { Nav.back() }; settle(2000)
        if (!StartMenu.open) wrong += "B from a tool: Start is not back"
        rule.runOnUiThread { StartMenu.close() }; settle(900); rule.runOnUiThread { play() }; settle(1500)
        start("after a tool", StartMenu.MUSIC); acts("after a tool")
        // By finger.
        quietly(); hands.setInTouchMode(true); rule.runOnUiThread { play() }; settle(1500)
        start("by finger", StartMenu.MUSIC); hands.setInTouchMode(false); acts("by finger")
        // A song begins while Start is open: the highlight stays on its row.
        quietly(); start("still no song", "apps")
        press(KEYCODE_DPAD_DOWN); val on = lit()
        rule.runOnUiThread { play() }; settle(1500)
        if (on == null || lit() != on) wrong += "begins while open: from $on to ${lit()}"
        press(KEYCODE_DPAD_DOWN); if (lit() == on || lit() == null) wrong += "begins while open: Down led to ${lit()}"
        rule.runOnUiThread { StartMenu.close() }; settle(900)
        // It ends while the highlight is on its row: on to the row Start opens on without one.
        start("before the end", StartMenu.MUSIC)
        rule.runOnUiThread { Album.stop() }; settle(1500)
        if (lit() != "apps") wrong += "ended on its row: on ${lit()}"
        press(KEYCODE_DPAD_DOWN); if (lit() != "settings") wrong += "ended on its row: Down led to ${lit()}"
        rule.runOnUiThread { StartMenu.close() }; settle(900)
        // Stop in its panel: back where the home was, and Start as it is without a song.
        rule.runOnUiThread { play() }; settle(1500)
        start("for Stop", StartMenu.MUSIC); press(KEYCODE_BUTTON_A); settle(900)
        repeat(3) { press(KEYCODE_DPAD_DOWN) }; press(KEYCODE_BUTTON_A); settle(1500)
        if (Album.on || FocusMemory.holder(Route.Home.key) == null) wrong += "after Stop: music ${Album.on}, the home on ${FocusMemory.holder(Route.Home.key)}"
        start("after Stop", "apps")
        note("start-first-${if (o == null) "one" else "two"}", wrong)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun theFirstPressOnStartCountsOnTwoScreens() = firstPress(Size(538, 468))
    @Test fun theFirstPressOnStartCountsOnOne() = firstPress(null)

    /** A finger on the library's screen: the panel goes, and the touch opens what it is on. */
    @Test fun aTouchOnTheOtherScreenClosesIt() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        go("carousel", "en") { play() }
        // A finger stays down for a few frames.
        fun gear() {
            val all = rule.onAllNodes(androidx.compose.ui.test.isRoot())[0]
            all.performTouchInput { down(androidx.compose.ui.geometry.Offset(500f * dot, 25.5f * dot)) }; settle(100)
            all.performTouchInput { up() }; settle(1500)
        }
        // With no panel, for comparison.
        gear()
        assertEquals("without the panel a tap highlights", Selected.Bar("settings"), Selection.current)
        go("carousel", "en") { play() }
        rule.onNodeWithTag("music-sign", useUnmergedTree = true).performTouchInput { click() }; settle(900)
        assertEquals(1, panels().size)
        gear()
        assertEquals("the panel went", 0, panels().size); assertFalse(MusicPanel.showing)
        // As everywhere: the first tap highlights, the next one opens.
        assertEquals("the touch counted", Selected.Bar("settings"), Selection.current)
        gear()
        assertTrue("Settings opened", Nav.inSettings); assertTrue("the music goes on", Album.on)
        // A page that opens without a touch there.
        rule.onNodeWithTag("music-sign", useUnmergedTree = true).performTouchInput { click() }; settle(900)
        assertEquals(1, panels().size)
        rule.runOnUiThread { Nav.back() }; settle(1200)
        assertEquals("with the page", 0, panels().size)
    }

    /** The library below, its details above: the cover and its panel are with the details. */
    @Test fun withTheScreensSwapped() {
        swap = true; size = Size(832, 468); other = Size(538, 468)
        open()
        for (l in listOf("carousel", "grid", "stage")) { go(l, "en") { play() }; look("swapped $l") }
        rule.onNodeWithTag("music-sign", useUnmergedTree = true).performTouchInput { click() }; settle(900); shoot("swapped panel")
        assertTrue("on the upper screen", panels().single().boundsInRoot.right <= size.w * dot)
        done("sign-swapped")
    }

    @Test fun inEveryLanguage() {
        size = Size(569, 427, 1.3f); other = null
        open()
        for (l in listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            go("carousel", l) { play(1); MusicPanel.show() }; shoot("$l panel")
            if (l == "ar" || l == "en") { go("carousel", l) { play(1); StartMenu.show() }; shoot("$l start") }
        }
        size = Size(832, 468); other = Size(538, 468); settle(600)
        go("carousel", "ar") { play() }
        rule.onNodeWithTag("music-sign", useUnmergedTree = true).performTouchInput { click() }; settle(900); shoot("ar two panel")
        sheetOut("sign-words")
    }
}
