package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Collections
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Every home with both its screens, and one game's details changing (what a scrape does all the while): nothing is
 * composed again for a game that is not on them, and what does show a game follows it. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w3160dp-h1080dp-land-mdpi")
class CalmHomeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "calm").apply { mkdirs() } }
    private val layouts = listOf("grid", "shelves", "console", "carousel", "spotlight", "stage", "list", "orbit", "prism")

    @org.junit.After fun clock() { WallClock.now = { System.currentTimeMillis() } }

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun pixels(name: String? = null): IntArray {
        val b = SettingsClarityShot.picture(rule.activity)
        if (name != null) File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); b.recycle() }
    }

    /** The home with [many] more games than are in view; the last of them is never on a screen. */
    private fun open(layout: String, many: Int = 120): Game {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose("en")
        Libraries.all = Libraries.all.orEmpty().map { l ->
            if (l.platform.id != "snes") l else PlatformLibrary(l.platform, l.games + (0 until many).map { Game(l.platform, File("/sdcard/ROMs/snes/Zz game %03d.bin".format(it)), "Zz game %03d".format(it), null) }, l.art, l.folders)
        }
        Store.updateSettings { it.copy(reduceMotion = true, welcomeDone = true, whatsNew = false, rowOffered = true, autoImportDone = true, look = it.look.copy(homeLayout = layout, gridRows = 3, oneRow = null, swapScreens = false)) }
        // One minute for the whole test: a clock that turns meanwhile is no doing of the change's.
        val minute = System.currentTimeMillis().let { it - it % 60_000L }
        WallClock.now = { minute }
        Toasts.message = null
        StartMenu.close(); FolderPopup.close(); IconGrid.openFolder = null
        while (Nav.back()) Unit
        Nav.route = Route.Home
        FocusMemory.forget(Route.Home.key)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f), LocalLibraryGuest provides true) {
                Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { 1920.toDp() }).fillMaxHeight().clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    Box(Modifier.width(with(d) { 1240.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(5000)
        return Libraries.all.orEmpty().first { it.platform.id == "snes" }.games.last()
    }

    private fun change(g: Game, to: (GameMeta) -> GameMeta) { rule.runOnUiThread { Store.update(g.key, to) }; settle(700) }

    @OptIn(InternalComposeTracingApi::class)
    private fun composed(what: () -> Unit): Map<String, Int> {
        val n = HashMap<String, Int>()
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { val f = info.substringBefore(" (").removePrefix("io.github.zahakj.tandem.ui."); synchronized(n) { n[f] = (n[f] ?: 0) + 1 } }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = true
        })
        try { what() } finally {
            Composer.setTracer(object : CompositionTracer {
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
                override fun traceEventEnd() {}
                override fun isTraceInProgress() = false
            })
        }
        return n
    }

    private fun calm(layout: String) {
        val far = open(layout)
        // Past the Start panel's getting ready (4 s idle), which is not the change's doing.
        settle(6000)
        // The very first ones after opening: a list that was read in the screen's name showed here, and only here.
        val quiet = composed { settle(700) }.keys + "rememberMinute"
        val first = (1..3).map { n -> composed { change(far) { it.copy(description = "First $n") } } }
        File(dir, "$layout-first.txt").writeText(first.joinToString("\n") { "${it.values.sum()} $it" })
        val early = first.mapIndexedNotNull { i, c -> "change ${i + 1} after opening: $c".takeIf { "rememberMinute" !in c && (c.keys - quiet).isNotEmpty() } }
        var wrong = emptyList<String>()
        // A minute that turns meanwhile redraws the clock: once more, then.
        for (go in 1..3) {
            val alone = composed { settle(700) }
            val before = still("$layout-before")
            // Another maker each time: the games keep theirs from one test to the next, and the same one again is no change.
            val text = composed { change(far) { it.copy(description = "A story $go", developer = "Someone of $layout $go", publisher = "Somebody of $layout $go") } }
            val picture = composed { change(far) { it.copy(screenshot = "/nowhere/shot$go.png") } }
            val played = composed { change(far) { it.copy(playSeconds = it.playSeconds + 30, playCount = go) } }
            val after = still("$layout-after")
            val off = before.indices.count { before[it] != after[it] }
            File(dir, "$layout.txt").writeText("alone ${alone.values.sum()} $alone\ntext ${text.values.sum()} $text\npicture ${picture.values.sum()} $picture\nplayed ${played.values.sum()} $played\npixels $off\n")
            wrong = listOfNotNull(
                "a story: $text".takeIf { (text.keys - alone.keys).isNotEmpty() },
                "a picture: $picture".takeIf { (picture.keys - alone.keys).isNotEmpty() },
                "half a minute played: ${played.values.sum()} $played".takeIf { layout in listOf("shelves", "console", "carousel", "prism") && played.values.sum() >= 90 },
                "$off pixels are not what they were".takeIf { off > 0 },
            )
            if (listOf(alone, text, picture, played).none { "rememberMinute" in it }) break
        }
        assertEquals(layout, emptyList<String>(), early + wrong)
    }

    /** Every word on both screens, but the clock's. */
    private fun words(seen: Boolean = false): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("has words") { n ->
        n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) || n.config.contains(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)
    }, useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false).filter { n -> !seen || n.boundsInRoot.let { it.width > 8f && it.height > 8f } }.flatMap { n ->
        n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.map { it.text } + n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { emptyList() }
    }.filterNot { Regex("""\d+:\d\d.*""").matches(it) }.sorted()

    /** The home's picture once its art is in: two in a row the same (ten tries). */
    private fun still(name: String): IntArray {
        var last = pixels()
        repeat(10) {
            Thread.sleep(60); settle(300)
            val now = pixels()
            if (now.contentEquals(last)) return pixels(name)
            last = now
        }
        return pixels(name)
    }

    @Test fun grid() = calm("grid")
    @Test fun shelves() = calm("shelves")
    @Test fun console() = calm("console")
    @Test fun carousel() = calm("carousel")
    @Test fun spotlight() = calm("spotlight")
    @Test fun stage() = calm("stage")
    @Test fun list() = calm("list")
    @Test fun orbit() = calm("orbit")
    @Test fun prism() = calm("prism")

    /** The other half: what does show follows. The home after each change is, to the pixel, the one opened with it made already. */
    @Test fun whatShowsFollows() {
        val wrong = ArrayList<String>()
        open("grid")
        val games = Libraries.all.orEmpty().flatMap { it.games }
        fun put(l: String) { rule.runOnUiThread { Store.updateSettings { it.copy(look = it.look.copy(homeLayout = l)) } }; settle(2500) }
        for (l in layouts) {
            put("none")
            // From the start of the home, where the game last played is.
            FocusMemory.forget(Route.Home.key)
            put(l)
            val last = Collections.continuePlaying().first()
            val other = games.first { it.key != last.key && !it.meta.hidden && !it.title.startsWith("Zz") }
            val third = games.last { it.key != last.key && it.key != other.key && !it.title.startsWith("Zz") }
            // The highlight was moved to the game last played: these two homes stay with the game, not with its place in the row.
            if (l == "stage") StageMode.rememberSpot(StageMode.CONTINUE, last.key)
            if (l == "spotlight") SpotlightMode.rememberSpot(RECENT, last.key)
            val at = still("$l-at")
            // One that shows: the game last played, or on a home that opens elsewhere any on the screen. Prism opens on its systems.
            val there = words(seen = true)
            val shown = (listOf(last) + games).firstOrNull { g -> there.any { g.title in it } }
            if (shown == null && l != "prism") wrong += "$l: no game's name on it"
            if (shown != null) {
                change(shown) { it.copy(title = "${shown.title} for $l", description = "Another story $l") }
                // Its name may only be spoken (Orbit's covers).
                if (still("$l-renamed").contentEquals(at) && words(seen = true) == there) wrong += "$l: a new name and story of ${shown.key} show nowhere"
            }
            change(other) { it.copy(favorite = !it.favorite) }
            change(other) { it.copy(lastPlayed = System.currentTimeMillis(), playSeconds = it.playSeconds + 7200) }
            change(third) { it.copy(hidden = !it.hidden) }
            val now = still("$l-followed")
            val words = words()
            put("none"); put(l)
            val made = still("$l-fresh")
            val off = now.indices.count { now[it] != made[it] }
            File(dir, "$l-follows.txt").writeText("$off pixels\n")
            // The words, all of them: a row that kept its place may stand a few pixels from one that was scrolled to it.
            val anew = words()
            // Orbit says a system's time on both screens.
            if (l == "orbit") anew.mapNotNull { w -> Regex("""(\d+) h played""").find(w)?.groupValues?.get(1) }.distinct().let { if (it.size != 1) wrong += "$l: played $it h" }
            if (words != anew) wrong += "$l: ${words - anew.toSet()} where the home made anew says ${anew - words.toSet()}"
        }
        assertEquals(emptyList<String>(), wrong)
    }
}
