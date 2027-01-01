package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.FeatFrom
import io.github.zahakj.tandem.data.FeatItem
import io.github.zahakj.tandem.data.Feats
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.HowFar
import io.github.zahakj.tandem.data.OwnMark
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.PlaySession
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** One game's play, both screens side by side or one alone, over made-up games and made-up lives: playpage/<what>.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class PlayPageShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "playpage").apply { mkdirs() } }
    private val today = LocalDate.of(2026, 12, 27)
    private val game: Game get() = Libraries.games.first { it.title == "Coral Quest" }
    private fun at(back: Int, hour: Int = 20) = today.minusDays(back.toLong()).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun settle(ms: Int = 1500) {
        Snapshot.sendApplyNotifications()
        repeat(ms / 100) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8) }
    }

    private fun save(name: String) {
        repeat(2) { SettingsClarityShot.picture(rule.activity).recycle(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1)); settle(200) }
        shoot(name)
    }

    private fun shoot(name: String) {
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    /** Key art as games have it: busy and bright, dark, or with the name painted low in it. */
    private fun art(kind: String, w: Int = 1280, h: Int = 720): File {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val u = h / 540f
        fun face(x: Float, y: Float, r: Float, skin: Long, hair: Long, coat: Long) {
            p.color = coat.toInt(); c.drawRoundRect(x - r * 1.5f, y + r * 1.2f, x + r * 1.5f, h + r * 2, r, r, p)
            p.color = hair.toInt(); c.drawCircle(x, y - r * 0.12f, r * 1.1f, p)
            p.color = skin.toInt(); c.drawCircle(x, y + r * 0.1f, r * 0.94f, p)
            p.color = 0xFF1C1626.toInt(); c.drawCircle(x - r * 0.35f, y, r * 0.12f, p); c.drawCircle(x + r * 0.35f, y, r * 0.12f, p)
        }
        val rnd = Random(21)
        when (kind) {
            "dark" -> {
                c.drawColor(0xFF070A12.toInt())
                p.shader = android.graphics.RadialGradient(w * 0.66f, h * 0.35f, h * 0.7f, 0xFF41639C.toInt(), 0x00141C30, android.graphics.Shader.TileMode.CLAMP); c.drawPaint(p); p.shader = null
                p.color = 0xFF05070C.toInt(); repeat(22) { val x = rnd.nextFloat() * w; c.drawRect(x, 0f, x + 12 * u, h.toFloat(), p) }
                face(w * 0.66f, h * 0.3f, 66 * u, 0xFFCDD8EE, 0xFF10131C, 0xFF1B2740)
            }
            else -> {
                c.drawColor(if (kind == "bright") 0xFF5FD0F5.toInt() else 0xFFE06A84.toInt())
                val balls = longArrayOf(0xFFFFD23F, 0xFFFF6B6B, 0xFF4ECDC4, 0xFFFF9F1C, 0xFF7AE582, 0xFFF15BB5, 0xFFFFFFFF)
                repeat(if (kind == "bright") 150 else 12) { p.color = balls[it % 7].toInt(); c.drawCircle(rnd.nextFloat() * w, rnd.nextFloat() * h, (6 + rnd.nextFloat() * 26) * u, p) }
                face(w * 0.2f, h * 0.5f, 62 * u, 0xFFFFD9B8, 0xFF7A3B1D, 0xFFE63946); face(w * 0.5f, h * 0.38f, 92 * u, 0xFFF3B98E, 0xFF222222, 0xFFFFBE0B); face(w * 0.8f, h * 0.5f, 66 * u, 0xFF8D5A3C, 0xFF3A1F5D, 0xFF06D6A0)
                if (kind == "named") { p.color = -1; p.textSize = 130 * u; p.typeface = android.graphics.Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.CENTER; c.drawText("CORAL QUEST", w / 2f, h * 0.82f, p) }
            }
        }
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "play-$kind-$w.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return f
    }

    /** A made-up life: days back from today with the minutes of each, always the same ones. */
    private fun life(kind: String): List<Pair<Int, Int>> {
        val r = Random(5)
        return when (kind) {
            "many" -> listOf(84 to 5, 77 to 3, 70 to 2, 49 to 6, 40 to 4, 28 to 3, 16 to 9, 6 to 4).flatMap { (from, n) -> (0 until n).filter { r.nextFloat() < 0.88f }.map { from - it to 25 + (r.nextFloat() * r.nextFloat() * 170).toInt() } } + (0 to 48)
            "years" -> (0..2210).filter { r.nextFloat() < if (kotlin.math.sin(it / 190.0) + kotlin.math.sin(it / 57.0) * 0.5 > 0.2) 0.5f else 0.04f }.map { it to 20 + (r.nextFloat() * 110).toInt() }
            "week" -> listOf(65, 40, 90, 30, 75, 120, 48).mapIndexed { i, m -> 6 - i to m }
            "marathon" -> listOf(15 to 724)
            "once" -> listOf(24 to 42)
            "left" -> listOf(400 to 60, 398 to 90, 397 to 45, 380 to 120, 377 to 30)
            else -> emptyList()
        }
    }

    private fun live(kind: String, art: String? = "bright", achievements: Boolean = true, note: Boolean = true, shots: Boolean = true) {
        val g = game
        val days = life(kind)
        HomeStore.editSessions { days.map { (back, m) -> PlaySession(g.key, at(back), m * 60L) }.sortedBy { it.s } }
        val extra = if (kind == "brought") 40 * 3600L else 0L
        Store.updateAll(Libraries.games.associate { x -> x.key to { m: GameMeta -> m.copy(playSeconds = 0, playCount = 0, lastPlayed = 0, hidden = false) } })
        Store.update(g.key) { m ->
            m.copy(
                playSeconds = days.sumOf { it.second } * 60L + extra, playCount = days.size + if (extra > 0) 21 else 0, lastPlayed = days.minOfOrNull { it.first }?.let { at(it) } ?: if (extra > 0) at(9) else 0,
                hero = if (art == "cover" || art == "none") null else art(art ?: "bright").path, box = if (art == "none") null else m.box, screenshot = null, titleScreen = null, logo = null, timeToBeat = null,
            )
        }
        val played = days.map { it.first }.sorted()
        val some = listOf(0.02f, 0.45f, 0.62f, 0.97f).map { played.getOrNull((it * (played.size - 1)).toInt()) }
        GameFeats.extra = if (!achievements) emptyList() else Feats.ofGame(FeatFrom.Retro, g.key, g.title, 900, (0 until 30).map { i ->
            val on = days.size > 1 && i < 12
            FeatItem("$i", listOf("Light every lamp on the pier", "Reach the harbour", "Night shift", "First catch")[i % 4], "", on, if (on) at(some[i % 4] ?: 0) else 0, 700 - i * 20)
        })
        ExtrasStore.updateNotes { it.copy(sessions = if (note && days.size > 1) mapOf("${g.key}@${at(days[days.size / 2].first)}" to "The key is under the third boat.") else emptyMap(), games = emptyMap()) }
        JournalData.extraPictures = if (!shots || days.size < 2) emptyList() else listOf(0.1f, 0.35f, 0.7f, 0.9f).mapIndexed { i, x -> Shot(art(listOf("dark", "bright")[i % 2], 640 + i, 360), at(played[(x * (played.size - 1)).toInt()], 21), "test", g) }
    }

    private fun open(tag: String = "en", theme: String? = null, one: Pair<Int, Int>? = null, words: Float = 1f, strips: Boolean = false) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Lang.choose(tag)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, reduceMotion = false, look = it.look.copy(homeLayout = "shelves", theme = theme ?: it.look.theme)) }
        SystemPrefs.update { it.copy(singleScreen = one != null) }
        StartMenu.close(); FolderPopup.close(); GameEditor.close(); TextEntry.request = null; Confirm.request = null; ChoicePicker.close(); PlaySessions.close(); Places.closeAll()
        while (Nav.back()) Unit
        Nav.search = false; Nav.route = Route.Home
        JournalData.clock = { today }
        JournalData.weekStart = DayOfWeek.MONDAY
        live("many")
        Nav.focusTick++
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(if (one != null) (if (one.second > 700) 2.25f else 1.125f) else 369f / 320f, words), LocalLibraryGuest provides true) {
                if (strips) { TandemTheme { Strips() } } else Row(Modifier.fillMaxSize().background(Color.Black)) {
                    val d = LocalDensity.current
                    Box(Modifier.width(with(d) { (one?.first ?: 960).toDp() }).height(with(d) { (one?.second ?: 540).toDp() }).clipToBounds()) {
                        Themes.Driver()
                        SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) { Main(1) } } }
                    }
                    if (one == null) Box(Modifier.width(with(d) { 620.toDp() }).fillMaxHeight().clipToBounds()) { SwapStage(ScreenSlot.Bottom) { TandemTheme { BottomContent() } } }
                }
            }
        }
        settle(4000)
    }

    /** The strip in the sizes it is used in, the smallest last. */
    @androidx.compose.runtime.Composable
    private fun Strips() = Row(Modifier.fillMaxSize().background(Color(0xFF101014)), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
        PlayStrip(game, Modifier.width(478.dp).height(PlayStripHeight)); PlayStrip(game, Modifier.width(250.dp).height(96.dp)); PlayStrip(game, Modifier.width(200.dp).height(90.dp))
    }

    /** The land keeps out of the words, at every size: nothing of its green among them. */
    private fun wordsClear() {
        val b = SettingsClarityShot.picture(rule.activity)
        val at = rule.onAllNodesWithTag("play-strip-words", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(3, at.size)
        for ((i, n) in at.withIndex()) {
            val r = n.boundsInRoot
            val green = (r.top.toInt() until r.bottom.toInt()).sumOf { y -> (r.left.toInt() until r.right.toInt()).count { x -> b.getPixel(x, y).let { p -> (p shr 8 and 255) - (p shr 16 and 255) > 55 } } }
            assertTrue("strip $i: $green places of the land among the words", green == 0)
        }
        b.recycle()
    }

    @Test fun strip() {
        open("ar", strips = true); save("strip-ar"); wordsClear()
        rule.runOnUiThread { Lang.choose("en") }; settle(900); save("strip"); wordsClear()
        live("once"); settle(900); save("strip-once"); wordsClear()
        live("years"); settle(900); save("strip-years"); wordsClear()
    }

    @Test fun stripLarge() { open(words = 1.3f, strips = true); save("strip-large"); wordsClear() }

    private fun show() { rule.runOnUiThread { PlayPageUi.show(game) }; settle(3000); assertTrue("the page is up", PlayPageUi.showing) }
    private fun close() { rule.runOnUiThread { Places.closeAll() }; settle(900) }
    private fun key(code: Int) { rule.runOnUiThread { PlayPageUi.onKey(code, true, 0); PlayPageUi.onKey(code, false, 0) }; settle(700) }
    private fun press(b: Button) { rule.runOnUiThread { PlayPageUi.onButton(b) }; settle(900) }

    @Test fun lives() {
        open()
        for (l in listOf("many", "years", "week", "marathon", "once", "left", "brought", "none")) { live(l, if (l == "once") "dark" else "bright"); show(); save("life-$l"); close() }
    }

    @Test fun arts() {
        open()
        for (a in listOf("dark", "named", "cover", "none")) { live("many", a); show(); save("art-$a"); close() }
        live("many", "bright", achievements = false, note = false, shots = false); show(); save("bare"); close()
    }

    /** How far along the game is, in each way it can be known; [marked] is the player's own mark. */
    private fun way(kind: String, marked: OwnMark? = null) {
        val hours = mapOf("time" to 62, "past" to 28, "story" to 75, "own" to 75, "begun" to 400)[kind]
        rule.runOnUiThread {
            Store.update(game.key) { it.copy(timeToBeat = hours?.let { h -> io.github.zahakj.tandem.data.TimeToBeat(h * 3600, h * 4500, h * 7000) }, finishedAt = if (kind == "done") at(0) else 0) }
            GameFeats.extraStories = if (kind != "story") emptyMap() else mapOf(game.key to GameFeats.Story(HowFar.Steps(9, 14), listOf(81, 74, 48, 40, 27, 16, 14, 5, 2).map { at(it) }))
            OwnStore.mark(game.key, marked)
        }
        val loading = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { GameFeats.load() }
        for (i in 0 until 100) { if (loading.isCompleted) break; org.robolectric.shadows.ShadowLooper.idleMainLooper(); settle(100) }
        settle(400)
        if (kind == "story") assertEquals("the story is known", 14, GameFeats.stories[game.key]?.steps?.all)
    }

    /** What one test marked is not the next one's. */
    @org.junit.After fun clean() { GameFeats.extraStories = emptyMap(); GameFeats.extra = emptyList(); OwnStore.update { io.github.zahakj.tandem.data.OwnData() } }

    private val chapter get() = OwnMark("Chapter 5", at = at(1))

    /** Every way of knowing it, on two screens: the words, and nothing in the words' or the clock's way. */
    @Test fun ways() {
        open()
        for (k in listOf("time", "past", "story", "done", "begun")) { way(k); show(); save("way-$k"); close() }
        way("own", chapter); show(); save("way-own"); close()
        way("story", chapter); show(); save("way-story-own"); assertEquals("a mark never goes away", "Your mark: Chapter 5", PlayPageUi.data?.way?.quiet); close()
        way("done", OwnMark("Chapter 2", at = at(-1))); show(); save("way-again"); assertEquals("Your mark: Chapter 2", PlayPageUi.data?.way?.quiet); close()
        way("done", chapter); show(); assertEquals("one from before the end is over", null, PlayPageUi.data?.way?.quiet); close()
        live("many", "dark"); way("story"); show(); save("way-dark"); close()
        live("many", "cover"); way("own", chapter); show(); save("way-cover"); close()
        live("once"); way("time"); show(); save("way-once"); close()
        way("none")
    }

    /** RetroAchievements' line about this game, beside the note. */
    private fun seen() { rule.runOnUiThread { PlayPageUi.seen = io.github.zahakj.tandem.RaSeen.Line("In the Lower Harbour, 3 lamps lit, on the way to the old lighthouse", at(4)); PlayPageUi.gather() }; settle(500); rule.onNodeWithTag("play-seen", useUnmergedTree = true).assertExists() }

    @Test fun lastSeen() { open(); way("story"); assertTrue(GameFeats.stories.isNotEmpty()); show(); seen(); save("way-seen"); ringsClear(); way("none") }

    @Test fun waysPale() { open(theme = "paper"); for (k in listOf("time", "story", "done")) { way(k); show(); save("way-pale-$k"); close() }; way("none") }

    @Test fun waysArabic() { open("ar"); for (k in listOf("time", "story", "done")) { way(k); show(); save("way-ar-$k"); close() }; way("none") }

    @Test fun waysLanguages() {
        for ((i, t) in listOf("es", "fr", "ja", "pt-BR", "zh-CN").withIndex()) { if (i == 0) open(t) else { rule.runOnUiThread { Lang.choose(t) }; settle(1200) }; way("story", chapter); show(); save("way-lang-$t"); ringsClear(); timeClear(); close(); way("past"); show(); save("way-lang-past-$t"); close() }
        way("none")
    }

    @Test @Config(qualifiers = "w640dp-h480dp-land-mdpi") fun waysSmall() {
        open(one = 640 to 480)
        for (k in listOf("time", "past", "story", "done")) { way(k); show(); save("way-small-$k"); close() }
        way("story", chapter); show(); save("way-small-story-own"); shareLeads(); roomOverAchievements(); seen(); key(KeyEvent.KEYCODE_DPAD_DOWN); save("way-small-below"); close(); way("none")
    }

    @Test fun wayStrip() {
        open(strips = true)
        for (k in listOf("time", "past", "story", "done")) { way(k); settle(900); save("way-strip-$k"); wordsClear() }
        way("own", chapter); settle(900); save("way-strip-own"); wordsClear(); way("none")
    }

    /** The mark in the page's menu: the next one with one press, its place along the way, and none. */
    @Test fun marking() {
        open(); way("own", chapter); show()
        press(Button.Y); rule.runOnUiThread { ToolMenu.pick("mark") }; settle(700); save("mark-choices")
        assertEquals("Chapter 6", ToolMenu.rows[ToolMenu.at].label)
        key(KeyEvent.KEYCODE_BUTTON_A); assertEquals("Chapter 6", OwnStore.data.marks[game.key]?.words); assertEquals("Chapter 6", PlayPageUi.data?.way?.lead)
        press(Button.Y); rule.runOnUiThread { ToolMenu.pick("mark"); ToolMenu.pick(ToolMenu.rows.indexOfFirst { it.label == "Place it on the way" }) }; settle(700)
        val from = PlayPageUi.placing!!
        repeat(3) { key(KeyEvent.KEYCODE_DPAD_LEFT) }; save("mark-place"); assertEquals(from - 0.15f, PlayPageUi.placing!!, 0.001f)
        rule.runOnUiThread { PlayPageUi.back() }; settle(400); assertTrue("Back keeps the page", PlayPageUi.showing); assertEquals(null, OwnStore.data.marks[game.key]?.way)
        press(Button.Y); rule.runOnUiThread { ToolMenu.pick("mark"); ToolMenu.pick(ToolMenu.rows.indexOfFirst { it.label == "Place it on the way" }) }; settle(700)
        key(KeyEvent.KEYCODE_DPAD_RIGHT); key(KeyEvent.KEYCODE_BUTTON_A); assertEquals(from + 0.05f, OwnStore.data.marks[game.key]?.way ?: 0f, 0.001f)
        // Other words for the same mark: it stays where it was put.
        press(Button.Y); rule.runOnUiThread { ToolMenu.pick("mark"); ToolMenu.pick(ToolMenu.rows.indexOfFirst { it.label == rule.activity.getString(io.github.zahakj.tandem.R.string.howfar_mark_write) }) }; settle(400)
        rule.runOnUiThread { val asked = TextEntry.request!!; TextEntry.request = null; asked.onDone("Chapter 6, the harbour") }; settle(400)
        assertEquals("Chapter 6, the harbour", OwnStore.data.marks[game.key]?.words); assertEquals("its place is kept", from + 0.05f, OwnStore.data.marks[game.key]?.way ?: 0f, 0.001f)
        press(Button.Y); rule.runOnUiThread { ToolMenu.pick("mark"); ToolMenu.pick(ToolMenu.rows.lastIndex) }; settle(700); assertEquals(null, OwnStore.data.marks[game.key])
        way("none")
    }

    /** Closed, the page sleeps through what happens to games; open, it follows. */
    @OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
    @Test fun closedItSleeps() {
        open(); settle(3000)
        var woken = 0
        val counting = object : androidx.compose.runtime.CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { if (info.substringBefore(" (").endsWith(".PlayPageHost")) woken++ }
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = true
        }
        val none = object : androidx.compose.runtime.CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
            override fun traceEventEnd() {}
            override fun isTraceInProgress() = false
        }
        val other = Libraries.games.first { it.key != game.key }.key
        fun wakes(n: Int): Int {
            woken = 0
            androidx.compose.runtime.Composer.setTracer(counting)
            try {
                rule.runOnUiThread {
                    Store.update(other) { it.copy(description = "Story $n", playSeconds = it.playSeconds + 3600) }
                    HomeStore.editSessions { it + PlaySession(other, at(1) + n, 3600) }
                    OwnStore.mark(other, OwnMark("Chapter $n"))
                }
                settle(1500)
            } finally { androidx.compose.runtime.Composer.setTracer(none) }
            return woken
        }
        assertEquals("closed, nothing wakes it", 0, wakes(2))
        show(); assertTrue("open, it follows", wakes(3) > 0)
        rule.runOnUiThread { OwnStore.mark(other, null) }; close()
    }

    @Test fun pale() {
        open(theme = "paper")
        for (a in listOf("bright", "dark", "cover", "none")) { live("many", a); show(); save("pale-$a"); close() }
        live("once", "bright"); show(); save("pale-once")
    }

    /** Each picture on the land is over its own pole, on either side of the screen. */
    private fun picturesOnPoles() {
        val at = rule.onAllNodesWithTag("play-mark", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("two pictures stand on the land", 2, at.size)
        assertTrue("and all of them on the screen", at.all { it.boundsInRoot.left >= 0 && it.boundsInRoot.right <= 960 && it.boundsInRoot.width > 60 })
    }

    @Test fun arabic() { open("ar"); show(); save("ar"); picturesOnPoles(); key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_LEFT); save("ar-pictures"); assertEquals(1, PlayPageUi.picture) }

    @Test fun languages() {
        for ((i, t) in listOf("es", "fr", "ja", "pt-BR", "zh-CN").withIndex()) { if (i == 0) open(t) else { rule.runOnUiThread { Lang.choose(t) }; settle(1200) }; show(); save("lang-$t"); ringsClear(); close() }
    }

    /** The ring reaches 10 dp out of its row, and stays off the rows over and under it. */
    private fun ringsClear() {
        fun at(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val achievements = at("play-row-Achievements"); val note = at("play-row-Note")
        val gaps = listOf(achievements.top - maxOf(at("play-weeks").bottom, at("play-facts").bottom), note.top - achievements.bottom, at("play-pictures").top - note.bottom)
        assertTrue("gaps $gaps", gaps.all { it >= 14 * 369f / 320f })
    }

    /** A known share stands large, and the time under it. */
    private fun shareLeads() {
        fun said(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().joinToString { it.text }
        assertTrue(said("play-time"), "64" in said("play-time") && "49" !in said("play-time"))
    }

    /** On one screen the ring round the achievements keeps clear of the numbers over it. */
    private fun roomOverAchievements() {
        fun at(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val gap = at("play-row-Achievements").top - at("play-facts-one").bottom
        assertTrue("room over the ring: $gap", gap >= 12f)
    }

    /** The big time stands clear of the picture's lower edge. */
    private fun timeClear() {
        val r = rule.onNodeWithTag("play-time", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val b = SettingsClarityShot.picture(rule.activity)
        val edge = (540 * 0.73f).toInt()
        val lit = (edge + 2..edge + 6).sumOf { y -> (r.left.toInt() until r.right.toInt()).count { x -> b.getPixel(x, y).let { p -> (p shr 16 and 255) > 120 && (p shr 8 and 255) > 120 && (p and 255) > 120 } } }
        b.recycle()
        assertTrue("the time is $lit places too high", lit == 0)
    }

    @Test fun largeText() { open(words = 1.3f); show(); save("large-text"); ringsClear(); close(); way("story", chapter); show(); save("way-large-text"); timeClear(); close(); way("none") }

    /** The land comes from the first day on and rests; with motion reduced it is there at once. */
    @Test fun opening() {
        open()
        rule.runOnUiThread { PlayPageUi.show(game) }
        Snapshot.sendApplyNotifications()
        for (i in 0..14) { rule.mainClock.advanceTimeBy(64); rule.waitForIdle(); Thread.sleep(30); shoot("open-%02d".format(i)) }
        settle(2000); val rest = SettingsClarityShot.picture(rule.activity)
        close()
        Store.updateSettings { it.copy(reduceMotion = true) }
        rule.runOnUiThread { PlayPageUi.show(game) }; settle(1500)
        val still = SettingsClarityShot.picture(rule.activity)
        // The top screen without its clock's corner.
        var off = 0
        for (y in 60 until 540 step 3) for (x in 0 until 960 step 3) if (rest.getPixel(x, y) != still.getPixel(x, y)) off++
        rest.recycle(); still.recycle()
        assertTrue("$off places differ", off < 60)
    }

    /** The rows, what opens from them and what comes back; a hidden game has no page. */
    @Test fun buttons() {
        open(); show()
        assertTrue(PlayPageUi.showing)
        rule.onNodeWithTag("playpage").assertExists(); rule.onNodeWithTag("playpage-deck").assertExists()
        assertEquals(PlayPageUi.Row.Achievements, PlayPageUi.row)
        key(KeyEvent.KEYCODE_BUTTON_A)
        assertTrue(AchievementsUi.showing); assertFalse(PlayPageUi.showing); assertEquals(game.key, AchievementsUi.feat?.game)
        rule.runOnUiThread { AchievementsUi.close() }; settle(900)
        assertTrue("back from the achievements", PlayPageUi.showing)
        key(KeyEvent.KEYCODE_DPAD_DOWN); assertEquals(PlayPageUi.Row.Note, PlayPageUi.row); save("row-note")
        key(KeyEvent.KEYCODE_DPAD_DOWN); assertEquals(PlayPageUi.Row.Pictures, PlayPageUi.row)
        repeat(6) { key(KeyEvent.KEYCODE_DPAD_RIGHT) }; assertEquals(3, PlayPageUi.picture); save("row-pictures")
        press(Button.Y); assertTrue(ToolMenu.isOf(PlayPageUi.MENU)); save("options")
        rule.runOnUiThread { ToolMenu.pick("edit") }; settle(1500)
        assertTrue(JournalUi.showing); assertEquals(game.key, JournalUi.only)
        rule.runOnUiThread { JournalUi.back() }; settle(900); assertTrue("back from the Journal", PlayPageUi.showing)
        rule.runOnUiThread { Store.update(game.key) { it.copy(hidden = true) } }; settle(900)
        assertFalse("a hidden game takes its page along", PlayPageUi.open)
        rule.runOnUiThread { PlayPageUi.show(game) }; settle(600)
        assertFalse("nor does it open", PlayPageUi.open)
    }

    /** The time on a game's details: a strip, said once, that opens the page. */
    @Test fun details() {
        open()
        rule.runOnUiThread { FocusMemory.remember(Route.Home.key, "g:${game.key}"); io.github.zahakj.tandem.Selection.current = io.github.zahakj.tandem.Selected.GameItem(game) }; settle(3000)
        save("details")
        assertEquals("one strip", 1, rule.onAllNodesWithTag("play-strip", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test @Config(qualifiers = "w640dp-h480dp-land-mdpi") fun small() {
        open(one = 640 to 480)
        show(); save("small"); assertEquals("nothing stands over the faces", 0, rule.onAllNodesWithTag("play-mark", useUnmergedTree = true).fetchSemanticsNodes().size); key(KeyEvent.KEYCODE_DPAD_DOWN); assertTrue(PlayPageUi.below); save("small-below"); press(Button.Y); save("small-options"); press(Button.Y); close()
        for (l in listOf("once", "none", "years", "brought")) {
            live(l, "bright"); show(); save("small-$l"); key(KeyEvent.KEYCODE_DPAD_DOWN)
            assertEquals(PlayPageUi.Row.Note, PlayPageUi.row); assertEquals("a second half only with something to say", l == "years" || l == "brought", PlayPageUi.below)
            save("small-$l-below"); close()
        }
    }

    @Test @Config(qualifiers = "w640dp-h480dp-land-mdpi") fun smallLarge() {
        open(one = 640 to 480, words = 1.3f)
        for (l in listOf("many", "once")) { live(l, "bright"); show(); save("small-large-$l"); key(KeyEvent.KEYCODE_DPAD_DOWN); save("small-large-$l-below"); close() }
    }

    @Test @Config(qualifiers = "w1920dp-h1080dp-land-mdpi") fun wide() {
        open(one = 1920 to 1080)
        show(); save("wide"); key(KeyEvent.KEYCODE_DPAD_DOWN); save("wide-below")
    }

    @Test @Config(qualifiers = "w640dp-h480dp-land-mdpi") fun smallArabic() { open("ar", one = 640 to 480); show(); save("small-ar"); key(KeyEvent.KEYCODE_DPAD_DOWN); save("small-ar-below") }
}
