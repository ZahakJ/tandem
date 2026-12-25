package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.remote.FakePc
import io.github.zahakj.tandem.remote.PcConfig
import io.github.zahakj.tandem.remote.PcGames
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

/**
 * The room round everything in the Shop, its popups, its downloads and its settings, in every language, at the usual
 * text size and the largest, measured as the Settings pages are (SpacingSweep): `spacing-shop/spacing.txt`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1240dp-land-mdpi")
class ShopSpacingShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val density = 369f / 160f
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "spacing-shop").apply { mkdirs() } }
    private lateinit var pc: FakePc

    @After fun over() {
        PcGames.pauseAll(); PcGames.disconnect(); ShadowLooper.idleMainLooper()
        if (::pc.isInitialized) pc.close()
        ShopConnect.close(); ShopGet.close(); Confirm.request = null; Nav.route = Route.Home
        ShopUi.query = ""; ShopUi.system = null
        Library.romsDir.deleteRecursively()
    }

    private fun until(what: () -> Boolean) { repeat(500) { ShadowLooper.idleMainLooper(); if (what()) return; Thread.sleep(50) }; error("never came") }

    /** Sets what only a server's answer sets. */
    private fun put(name: String, v: Any?) {
        @Suppress("UNCHECKED_CAST")
        (ShopConnect::class.java.getDeclaredField("$name\$delegate").apply { isAccessible = true }.get(ShopConnect) as MutableState<Any?>).value = v
    }

    /** The pages of connecting a PC, by the name its pictures get. */
    private val guide: Map<String, () -> Unit> = mapOf(
        "kind" to { at(ShopConnect.Page.Kind) }, "program" to { at(ShopConnect.Page.Program) }, "folders" to { at(ShopConnect.Page.Folders) },
        "command" to { at(ShopConnect.Page.Command) }, "names" to { at(ShopConnect.Page.Names) },
        "find" to { at(ShopConnect.Page.Find); put("found", listOf("192.168.1.20", "192.168.1.24")) },
        "romm" to { ShopConnect.choose(PcConfig.ROMM); put("address", "192.168.1.20:8080") }, "other" to { ShopConnect.choose(PcConfig.ROMM); at(ShopConnect.Page.Other) },
        "code" to { ShopConnect.choose(PcConfig.ROMM); put("code", Triple("http://192.168.1.20:8080/pair/device", "http://192.168.1.20:8080/pair/device?user_code=ABCD2345", "ABCD2345")); at(ShopConnect.Page.Code) },
        "windows" to { HomeFirewall.os = HomeFirewall.Os.Windows; at(ShopConnect.Page.Blocked) }, "mac" to { HomeFirewall.os = HomeFirewall.Os.Mac; at(ShopConnect.Page.Blocked) }, "linux" to { HomeFirewall.os = HomeFirewall.Os.Linux; at(ShopConnect.Page.Blocked) },
        "trouble" to { put("problem", ShopConnect.Problem(io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.shop_guide_not_folder_title), io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.shop_guide_not_folder), io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.shop_guide_see_command)) {}); at(ShopConnect.Page.Trouble) },
        "asking" to { at(ShopConnect.Page.Asking) }, "done" to { at(ShopConnect.Page.Done) },
    )
    private fun at(p: ShopConnect.Page) = put("page", p)

    private fun game(title: String) = PcGames.games.values.flatten().first { it.title == title }

    @Test fun roomInTheShop() {
        dir.listFiles()?.forEach { it.delete() }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        // Titles no other shot gives a cover: a cover would stand in for the words measured and looked for here.
        val long = "The Extraordinarily Long Voyage of the Lighthouse Keepers"
        val files = listOf("snes/Slow River.sfc" to 1500, "snes/$long.sfc" to 2000, "gba/Amber Coast.gba" to 7000, "gba/Night Baker.gba" to 8000, "gba/Kite Harbour.gba" to 4000, "gb/Tiny Orchard.gb" to 60, "nes/Copper Lamp.nes" to 200)
            .associate { (n, kb) -> n to ByteArray(kb * 1024) }
        val serve = FakePc.folder(files)
        pc = FakePc { a -> serve(a).let { if (a.method == "GET") FakePc.Say(it.status, it.body, it.headers, pace = 400) else it } }
        val all = Platforms.all(ctx)
        val snes = all.first { it.id == "snes" }
        val here = File(Library.romsDir, "snes/Slow River.sfc").apply { parentFile!!.mkdirs(); writeBytes(files.getValue("snes/Slow River.sfc")) }
        val libs = listOf(PlatformLibrary(snes, listOf(Game(snes, here, "Slow River", null)), ArtIndex(listOf("snes"), true, emptyList())))
        Libraries.all = libs
        PcGames.init(ctx)

        var scale by mutableStateOf(1f)
        var what by mutableStateOf("off")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, scale), LocalLayoutDirection provides Lang.layoutDirection) {
                TandemTheme {
                    Box(Modifier.fillMaxSize().background(Palette.Night), contentAlignment = Alignment.TopStart) {
                        key(what, Lang.revision.intValue, scale) {
                            val top = Modifier.requiredSize(832.dp, 468.dp)
                            when (what) {
                                "get", "warning", in guide.keys -> Box(top) { ShopConnectOverlay(); ShopGetOverlay(); ConfirmOverlay() }
                                "settings" -> Box(top) { SettingsPage(ShopUi.SETTINGS) }
                                "downloads" -> Box(top) { ToolScreen(Route.Tool(ShopUi.DOWNLOADS)) }
                                "bottom", "bar" -> Box(Modifier.requiredSize(468.dp, 537.dp)) { CompositionLocalProvider(LocalScreenSlot provides ScreenSlot.Bottom) { BottomContent() } }
                                else -> Box(top) { ToolScreen(Route.Tool(ShopUi.ID)) }
                            }
                        }
                    }
                }
            }
        }
        val sweep = SpacingSweep(rule, density, dir)
        fun pages(names: List<String>, set: (String) -> Unit) {
            for (l in Lang.offered) for (f in listOf(1f, 1.3f)) for (n in names) {
                rule.runOnUiThread { Lang.choose(l.tag); scale = f; ShopConnect.close(); ShopGet.close(); Confirm.request = null; ShopUi.query = ""; ShopUi.system = null; set(n); what = n }
                if (n == "get") until { ShopGet.asked?.offer != null }
                Snapshot.sendApplyNotifications()
                // The page's lists are made on another thread.
                val must = when (n) { "found" -> long; "shop", "system" -> "Amber Coast"; else -> null }
                fun there() = must == null || rule.onAllNodesWithText(must, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                var i = 0
                do { rule.mainClock.advanceTimeBy(200); ShadowLooper.idleMainLooper(); rule.waitForIdle(); Thread.sleep(40) } while (++i < 6 || (!there() && i < 80))
                assertTrue("$n ${l.tag} $f is empty", there())
                sweep.sweep("$n ${l.tag} $f", draw = f == 1.3f)
            }
            File(dir, "spacing.txt").writeText(sweep.faults.joinToString("\n"))
        }
        pages(listOf("off", "settings")) { Nav.route = if (it == "settings") Route.SettingsPage(ShopUi.SETTINGS) else Route.Tool(ShopUi.ID) }
        dir.listFiles()?.filter { it.name.startsWith("settings") }?.forEach { it.renameTo(File(dir, "unset-" + it.name)) }

        PcGames.connect(PcConfig(PcConfig.FOLDER, "127.0.0.1:${pc.port}", "tandem", "x", name = "127.0.0.1", lookUp = false))
        until { !PcGames.looking && PcGames.syncedAt > 0 }
        Libraries.all = PcGames.blend(libs, all, false, listOf(Library.romsDir))
        until { PcGames.games.values.sumOf { it.size } == files.size }
        for (t in listOf("Amber Coast", "Night Baker", "Kite Harbour")) PcGames.get(PcGames.offer(game(t)))
        until { PcGames.jobs.size == 3 }
        PcGames.pause(PcGames.jobs.first { it.title == "Night Baker" })
        until { PcGames.jobs.any { PcGames.gotOf(it) > 300_000 } }
        PcGames.pauseAll()

        pages(listOf("shop", "system", "found", "none", "downloads", "settings", "get", "warning", "bottom", "bar") + guide.keys) { n ->
            Nav.route = when (n) { "settings" -> Route.SettingsPage(ShopUi.SETTINGS); "downloads" -> Route.Tool(ShopUi.DOWNLOADS); else -> Route.Tool(ShopUi.ID) }
            when (n) {
                "system" -> ShopUi.system = "gba"
                "found" -> ShopUi.query = "voyage"
                "none" -> ShopUi.query = "zzz"
                "get" -> ShopGet.ask(game(long))
                in guide.keys -> { ShopConnect.open(); guide.getValue(n)() }
                "warning" -> Confirm.ask({ io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.shop_connect_http_key_title) }, { io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.shop_connect_http_key) }, { io.github.zahakj.tandem.Tx.s(io.github.zahakj.tandem.R.string.shop_connect_anyway) }) {}
                "bottom" -> Selection.current = Selected.GameItem(game(long))
                "bar" -> Selection.current = Selected.Bar(ShopUi.ID)
            }
        }
    }
}
