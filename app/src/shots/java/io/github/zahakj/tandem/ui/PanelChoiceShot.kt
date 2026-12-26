package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.monitor.DeviceKind
import io.github.zahakj.tandem.monitor.Maker
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorSettings
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Settings › Playing › Monitor panel (MonitorSettingsRows.kt) on a Thor, a Retroid with a panel of its own and a
 * handheld without one, its choices open as cards, the popup that waits for a button and the welcome's step, in
 * English and Arabic, at two screens' sizes and one's. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class PanelChoiceShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "panel").apply { mkdirs() }

    /** A screen: its pixels and density. The Thor's top one, a Pocket Duo's, and a small 4:3 handheld with only one. */
    private enum class On(val w: Int, val h: Int, val dpi: Int) { Thor(1920, 1080, 369), Duo(1920, 1080, 400), One(1280, 960, 360) }

    @After fun reset() {
        MonitorKeyPick.kind = null
        MonitorKeyPick.access = null
        MonitorKeyPick.maker = null
        MonitorKeyPick.close()
        MonitorLink.settings = MonitorSettings()
        ChoicePicker.close()
        ScreenRoles.hasBottom = true
        Store.updateSettings { it.copy(welcomeDone = true) }
        Welcome.step = 0
    }

    private fun shoot(name: String, tag: String, on: On, s: MonitorSettings, kind: DeviceKind = DeviceKind.Retroid, access: Boolean = true, open: () -> Unit = {}) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true) }
        Lang.choose(tag)
        ScreenRoles.hasBottom = on != On.One
        MonitorKeyPick.kind = kind
        MonitorKeyPick.access = access
        MonitorKeyPick.maker = when (kind) { DeviceKind.Thor -> Maker.Ayn; DeviceKind.Retroid -> Maker.Retroid; DeviceKind.Other -> null }
        MonitorLink.settings = s
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(on.dpi / 160f, 1f)) {
                TandemTheme {
                    Box(Modifier.requiredSize((on.w * 160f / on.dpi).dp, (on.h * 160f / on.dpi).dp).background(Palette.Night)) {
                        if (Store.settings.welcomeDone) Box(Modifier.fillMaxSize().padding(top = TopBarHeight)) { SettingsPage("controls/middle") }
                        ChoicePickerOverlay()
                        WelcomeOverlay()
                        MonitorKeyPickOverlay()
                    }
                }
            }
        }
        rule.runOnUiThread { PictureStage.show(rule.activity, "start", tag) }
        // The stage opens its page (the Start panel) a moment later: away with it.
        settle(1600)
        StartMenu.close(); Nav.goNow(Route.Home)
        rule.runOnUiThread(open)
        settle(4000)
        val full = SettingsClarityShot.picture(rule.activity)
        val bmp = Bitmap.createBitmap(full, (full.width - on.w) / 2, (full.height - on.h) / 2, on.w, on.h)
        File(dir, "$name-${on.name.lowercase()}-$tag.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settle(ms: Int) = repeat(ms / 100) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(5) }

    private val picked = MonitorSettings(shortcut = "key", shortcutKey = 109)
    private val both = MonitorSettings(ownButton = true, shortcut = "device", middle = "split")
    private val own = MonitorSettings(ownButton = true, shortcut = "device")
    private fun cards(row: String): () -> Unit = { PictureStage.row("controls/middle", "Middle button & Monitor/$row")!!.let(ChoicePicker::open) }
    private val welcome: () -> Unit = { Store.updateSettings { it.copy(welcomeDone = false) }; Welcome.step = 4 }

    @Test fun thorEn() = shoot("page", "en", On.Thor, MonitorSettings(), DeviceKind.Thor)
    @Test fun thorAr() = shoot("page", "ar", On.Thor, MonitorSettings(), DeviceKind.Thor)
    @Test fun thorCards() = shoot("cards", "en", On.Thor, MonitorSettings(), DeviceKind.Thor, open = cards("Monitor panel"))
    @Test fun thorCardsAr() = shoot("cards", "ar", On.Thor, MonitorSettings(), DeviceKind.Thor, open = cards("Monitor panel"))
    @Test fun duoFirst() = shoot("first", "en", On.Duo, MonitorSettings())
    @Test fun duoBothEn() = shoot("both", "en", On.Duo, both)
    @Test fun duoBothAr() = shoot("both", "ar", On.Duo, both)
    @Test fun duoOwnEn() = shoot("own", "en", On.Duo, own)
    @Test fun duoOwnFr() = shoot("own", "fr", On.Duo, own)
    @Test fun duoCardsEn() = shoot("cards", "en", On.Duo, own, open = cards("Monitor panel"))
    @Test fun duoCardsAr() = shoot("cards", "ar", On.Duo, own, open = cards("Monitor panel"))
    @Test fun duoScreens() = shoot("screens", "en", On.Duo, own, open = cards("Monitor screen"))
    @Test fun duoNoAccess() = shoot("access", "en", On.Duo, picked, access = false)
    @Test fun duoPickEn() = shoot("pick", "en", On.Duo, both, open = { MonitorKeyPick.open { } })
    @Test fun duoPickAr() = shoot("pick", "ar", On.Duo, both, open = { MonitorKeyPick.open { } })
    @Test fun duoWelcomeEn() = shoot("welcome", "en", On.Duo, MonitorSettings(), open = welcome)
    @Test fun duoWelcomeAr() = shoot("welcome", "ar", On.Duo, MonitorSettings(), open = welcome)
    @Test fun oneWelcome() = shoot("welcome", "ja", On.One, MonitorSettings(), open = welcome)
    @Test fun onePage() = shoot("page", "en", On.One, MonitorSettings(shortcut = "key", shortcutKey = 109), DeviceKind.Other)
    @Test fun oneBothPt() = shoot("both", "pt-BR", On.One, both)
}
