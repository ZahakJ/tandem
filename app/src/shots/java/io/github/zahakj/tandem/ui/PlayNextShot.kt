package io.github.zahakj.tandem.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.PlayFit
import io.github.zahakj.tandem.data.PlayNextState
import io.github.zahakj.tandem.data.PlayNextStore
import io.github.zahakj.tandem.data.PlayNote
import io.github.zahakj.tandem.data.PlaySay
import io.github.zahakj.tandem.data.PlaySpan
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.data.TimeToBeat
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsState
import io.github.zahakj.tandem.data.ToolsStore
import io.github.zahakj.tandem.data.UpNextEntry
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Play next in the whole of Tandem, both screens side by side, over the made-up library: playnext/<what>-<language>.png.
 * On the way it checks what the buttons do in each layout.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class PlayNextShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "playnext").apply { mkdirs() } }
    private lateinit var tag: String

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); io.github.zahakj.tandem.rest(8) }
    }

    private lateinit var art: HomeLayoutsShot

    /** Until every cover is there, however busy the computer: none is being read, a few frames in a row. */
    private fun covers() {
        var quiet = 0
        for (i in 1..1500) {
            settle(100)
            quiet = if (art.loading.get() == 0) quiet + 1 else 0
            if (quiet == 3) return
            if (quiet == 0) Thread.sleep(20)
        }
        throw AssertionError("${art.loading.get()} pictures are still being read")
    }

    private fun save(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun game(title: String): Game = Libraries.games.first { it.title == title }
    private val day = 86_400_000L
    private val hour = 3600L

    /** What has been played, so every kind of idea has its proof. */
    private fun played() {
        val now = System.currentTimeMillis()
        val blank = Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, timeToBeat = null, firstSeen = now - 200 * day) } }
        Store.updateAll(blank)
        fun set(title: String, change: (GameMeta) -> GameMeta) = Store.update(game(title).key, change)
        set("Coral Quest") { it.copy(playSeconds = 5 * hour, playCount = 6, lastPlayed = now - 3 * day, timeToBeat = TimeToBeat(main = (7 * hour).toInt()), status = "playing") }
        set("Star Kite Racing") { it.copy(playSeconds = 4 * 22 * 60L, playCount = 4, lastPlayed = now - 8 * day) }
        set("Lantern Bay") { it.copy(playSeconds = 21 * hour, playCount = 9, lastPlayed = now - 40 * day, status = "finished", finishedAt = now - 40 * day, statusAt = now - 40 * day) }
        set("Night Bloom") { it.copy(developer = game("Lantern Bay").meta.developer) }
        set("Paper Lantern") { it.copy(timeToBeat = TimeToBeat(main = (2 * hour).toInt())) }
        set("Meadow Makers") { it.copy(firstSeen = now - 2 * day) }
        set("Tiny Tactics") { it.copy(playSeconds = 9 * hour, playCount = 5, lastPlayed = now - 20 * day, timeToBeat = TimeToBeat(main = (11 * hour).toInt())) }
    }

    /** A screen: what there is of the main one in px, and with [two] the other beside it (620 px). */
    private class Place(val name: String, val w: Int, val h: Int, val density: Float, val two: Boolean, val slot: ScreenSlot = ScreenSlot.Top, val font: Float = 1f)
    private val both = Place("two", 960, 540, 369f / 320f, true)
    private val singles = listOf(Place("one-16x9", 960, 540, 369f / 320f, false), Place("one-4x3", 720, 540, 1f, false), Place("one-640x480", 640, 480, 1.125f, false))
    private var place by mutableStateOf(both)

    private fun open(tag: String, at: Place = both, theme: String? = null) {
        this.tag = tag
        place = at
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        art = HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = it.look.copy(homeLayout = "shelves", theme = theme ?: it.look.theme)) }
        SystemPrefs.update { it.copy(singleScreen = !at.two) }
        PlayNextStore.update { PlayNextState(list = emptyList()) }
        ToolsStore.update { ToolsState() }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null
        PlayNextUi.close()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        played()
        listed("Pocket Orchard", "Tiny Tactics", "Rocket Rally")
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val p = place
            val conf = Configuration(LocalConfiguration.current).apply { fontScale = p.font; screenWidthDp = (p.w / p.density).toInt(); screenHeightDp = (p.h / p.density).toInt() }
            CompositionLocalProvider(LocalDensity provides Density(p.density, p.font), LocalConfiguration provides conf, LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.size(with(d) { p.w.toDp() }, with(d) { p.h.toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(p.slot) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (p.two) Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
    }

    private fun listed(vararg titles: String) = PlayNextStore.updateList { titles.mapIndexed { i, t -> UpNextEntry(game(t).key, null, System.currentTimeMillis() - 5 * day + i) } }

    private fun ui(block: () -> Unit) { rule.runOnUiThread(block); rule.waitForIdle() }
    private fun key(code: Int) = ui { PlayNextUi.onKey(code, true, 0); PlayNextUi.onKey(code, false, 0) }
    private fun press(b: Button) = ui { PlayNextUi.onButton(b) }
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private val down = KeyEvent.KEYCODE_DPAD_DOWN
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val next get() = if (tag == "ar") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
    private val before get() = if (tag == "ar") KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
    private fun lay(id: String) = ui { ToolsStore.update(ToolPlans.PlayNext) { it.withLayout(ToolPlans.PlayNext, id) }; PlayNextUi.relaid(true) }
    private fun at() = PlayNextUi.current?.game?.title

    private fun art(b: Bitmap, s: PlaySpan): Array<IntArray> {
        val r = rule.onNodeWithTag("playnext-art-${s.name}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // Inside its rounded corners.
        val x = r.left.toInt() + 16; val w = r.width.toInt() - 32; val y = r.top.toInt() + 16; val h = r.height.toInt() - 32
        return Array(h / 4) { n -> IntArray(w).also { b.getPixels(it, 0, w, x, y + n * 4, w, 1) } }
    }

    /** How far [some] is from being a piece of [whole], cut straight out of it: 0 for just that, up to 255. */
    private fun apart(some: Array<IntArray>, whole: Array<IntArray>): Double {
        val w = some[0].size; val room = whole[0].size - w
        fun off(p: Int, q: Int) = (Math.abs((p shr 16 and 255) - (q shr 16 and 255)) + Math.abs((p shr 8 and 255) - (q shr 8 and 255)) + Math.abs((p and 255) - (q and 255))) / 3.0
        return (0..room).minOf { s -> some.indices.sumOf { n -> (0 until w).sumOf { x -> off(some[n][x], whole[n][x + s]) } } / (w * some.size) }
    }

    /** From one window to the next, a picture every other frame: each window shows one picture, whole or in part, all the way. */
    @Test fun aWindowOpensOverOnePicture() {
        open("en")
        ui { PlayNextUi.show() }; settle(2500)
        val from = PlaySpan.Hours; val to = PlaySpan.Evening
        val first = SettingsClarityShot.picture(rule.activity)
        val closing = art(first, from)
        key(next); settle(2500)
        val opened = art(SettingsClarityShot.picture(rule.activity), to)
        key(before); settle(2500)
        key(next)
        var seen = 0
        for (n in 0 until 14) {
            repeat(2) { rule.mainClock.advanceTimeByFrame() }; rule.waitForIdle()
            val now = SettingsClarityShot.picture(rule.activity)
            if (n in listOf(2, 4, 7)) save("windows-halfway-$n")
            for ((span, whole) in listOf(from to closing, to to opened)) {
                val a = art(now, span)
                if (a[0].size > whole[0].size) continue
                seen++
                val d = apart(a, whole)
                assertTrue("$span, step $n: not one picture, $d apart", d < 6)
            }
        }
        assertTrue("the move was looked at", seen > 12)
        // Turned round halfway, and pressed twice: still one.
        key(before); repeat(4) { rule.mainClock.advanceTimeByFrame() }; key(next); repeat(3) { rule.mainClock.advanceTimeByFrame() }; rule.waitForIdle()
        val b = SettingsClarityShot.picture(rule.activity)
        assertTrue(apart(art(b, from), closing) < 6)
        ui { PlayNextUi.close() }; settle()
    }

    /** What the rows on the other screen say, from the top. */
    private fun rowsSaid(): List<String> = (0 until PlayNextUi.rows.size).map { i ->
        rule.onAllNodes(androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("playnext-row-$i")), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty() }.joinToString(" ") { it.text }
    }

    /** The press's frame has only the windows to do: the ideas under them change right after it, a row a frame, never a mixed one. */
    @Test fun theIdeasFollowTheWindow() {
        open("en")
        ui { PlayNextUi.show() }; settle(2500)
        val old = rowsSaid()
        rule.runOnUiThread { PlayNextUi.onKey(next, true, 0); PlayNextUi.onKey(next, false, 0) }
        val seen = (0 until 10).map { rule.mainClock.advanceTimeByFrame(); rowsSaid() }
        settle(2500)
        val new = rowsSaid()
        assertTrue("other ideas for another length: $old", old != new && old.any { it.isNotEmpty() })
        assertEquals("not in the frame of the press", old, seen[0])
        for (n in 1..3) { val (a, b) = seen[n - 1] to seen[n]; assertTrue("frame $n does more than a row: $a, $b", b.indices.count { b[it] != a.getOrNull(it) } <= 1 || b.size != a.size) }
        assertTrue("a mixed row: $seen", seen.all { f -> f.indices.all { f[it] == old.getOrNull(it) || f[it] == new.getOrNull(it) } })
        assertEquals("there within eight frames", new, seen[7])
        // Going down into them at once, they are the new ones already.
        rule.runOnUiThread { PlayNextUi.onKey(before, true, 0); PlayNextUi.onKey(before, false, 0); PlayNextUi.onKey(down, true, 0); PlayNextUi.onKey(down, false, 0) }
        rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
        assertEquals(old, rowsSaid())
        ui { PlayNextUi.close() }; settle()
    }

    /** Your list, from card to card, a picture every frame: no card on another, none gone or see-through on the way. */
    @Test fun aCardOfYourListOpensInItsPlace() {
        open("en")
        ui { PlayNextUi.show() }; lay(ToolPlans.LIST); settle(2500)
        fun card(i: Int) = rule.onNodeWithTag("playnext-list-$i", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // A band of its picture, below the number.
        fun band(b: Bitmap, i: Int): Array<IntArray> {
            val r = card(i); val x = r.left.toInt() + 24; val w = r.width.toInt() - 48; val y = (r.top + r.height * 0.25f).toInt()
            return Array((r.height * 0.25f).toInt() / 4) { n -> IntArray(w).also { b.getPixels(it, 0, w, x, y + n * 4, w, 1) } }
        }
        repeat(6) { key(up) }; repeat(3) { key(before) }; settle(2500)
        val opened = (0..2).map { i -> if (i > 0) { key(next); settle(2500) }; band(SettingsClarityShot.picture(rule.activity), i) }
        val wrong = mutableListOf<String>()
        for ((name, step) in listOf("3 to 2" to before, "2 to 1" to before, "1 to 2" to next, "2 to 3" to next)) {
            key(step)
            for (n in 0 until 24) {
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val now = SettingsClarityShot.picture(rule.activity)
                if (n == 6) save("list-halfway-${name.replace(' ', '-')}")
                for (i in 0..1) if (card(i).right > card(i + 1).left - 2) wrong += "$name, step $n: ${i + 1} on ${i + 2}"
                for (i in 0..2) { val a = band(now, i); if (a[0].size <= opened[i][0].size) apart(a, opened[i]).let { if (it >= 8) wrong += "$name, step $n: ${i + 1} is $it apart" } }
                now.recycle()
            }
            settle(2500)
        }
        // A card that is carried passes over the others, there and back.
        repeat(3) { key(before) }; press(Button.Y); key(a); assertTrue(PlayNextUi.moving != null); settle(2500)
        val held = band(SettingsClarityShot.picture(rule.activity), 0)
        for ((step, i) in listOf(next to 1, next to 2, before to 1, before to 0)) {
            key(step)
            for (n in 0 until 16) {
                rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                val now = SettingsClarityShot.picture(rule.activity)
                val x = band(now, i); val r = card(i)
                if (n == 5) save("list-carried-$i-${if (step == next) "on" else "back"}")
                if (r.left >= 0 && r.right <= 940 && x[0].size <= held[0].size) apart(x, held).let { if (it >= 8) wrong += "carried to ${i + 1}, step $n: $it apart" }
                now.recycle()
            }
            settle(2500)
        }
        key(b)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        ui { PlayNextUi.close() }; settle()
    }

    /** A game that has only its cover shows all of it, in an open window and card and in a closed one, on either screen. */
    @Test fun aGameWithOnlyItsCoverShowsItWhole() = coverOnly("top", both)
    @Test fun aGameWithOnlyItsCoverShowsItWholeOnTheBottomScreen() = coverOnly("bottom", Place("low", 960, 540, 369f / 320f, true, ScreenSlot.Bottom))

    private fun coverOnly(on: String, at: Place) {
        open("en", at)
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(hero = null, screenshot = null) } })
        ui { PlayNextUi.show() }; settle(3500)
        val wrong = mutableListOf<String>()
        // Down the middle: the cover's own colours from near its top to near its foot, as large as a closed window has room for.
        fun look(name: String, b: Bitmap, r: androidx.compose.ui.geometry.Rect, slim: Float, g: Game) {
            val cover = android.graphics.BitmapFactory.decodeFile(g.meta.box!!)
            val high = minOf(r.height, slim * cover.height / cover.width)
            var off = 0.0; val steps = (20..88 step 2).toList()
            for (p in steps) {
                val x = b.getPixel(r.center.x.toInt(), (r.center.y + high * (p - 50) / 100f).toInt()); val y = cover.getPixel(cover.width / 2, cover.height * p / 100)
                off += (Math.abs((x shr 16 and 255) - (y shr 16 and 255)) + Math.abs((x shr 8 and 255) - (y shr 8 and 255)) + Math.abs((x and 255) - (y and 255))) / 3.0
            }
            println("$on, $name: ${r.width} x ${r.height}, cover ${cover.width} x ${cover.height}, ${off / steps.size} apart")
            // Scaling the title and edges makes a whole cover differ by about 9; one cropped to the window was 66 apart.
            if (off / steps.size > 18) wrong += "$on, $name: the cover is not whole, ${off / steps.size} apart"
        }
        for (span in listOf(PlaySpan.Hours, PlaySpan.Evening)) {
            if (span == PlaySpan.Evening) { key(next); settle(2500) }
            covers()
            save("cover-only-$on-windows-${span.name}")
            val now = SettingsClarityShot.picture(rule.activity)
            val at = PlayNextUi.spans.associateWith { rule.onNodeWithTag("playnext-art-${it.name}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
            for ((s, r) in at) look("window ${s.name} while ${span.name} is open", now, r, at.values.minOf { it.width }, PlayNextUi.game(PlayNextUi.shown(s))!!)
        }
        lay(ToolPlans.LIST); settle(2500); repeat(6) { key(up) }; repeat(3) { key(before) }; settle(2500); covers()
        save("cover-only-$on-list")
        val now = SettingsClarityShot.picture(rule.activity)
        val cards = (0..1).map { rule.onNodeWithTag("playnext-list-art-$it", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        cards.forEachIndexed { i, r -> look("card ${i + 1}", now, r, cards.minOf { it.width }, PlayNextUi.list[i].game!!) }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        ui { PlayNextUi.close() }; settle()
    }

    private fun texts(id: Int, vararg with: Any) = rule.onAllNodesWithText(Tx.s(id, *with), useUnmergedTree = true).fetchSemanticsNodes().size
    /** The bar's Play next under the highlight: its card is on the bottom screen. */
    private fun onTheBar(yes: Boolean) { ui { Selection.current = if (yes) Selected.Bar("upnext") else Selected.Home; TopBarFocus.hold(this, yes) }; settle(2500) }

    /** A game put on the list while the bar's card shows is on the card at once: its head and its body tell of one list. */
    @Test fun theCardShowsTheListAsItIs() {
        open("en")
        ui { PlayNextStore.updateList { emptyList() } }
        onTheBar(true); save("card-1-empty")
        assertEquals(1, texts(R.string.apps_upnext_empty))
        listed("Rocket Rally"); settle(2500); save("card-2-one")
        assertEquals("still says there is nothing", 0, texts(R.string.apps_upnext_empty))
        assertEquals(1, texts(R.string.bar_upnext_played, 0, 1))
        onTheBar(false)
    }

    /** The games of your list the card counts as played are the ones Play next marks, in every layout. */
    @Test fun theCardAndTheListAgreeOnWhatIsPlayed() {
        open("en")
        Store.update(game("Tiny Tactics").key) { it.copy(lastPlayed = System.currentTimeMillis() - hour * 1000) }
        onTheBar(true); save("played-1-card")
        assertEquals(1, texts(R.string.bar_upnext_played, 1, 3))
        onTheBar(false)
        ui { PlayNextUi.show() }
        for (l in listOf(ToolPlans.WINDOWS, ToolPlans.ONE, ToolPlans.LIST)) {
            lay(l); settle(2500); save("played-2-${l.substringAfterLast('/')}")
            assertEquals("marked as played in $l", 1, rule.onAllNodesWithTag("playnext-played", useUnmergedTree = true).fetchSemanticsNodes().size)
        }
        ui { PlayNextUi.close() }; settle()
    }

    /** An idea that can be chosen looks it, also when no game fits the length: its name is as bright as any. */
    /** [words] on the screen, wherever its line is broken (Japanese and Chinese break at a phrase). */
    private fun said(words: String) = androidx.compose.ui.test.SemanticsMatcher("says $words") { n ->
        androidx.compose.ui.semantics.SemanticsProperties.Text in n.config && n.config[androidx.compose.ui.semantics.SemanticsProperties.Text].any { it.text.replace("\n", "") == words }
    }

    /** Every game is played about an hour at a time: no window stands empty, and each says how long its game is, whole. */
    private fun nearest(tag: String, at: Place) {
        open(tag, at)
        Libraries.games.forEachIndexed { i, g -> Store.update(g.key) { it.copy(playSeconds = 4 * (50L + i) * 60, playCount = 4, lastPlayed = System.currentTimeMillis() - (i + 1) * day, timeToBeat = null, status = null, finishedAt = 0) } }
        ui { PlayNextUi.show() }; settle(2500)
        val name = "nearest-${at.name}"
        fun whole(s: PlaySpan) {
            val say = PlayNextUi.shown(s)!!.says.first() as PlaySay.Closest
            for (n in rule.onAllNodes(said(PlayText.say(say)), useUnmergedTree = true).fetchSemanticsNodes().also { assertTrue("$s: not said", it.isNotEmpty()) }) {
                val lines = ArrayList<androidx.compose.ui.text.TextLayoutResult>().also { l -> n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(l) }
                assertTrue("$s: cut", lines.none { l -> l.isLineEllipsized(l.lineCount - 1) || l.didOverflowHeight })
                val window = rule.onAllNodesWithTag("playnext-window-${PlayNextUi.spans.indexOf(s)}", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: continue
                assertTrue("$s: out of its window", n.boundsInRoot.bottom <= window.bottom - 3 && n.boundsInRoot.right <= window.right && n.boundsInRoot.left >= window.left)
            }
        }
        assertEquals("a game each", 3, PlayNextUi.spans.mapNotNull { PlayNextUi.shown(it)?.key }.toSet().size)
        assertEquals(0, rule.onAllNodesWithTag("playnext-note", useUnmergedTree = true).fetchSemanticsNodes().size)
        repeat(3) { key(before) }; settle(); save("$name-short")
        whole(PlaySpan.Short); whole(PlaySpan.Evening)
        val far = PlayNextUi.ideas.map { it.idea!!.off[PlaySpan.Short] ?: 0 }
        assertEquals("the nearest first", far.sorted(), far)
        repeat(3) { key(next) }; settle(); save("$name-evening")
        whole(PlaySpan.Short); whole(PlaySpan.Evening)
        // Reasons off: how far off it is still stands there.
        ui { ToolsStore.update(ToolPlans.PlayNext) { it.withValue(ToolPlans.PlayNext, ToolPlans.REASONS, ToolChoice.OFF) }; PlayNextUi.relaid(true) }; settle(); save("$name-no-reasons")
        assertFalse(PlayNextUi.reasons); whole(PlaySpan.Evening)
        ui { ToolsStore.update { ToolsState() }; PlayNextUi.relaid(true) }
        lay(ToolPlans.ONE); settle(2500); repeat(3) { key(up) }; settle(); save("$name-one")
        ui { PlayNextUi.close(); ToolsStore.update { ToolsState() }; SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }

    private val smallest = Place("569x427", 569, 427, 1f, false)
    @Test fun nearestTwo() = nearest("en", both)
    @Test fun nearestTwoArabic() = nearest("ar", both)
    @Test fun nearestSmall() = nearest("en", smallest)
    @Test fun nearestSmallFrenchLarge() = nearest("fr", Place("569x427-large", 569, 427, 1f, false, font = 1.3f))
    @Test fun nearestSmallArabicLarge() = nearest("ar", Place("569x427-large", 569, 427, 1f, false, font = 1.3f))
    @Test fun nearestSmallJapanese() = nearest("ja", smallest)

    @Test fun anIdeaThatCanBeChosenIsNeverGray() {
        open("en")
        // Every sitting runs 50 minutes: no game fits 20 minutes or an evening.
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 4 * 3000L, playCount = 4, lastPlayed = System.currentTimeMillis() - 6 * day, timeToBeat = null) } })
        ui { PlayNextUi.show() }; settle(2500)
        repeat(3) { key(before) }
        var unfit = 0; val wrong = mutableListOf<String>()
        for (span in PlayNextUi.spans) {
            settle(); assertEquals(span, PlayNextUi.span); save("ideas-${span.name}")
            val b = SettingsClarityShot.picture(rule.activity)
            val rows = PlayNextUi.list + PlayNextUi.ideas
            for ((i, r) in rows.withIndex()) {
                val at = rule.onAllNodesWithTag("playnext-row-$i", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: continue
                // Whole, clear of the list's soft foot.
                if (at.height < 36 || at.bottom > 440) continue
                if (r.entry == null && r.idea?.fit(span) == PlayFit.No) unfit++
                var bright = 0
                for (y in at.top.toInt() + 4 until at.bottom.toInt() - 4) for (x in at.left.toInt() + 80 until at.center.x.toInt()) b.getPixel(x, y).let { bright = maxOf(bright, minOf(it shr 16 and 255, it shr 8 and 255, it and 255)) }
                if (bright < 200) wrong += "$span, ${r.game?.title}: its name is only $bright bright"
            }
            key(next)
        }
        assertTrue("no idea was there that does not fit", unfit > 0)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        ui { PlayNextUi.close() }; settle()
    }

    /** Reads a picture at a time and takes a while over it, as a handheld does beside this test's slow frames. */
    private val slow = java.util.concurrent.Executors.newSingleThreadExecutor().let { one -> java.util.concurrent.Executor { r -> one.execute { Thread.sleep(40); r.run() } } }.asCoroutineDispatcher()

    /** Surprise me, a picture every frame: from the first one with the frame on it, a cover is in it. */
    @Test fun theReelNeverRollsWithBlankCards() {
        open("en")
        ui { PlayNextUi.show() }; settle(2500); covers()
        // As on a first start: no cover is in memory.
        HomeLayoutsShot().loader(slow)
        press(Button.Select)
        assertTrue(SlotSpin.spin != null)
        val pick = SlotSpin.spin!!.reel.last()
        val gold = android.graphics.Color.rgb((Palette.Butter.red * 255).toInt(), (Palette.Butter.green * 255).toInt(), (Palette.Butter.blue * 255).toInt())
        var framed = 0; var n = 0; val blank = mutableListOf<Int>()
        while (SlotSpin.spin != null && n < 400) {
            rule.mainClock.advanceTimeByFrame(); Thread.sleep(8); rule.waitForIdle(); n++
            val b = SettingsClarityShot.picture(rule.activity)
            val edge = b.getPixel(376, 270)
            val off = maxOf(Math.abs((edge shr 16 and 255) - (gold shr 16 and 255)), Math.abs((edge shr 8 and 255) - (gold shr 8 and 255)), Math.abs((edge and 255) - (gold and 255)))
            if (off < 40) {
                framed++
                if (framed in listOf(1, 6, 20, 60)) save("reel-$framed")
                var low = 255; var high = 0
                for (y in 200..340 step 2) for (x in 430..530 step 2) b.getPixel(x, y).let { val l = ((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)) / 3; low = minOf(low, l); high = maxOf(high, l) }
                if (high - low < 12) blank += framed
            }
            b.recycle()
        }
        println("the reel: $n frames, $framed with its frame, blank $blank")
        assertTrue("it rolled", framed > 50)
        assertTrue("blank cards in frames $blank", blank.isEmpty())
        assertEquals(pick.title, at())
        ui { PlayNextUi.close() }; settle()
    }

    /** Three windows: what each length has, down to the list, moving in it, the Y menu, and other libraries. */
    private fun windows(tag: String) {
        open(tag)
        val took = System.nanoTime()
        ui { Buttons.press(Button.Select) }
        ui { if (!PlayNextUi.open) PlayNextUi.show() }
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        println("PlayNext[$tag] here: first frame %.1f ms".format((System.nanoTime() - took) / 1e6))
        assertTrue(PlayNextUi.showing)
        settle(2500); save("windows-1-opens")
        // Every length has a game of its own, and the one proven for it is where it should be.
        val leads = PlayNextUi.spans.map { PlayNextUi.shown(it)!!.key }
        assertEquals(3, leads.toSet().size)
        assertEquals("Coral Quest", at())
        assertEquals(PlaySay.Left((2 * hour).toInt(), (7 * hour).toInt()), PlayNextUi.current!!.idea!!.says.first())
        key(before)
        assertEquals(PlaySpan.Short, PlayNextUi.span)
        assertEquals("Star Kite Racing", at())
        settle(); save("windows-2-short")
        key(next); key(next)
        assertEquals(PlaySpan.Evening, PlayNextUi.span)
        settle(); save("windows-3-evening")
        key(next); assertEquals("the last one stays", PlaySpan.Evening, PlayNextUi.span)

        // Down to your list; beside it Left and Right choose the length.
        key(down); assertEquals("Pocket Orchard", at())
        key(before); assertEquals(PlaySpan.Hours, PlayNextUi.span)
        settle(); save("windows-4-list")
        // No game of the list or the windows is under Ideas.
        val shown = PlayNextUi.spans.mapNotNull { PlayNextUi.shown(it)?.key } + PlayNextUi.list.mapNotNull { it.entry?.key }
        assertTrue(PlayNextUi.ideas.none { it.idea!!.key in shown })
        // The Y menu, and moving: B puts it back, A leaves it there.
        press(Button.Y); settle(400); save("windows-5-menu")
        key(a); assertTrue(PlayNextUi.moving != null)
        key(down); key(b); assertEquals(listOf("Pocket Orchard", "Tiny Tactics", "Rocket Rally"), PlayNextUi.list.map { it.game!!.title })
        press(Button.Y); key(a); key(down); settle(400); save("windows-6-moving"); key(a)
        assertEquals(listOf("Tiny Tactics", "Pocket Orchard", "Rocket Rally"), PlayNextUi.list.map { it.game!!.title })
        // An idea put on the list leaves the ideas.
        repeat(2) { key(down) }
        val idea = PlayNextUi.current!!.idea!!.key
        press(Button.Y); key(a)
        assertTrue(PlayNextUi.list.any { it.entry!!.key == idea } && PlayNextUi.ideas.none { it.idea!!.key == idea })
        repeat(9) { key(up) }
        assertEquals(PlayNextUi.Area.Lead, PlayNextUi.area)
        // Not now: another takes its place.
        val gone = PlayNextUi.current!!.idea!!.key
        press(Button.X)
        assertTrue(gone in PlayNextStore.state.notNow && PlayNextUi.spans.none { PlayNextUi.shown(it)?.key == gone })
        ui { SlotSpin.stop(); PlayNextUi.close(); PlayNextStore.update { PlayNextState(list = emptyList()) } }; settle()

        // A library nobody has played yet, and nothing on the list.
        Store.updateAll(Libraries.games.associate { g -> g.key to { m: GameMeta -> m.copy(playSeconds = 0, lastPlayed = 0, playCount = 0, status = null, timeToBeat = null) } })
        ui { PlayNextUi.show() }; settle(); save("windows-7-nothing-played")
        assertEquals(3, PlayNextUi.spans.mapNotNull { PlayNextUi.shown(it)?.key }.toSet().size)
        ui { PlayNextUi.close() }; settle()
        // Two games: one length says there is no other.
        val kept = Libraries.all
        Libraries.all = kept!!.filter { it.games.size >= 2 }.take(1).map { io.github.zahakj.tandem.PlatformLibrary(it.platform, it.games.take(2), it.art) }
        ui { PlayNextUi.show() }; settle(); save("windows-8-two-games")
        ui { PlayNextUi.close() }
        Libraries.all = emptyList()
        ui { PlayNextUi.show() }; settle(); save("windows-9-no-games")
        assertEquals(PlayNote.NoGames, PlayNextUi.board.note(PlaySpan.Hours))
        ui { PlayNextUi.close() }
        Libraries.all = kept
        settle()
    }

    /** The other two layouts and the change panel, on [where]. */
    private fun layouts(tag: String, where: Place) {
        open(tag, where)
        val n = where.name
        ui { PlayNextUi.show() }; settle(2500); save("$n-windows")
        key(down); settle(); save("$n-windows-list")
        press(Button.Y); settle(400); save("$n-windows-menu"); key(b)
        lay(ToolPlans.ONE); settle(2500); save("$n-one")
        val first = at()
        key(next); assertNotEquals(first, at())
        key(down); assertEquals(PlaySpan.Short, PlayNextUi.span)
        assertEquals("Star Kite Racing", at()); settle(); save("$n-one-short")
        repeat(3) { key(down) }; assertEquals(PlayNextUi.Area.Rows, PlayNextUi.area)
        lay(ToolPlans.LIST); settle(2500); save("$n-list")
        assertEquals("Pocket Orchard", at())
        key(next); settle(); save("$n-list-second"); assertEquals("Tiny Tactics", at())
        press(Button.X); assertEquals(2, PlayNextUi.list.size)
        key(down); settle(); save("$n-list-ideas")
        ui { PlayNextStore.updateList { emptyList() }; Toasts.message = null }; settle(); save("$n-list-empty")
        listed("Pocket Orchard", "Tiny Tactics", "Rocket Rally")

        // Change layout: at once on the tool, a draft until X; B asks, Don't Save puts it back.
        lay(ToolPlans.WINDOWS); settle()
        press(Button.Y); ui { ToolMenu.pick(ToolMenu.rows.lastIndex) }; settle(); save("$n-change")
        assertTrue(ToolChange.inTool)
        key(next); assertEquals(ToolPlans.ONE, PlayNextUi.layout); assertTrue(ToolsStore.dirty); settle(2000); save("$n-change-one")
        key(down); key(next); assertEquals(listOf(PlaySpan.Ten, PlaySpan.Half, PlaySpan.Hour), PlayNextUi.spans)
        key(down); key(next); assertFalse(PlayNextUi.reasons); settle(); save("$n-change-choices")
        key(b); assertTrue(ToolChange.asking); settle(); save("$n-change-leave")
        key(down); key(a); assertFalse(ToolChange.inTool); assertEquals(ToolPlans.WINDOWS, PlayNextUi.layout); assertTrue(PlayNextUi.reasons)
        ui { PlayNextUi.changeLayout() }; repeat(2) { key(next) }; press(Button.X); assertFalse(ToolsStore.dirty); key(b)
        assertEquals(ToolPlans.LIST, PlayNextUi.layout); assertTrue(PlayNextUi.showing)
        ui { PlayNextUi.close(); ToolsStore.update { ToolsState() } }; settle()

        // The screens swapped: the tool is on the bottom one, and so are the names of the buttons.
        if (where.two) {
            ui { ScreenRoles.bottomShowing = true; Store.updateSettings { it.copy(look = it.look.copy(swapScreens = true)) }; PlayNextUi.show() }; settle(2500); save("$n-swapped")
            ui { PlayNextUi.changeLayout() }; settle(); save("$n-swapped-change"); key(b)
            ui { ScreenRoles.bottomShowing = false; Store.updateSettings { it.copy(look = it.look.copy(swapScreens = false)) }; PlayNextUi.close() }; settle()
        }

        // The same in Make it yours.
        ui { Studio.show(tab = Studio.Tab.Tools) }; settle(3000); save("$n-studio")
        ui { Studio.onKey(next, true, 0); Studio.onKey(next, false, 0) }; settle(2500); save("$n-studio-one")
        assertTrue(Studio.dirty); assertEquals(ToolPlans.ONE, PlayNextUi.layout)
        ui { Studio.onButton(Button.Y) }; assertEquals(ToolPlans.WINDOWS, PlayNextUi.layout)
        ui { Studio.onButton(Button.Y) }; assertEquals(ToolPlans.ONE, PlayNextUi.layout)
        ui { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }; settle()
        assertEquals(ToolPlans.WINDOWS, PlayNextUi.layout)
        ui { SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }

    @Test fun windowsEnglish() = windows("en")
    @Test fun windowsArabic() = windows("ar")
    @Test fun twoEnglish() = layouts("en", both)
    @Test fun twoArabic() = layouts("ar", both)
    @Test fun wideEnglish() = layouts("en", singles[0])
    @Test fun squareEnglish() = layouts("en", singles[1])
    @Test fun smallEnglish() = layouts("en", singles[2])
    @Test fun smallArabic() = layouts("ar", singles[2])
    @Test fun smallFrench() = layouts("fr", singles[2])
    @Test fun twoJapanese() = layouts("ja", both)

    /** A light look: the three layouts, the list, the Y menu and Change layout. */
    private fun light(theme: String, tag: String, where: Place) {
        open(tag, where, theme)
        val n = "$theme-${where.name}"
        ui { PlayNextUi.show() }; settle(2500); save("$n-windows")
        key(down); settle(); save("$n-windows-list")
        press(Button.Y); settle(400); save("$n-windows-menu"); key(b)
        lay(ToolPlans.ONE); settle(2500); save("$n-one")
        repeat(4) { key(down) }; settle(); save("$n-one-rows")
        lay(ToolPlans.LIST); settle(2500); save("$n-list")
        key(down); settle(); save("$n-list-ideas")
        ui { PlayNextUi.changeLayout() }; settle(); save("$n-change")
        ui { ToolChange.drop(); PlayNextUi.close(); ToolsStore.update { ToolsState() } }; settle()
        ui { SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }
    /** What is chosen and the Y menu, the same in Play next, the Journal, Achievements and Stats: one shot of each per tool. */
    private fun same(name: String, tag: String, theme: String?, where: Place = both) {
        open(tag, where, theme)
        ui { PlayNextUi.show() }; settle(2500)
        key(down); settle(); save("same-row-$name")
        press(Button.Y); settle(900); save("same-menu-$name")
        ui { PlayNextUi.close(); SystemPrefs.update { it.copy(singleScreen = false) } }; settle()
    }
    @Test fun sameDark() = same("dark", "en", null)
    @Test fun samePaper() = same("paper", "en", "paper")
    @Test fun sameSmall() = same("small", "fr", null, singles[2])
    @Test fun sameArabic() = same("dark", "ar", null)

    @Test fun lightPaper() = light("paper", "en", both)
    @Test fun lightPaperArabic() = light("paper", "ar", both)
    @Test fun lightMist() = light("mist", "en", both)
    @Test fun lightPaperWide() = light("paper", "en", singles[0])
    @Test fun lightPaperSmallArabic() = light("paper", "ar", singles[2])

    /** Paper, frame by frame from a game to a window without one: the art fades with its shade on, never bare. */
    @Test fun theGroundIsNeverBare() {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(look = it.look.copy(theme = "paper")) }
        var on by androidx.compose.runtime.mutableStateOf<Game?>(game("Coral Quest"))
        rule.mainClock.autoAdvance = false
        rule.setContent { Themes.Driver(); TandemTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(Palette.NightDeep)) { ToolGround(on) } } }
        settle(4000)
        fun light(): Float { val b = SettingsClarityShot.picture(rule.activity); return (0 until b.width step 40).flatMap { x -> (0 until b.height step 40).map { y -> Contrast.luminance(androidx.compose.ui.graphics.Color(b.getPixel(x, y))) } }.average().toFloat().also { b.recycle() } }
        val art = light()
        ui { on = null }
        val way = (1..30).map { rule.mainClock.advanceTimeBy(32); rule.waitForIdle(); light() }
        assertTrue("the art was there: $art, then $way", way.last() > art + 0.02f)
        assertTrue("darker on the way: $art, then $way", way.all { it > art - 0.02f })
    }
}
