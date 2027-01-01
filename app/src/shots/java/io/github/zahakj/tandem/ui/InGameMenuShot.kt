package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.InGameMenu
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MenuGame
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.MenuState
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.RetroAchievements
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeStore
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** The menu over a running game on one screen, over a made-up game, as big as the handheld shows it. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class InGameMenuShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "ingame-menu").apply { mkdirs() } }

    private class Screen(val w: Int, val h: Int, val density: Float, val font: Float = 1f)

    private val four = Screen(640, 480, 1.125f)
    private val wide = Screen(854, 480, 1.125f)
    private val full = Screen(1920, 1080, 369f / 160f)

    private fun settle(ms: Int) = repeat(ms / 100) {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(8)
    }

    private val away = ArrayList<() -> Unit>()
    @After fun tidy() { away.forEach { it() }; WallClock.now = { System.currentTimeMillis() }; Libraries.all = null }

    /** A made-up song is on, over a game whose sound can be set. */
    private fun song(ctx: android.content.Context) {
        val album = io.github.zahakj.tandem.music.Album; val mix = io.github.zahakj.tandem.music.GameMix; val lib = io.github.zahakj.tandem.music.MusicLib
        val deck = album.deckOf; val unheard = album.unheardOf; val could = mix.possible; val ask = mix.ask; val at = mix.isAt
        away += { mix.over(); mix.possible = could; mix.ask = ask; mix.isAt = at; album.stop(); album.deckOf = deck; album.unheardOf = unheard; lib.show(io.github.zahakj.tandem.music.Shelf.EMPTY); Lang.choose("en") }
        rule.runOnUiThread {
            ctx.getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 7, 0)
            Music.init(ctx)
            album.deckOf = { _, _ -> MusicPieceShot.Still() }; album.unheardOf = { false }
            mix.possible = { true }; mix.ask = { _, _, _ -> }; mix.isAt = { 1f }
            val title = "The Longest Pier in the World, and the Even Longer Walk Back"
            lib.show(io.github.zahakj.tandem.music.Shelf(listOf(io.github.zahakj.tandem.music.Tune(ctx.cacheDir.path, "1.mp3", 1, 1, io.github.zahakj.tandem.music.Tags(title, "Mira Holt", "Harbor Lights", "Mira Holt", 1, 1, 2020, 200_000L)))))
            val from = io.github.zahakj.tandem.music.From.Album(lib.shelf.records.first().key)
            album.play(ctx, from, io.github.zahakj.tandem.music.From.pieces(from, lib.shelf, emptyList()), 0, 74_000, shuffle = false)
            mix.play(ctx, io.github.zahakj.tandem.music.GameMix.Beside("stand:in", "org.example.game")); mix.level(0.4f)
        }
    }

    /** A made-up set, kept as it is after a look: twelve of forty earned. */
    private fun set(ctx: android.content.Context, key: String) {
        HomeStore.updateRa { it.copy(user = "someone", key = "made-up", enabled = true, matches = mapOf(key to 77)) }
        val said = listOf("Dry Feet" to "Cross the first pond without touching the water", "Light Bag" to "Reach the lighthouse with an empty bag", "Early Bird" to "Ring the harbor bell before sunrise", "All Aboard" to "Find every ferry ticket on the north shore")
        val each = (1..40).joinToString(",") { n ->
            val (t, d) = said[n % said.size]
            """"$n":{"ID":$n,"Title":"$t $n","Description":"$d","Points":${5 * (1 + n % 3)},"BadgeName":"0","DisplayOrder":$n,"NumAwarded":${900 - n * 20},"NumAwardedHardcore":10${if (n % 10 < 3) ",\"DateEarned\":\"2026-05-01 10:00:00\"" else ""}}"""
        }
        File(ctx.filesDir, "ra").apply { mkdirs() }.resolve("progress-77.json").writeText("""{"ID":77,"Title":"Coral Quest","NumAchievements":40,"NumDistinctPlayers":1000,"Achievements":{$each}}""")
        RetroAchievements.init(ctx)
    }

    private fun show(name: String, s: Screen, lang: String = "en", page: MenuState.Page = MenuState.Page.Items, at: MenuItem = MenuItem.Resume, row: Int = 0, shell: Boolean = true, art: List<Int>? = null, words: Boolean = false, charging: Boolean = false, armed: Boolean = false, strip: Boolean = false, mark: String? = null, music: Boolean = false, only: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        Lang.choose(lang)
        val p = Platforms.all(ctx).first { it.id == "snes" }
        val g = Game(p, File("/sdcard/ROMs/snes/Coral Quest.sfc"), "Coral Quest: The Long Way Home", null)
        Libraries.all = listOf(PlatformLibrary(p, listOf(g), ArtIndex(listOf("snes"), false, emptyList(), File("/sdcard/ROMs"))))
        set(ctx, g.key)
        if (music) song(ctx)
        if (only) rule.runOnUiThread { io.github.zahakj.tandem.music.GameMix.only(true) }
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(hintStyle = if (words) "words" else "icons")) }
        io.github.zahakj.tandem.data.Store.update(g.key) { it.copy(playSeconds = 50_040, hero = art?.let { a -> art(ctx, name, a) }) }
        org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.os.BatteryManager::class.java)).setIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY, 82)
        ctx.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra(android.os.BatteryManager.EXTRA_STATUS, if (charging) android.os.BatteryManager.BATTERY_STATUS_CHARGING else android.os.BatteryManager.BATTERY_STATUS_DISCHARGING))
        // As a second look at the same game: its colours are known, so the first frame has them.
        SheetArt.look(g.key)
        WallClock.now = { SampleTime.date.time }
        io.github.zahakj.tandem.data.OwnStore.mark(g.key, mark?.let { io.github.zahakj.tandem.data.OwnMark(it) })
        val state = MenuState(InGameMenu.items(shell, shell, shell, progress = mark != null, close = shell, music = music), rtlNow).apply { put(at); if (page == MenuState.Page.Music) openMusic(game = true) else if (page != MenuState.Page.Marks) open(page) }
        val game = MenuGame(g.key, g.title, "snes", SampleTime.date.time - 42 * 60_000L)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(s.density, s.font)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                    Box(Modifier.size((s.w / s.density).dp, (s.h / s.density).dp).clipToBounds()) {
                        MadeUpGame()
                        TandemTheme(bare = true) {
                            Box(Modifier.align(if (state.rtl) Alignment.TopEnd else Alignment.TopStart).fillMaxSize()) { InGameMenuSheet(state, game, true, {}, {}) { inGameMenuWidth(it, (s.w / s.density).dp, s.font) } }
                        }
                    }
                }
            }
        }
        settle(1500)
        if (page == MenuState.Page.Marks) { rule.runOnUiThread { state.openMarks(io.github.zahakj.tandem.data.OwnStore.data.marks[g.key], io.github.zahakj.tandem.data.GameMarks.choices(g.key)) }; settle(600) }
        repeat(row) { rule.runOnUiThread { state.move(io.github.zahakj.tandem.monitor.Pad.Down) }; settle(300) }
        settle(600)
        if (armed) { rule.runOnUiThread { state.closeAsk.press("x") }; settle(300) }
        val seen = if (page == MenuState.Page.Items) rule.onAllNodesWithText(Tx.s(R.string.home_running_hint_resume))
        else rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(Tx.s(R.string.common_back)))
        assertTrue("$name shows the menu", seen.fetchSemanticsNodes().isNotEmpty())
        if (strip) { strip(name, s, state); return }
        val whole = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { Bitmap.createBitmap(whole, 0, 0, s.w, s.h).compress(Bitmap.CompressFormat.PNG, 100, it) }
        whole.recycle()
    }

    private fun strip(name: String, s: Screen, state: MenuState) {
        val seen = ArrayList<Bitmap>()
        fun look() { val b = SettingsClarityShot.picture(rule.activity); seen += Bitmap.createScaledBitmap(Bitmap.createBitmap(b, 0, 0, s.w, s.h), s.w / 3, s.h / 3, true); b.recycle() }
        for (p in listOf(MenuState.Page.Achievements, MenuState.Page.Items)) {
            rule.runOnUiThread { state.open(p) }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            repeat(6) { rule.mainClock.advanceTimeBy(32); rule.waitForIdle(); look() }
            settle(600)
        }
        val all = Bitmap.createBitmap(s.w / 3 * 3, s.h / 3 * 4, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(all)
        seen.forEachIndexed { n, b -> c.drawBitmap(b, (n % 3 * (s.w / 3)).toFloat(), (n / 3 * (s.h / 3)).toFloat(), null) }
        File(dir, "$name.png").outputStream().use { all.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A made-up picture in three [colours]: sky, hills and a sun. */
    private fun art(ctx: android.content.Context, name: String, colours: List<Int>): String {
        val b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        c.drawColor(colours[0])
        p.color = colours[2]; c.drawCircle(900f, 220f, 130f, p)
        p.color = colours[1]; for (n in 0..4) c.drawCircle(n * 330f, 760f, 260f + n % 2 * 70f, p)
        return File(ctx.filesDir, "art-$name.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }.path
    }

    /** A bright made-up game, the hardest ground for a card over it. */
    @androidx.compose.runtime.Composable
    private fun MadeUpGame() = Canvas(Modifier.fillMaxSize()) {
        val u = size.height / 100f
        drawRect(Brush.verticalGradient(listOf(Color(0xFF7FC7F2), Color(0xFFD8F1FF))))
        drawCircle(Color(0xFFFFE9A0), 9 * u, Offset(size.width * 0.8f, 20 * u))
        for (n in 0..5) drawCircle(Color(0xFF6CB47A), (22 + n % 3 * 6) * u, Offset(size.width * n / 5f, 82 * u))
        drawRect(Color(0xFF4E8F5C), Offset(0f, 78 * u), Size(size.width, 22 * u))
        for (n in 0..3) drawRoundRect(Color(0xFFC98B4E), Offset(size.width * (0.12f + n * 0.2f), (56 - n % 2 * 10) * u), Size(16 * u, 6 * u), androidx.compose.ui.geometry.CornerRadius(u))
        drawRoundRect(Color(0xFFE8604C), Offset(size.width * 0.36f, 34 * u), Size(7 * u, 12 * u), androidx.compose.ui.geometry.CornerRadius(3 * u))
    }

    @Test fun four() = show("640x480", four)
    @Test fun wide() = show("854x480", wide, at = MenuItem.Clip)
    @Test fun full() = show("16x9", full, at = MenuItem.Achievements)
    @Test fun arabic() = show("640x480-ar", four, "ar")
    @Test fun arabicFull() = show("16x9-ar", full, "ar", at = MenuItem.Home)
    @Test fun large() = show("640x480-fr-large", Screen(640, 480, 1.125f, 1.3f), "fr", at = MenuItem.Screenshot)
    @Test fun spanishLarge() = show("640x480-pt-large", Screen(640, 480, 1.125f, 1.3f), "pt-BR", at = MenuItem.Clip)
    @Test fun list() = show("640x480-list", four, page = MenuState.Page.Achievements, row = 6)
    @Test fun listArabic() = show("16x9-list-ar", full, "ar", page = MenuState.Page.Achievements, row = 2)
    // The colours come from the game's picture: a very pale one, a very red one and one without any.
    @Test fun pale() = show("16x9-art-pale", full, at = MenuItem.Screenshot, art = listOf(0xFFFDFBF4.toInt(), 0xFFF0EBDD.toInt(), 0xFFFFFFFF.toInt()))
    @Test fun red() = show("16x9-art-red", full, at = MenuItem.Screenshot, art = listOf(0xFFE00010.toInt(), 0xFF7A0008.toInt(), 0xFFFF5040.toInt()))
    @Test fun grey() = show("16x9-art-grey", full, at = MenuItem.Screenshot, art = listOf(0xFF8A8A8A.toInt(), 0xFF4C4C4C.toInt(), 0xFFC8C8C8.toInt()))
    @Test fun paleSmall() = show("640x480-art-pale", four, "ar", at = MenuItem.Close, art = listOf(0xFFFDFBF4.toInt(), 0xFFF0EBDD.toInt(), 0xFFFFFFFF.toInt()))
    @Test fun redList() = show("640x480-list-red", four, page = MenuState.Page.Achievements, row = 29, art = listOf(0xFFE00010.toInt(), 0xFF7A0008.toInt(), 0xFFFF5040.toInt()))
    @Test fun redSmall() = show("640x480-art-red", four, art = listOf(0xFFE00010.toInt(), 0xFF7A0008.toInt(), 0xFFFF5040.toInt()))
    @Test fun words() = show("640x480-words", four, words = true)
    @Test fun armedFrench() = show("640x480-fr-large-armed", Screen(640, 480, 1.125f, 1.3f), "fr", at = MenuItem.Close, armed = true)
    @Test fun armedArabic() = show("640x480-ar-large-armed", Screen(640, 480, 1.125f, 1.3f), "ar", at = MenuItem.Close, armed = true)
    @Test fun listArabicLarge() = show("640x480-list-ar-large", Screen(640, 480, 1.125f, 1.3f), "ar", page = MenuState.Page.Achievements, row = 3)
    // How far the player says they are: eight rows on the smallest screen, what is offered, and long words of their own.
    @Test fun marked() = show("640x480-marked", four, at = MenuItem.Progress, mark = "Chapter 5")
    @Test fun markedArabicLarge() = show("640x480-marked-ar-large", Screen(640, 480, 1.125f, 1.3f), "ar", at = MenuItem.Progress, mark = "الفصل 5")
    @Test fun markedLong() = show("640x480-marked-fr-long", Screen(640, 480, 1.125f, 1.3f), "fr", at = MenuItem.Resume, mark = "Juste avant la tour de verre du nord")
    @Test fun marks() = show("640x480-marks", four, page = MenuState.Page.Marks, at = MenuItem.Progress, mark = "Chapter 5")
    @Test fun marksArabic() = show("16x9-marks-ar", full, "ar", page = MenuState.Page.Marks, at = MenuItem.Progress, mark = "الفصل 5")
    @Test fun marksOwnWords() = show("640x480-marks-words", four, page = MenuState.Page.Marks, at = MenuItem.Progress, mark = "Just before the glass tower in the north")
    /** To the achievements and back, frame by frame, side by side. */
    @Test fun pages() = show("16x9-pages", full, at = MenuItem.Achievements, strip = true)
    @Test fun pagesArabic() = show("16x9-pages-ar", full, "ar", at = MenuItem.Achievements, strip = true)
    @Test fun charging() = show("16x9-charging", full, charging = true)
    @Test fun chargingArabic() = show("16x9-charging-ar", full, "ar", charging = true)
    // The music's own rows, with the game's level; and all nine rows the menu can have on the smallest screen.
    @Test fun music() = show("640x480-music", four, page = MenuState.Page.Music, row = 5, music = true)
    @Test fun musicFrenchLarge() = show("640x480-music-fr-large", Screen(640, 480, 1.125f, 1.3f), "fr", page = MenuState.Page.Music, row = 4, music = true)
    @Test fun musicFrenchOnly() = show("640x480-music-fr-only", Screen(640, 480, 1.125f, 1.3f), "fr", page = MenuState.Page.Music, row = 1, music = true, only = true)
    @Test fun musicPortugueseLarge() = show("640x480-music-pt-large", Screen(640, 480, 1.125f, 1.3f), "pt-BR", page = MenuState.Page.Music, row = 5, music = true)
    @Test fun musicArabicLarge() = show("640x480-music-ar-large", Screen(640, 480, 1.125f, 1.3f), "ar", page = MenuState.Page.Music, row = 5, music = true)
    @Test fun musicSquarer() = show("960x720-music", Screen(960, 720, 1.5f), page = MenuState.Page.Music, row = 4, music = true)
    @Test fun nine() = show("640x480-nine", four, at = MenuItem.Music, mark = "Chapter 5", music = true)
    @Test fun nineLarge() = show("640x480-nine-ar-large", Screen(640, 480, 1.125f, 1.3f), "ar", at = MenuItem.Close, mark = "الفصل 5", music = true)
    @Test fun fewest() = show("640x480-fewest", four, shell = false)
}
