package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * L1 and R1 on the edit screens, frame by frame: what leaves keeps its own words and goes out as the new one comes in,
 * all of it by one movement. `film-*` holds a JPEG of every frame, `*.csv` where each panel's words stood.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class EditorGlideShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }
    private lateinit var g: Game

    private fun art(name: String, w: Int, h: Int, kind: ShotArt.Kind, seed: Int = 7): String =
        ShotArt.draw(File(dir, "art/glide_$name.png"), w, h, kind, ShotArt.Tint(0xFF1B2A6B.toInt(), 0xFFFFB45B.toInt()), "STAR DRIFT", seed)

    private fun start(tag: String = "en", one: Boolean = false, density: Float = 369f / 160f, still: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        ScreenRoles.hasBottom = !one
        Lang.choose(tag)
        if (still) Store.updateSettings { it.copy(reduceMotion = true) }
        val snes = Platforms.all(ctx).first { it.id == "snes" }
        g = Game(snes, File("/sdcard/ROMs/snes/Star Drift.sfc"), "Star Drift", null)
        val libs = listOf(PlatformLibrary(snes, listOf(g), ArtIndex(emptyList(), true, emptyList())))
        Libraries.all = libs
        val box = art("box", 600, 600, ShotArt.Kind.Box); val hero = art("hero", 1280, 720, ShotArt.Kind.Key, 3); val logo = art("logo", 800, 260, ShotArt.Kind.Logo)
        Store.update(g.key) { it.copy(box = box, hero = hero, logo = logo, year = 1994, genres = listOf("Shooter"), developer = "Pixel Harbor", playSeconds = 3600, playCount = 4, lastPlayed = 1_000_000) }
        IconGrid.menuData = GridCatalog(ctx, libs) to listOf("s:snes")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { TileEditorHost(); GameEditorOverlays() } }
            }
        }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
    }

    @After fun over() {
        rule.runOnUiThread { GameEditor.closeChooser(); GameEditor.close(); TileEditor.close(); IconGrid.menuData = null }
        ScreenRoles.hasBottom = true; Lang.choose("en")
        Store.updateSettings { it.copy(reduceMotion = false) }
    }

    private fun ui(f: () -> Unit) = rule.runOnUiThread(f)
    private fun settle(ms: Int = 3000) = repeat(ms / 250) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); io.github.zahakj.tandem.rest(60) }
    private fun frame() { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    private fun game() { ui { GameEditor.edit(g) }; settle(5000) }
    private fun tile() { ui { TileEditor.open("s:snes", null) }; settle(5000); assertNotNull(TileEditor.target) }

    // ---- where the words stand

    /** Each line of words that is on the screen once, and where. */
    private fun words(): Map<String, Pair<Float, Float>> =
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
            .groupBy { n -> n.config.getOrNull(SemanticsProperties.Text)!!.joinToString(" ") }
            .filter { it.value.size == 1 }.mapValues { it.value[0].positionInRoot.let { p -> p.x to p.y } }

    /** Every line of words on the screen, those that are there twice (a part's name and its tab) too. */
    private fun all(): Set<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .mapTo(HashSet()) { n -> n.config.getOrNull(SemanticsProperties.Text)!!.joinToString(" ") }

    /** What one panel did in a film: its offset from its own place in each frame, and how far its words moved against each other. */
    private class Path(val x: List<Float?>, val apart: Float)

    /** [own]: the panel's words at rest. */
    private fun path(own: Map<String, Pair<Float, Float>>, film: List<Map<String, Pair<Float, Float>>>): Path {
        var apart = 0f
        val x = film.map { f ->
            val moved = own.mapNotNull { (w, at) -> f[w]?.let { (it.first - at.first) to (it.second - at.second) } }
            if (moved.isEmpty()) null else {
                apart = maxOf(apart, moved.maxOf { it.first } - moved.minOf { it.first }, moved.maxOf { abs(it.second) })
                // All of it is there, never a part.
                if (moved.size < own.size) apart = maxOf(apart, 1000f + own.size - moved.size)
                moved.map { it.first }.average().toFloat()
            }
        }
        return Path(x, apart)
    }

    private val table = StringBuilder()
    private fun note(what: String, x: List<Float?>) { table.append(what).append(',').append(x.joinToString(",") { if (it == null) "" else "%.0f".format(java.util.Locale.ROOT, it) }).append('\n') }

    /** One press, and the two panels' ways while it lasts. [ahead]: 1 when the new one comes from the right. */
    private fun turn(what: String, ahead: Int, press: () -> Unit) {
        val before = words(); val had = all()
        ui(press)
        val film = List(40) { frame(); words() }
        settle(1500)
        val after = words(); val has = all()
        val old = path(before.filterKeys { it !in has }, film); val new = path(after.filterKeys { it !in had }, film)
        note("$what leaves", old.x); note("$what comes", new.x)
        File(dir, "$what.csv").writeText(table.toString())
        // What has the highlight is a little bigger, and takes or loses that on the way; nothing else moves in a panel.
        assertTrue("$what: the panel that leaves stays in one piece (${old.apart})", old.apart < 16f)
        assertTrue("$what: the panel that comes is in one piece (${new.apart})", new.apart < 16f)
        val both = film.indices.filter { old.x[it] != null && new.x[it] != null }
        assertTrue("$what: they are seen together, in ${both.size} frames", both.size >= 6)
        val gap = both.map { new.x[it]!! - old.x[it]!! }
        assertTrue("$what: side by side all the way ($gap)", gap.max() - gap.min() < 3f && gap[0] * ahead > 400f)
        val way = new.x.filterNotNull().map { it * ahead }
        assertTrue("$what: never back ($way)", way.zipWithNext().all { (a, b) -> b <= a + 0.5f })
        assertTrue("$what: no leap (${way.zipWithNext().maxOf { (a, b) -> a - b }} of ${gap[0]})", way.zipWithNext().all { (a, b) -> a - b < abs(gap[0]) * 0.34f })
        assertTrue("$what: there in 350 ms, at ${way.getOrNull(21)}", abs(new.x[21] ?: 999f) < 2f)
    }

    private fun r1() = Buttons.press(Button.R1)
    private fun l1() = Buttons.press(Button.L1)

    @Test(timeout = 240_000) fun game_() {
        start(); game()
        turn("game-art-details", 1) { r1() }
        assertEquals(GameEditSection.Details, GameEditor.section)
        // Further down the list, so it has to scroll as it comes back.
        turn("game-details-play", 1) { r1() }
        turn("game-play-details", -1) { l1() }
        turn("game-details-play-again", 1) { r1() }
        turn("game-play-organize", 1) { r1() }
        turn("game-organize-danger", 1) { r1() }
        // Round the end it goes on the same way.
        turn("game-danger-art", 1) { r1() }
        turn("game-art-danger", -1) { l1() }
        assertNotNull("the highlight came along", FocusMemory.holder(GameEditor.routeOf(g, GameEditSection.Danger) + ":section"))
    }

    /** It opens where it was left, scrolled, and doesn't scroll there on the way. */
    @Test(timeout = 240_000) fun scrolled() {
        start(); game()
        ui { r1() }; settle()
        val route = GameEditor.routeOf(g, GameEditSection.Details) + ":section"
        ui { FocusMemory.remember(route, "f:description"); Nav.focusTick++ }; settle()
        assertEquals("f:description", FocusMemory.holder(route))
        turn("scrolled-away", 1) { r1() }
        turn("scrolled-back", -1) { l1() }
        assertEquals("f:description", FocusMemory.holder(route))
    }

    @Test(timeout = 240_000) fun arabic() {
        start("ar"); game()
        turn("arabic-art-details", -1) { r1() }
        turn("arabic-details-art", 1) { l1() }
    }

    @Test(timeout = 240_000) fun tile_() {
        start(); tile()
        turn("tile-look-options", 1) { r1() }
        turn("tile-options-organize", 1) { r1() }
        turn("tile-organize-options", -1) { l1() }
    }

    /** Nothing leaps or lies over another, however quickly it is pressed, and the last press counts. */
    private fun quick(what: String, presses: Map<Int, () -> Unit>, end: GameEditSection) {
        val rest = HashMap<GameEditSection, Map<String, Pair<Float, Float>>>()
        val first = GameEditor.section
        for (s in GameEditSection.entries) { ui { GameEditor.section = s }; settle(1500); rest[s] = words() }
        ui { GameEditor.section = first }; settle(2000)
        val own = rest.mapValues { (s, w) -> w.filterKeys { k -> rest.none { it.key != s && k in it.value } } }
        val film = List(60) { i -> presses[i]?.let(::ui); frame(); words() }
        settle(1500)
        assertEquals(what, end, GameEditor.section)
        val ways = own.mapValues { path(it.value, film) }
        ways.forEach { (s, p) -> note("$what ${s.name}", p.x) }
        File(dir, "$what.csv").writeText(table.toString())
        for ((s, p) in ways) {
            // A row that lost the highlight on the way stands a little lower than it does at rest with it.
            assertTrue("$what: $s in one piece (${p.apart})", p.apart < 16f)
            p.x.zipWithNext().forEachIndexed { i, (a, b) -> if (a != null && b != null) assertTrue("$what: $s leaps in frame $i, $a to $b", abs(a - b) < 520f) }
        }
        for (i in film.indices) {
            val at = ways.values.mapNotNull { it.x[i] }.sorted()
            assertTrue("$what: nothing on the screen in frame $i", at.any { abs(it) < 1000f })
            at.zipWithNext().forEach { (a, b) -> assertTrue("$what: two panels over each other in frame $i: $at", b - a > 400f) }
        }
        assertNotNull("$what: a highlight", FocusMemory.holder(GameEditor.routeOf(g, end) + ":section"))
    }

    @Test(timeout = 300_000) fun fast() {
        start(); game()
        quick("fast-three", mapOf(0 to ::r1, 4 to ::r1, 8 to ::r1), GameEditSection.Organize)
    }

    @Test(timeout = 300_000) fun turnedRound() {
        start(); game()
        quick("turned-round", mapOf(0 to ::r1, 5 to ::l1, 9 to ::r1, 12 to ::l1), GameEditSection.Art)
    }

    @Test(timeout = 300_000) fun held() {
        start(); game()
        quick("held", (0..8).associate { it * 3 to ::r1 }, GameEditSection.Danger)
    }

    /** Less motion: nothing moves sideways. */
    @Test(timeout = 240_000) fun still() {
        start(still = true); game()
        val before = words(); val had = all()
        ui { r1() }
        val film = List(30) { frame(); words() }
        settle(1500)
        val after = words(); val has = all()
        for (w in listOf(before.filterKeys { it !in has }, after.filterKeys { it !in had })) {
            val p = path(w, film)
            assertTrue("moved: ${p.x}", p.apart < 16f && p.x.filterNotNull().all { abs(it) < 1.5f })
        }
    }

    /** The pictures to choose from: box art, hero and logo go by the same way. */
    @Test(timeout = 240_000) fun chooser() {
        start()
        ui { GameEditor.chooseArt(g) }; settle(4000)
        fun adds() = rule.onAllNodes(androidx.compose.ui.test.hasText("＋"), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.positionInRoot.x }.sorted()
        assertEquals(1, adds().size)
        ui { r1() }
        val film = List(40) { frame(); adds() }
        File(dir, "chooser.csv").writeText(film.joinToString("\n") { it.joinToString(",") })
        assertTrue("both kinds seen on the way: ${film.map { it.size }}", film.count { it.size == 2 } >= 6)
        assertTrue("side by side: $film", film.filter { it.size == 2 }.all { it[1] - it[0] > 800f })
        assertEquals("only the new one at the end", 1, film[30].size)
    }

    // ---- films

    private fun film(name: String, frames: Int, presses: Map<Int, () -> Unit>) {
        val into = File(dir, "film-$name").apply { deleteRecursively(); mkdirs() }
        for (i in 0 until frames) {
            presses[i]?.let(::ui)
            frame()
            val p = SettingsClarityShot.picture(rule.activity)
            val small = Bitmap.createScaledBitmap(p, 960, 960 * p.height / p.width, true)
            File(into, "%04d.jpg".format(i)).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            p.recycle(); small.recycle()
        }
    }

    private val steps = mapOf<Int, () -> Unit>(4 to ::r1, 34 to ::r1, 64 to ::r1, 94 to ::r1, 124 to ::l1, 154 to ::l1, 158 to ::l1, 162 to ::l1, 190 to ::r1, 196 to ::l1)

    @Test(timeout = 400_000) fun filmGame() { start(); game(); film("game", 226, steps) }
    @Test(timeout = 400_000) fun filmArabic() { start("ar"); game(); film("arabic", 70, steps) }
    @Config(qualifiers = "w1138dp-h854dp-land-mdpi") @Test(timeout = 400_000) fun filmSmall() { start(one = true, density = 2f); game(); film("small", 100, steps) }
    @Test(timeout = 400_000) fun filmTile() { start(); tile(); film("tile", 100, steps) }
    @Test(timeout = 400_000) fun filmChooser() { start(); ui { GameEditor.chooseArt(g) }; settle(4000); film("chooser", 100, steps) }
}
