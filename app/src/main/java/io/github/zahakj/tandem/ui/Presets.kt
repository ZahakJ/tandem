package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.HomeSettings
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.WidgetConfig
import io.github.zahakj.tandem.data.WidgetStore

/**
 * Quick looks: a whole setup in one press, for people who'd rather not tune twenty rows. Each one changes a handful
 * of related settings together, says exactly what it changes, and can be undone with a second press (the card
 * says so) until another one is picked. Themes are left alone, except that "Icon grid look" puts on an installed
 * Cocoon theme pack when a built-in theme is in use.
 */
class LookPreset(
    val id: String,
    @StringRes private val titleRes: Int,
    val color: Color,
    val icon: Glyph,
    /** Which home layout the preview card draws; empty for the one in use. */
    val layout: String,
    @StringRes private val blurbRes: Int,
    private val changeRes: List<Int>,
    /** True when the current settings already look like this preset. */
    val matches: (Look, Settings) -> Boolean,
    val apply: (Context) -> Unit,
) {
    val title: String get() = Tx.s(titleRes)
    val blurb: String get() = Tx.s(blurbRes)

    /** What it changes, a line each. */
    val changes: List<String> get() = changeRes.filter { it !in if (ScreenRoles.oneScreen) otherScreen else onlyScreen }.map { Tx.s(it) } + listOfNotNull(if (id == Pocket.ID) Pocket.moves() else null)

    private companion object {
        /** The lines about the other screen, left out where there is none. */
        val otherScreen = setOf(
            R.string.look_preset_cozy_3, R.string.look_preset_cozy_5, R.string.look_preset_grid_2, R.string.look_preset_grid_3,
            R.string.look_preset_orbit_4, R.string.look_preset_orbit_5, R.string.look_preset_pocket_4,
        )
        /** And the ones only for a single screen. */
        val onlyScreen = setOf(R.string.look_preset_pocket_5)
    }
}

object Presets {
    private class Snapshot(val settings: Settings, val home: HomeSettings, val widgets: WidgetConfig, val grid: io.github.zahakj.tandem.data.IconGridConfig, val extras: io.github.zahakj.tandem.data.ExtrasSettings, /** What the home had highlighted. */ val at: String?)

    /** The preset applied last, while it can still be undone. */
    var undoable by mutableStateOf<String?>(null)
        private set
    private var before: Snapshot? = null

    val all: List<LookPreset> get() = listOf(Cozy, Cocoon, PocketLook, OrbitLook, Minimal)

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** A on a preset: applies it, or undoes it if it was the last one applied. */
    fun press(ctx: Context, p: LookPreset) {
        if (undoes(p.id)) { undo(ctx); return }
        // Undo always goes back to how things were before the first of a run of presets.
        if (undoable == null) before = Snapshot(Store.allSettings, HomeStore.settings, WidgetStore.config, io.github.zahakj.tandem.data.IconGridStore.config, io.github.zahakj.tandem.data.ExtrasStore.settings, FocusMemory.get(Route.Home.key))
        io.github.zahakj.tandem.data.Backups.auto(ctx, "Quick look") // tx-ok: the reason is saved with the backup
        wear(ctx, p)
        remember(p.id)
        refresh(ctx)
        Sounds.confirm()
        Toasts.show(Tx.s(R.string.look_setup_on, p.title))
    }

    fun undo(ctx: Context) {
        val b = before ?: return
        Store.updateSettings { b.settings }
        HomeStore.updateSettings { b.home }
        WidgetStore.update { b.widgets }
        io.github.zahakj.tandem.data.IconGridStore.update { b.grid }
        io.github.zahakj.tandem.data.ExtrasStore.update { b.extras }
        b.at?.let { FocusMemory.remember(Route.Home.key, it); Nav.focusTick++ }
        undoable = null
        before = null
        refresh(ctx)
        Toasts.show(Tx.s(R.string.look_preset_undone))
    }

    /** Whether A on the preset [id] takes it off again: only while it is the one put on last and not forgotten since. */
    internal fun undoes(id: String): Boolean = undoable == id

    /** The preset [id] is the one put on last. */
    internal fun remember(id: String) { undoable = id }

    /** Forgets the undo (a setup was put on since, Setups.kt): A on the preset then puts it on again. */
    fun forgetUndo() { undoable = null; before = null }

    /** Applies [p] without the undo toast (the first-run welcome). */
    fun applyQuietly(ctx: Context, p: LookPreset) { wear(ctx, p); refresh(ctx) }

    /** One setup's things never stay behind under another. */
    private fun wear(ctx: Context, p: LookPreset) {
        if (p.id != Pocket.ID) Pocket.off()
        p.apply(ctx)
    }

    private fun refresh(ctx: Context) {
        (ctx as? MainActivity)?.applyScreenRoles()
        Music.refresh()
    }

    private fun look(change: (Look) -> Look) = Store.updateSettings { it.copy(look = change(it.look)) }

    /**
     * The theme [p] puts on over [now] when it brings one, for its card: the icon grid's starter comes with the newest
     * Cocoon pack while a built-in theme is on (and no Cocoon backup decides instead). Null: the theme stays.
     */
    fun themeOf(p: LookPreset, now: Look): ThemeSpec? {
        if (p.id != "cocoon" || ThemePacks.byId(now.theme) != null || CocoonSetup.newestBackup() != null) return null
        val pack = ThemePacks.newestCocoonPack() ?: return null
        return Themes.resolve(themeWorn(now, pack.id))
    }

