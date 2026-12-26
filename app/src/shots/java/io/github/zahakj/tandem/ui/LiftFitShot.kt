package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The card beside a lifted tile with every row a game can have, on the top screen: no row is cut by the hint under
 * them, and the emulator's name is whole however long. Pictures: <shots>/lift/. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-mdpi")
class LiftFitShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots", "lift").apply { mkdirs() } }

    private fun card(name: String, lang: String, emulator: String, more: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        Lang.choose(lang)
        Store.updateSettings { it.copy(reduceMotion = false) }
        val g = Game(Platforms.all(ctx).first { it.id == "snes" }, File("/roms/snes/Star Drift.sfc"), "Star Drift", null)
        ActionMenu.group = null; ActionMenu.choosing = null; ActionMenu.origin = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 320f, 1f)) {
                Themes.Driver()
                TandemTheme {
                    Box(Modifier.fillMaxSize().background(Palette.Night)) {
                        ActionMenuHost(true, {}) {
                            fun row(id: String, label: Int, glyph: Glyph, value: String? = null) = MenuAction(id, Tx.s(label), glyph, Palette.Sky, value = value) {}
                            MenuSpec(
                                "lift", g.title, g.platform.name, Palette.Mint,
                                listOfNotNull(
                                    row("open", R.string.grid_menu_play, Glyph.Play), row("fav", R.string.menus_game_favorite, Glyph.Heart),
                                    row("close", R.string.grid_menu_resume, Glyph.Play).takeIf { more },
                                    StatusUi.group(g) {}, RatingUi.action(g, back = {}) {},
                                    row("up", R.string.menus_game_upnext_add, Glyph.Plus),
                                    quickEmulator(emulator), row("edit", R.string.grid_lift_edit, Glyph.Pencil),
                                ),
                                compact = true, footer = Tx.s(R.string.grid_lift_hold_move),
                            ) { PlainGameArt(g) }
                        }
                    }
                }
            }
        }
        repeat(30) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
        val b = SettingsClarityShot.picture(rule.activity)
        File(dir, "$name-$lang.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
    }

    private fun quickEmulator(name: String) =
        MenuAction("emu", Tx.s(R.string.menus_game_emulator), Glyph.Gamepad, Palette.Sky, sub = name) {}

    @Test fun long() = card("long", "en", "RetroArch (Snes9x – Current)")
    @Test fun longArabic() = card("long", "ar", "RetroArch (Snes9x – Current)")
    @Test fun short() = card("short", "en", "Peanuts Native")
    @Test fun nine() = card("nine", "en", "Peanuts Native", more = true)
}
