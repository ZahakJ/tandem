package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx

/*
 * The first Settings screen: eight boxy tiles, three to a row, the seven pages and then Search, two columns wide (X
 * works anywhere in Settings too). The tiles are one set in the theme's accent (SettingsTiles.kt), each with a tiny live
 * sketch of what is set inside. The side panel, as tall as the grid, shows what's inside the highlighted page with
 * the values of its main settings, so a glance often answers the question without opening anything (the bottom
 * screen shows the page's summary too; with one screen the panel is the only place).
 */

private const val SEARCH_KEY = "search"
/** The wide tile that opens the Studio (Studio.kt). */
const val STUDIO_KEY = "studio"

@Composable
fun SettingsScreen() {
    // The six pages; their subpages open from rows on them. Pages and search reuse this catalog (SharedCatalog).
    CatalogSource()
    val all = SharedCatalog.latest ?: settingsCatalog()
    val cats = all.filter { it.parent == null }
    val routeKey = Route.Settings.key
    val keys = listOf(STUDIO_KEY, SEARCH_KEY) + cats.map { "cat:${it.id}" }
    // The first visit opens on Make it yours.
    remember { if (FocusMemory.get(routeKey) == null) FocusMemory.remember(routeKey, STUDIO_KEY) }
    val target = rememberFocusTarget(routeKey, keys)
    var focused by remember { mutableStateOf(FocusMemory.get(routeKey) ?: STUDIO_KEY) }
    val accent = Palette.Accent
    fun onFocus(key: String, title: String, value: String, detail: String, action: String) {
        FocusMemory.remember(routeKey, key)
        focused = key
        Selection.current = Selected.Setting(title, value, detail, accent, action)
    }
    // Eight tiles in three rows: Make it yours, two columns wide, with Search beside it; then the six pages, three
    // to a row.
    val rows = listOf(listOf(STUDIO_KEY, SEARCH_KEY)) + cats.map { it.id }.chunked(3)
    val shape = RoundedCornerShape(Themes.live.corner.coerceIn(8f, 26f).dp + 4.dp)
    val narrow = oneNarrow
    val gap = if (narrow) 10.dp else 14.dp
    Row(settingsPane) {
        // The grid and the panel share their top and bottom edges. Every tile is one column wide and one row tall
        // (Make it yours two columns and the gap between), so the edges line up down and across with equal gutters.
        BoxWithConstraints(
            Modifier.weight(SettingsGrid.List).fillMaxHeight().padding(start = FocusRoomSide, end = FocusRoomSide, top = FocusRoom, bottom = SettingsGrid.PanelBottom),
        ) {
            val col = (maxWidth - gap * 2) / 3
            val tight = narrow || col < NarrowTile
            val rowH = (maxHeight - gap * (rows.size - 1)) / rows.size
            // Every name in one size, the size the set fits in.
            val nameStyle = tileNameStyle(cats.map { it.title } + Tx.s(R.string.settings_hint_search) + Tx.s(R.string.studio_title), col - if (tight) NarrowTileInset else TileNameInset)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                rows.forEach { row ->
                    Row(Modifier.focusRow(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEachIndexed { i, id ->
                            val span = if (id == STUDIO_KEY) 2 else 1
                            val tileMod = Modifier.size(col * span + gap * (span - 1), rowH)
                            if (id == STUDIO_KEY) {
                                SettingsHomeTile(
                                    Tx.s(R.string.studio_title), nameStyle, Glyph.Sparkle, tileMod.takesFocus(routeKey, STUDIO_KEY, target == STUDIO_KEY), shape,
                                    onFocus = { onFocus(STUDIO_KEY, Tx.s(R.string.studio_title), studioSummary(), Tx.s(R.string.studio_blurb), Tx.s(R.string.settings_a_open)) },
                                    onClick = { Studio.show() },
                                    narrow = tight,
                                ) { SettingsTileHint(STUDIO_KEY) }
                            } else if (id == SEARCH_KEY) {
                                SettingsHomeTile(
                                    Tx.s(R.string.settings_hint_search), nameStyle, Glyph.Search, tileMod.takesFocus(routeKey, SEARCH_KEY, target == SEARCH_KEY), shape,
                                    onFocus = { onFocus(SEARCH_KEY, Tx.s(R.string.settings_home_search), "", Tx.s(R.string.settings_home_search_help), Tx.s(R.string.settings_hint_search)) },
                                    onClick = { SettingsSearch.show() },
                                    narrow = tight,
                                ) { SettingsTileHint(SEARCH_KEY) }
                            } else {
                                val c = cats.first { it.id == id }
                                val key = "cat:$id"
                                SettingsHomeTile(
                                    c.title, nameStyle, c.icon, tileMod.takesFocus(routeKey, key, key == target), shape,
                                    onFocus = { onFocus(key, c.title, c.summary, c.blurb, Tx.s(R.string.settings_a_open)) },
                                    onClick = { Nav.go(c.route) },
                                    narrow = tight,
                                ) { SettingsTileHint(id) }
                            }
                        }
                    }
                }
            }
        }
        SettingsPanel {
            PanelSwap(focused) {
                val key = focused
                when {
                    key.startsWith("cat:") -> cats.firstOrNull { "cat:${it.id}" == key }?.let { CategoryPanel(it, tint = accent) }
                    key == STUDIO_KEY -> StudioPanel()
                    else -> SearchPanel()
                }
            }
        }
    }
}

