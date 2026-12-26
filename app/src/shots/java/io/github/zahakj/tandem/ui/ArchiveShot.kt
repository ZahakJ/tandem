package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.ArchiveStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.ArchiveCheck
import io.github.zahakj.tandem.remote.Archiving
import io.github.zahakj.tandem.remote.FakePc
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcGames
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Archiving a game in Tandem itself ([ArchiveGame], Archiving), with [HomeLayoutsShot]'s made-up library, files of
 * nothing and a small server here as the PC: the popups, the tile while it is compared and after, and back again.
 * Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ArchiveShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** As in [ShopShot]: Compose's wait is taken up again after a test that closed a popup. */
    @get:org.junit.Rule(order = -5) val loose = object : org.junit.rules.ExternalResource() {
        override fun before() {
            val main = Class.forName("androidx.compose.ui.platform.AndroidUiDispatcher").getDeclaredField("Main\$delegate").apply { isAccessible = true }.get(null) as Lazy<*>
            val to = (main.value as kotlin.coroutines.CoroutineContext)[kotlin.coroutines.ContinuationInterceptor] as kotlinx.coroutines.CoroutineDispatcher
            for (n in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) to.javaClass.getDeclaredField(n).apply { isAccessible = true }.setBoolean(to, false)
            to.dispatch(kotlin.coroutines.EmptyCoroutineContext) {}
            ShadowLooper.idleMainLooper()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
    }

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "archive").apply { mkdirs() } }
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private var deck by mutableStateOf(false)
    private var pc: FakePc? = null
    private val name = "Drift Island"
    private val key = "gba/$name.gba"
    private val data = ByteArray(24 * 1024 * 1024) { (it * 7 % 253).toByte() }
    private val file get() = File(Library.romsDir, key)
    private var games = 0
    private val game get() = Libraries.byKey(key)!!

    @After fun over() {
        PcGames.disconnect(); ShadowLooper.idleMainLooper(); pc?.close()
        ArchiveStore.remove(ArchiveStore.data.games.map { it.key }.toSet())
        Archiving.thisDevice = { ArchiveCheck.thisDevice(it) }
        ArchiveGame.close(); ShopGet.close(); Confirm.request = null; Nav.closeOverlays(); Selection.current = Selected.Home
        Store.updateSettings { it.copy(look = Look()) }
        Library.romsDir.deleteRecursively()
    }

    private fun until(what: () -> Boolean) { repeat(600) { ShadowLooper.idleMainLooper(); if (what()) return; Thread.sleep(50) }; error("never came: ${Archiving.jobs} got ${Archiving.got}, ${Toasts.message}, asked ${pc?.asked?.size}") }
    private fun settle(ms: Long = 2500) { var t = 0L; while (t < ms) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle(); Thread.sleep(60); t += 250 } }

    private fun start(tag: String = "en", withPc: Boolean, served: ByteArray = data, pace: Long = 0) {
        HomeLayoutsShot().run { library(); loader() }
        ArchiveStore.init(ctx); Archiving.init(ctx)
        // Every game a file of its own: a scan runs in the middle of this, and leaves out what isn't there.
        val kinds = mapOf("switch" to "nsp", "snes" to "sfc", "gba" to "gba", "ps2" to "iso")
        Libraries.all = Libraries.all.orEmpty().map { l ->
            PlatformLibrary(l.platform, l.games.map { old ->
                val f = File(Library.romsDir, "${l.platform.id}/${old.title}.${kinds.getValue(l.platform.id)}")
                f.parentFile!!.mkdirs(); f.writeBytes(if (old.title == name) data else ByteArray(2048) { old.title.hashCode().toByte() })
                Game(l.platform, f, old.title, null).also { g ->
                    // The one archived first in the row.
                    Store.updateAll(mapOf(g.key to { _ -> Store.get(old.key).let { if (old.title == name) it.copy(lastPlayed = System.currentTimeMillis() - 60_000, playCount = 9, playSeconds = 41_000) else it.copy(lastPlayed = (it.lastPlayed - 7_200_000).coerceAtLeast(0)) } }))
                }
            }, l.art, l.folders)
        }
        games = Libraries.games.size
        if (withPc) {
            pc = FakePc { a -> FakePc.folder(mapOf(key to served))(a).let { if (a.method == "GET" && pace > 0) FakePc.Say(it.status, it.body, it.headers, pace = pace) else it } }
            Archiving.thisDevice = { false }
            PcGames.init(ctx)
            PcGames.connect(PcConfig(PcConfig.FOLDER, "127.0.0.1:${pc!!.port}", "", "", name = "PC", lookUp = false))
            until { !PcGames.looking && PcGames.syncedAt > 0 }
            val libs = Libraries.all.orEmpty()
            PcGames.blend(libs, libs.map { it.platform }, false, listOf(Library.romsDir))
            until { PcGames.onPc(game) != null }
        }
        Lang.choose(tag)
        Panels.switcher = false; ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key)
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true, look = Look(homeLayout = "console", wallTop = "theme")) }
        Nav.route = Route.Home
        Selection.current = Selected.GameItem(game)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f), LocalLibraryGuest provides true) {
                Themes.Driver()
                SwapStage(ScreenSlot.Top) { TandemTheme { Box(Modifier.fillMaxSize()) {
                    Main(1)
                    ToastCard()
                    if (deck) Box(Modifier.size((1240 * 160 / 369f).dp, (1080 * 160 / 369f).dp).background(Palette.Night)) { CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Bottom) { BottomContent() } }
                } } }
            }
        }
        settle(4000)
    }

    private fun picture(): Bitmap {
        val view = rule.activity.window.decorView
        // Real frames for a moment, and everything drawn anew: big steps of the clock leave tiles out of a row.
        repeat(40) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle() }
        fun again(v: android.view.View) { v.invalidate(); (v as? android.view.ViewGroup)?.let { for (i in 0 until it.childCount) again(it.getChildAt(i)) } }
        again(view); rule.waitForIdle()
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Palette.Night.copy(alpha = 1f).toArgb())
        Canvas(bmp).drawBitmap(SettingsClarityShot.picture(rule.activity), 0f, 0f, null)
        return bmp
    }
    private fun save(n: String, both: Boolean = false, wait: Long = 2500) {
        settle(wait)
        assertEquals("every other game is still there", games, Libraries.games.size)
        val top = picture()
        val out = if (!both) top else {
            deck = true; settle()
            val low = picture()
            deck = false; settle(500)
            val x = if (Lang.locale.language == "ar") low.width - 1240 else 0
            Bitmap.createBitmap(1920, 2184, Bitmap.Config.ARGB_8888).also { b ->
                b.eraseColor(android.graphics.Color.rgb(8, 8, 12))
                Canvas(b).run { drawBitmap(top, 0f, 0f, null); drawBitmap(low, android.graphics.Rect(x, 0, x + 1240, 1080), android.graphics.Rect(340, 1104, 1580, 2184), null) }
            }
        }
        File(dir, "$n.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun withAPc() {
        start(withPc = true, pace = 60)
        save("before", both = true)
        val before = Store.get(key)
        assertTrue(ArchiveGame.offered(game))
        // The way a player goes: Edit game, Reset & delete, Archive.
        GameEditor.edit(game); GameEditor.section = GameEditSection.Danger
        FocusMemory.remember(GameEditor.routeOf(game, GameEditSection.Danger) + ":section", "archive")
        save("menu")
        rule.onNodeWithText("Archive…").performClick(); until { ArchiveGame.asked?.files != null }
        assertTrue(ArchiveGame.asked!!.pc)
        assertTrue("nothing was read yet", pc!!.asked.none { it.method == "GET" })
        save("pc-popup")
        ArchiveGame.compare(ctx)
        assertNull("back on the home, where the tile shows how far it is", GameEditor.editing)
        until { Archiving.got > data.size / 3 }
        assertTrue("still here while it is compared", file.isFile)
        save("pc-comparing")
        until { Archiving.jobs.isEmpty() && game.remote != null }
        assertFalse(file.exists())
        assertNotNull(game.remote!!.archived)
        assertEquals("everything Tandem keeps of it stays", before, Store.get(key))
        settle(8000); save("archived", both = true)
        assertEquals("Archived", ShopWords.state(game)); assertEquals("Get back", ShopWords.press(game))
        ShopGet.ask(game); until { ShopGet.asked?.offer != null }
        assertEquals("to the folder it was in", file.parentFile, ShopGet.asked!!.offer!!.folder)
        save("pc-back")
        ShopGet.get(ShopGet.asked!!.offer!!)
        until { file.isFile && PcGames.jobs.none { it.open } }
        assertArrayEquals(data, file.readBytes())
        val libs = Archiving.blend(Libraries.all.orEmpty(), Libraries.all.orEmpty().map { it.platform }, false, listOf(Library.romsDir))
        assertNull("here again, nothing is archived", ArchiveStore.of(key))
        assertTrue(libs.isNotEmpty())
    }

    @Test fun aPcWithAnotherCopy() {
        start(withPc = true, served = data.copyOf().also { it[data.size / 2] = 0x55 })
        ArchiveGame.ask(ctx, game); until { ArchiveGame.asked?.files != null }
        ArchiveGame.compare(ctx)
        until { Archiving.jobs.isEmpty() && Toasts.message?.contains("different") == true }
        assertArrayEquals(data, file.readBytes()); assertNull(ArchiveStore.of(key)); assertNull(game.remote)
        save("pc-different", wait = 300)
    }

    @Test fun withoutAPc() {
        start(withPc = false)
        ArchiveGame.ask(ctx, game); until { ArchiveGame.asked?.files != null }
        assertFalse(ArchiveGame.asked!!.pc)
        ArchiveGame.own(ctx); settle(500)
        assertTrue("not without the player's word", file.isFile)
        ArchiveGame.mine = true
        save("own-popup")
        ArchiveGame.own(ctx); until { game.remote != null && !ArchiveGame.open }
        assertFalse(file.exists())
        settle(8000); save("own-archived", both = true)
        ShopGet.ask(game); until { ArchiveGame.back != null }
        settle(); ArchiveGame.getBack(game, looked = true); settle()
        save("own-back")
        file.writeBytes(data)
        ArchiveGame.getBack(game, looked = true); until { ArchiveGame.back == null }
        assertEquals("$name is back", Toasts.message)
    }

    /** The popup with a PC in every other language, and what it says while it compares: nothing cut. */
    @Test fun everyLanguageWithAPc() {
        start(withPc = true, pace = 60)
        for (tag in listOf("ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            Lang.choose(tag); settle(500)
            ArchiveGame.ask(ctx, game); until { ArchiveGame.asked?.files != null }
            assertTrue(ArchiveGame.asked!!.pc)
            save("pc-popup-$tag"); ArchiveGame.close(); settle(500)
        }
        Lang.choose("ar"); settle(500)
        ArchiveGame.ask(ctx, game); until { ArchiveGame.asked?.files != null }; ArchiveGame.compare(ctx)
        save("pc-comparing-ar", wait = 300)
        until { Archiving.jobs.isEmpty() && game.remote != null }
        save("archived-ar", both = true, wait = 300)
    }

    /** The popups in every other language: nothing cut. */
    @Test fun everyLanguage() {
        start(withPc = false)
        for (tag in listOf("ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            Lang.choose(tag); settle(500)
            ArchiveGame.ask(ctx, game); until { ArchiveGame.asked?.files != null }; save("own-popup-$tag"); ArchiveGame.close(); settle(500)
        }
        ArchiveGame.mine = true
        ArchiveGame.ask(ctx, game); until { ArchiveGame.asked?.files != null }; ArchiveGame.mine = true; ArchiveGame.own(ctx); until { game.remote != null }
        // What it said about it is gone before the pictures.
        settle(5000)
        for (tag in listOf("ar", "es", "fr", "ja", "pt-BR", "zh-CN")) {
            Lang.choose(tag); settle(500)
            ShopGet.ask(game); settle(500); ArchiveGame.getBack(game, looked = true); save("own-back-$tag"); ArchiveGame.close(); settle(500)
        }
    }
}
