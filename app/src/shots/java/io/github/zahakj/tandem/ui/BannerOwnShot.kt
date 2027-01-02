package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.HomeFolder
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.OneRow
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** One row's banner is about what is highlighted: never a game of the library for a widget, a tool or an app. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class BannerOwnShot : BannerHome() {
    private fun item(key: String): GridItem = IconGrid.menuData!!.first.item(key) ?: error("no $key on the home")

    /** [i] as the banner saw it before: what has no games had all of them. */
    private fun before(i: GridItem) = GridItem(
        i.key + ":before", i.kind, i.title, i.type, i.detail, i.color, i.art, i.games.ifEmpty { Libraries.games }, i.selected, i.default, i.open,
        pkg = i.pkg, builtIn = i.builtIn, widgetId = i.widgetId,
    )

    private fun words(): Set<String> = rule.onAllNodes(SemanticsMatcher("all") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }.toSet()

    private fun alone(i: GridItem): Set<String> {
        rule.runOnUiThread { shown.value = { androidx.compose.runtime.key(i.key) { Box(Modifier.padding(20.dp)) { RowBanner(i, 112.dp, OneRow.MARQUEE, named = true, here = true) } } } }
        settle(900)
        return words()
    }

    private val titles by lazy { Libraries.games.map { it.title }.toSet() }

    @Test fun neverAStrayGame() {
        open()
        val all = (plain.map(::widget) + tools + "app:$app").map(::item)
        // The way it was does show one, so this test would see it.
        assertTrue("the old way has a game", alone(before(all.first())).any { it in titles })
        for (i in all) {
            val said = alone(i)
            assertEquals("${i.key} shows a game", emptySet<String>(), said intersect titles)
            assertNull("${i.key} was given a game", BannerPicks.shown.still(i.key, System.currentTimeMillis()))
            assertTrue("${i.key} says its name twice: $said", i.title !in said)
        }
    }

    @Test fun aGameWidgetHasItsOwnGame() {
        open()
        Surprise.ensure("random-a", "unplayed")
        val of = mapOf<String, Game?>(
            widget("continue") to Collections.continuePlaying().first(), widget("favorites") to Collections.favorites().first(),
            widget("recent") to Collections.recentlyAdded().first(), widget("random") to Surprise.current("random-a", "unplayed"),
            widget("upnext") to Libraries.games[2], "tandem:upnext" to Libraries.games[2], widget("nowplaying") to null,
        )
        assertTrue("nothing to choose for the Surprise widget", of[widget("random")] != null)
        for ((key, g) in of) assertEquals(key, setOfNotNull(g?.title), alone(item(key)) intersect titles)
    }

    /** How much of the picture is [color], in pixels. */
    private fun amount(color: Int): Int {
        val b = shot()
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        b.recycle()
        fun near(a: Int, shift: Int) = kotlin.math.abs((a shr shift and 255) - (color shr shift and 255)) < 14
        return px.count { near(it, 16) && near(it, 8) && near(it, 0) }
    }

    /** A folder of apps alone: what its tile looks like, and no game. */
    @Test fun aFolderWithoutGamesHasItsOwnTile() {
        open()
        rule.runOnUiThread { IconGridStore.update { it.copy(folders = listOf(HomeFolder("f", "Drawer", listOf("app:$app"))), order = listOf("folder:f") + it.order, added = it.added + "folder:f") } }
        settle(2500)
        val i = item("folder:f")
        assertTrue("the old way has a game", alone(before(i)).any { it in titles })
        assertEquals(emptySet<String>(), alone(i) intersect titles)
        save("folder", shot())
        // The same folder with a picture of the player's own on its tile.
        val blue = 0xFF1020FF.toInt()
        val own = File(rule.activity.cacheDir, "tile.png")
        own.outputStream().use { Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(blue) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        alone(GridItem(i.key + ":own", i.kind, i.title, i.type, i.detail, i.color, TileArt.Picture(own), i.games, i.selected, i.default, i.open)); settle(1500)
        val n = amount(blue)
        assertTrue("its tile is not there: $n", n > 5000)
    }

    /** The Gallery's newest picture is a game's that is then tucked away. */
    @Test fun aHiddenGamesPictureLeavesTheGallery() {
        val storage = Gallery.storage
        val root = File(rule.activity.cacheDir, "banner-gallery").apply { deleteRecursively() }
        val pink = 0xFFFF10C0.toInt()
        open()
        val g = Libraries.games.first()
        try {
            File(root, "ROMs/screenshots").mkdirs()
            val b = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply { eraseColor(pink) }
            File(root, "ROMs/screenshots/${g.title} 1.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            Gallery.storage = { root }
            rule.runOnUiThread { Gallery.version++ }
            settle(3000)
            val i = item("tandem:gallery")
            alone(i); settle(1500)
            save("gallery-shown", shot())
            assertTrue("its picture is there first", amount(pink) > 2000)
            rule.runOnUiThread { Store.update(g.key) { it.copy(hidden = true) } }
            settle(1500)
            save("gallery-hidden", shot())
            assertEquals("the hidden game's picture", 0, amount(pink))
        } finally { Gallery.storage = storage; Store.update(g.key) { it.copy(hidden = false) } }
    }

    /** What the tools' lines cost with a long play history; a step onto a tool only reads them ([BarLines]). */
    @Test fun whatTheLinesCost() {
        open()
        val games = Libraries.games
        val now = System.currentTimeMillis()
        HomeStore.editSessions { (0L until 5000L).map { PlaySession(games[(it % games.size).toInt()].key, now - it * 7_200_000L, 1200L) }.reversed() }
        val today = java.time.LocalDate.now()
        fun ms(n: Int, work: () -> Unit) = List(n) { val t = System.nanoTime(); work(); (System.nanoTime() - t) / 1e6 }
        val first = ms(1) { barLiveOn(today) }.single()
        val later = ms(40) { barLiveOn(today) }.sorted()
        // They are worked out on a thread of its own, twice a second at most.
        val want = barLiveOn(today).mapValues { it.value.line }
        val end = System.nanoTime() + 10_000_000_000L
        while (BarLines.now?.mapValues { it.value.line } != want && System.nanoTime() < end) { settle(300); Thread.sleep(50) }
        val step = ms(40) { BarLines.now?.get("stats")?.line }.sorted()
        val said = "5000 sessions: first %.2f ms, then median %.2f, worst %.2f; read by a step: median %.4f".format(java.util.Locale.ROOT, first, later[20], later.last(), step[20])
        println(said); File(dir, "cost.txt").writeText(said)
        assertEquals("kept ready as it would be worked out", want, BarLines.now?.mapValues { it.value.line })
    }

    /** What the row tells about, and what is highlighted: null when they are one. */
    private fun apart(): String? {
        val at = FocusMemory.get(home)
        val spot = IconGrid.spot?.key
        if (at != HomeExtras.RESUME) return if (spot == at || at != null && isGapKey(at) && IconGrid.spot?.kind == TileKind.Empty) null else "$at is highlighted, told is ${spot ?: io.github.zahakj.tandem.Selection.page}"
        val g = (io.github.zahakj.tandem.Selection.page as? io.github.zahakj.tandem.Selected.GameItem)?.game
        val told = IconGrid.told(emptyList(), rule.activity)
        return if (spot == null && g != null && told?.game?.key == g.key) null else "the Last played card is highlighted, told is ${spot ?: g?.title}"
    }

    /** One press at a time from the first to the last and back: every two neighbors, both ways. */
    private fun walk(what: String) {
        go(widget("clock"))
        val wrong = ArrayList<String>()
        val been = LinkedHashSet<String>()
        fun run(code: Int) {
            var was: String?
            do {
                was = FocusMemory.get(home)
                press(code); settle(700)
                apart()?.let { wrong += "$what, from $was: $it" }
                FocusMemory.get(home)?.let { been += it }
            } while (FocusMemory.get(home) != was && been.size < 200)
        }
        run(KeyEvent.KEYCODE_DPAD_LEFT); run(KeyEvent.KEYCODE_DPAD_RIGHT); run(KeyEvent.KEYCODE_DPAD_LEFT)
        val all = (plain + played).map(::widget) + tools + "tandem:upnext" + "app:$app" + HomeExtras.RESUME
        assertEquals("$what: not all were passed", emptyList<String>(), all.filter { it !in been })
        assertEquals(what, emptyList<String>(), wrong)
    }

    @Test fun everyStepIsTold() { open(); walk("a banner") }
    @Test fun everyStepIsToldWithoutABanner() { open(OneRow(above = "none", under = "none")); walk("no banner") }
    @Test fun everyStepIsToldOnOneScreen() {
        val was = ScreenRoles.hasBottom
        try {
            open()
            rule.runOnUiThread { one = true; ScreenRoles.hasBottom = false; io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = true) } }
            settle(2500); walk("one screen")
        } finally { rule.runOnUiThread { ScreenRoles.hasBottom = was; io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = false) } } }
    }

    private fun theme(dark: Boolean) = rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(theme = Themes.all.first { t -> t.dark == dark }.id)) } }

    /** Every kind, before at the left and now at the right. */
    private fun sheets(name: String) {
        val keys = plain.map(::widget) + played.map(::widget) + tools + "tandem:upnext" + "app:$app"
        for ((page, some) in keys.map(::item).chunked(6).withIndex()) {
            rule.runOnUiThread {
                shown.value = {
                    Column(Modifier.fillMaxSize().background(Palette.Night).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in some) androidx.compose.runtime.key(i.key) {
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text(i.title, Modifier.width(110.dp), color = Palette.Text)
                                Box(Modifier.width(590.dp)) { RowBanner(before(i), 72.dp, OneRow.MARQUEE, named = true, here = true) }
                                Box(Modifier.width(590.dp)) { RowBanner(i, 72.dp, OneRow.MARQUEE, named = true, here = true) }
                            }
                        }
                    }
                }
            }
            settle(1800)
            save("sheet-$name-$page", shot())
        }
        rule.runOnUiThread { shown.value = null }
        settle(1500)
    }

    @Test fun sheetsDark() { open(); sheets("dark") }
    @Test fun sheetsLight() { open(); theme(false); settle(); sheets("light"); theme(true) }
    @Test fun sheetsArabicLarge() { open(); font = 1.3f; rule.runOnUiThread { Lang.choose("ar") }; settle(3000); sheets("ar-large"); rule.runOnUiThread { Lang.choose("en") } }

    private val few = listOf("clock", "battery", "continue", "stats").map(::widget) + listOf("tandem:journal", "app:$app")

    /** The home itself, at its real size. */
    private fun homes(name: String, keys: List<String> = few) { for (k in keys) { go(k); save("home-$name-${k.substringAfterLast(':').substringAfterLast('.')}", shot()) } }

    @Test fun homeTwoScreens() { open(); homes("two") }
    @Test fun homeBelow() { open(OneRow.PANORAMA.copy(above = "none", under = "banner")); homes("below", few.take(2)) }
    @Test fun homeSwapped() { open(); rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(swapScreens = true)) }; swap = true }; settle(2500); homes("swapped", few.take(3)) }
    @Test fun homeLight() { open(); theme(false); settle(); homes("light"); theme(true) }
    @Test fun homeLanguages() {
        open()
        for (l in listOf("ar", "ja", "zh-CN", "fr", "es", "pt-BR")) { rule.runOnUiThread { Lang.choose(l) }; settle(2500); homes(l, listOf("battery", "stats").map(::widget)) }
        rule.runOnUiThread { Lang.choose("en") }
    }
    @Test fun homeOneScreen() {
        val was = ScreenRoles.hasBottom
        try {
            open()
            rule.runOnUiThread { one = true; ScreenRoles.hasBottom = false; io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = true) } }
            settle(2500); homes("one")
        } finally { rule.runOnUiThread { ScreenRoles.hasBottom = was; io.github.zahakj.tandem.data.SystemPrefs.update { it.copy(singleScreen = false) } } }
    }

    /** From a widget to the next, to a tool and to an app, every third frame: no flash, nothing empty, one height. */
    @Test fun theChange() {
        open()
        for ((name, from, to) in listOf(Triple("widgets", "clock", "battery"), Triple("to-a-game", "greeting", "continue")).map { Triple(it.first, widget(it.second), widget(it.third)) }) {
            go(from)
            val cells = ArrayList<Bitmap>()
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            repeat(36) {
                rule.mainClock.advanceTimeByFrame(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle()
                if (it % 3 == 0) shot().let { b -> cells += Bitmap.createScaledBitmap(Bitmap.createBitmap(b, 0, 0, 1920, 1080), 640, 360, true); b.recycle() }
            }
            assertEquals(to, FocusMemory.get(home))
            val sheet = Bitmap.createBitmap(640 * 3, 360 * 4, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(sheet)
            cells.forEachIndexed { i, b -> c.drawBitmap(b, i % 3 * 640f, i / 3 * 360f, null) }
            save("change-$name", sheet)
        }
    }
}