/** The theme and the home layout in use, for Make it yours. */
internal fun studioSummary(look: io.github.zahakj.tandem.data.Look = io.github.zahakj.tandem.data.Store.allSettings.look): String {
    return listOfNotNull(Themes.resolve(look).name, HomeLayouts.firstOrNull { it.first == look.homeLayout }?.second).joinToString(" · ")
}

/** What Make it yours is, beside its tile: the home as it looks now. */
@Composable
private fun StudioPanel() {
    Column(Modifier.fillMaxSize()) {
        StudioAbout(Modifier.weight(1f))
        HintsBelow.Show(ownsA = true) {
            ButtonHint("A", Tx.s(R.string.settings_a_open), Palette.Mint)
            ButtonHint("X", Tx.s(R.string.settings_hint_search), Palette.Accent, glyph = Glyph.Search)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        }
    }
}

/** What [StudioPanel] shows (drawn ahead too: SettingsAhead.kt). */
@Composable
internal fun StudioAbout(modifier: Modifier = Modifier) {
    val look = RestedLook.look
    Column(modifier.fillMaxWidth()) {
        PanelHeader(Glyph.Sparkle, Palette.Accent, Tx.s(R.string.studio_title), studioSummary(look), Palette.readable(Palette.Accent))
        Spacer(Modifier.height(SettingsGrid.PanelGap))
        PanelHelp(Tx.s(R.string.studio_blurb))
        Spacer(Modifier.height(SettingsGrid.PanelGap))
        ThemeMiniature(look, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)))
    }
}

/** A page of Settings: Screens, Sound... (see SettingsCatalog.kt). */
@Composable
fun SettingsPage(id: String) {
    val cat = sharedSettingsCatalog().firstOrNull { it.id == id } ?: return
    val routeKey = cat.route.key
    // While nothing on the page has published a row yet (the first frames, a gallery without a row), the details
    // screen explains the page itself instead of falling back to the idle greeting.
    val summary = Selected.Setting(cat.title, cat.summary, cat.blurb, cat.color, Tx.s(R.string.common_choose))
    SettingsIdle.Publish(summary, cat.route)
    SettingsLayout(
        routeKey, cat.sections,
        sidePanelFallback = { CategoryPanel(cat, inside = true) },
    )
}

/**
 * What's inside a page: its blurb, its main settings with their values, and its groups. [tint] colours it all in one
 * colour (the Settings home's accent) instead of the page's and its rows' own.
 */
@Composable
fun CategoryPanel(c: SettingsCategory, inside: Boolean = false, tint: Color? = null) {
    Column(Modifier.fillMaxSize()) {
        val own = tint?.let { Palette.readable(it) }
        PanelHeader(c.icon, tint ?: c.color, c.title, c.summary, own ?: c.color)
        Spacer(Modifier.height(SettingsGrid.PanelGap))
        PanelHelp(c.blurb)
        Spacer(Modifier.height(SettingsGrid.PanelGap))
        Box(Modifier.fillMaxWidth().weight(1f)) { PanelLines(c.highlights.map { it.label to it.shownValue }, own ?: c.color) }
        // The hints go to the details screen (HintsBelow), the only screen with button hints.
        if (!inside) {
            HintsBelow.Show(ownsA = true) {
                ButtonHint("A", Tx.s(R.string.settings_a_open), Palette.Mint)
                ButtonHint("X", Tx.s(R.string.settings_hint_search), tint ?: Palette.Sky, glyph = Glyph.Search)
                ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
            }
        } else {
            HintsBelow.Show {
                PairHint("L1", "R1", Tx.s(R.string.settings_home_pages), Palette.Lavender)
                ButtonHint("X", Tx.s(R.string.settings_hint_search), Palette.Sky, glyph = Glyph.Search)
                // A subpage goes back to its page.
                if (c.parent != null) ButtonHint("B", SettingsCategories.title(c.parent), Palette.Lavender)
            }
        }
    }
}

@Composable
private fun SearchPanel() {
    Column(Modifier.fillMaxSize()) {
        PanelHeader(Glyph.Search, Palette.Accent, Tx.s(R.string.settings_home_search))
        Spacer(Modifier.height(SettingsGrid.PanelGap))
        ShrinkText(Tx.s(R.string.settings_home_search_help), MaterialTheme.typography.bodyLarge, color = Palette.Text.copy(alpha = 0.88f), maxLines = 8)
        HintsBelow.Show(ownsA = true) {
            ButtonHint("A", Tx.s(R.string.settings_hint_search), Palette.Mint)
            ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
        }
    }
}