    private val Cozy = LookPreset(
        "cozy", R.string.look_preset_cozy, Palette.Butter, Glyph.Home, "shelves", R.string.look_preset_cozy_blurb,
        listOf(
            R.string.look_preset_cozy_1, R.string.look_preset_cozy_2, R.string.look_preset_cozy_3, R.string.look_preset_cozy_4,
            R.string.look_preset_cozy_5,
        ),
        matches = { l, s -> l.homeLayout == "shelves" && !l.swapScreens && s.bottomMode == "details" },
    ) {
        look {
            it.copy(
                homeLayout = "shelves", gameViews = mapOf("shelves" to "grid"), folderPopup = false, fullscreenFolders = false, swapScreens = false,
                dockStyle = "bar", nowPlaying = true, homeSections = Look().homeSections, homeRows = emptyList(),
            )
        }
        Store.updateSettings { it.copy(bottomMode = "details") }
        HomeStore.updateSettings { it.copy(showDock = true) }
    }

    private val Cocoon = LookPreset(
        // The id stays "cocoon" so saved settings and search keep finding it.
        "cocoon", R.string.look_preset_grid, Palette.Sky, Glyph.Grid, "grid", R.string.look_preset_grid_blurb,
        listOf(
            R.string.look_preset_grid_1, R.string.look_preset_grid_2, R.string.look_preset_grid_3, R.string.look_preset_grid_4,
            R.string.look_preset_grid_5, R.string.look_preset_grid_6, R.string.look_preset_grid_7,
        ),
        matches = { l, _ -> l.homeLayout == "grid" && l.gridDetails == "spotlight" },
    ) { ctx ->
        look {
            it.copy(
                homeLayout = "grid", gridScroll = "horizontal", gridAcross = 7, gridHeroSplit = 0f, gridLabels = false,
                gridDetails = "spotlight", gridFolders = "popup", xButton = "swap-grid", iconPack = "auto", dockStyle = "bar",
            )
        }
        // With a Cocoon backup, the backup's setup comes over whole (CocoonSetup.kt): layout, dock, theme.
        if (CocoonSetup.newestBackup() != null) { CocoonSetup.run(ctx); return@LookPreset }
        HomeStore.updateSettings { it.copy(showDock = true) }
        // An installed Cocoon pack comes in whole when a built-in theme is on: the most recently installed one.
        if (ThemePacks.byId(Store.settings.look.theme) == null) {
            val pack = ThemePacks.newestCocoonPack()
            if (pack != null) applyTheme(pack.id)
        }
    }

    private val PocketLook = LookPreset(
        // Its sketch is its own (Pocket.kt): "grid" would show the grid as it is now.
        Pocket.ID, R.string.look_preset_pocket, Palette.Mint, Glyph.Grid, Pocket.ID, R.string.look_preset_pocket_blurb,
        listOf(
            R.string.look_preset_pocket_1, R.string.look_preset_pocket_2, R.string.look_preset_pocket_3, R.string.look_preset_pocket_4,
            R.string.look_preset_pocket_5, R.string.look_preset_pocket_6,
        ),
        matches = { l, _ -> Pocket.worn(l) },
    ) {
        Pocket.put(it)
    }

    private val OrbitLook = LookPreset(
        "orbit", R.string.look_preset_orbit, Palette.Lavender, Glyph.Sparkle, "orbit", R.string.look_preset_orbit_blurb,
        listOf(
            R.string.look_preset_orbit_1, R.string.look_preset_orbit_2, R.string.look_preset_orbit_3, R.string.look_preset_orbit_4,
            R.string.look_preset_orbit_5,
        ),
        matches = { l, _ -> l.homeLayout == "orbit" },
    ) {
        look {
            it.copy(
                homeLayout = "orbit", orbitGroups = "all", orbitContinue = true, gameViews = emptyMap(), folderPopup = false,
                fullscreenFolders = false, xButton = if (it.xButton == "search") "swap-grid" else it.xButton,
            )
        }
        Store.updateSettings { it.copy(bottomMode = "details") }
        HomeStore.updateSettings { it.copy(showDock = true) }
    }

    private val Minimal = LookPreset(
        "minimal", R.string.look_preset_minimal, Palette.Lavender, Glyph.Sort, "list", R.string.look_preset_minimal_blurb,
        listOf(
            R.string.look_preset_minimal_1, R.string.look_preset_minimal_2, R.string.look_preset_minimal_3, R.string.look_preset_minimal_4,
            R.string.look_preset_minimal_5,
        ),
        matches = { l, _ -> l.homeLayout == "list" && l.motion == AnimationStyle.Minimal.id },
    ) {
        look {
            it.copy(
                homeLayout = "list", gameViews = emptyMap(), motion = AnimationStyle.Minimal.id, highlight = HighlightStyle.Outline.id,
                music = false, splash = false, dockStyle = "minimal", dockAutoHide = true,
            )
        }
        WidgetStore.update { it.copy(homeEnabled = false) }
    }
}
