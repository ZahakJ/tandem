package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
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

/**
 * The fullest menus of tiles without pictures ([ChoicePopup]), on a big screen and on 640x480: every name in letters of
 * one size, and no word broken inside. menus/<menu>-<screen>-<language>.png.
 * The ones of Settings are given their words here: most of their rows only show with a controller, a layout or a device a
 * test doesn't have.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class MenuTilesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir get() = File(System.getProperty("tandem.shots") ?: "build/shots", "menus").apply { mkdirs() }

    private enum class On(val w: Int, val h: Int, val density: Float) { Big(1920, 1080, 369f / 160f), Small(1280, 960, 2f) }

    @After fun reset() { ChoicePicker.close(); ScreenRoles.hasBottom = true }

    private fun settle(ms: Int) = repeat(ms / 100) { Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }

    private fun menus(): Map<String, List<Pair<String, String?>>> = mapOf(
        "journal" to listOf(R.string.apps_journal_note, R.string.journal_more_edit, R.string.apps_journal_game_note, R.string.apps_journal_rate, R.string.journal_more_only, R.string.menus_action_options, R.string.home_play_export, R.string.stats_sessions_clear_all)
            .mapIndexed { i, r -> Tx.s(r) to if (i in listOf(0, 2, 3, 4)) "Coral Quest" else null },
        "achievements" to listOf(Tx.s(R.string.achievements_days) to null, Tx.s(R.string.achievements_from) to Tx.s(R.string.achievements_from_everywhere), Tx.s(R.string.achievements_finished_games) to null, Tx.s(R.string.settings_sub_accounts) to null, Tx.s(R.string.tools_change) to null),
        "source" to listOf(Tx.s(R.string.achievements_from_everywhere) to null, "Retro\u200BAchievements" to null, "Steam" to null),
        "language" to listOf(Tx.s(R.string.common_language_system) to null) + Lang.listed.take(7).map { it.name to null },
        "place" to of(R.string.shop_place_tandem, R.string.artplace_games, R.string.widgets_volume_sd),
        "opens" to of(R.string.grid_screens_default, R.string.grid_screens_top, R.string.grid_screens_bottom),
        "zoom" to of(R.string.tune_zoom_none, R.string.tune_zoom_nudge, R.string.tune_zoom_lift, R.string.tune_zoom_pop, R.string.tune_zoom_big),
        "x" to of(R.string.look_grid_x_button_swap_grid, R.string.look_grid_x_button_swap, R.string.look_grid_x_button_search),
        "offline" to of(R.string.common_off, R.string.home_play_offline_closes, R.string.home_play_offline_plays),
        "hold" to of(R.string.controls_hold_home_switcher, R.string.controls_hold_home_recents),
    )

    private fun of(vararg names: Int) = names.map { Tx.s(it) to null }

    private fun names() = rule.onAllNodesWithTag("choice-name", useUnmergedTree = true).fetchSemanticsNodes().map { n -> ArrayList<TextLayoutResult>().also { n.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.first() }

    private fun faults(name: String, texts: List<TextLayoutResult>) = buildList {
        if (texts.map { it.layoutInput.style.fontSize }.toSet().size > 1) add("$name: letters of more than one size")
        for (t in texts) {
            val s = t.layoutInput.text.text
            for (l in 0 until t.lineCount - 1) t.getLineEnd(l).let { e -> if (e in 1 until s.length && s[e - 1] != ' ' && s[e - 1] != '\u200B' && s[e - 1] != '-' && s[e - 1].code < 0x2E80 && s[e].code < 0x2E80) add("$name: \"$s\" is broken inside a word") }
            // The width the test is given is the slot's, not the letters': only a line left out or dots say that something is missing.
            if (t.multiParagraph.didExceedMaxLines || t.isLineEllipsized(t.lineCount - 1)) add("$name: \"$s\" is cut")
        }
    }

    private fun all(tag: String, on: On, text: Float = 1f) {
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(welcomeDone = true, whatsNew = false, autoImportDone = true) }
        Lang.choose(tag)
        ScreenRoles.hasBottom = on == On.Big
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(on.density, text)) {
                TandemTheme { Box(Modifier.requiredSize((on.w / on.density).dp, (on.h / on.density).dp).background(Palette.Night)) { ChoicePickerOverlay() } }
            }
        }
        settle(600)
        val wrong = ArrayList<String>()
        for ((name, options) in menus()) {
            // The one menu with a tile more, which has a plus before its name.
            val plus = if (name == "place") Tx.s(R.string.artplace_pick) to {} else null
            val ids = options.mapIndexed { i, o -> "$i" to o.first }
            rule.runOnUiThread { ChoicePicker.open(choice(name, Glyph.Journal, Palette.Peach, null, ids, "", details = options.withIndex().mapNotNull { (i, o) -> o.second?.let { "$i" to it } }.toMap().ifEmpty { null }, extra = plus, en = name) { }) }
            settle(1500)
            val full = SettingsClarityShot.picture(rule.activity)
            val b = Bitmap.createBitmap(full, (full.width - on.w) / 2, (full.height - on.h) / 2, on.w, on.h)
            File(dir, "$name-${on.name.lowercase()}${if (text > 1f) "-large" else ""}-$tag.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            b.recycle(); full.recycle()
            val texts = names()
            assertEquals(name, options.size + (if (plus != null) 1 else 0), texts.size)
            wrong += faults(name, texts)
            rule.runOnUiThread { ChoicePicker.close() }; settle(600)
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun english() = all("en", On.Big)
    @Test fun englishSmall() = all("en", On.Small)
    @Test fun french() = all("fr", On.Big)
    @Test fun frenchSmall() = all("fr", On.Small)
    @Test fun spanishSmall() = all("es", On.Small)
    @Test fun portugueseSmall() = all("pt-BR", On.Small)
    @Test fun arabicSmall() = all("ar", On.Small)
    @Test fun japaneseSmall() = all("ja", On.Small)
    @Test fun chineseSmall() = all("zh-CN", On.Small)
    @Test fun largeText() = all("fr", On.Small, 1.3f)
}
