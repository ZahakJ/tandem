package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx

/*
 * Settings search (X anywhere in Settings): a controller keyboard on the left, results on the right as you type.
 * It searches every row of every page and subpage by label, by synonyms the row lists ("nintendo" finds Swap A and B),
 * by its group and page and, last, by its help text; plus the pages, themes, home layouts, and the few settings that
 * live on a screen of their own (the scrape options, the art sources). A result opens its page (a subpage over its
 * page, so Back goes there) and the row pulses so the eye finds it.
 */

object SettingsSearch {
    var open by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    internal var inResults by mutableStateOf(false)

    fun show() {
        FocusMemory.forget(KEYS_ROUTE)
        FocusMemory.forget(RESULTS_ROUTE)
        inResults = false
        open = true
    }

    fun close() { open = false; Nav.focusTick++ }
}

private const val KEYS_ROUTE = "settings-search"
private const val RESULTS_ROUTE = "settings-search:results"

/** One thing search can find, with where it lives and how to get there. */
internal class Hit(
    val key: String,
    val title: String,
    val where: String,
    val value: String,
    val color: Color,
    val icon: Glyph?,
    val help: String?,
    /** Label words weigh most, then synonyms and place, then the help text. */
    val strong: String,
    val words: String,
    val weak: String,
    val go: () -> Unit,
)

/** Things worth suggesting before anything is typed: what people look for most. */
private val Suggested = listOf(
    STUDIO_KEY, "Color & highlight/Accent color", "layout:grid", "Buttons/Swap A and B", "Screens/Swap screens",
    "Music/Music", "Artwork & accounts/Scrape library", "More/Use Tandem as the Home screen",
)

@Composable
fun SettingsSearchOverlay() {
    val open = SettingsSearch.open
    InterceptButtons(open && TextEntry.request == null) { b ->
        when (b) {
            Button.X -> SettingsSearch.query = SettingsSearch.query.dropLast(1)
            Button.R2, Button.SidePanel -> if (!SettingsSearch.inResults) SettingsSearch.query = spaced(SettingsSearch.query)
            else -> Unit
        }
        true
    }
    KeyHold.Deletes(open && TextEntry.request == null)
    // A touch beside it closes it only while nothing is typed.
    OverlayPanel(open, onClose = { SettingsSearch.close() }, onBeside = { if (SettingsSearch.query.isEmpty()) SettingsSearch.close() }) {
        if (!open) return@OverlayPanel
        SearchBody()
    }
}

@Composable
private fun SearchBody() {
    val hits = rememberSettingsHits()
    val query = SettingsSearch.query
    val q = normalize(query)
    // Hits hold text in the language: a change of language makes them again.
    val results = remember(q, hits.size, Lang.revision.intValue) {
        if (q.isEmpty()) Suggested.mapNotNull { s -> hits.firstOrNull { it.key == s || it.key == "cat:$s" } }
        else matchHits(hits, q, 40)
    }
    SearchPanes(query, q, results)
}

/**
 * [settingsHits], made in a scope of its own: every page's rows were built again on each letter typed (the search
 * recomposes for it), tens of milliseconds a key. Now only a change to something they show makes them again, and the
 * search then recomposes with them.
 */
@Composable
internal fun rememberSettingsHits(): List<Hit> {
    val box = remember { HitsBox() }
    SettingsHitsInto(box)
    return box.hits
}

private class HitsBox {
    var hits by mutableStateOf(emptyList<Hit>())
}

@Composable
private fun SettingsHitsInto(box: HitsBox) {
    box.hits = settingsHits()
}

/** Everything settings search can find, with live values. */
@Composable
internal fun settingsHits(): List<Hit> {
    val cats = sharedSettingsCatalog()
    // A subpage holding a row of its own name (Updates) is found once: by that row, which opens the subpage.
    val twins = cats.filter { c -> c.parent != null && c.sections.any { s -> s.rows.any { it.en == c.en } } }.map { it.parent to it.en }.toSet()
    return buildList {
        for (c in cats) {
            // A subpage is found by its row on its page; the six pages by their tiles.
            if (c.parent == null) add(
                Hit(
                    "cat:${c.id}", c.title, Tx.s(R.string.settings_search_where_settings), c.summary, c.color, c.icon, c.blurb,
                    c.title, "${c.blurb} ${englishWords(c.en, c.title)}", "",
                ) { jump(Route.Settings, "cat:${c.id}") },
            )
            // Where a row lives, in two levels at most: its page and its group when that says more, else the page the
            // subpage is on.
            val page = c.parent?.let { Tx.s(R.string.settings_search_where_in, SettingsCategories.title(it), c.title) } ?: c.title
            for (s in c.sections) {
                for (r in s.rows) {
                    if (r.opens && (c.id to r.en) in twins || r.en in SettingsPlan.doors) continue
                    val key = rowKey(s.en, r.en)
                    add(
                        Hit(
                            key, r.label, if (s.en == c.en || s.title == c.title) page else Tx.s(R.string.settings_search_where_in, c.title, s.title), r.shownValue, r.color, r.icon, r.help,
                            // The English label, group and page ([SettingRow.en]) count as synonyms, so English words find
                            // a setting in every language (the search keyboard has Latin letters only).
                            r.label,
                            "${r.keywords} ${s.title} ${c.title} ${englishWords(r.en, r.label)} ${englishWords(s.en, s.title)} ${englishWords(c.en, c.title)}",
                            r.help.orEmpty(),
                        ) {
                            jump(c.route, key)
                            SettingsUi.flash(key)
                        },
                    )
                }
            }
        }
        addAll(elsewhereHits())
        // Make it yours: the Studio itself, then every knob on its parts and its tabs, each opening the Studio on it.
        val studio = Tx.s(R.string.studio_title)
        add(
            Hit(
                STUDIO_KEY, studio, Tx.s(R.string.settings_search_where_settings), studioSummary(), Palette.Accent, Glyph.Sparkle, Tx.s(R.string.studio_blurb),
                studio, "${englishWords("Make it yours", studio)} look feel home layout customize studio theme", Tx.s(R.string.studio_blurb),
            ) { Studio.show() },
        )
        val seen = HashSet<String>()
        // A knob that also has a row on a Settings page (Music, Sound volume) is found once, there.
        val placed = cats.flatMap { c -> c.sections.flatMap { s -> s.rows.map { it.en to it.label } } }.toSet()
        for ((part, rows) in StudioCatalog.parts) {
            val spot = StudioPlan.spot(part)
            val where = when (part) {
                StudioPlan.TUNE -> Tx.s(R.string.tune_title)
                StudioPlan.SHARE -> Tx.s(R.string.studio_tab_share)
                else -> spot?.let { Tx.s(it.name) } ?: continue
            }
            for (r in rows) {
                // A knob shown on two parts (a mirror) is found once, on the first.
                if (!seen.add(r.en) || (r.en to r.label) in placed) continue
                add(
                    Hit(
                        "studio:${r.en}", r.label, Tx.s(R.string.settings_search_where_in, studio, where), r.shownValue, r.color, r.icon, r.help,
                        r.label, "${r.keywords} $where ${englishWords(r.en, r.label)}", r.help.orEmpty(),
                    ) {
                        when (part) {
                            StudioPlan.TUNE -> Studio.show(tab = Studio.Tab.Tune, knob = r.en)
                            StudioPlan.SHARE -> Studio.show(tab = Studio.Tab.Share, knob = r.en)
                            else -> Studio.show(spot = part, knob = r.en)
                        }
                    },
                )
            }
        }
        // Setups: saving one, and each saved one by its name.
        val setups = Tx.s(R.string.settings_search_where_in, studio, Tx.s(R.string.setups_title))
        setupGalleryRow(Setups.NEW_KEY)?.let { r ->
            add(
                Hit(
                    Setups.NEW_KEY, r.label, setups, "", r.color, r.icon, r.help, r.label,
                    "${r.keywords} ${Tx.s(R.string.setups_title)} ${englishWords("Setups", Tx.s(R.string.setups_title))} ${englishWords(r.en, r.label)}", r.help.orEmpty(),
                ) { Studio.show(tab = Studio.Tab.Setups, card = Setups.NEW_KEY) },
            )
        }
        for (s in io.github.zahakj.tandem.data.SetupStore.setups) {
            val key = Setups.key(s)
            add(Hit(key, s.name, setups, Setups.holds(s), Palette.Mint, Glyph.Home, null, s.name, "setup preset", "") {
                Studio.show(tab = Studio.Tab.Setups, card = key)
            })
        }
        // Themes and theme packs: cards on Discover.
        for (t in BuiltInThemes.list) {
            // A built-in theme's English name finds it too.
            val en = if (t.nameRes != 0) englishWords(Tx.en(t.nameRes), t.name) else ""
            add(
                Hit(
                    "theme:${t.id}", t.name, Tx.s(R.string.settings_search_where_in, studio, Tx.s(R.string.look_gallery_themes)), Tx.s(R.string.settings_search_theme), t.accent, Glyph.Theme,
                    t.tagline, t.name, "theme colours $en", t.tagline,
                ) { Studio.show(tab = Studio.Tab.Discover, card = "theme:${t.id}") },
            )
        }
        for (p in ThemePacks.packs) {
            add(Hit("theme:${p.id}", p.name, Tx.s(R.string.settings_search_where_in, studio, Tx.s(R.string.look_gallery_packs)), p.format.label, p.spec.accent, Glyph.Theme, null, p.name, "theme pack cocoon", "") {
                Studio.show(tab = Studio.Tab.Discover, card = "theme:${p.id}")
            })
        }
        // A home layout by its name: the Studio opens with Home layout held on it.
        val layoutWhere = Tx.s(R.string.settings_search_where_in, studio, Tx.s(R.string.studio_part_tiles))
        for ((id, name) in HomeLayouts) {
            add(Hit("layout:$id", name, layoutWhere, Tx.s(R.string.settings_search_layout), Palette.Butter, Glyph.Home, null, name, "home layout $id", "") {
                Studio.show(spot = StudioPlan.START, knob = "Home layout")
            })
        }
    }
}

/** A row's or group's English name ([SettingRow.en]) as extra search words, when it isn't what shows already ([shown]). */
private fun englishWords(en: String, shown: String) = if (en == shown) "" else en

/**
 * [normalize], kept: the hits' texts are the same from one letter typed to the next (a few thousand strings, each an
 * NFD pass and two regexes), so each is worked out once.
 */
private fun normalizeKept(s: String): String {
    NormalizedHits[s]?.let { return it }
    if (NormalizedHits.size > 8192) NormalizedHits.clear()
    return joined(normalize(s)).also { NormalizedHits[s] = it }
}

/**
 * "Wi-Fi" and "wifi" are one word ([normalize] makes the first two), and so are "colour" and "color", also while one
 * is still being typed.
 */
private fun joined(s: String) = (if ("wi f" !in s) s else s.replace(WI_FI, "wif$1"))
    .replace("colou", "colo").replace("favou", "favo").replace("behaviou", "behavio").replace("customis", "customiz").replace("grey", "gray").replace("centre", "center")

private val WI_FI = Regex("\\bwi f(i?)\\b")

private val NormalizedHits = java.util.concurrent.ConcurrentHashMap<String, String>()

/**
 * Hits for the normalized query [q], best first: every word typed must match. A word at the start of the label
 * beats one inside it, which beats a synonym, the group or the page, which beats the help text. Without [help], a
 * word found only in the help text doesn't count: the home search's finds sit above the games, and "poke" found
 * Rescan games there, by the example in its help (Pokemon Red.pdf), over every Pokémon game.
 */
internal fun matchHits(hits: List<Hit>, q: String, limit: Int, help: Boolean = true): List<Hit> {
    val tokens = joined(q).split(" ").filter { it.isNotEmpty() }
    return hits.mapNotNull { h ->
        val strong = normalizeKept(h.strong)
        val words = normalizeKept(h.words)
        val weak = normalizeKept(h.weak)
        var score = 0
        for (t in tokens) {
            score += when {
                strong.startsWith(t) -> 0
                strong.split(" ").any { it.startsWith(t) } -> 1
                strong.contains(t) -> 2
                words.split(" ").any { it.startsWith(t) } -> 3
                help && weak.split(" ").any { it.startsWith(t) } -> 6
                else -> return@mapNotNull null
            }
        }
        h to score
    }.sortedBy { it.second }.map { it.first }.distinctBy { it.key + it.where }.take(limit)
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun SearchPanes(query: String, q: String, results: List<Hit>) {
    LaunchedEffect(results.isEmpty()) { if (results.isEmpty()) SettingsSearch.inResults = false }
    // A new search shows its best hit first: the list would hold on to the row it had at its top, wherever that is now.
    val list = remember(q) { androidx.compose.foundation.lazy.LazyListState() }
    val first = remember { FocusRequester() }
    // Back on the keys, the results wait at the first hit again.
    LaunchedEffect(SettingsSearch.inResults, list) {
        if (!SettingsSearch.inResults) { FocusMemory.forget(RESULTS_ROUTE); list.scrollToItem(0) }
    }
    androidx.activity.compose.BackHandler(enabled = SettingsSearch.inResults) {
        SettingsSearch.inResults = false
        // Before the tick: the results are asked for their target again with it.
        FocusMemory.forget(RESULTS_ROUTE)
        Nav.focusTick++
    }

    val layout = remember(Lang.revision.intValue) { KeyLayout.search(keyTag) }
    val keyTarget = rememberFocusTarget(KEYS_ROUTE, layout.focusKeys)
    val resultKeys = results.map { it.key + "|" + it.where }
    val resultTarget = rememberFocusTarget(RESULTS_ROUTE, resultKeys)
    val alone = ScreenRoles.alone
    val keyHints: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        ButtonHint("X", Tx.s(R.string.menus_keyboard_delete), Palette.Peach)
        ButtonHint("R2", Tx.s(R.string.menus_keyboard_space), Palette.Mint)
        if (results.isNotEmpty()) ButtonHint("◀▶", Tx.s(R.string.settings_search_results), Palette.Sky)
        ButtonHint("B", Tx.s(R.string.common_close), Palette.Lavender)
    }
    val resultHints: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        ButtonHint("A", Tx.s(R.string.settings_search_go), Palette.Mint)
        ButtonHint("B", Tx.s(R.string.settings_search_keys), Palette.Lavender)
    }
    Column(Modifier.fillMaxSize().background(Palette.Card, RoundedCornerShape(26.dp)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Row(Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.width(SearchKeysWidth).fillMaxHeight().onFocusChanged { if (it.hasFocus) SettingsSearch.inResults = false }) {
            Box(Modifier.padding(horizontal = 8.dp).fillMaxWidth().background(Palette.NightDeep, RoundedCornerShape(14.dp)).padding(12.dp)) {
                if (query.isEmpty()) Text(Tx.s(R.string.settings_search_box), style = MaterialTheme.typography.titleLarge, color = Palette.Muted, maxLines = 1)
                else TailText("⌕ $query", Palette.Text)
            }
            SearchKeys(layout, KEYS_ROUTE, keyTarget.takeIf { !SettingsSearch.inResults }, Palette.Sky, query, leaves = results.isNotEmpty()) { SettingsSearch.query = it }
            if (!SettingsSearch.inResults && !alone) KeyHints.Show(open = SettingsSearch.open, hints = keyHints)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text(
                when {
                    q.isEmpty() -> Tx.s(R.string.settings_search_popular)
                    results.size >= 40 -> Tx.p(R.plurals.settings_search_found_more, results.size)
                    else -> Tx.p(R.plurals.settings_search_found, results.size)
                },
                Modifier.padding(start = FocusRoomSide, top = 4.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1,
            )
            if (results.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Pip(64.dp, mood = 2)
                        Spacer(Modifier.height(8.dp))
                        Text(Tx.s(R.string.settings_search_nothing, query.trim()), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(Tx.s(R.string.settings_search_try), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center)
                    }
                }
            } else {
                if (SettingsSearch.inResults) KeepInView(list, resultKeys.indexOf(resultTarget))
                ListScrolling(list, SettingsScrollRoom) { LazyColumn(
                    // From the keys, Right goes to the first hit, not to the one level with the key.
                    Modifier.weight(1f).focusProperties {
                        enter = { d -> if ((d == FocusDirection.Right || d == FocusDirection.Left) && list.layoutInfo.visibleItemsInfo.any { it.index == 0 }) first else FocusRequester.Default }
                    }.focusGroup().fadingEdges(list).onFocusChanged { if (it.hasFocus) SettingsSearch.inResults = true },
                    state = list,
                    contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(results, key = { _, it -> it.key + "|" + it.where }) { i, h ->
                        val k = h.key + "|" + h.where
                        ResultRow(h, (if (i == 0) Modifier.focusRequester(first) else Modifier).takesFocus(RESULTS_ROUTE, k, SettingsSearch.inResults && resultTarget == k)) {
                            SettingsSearch.close()
                            h.go()
                        }
                    }
                } }
                // Only while a result is highlighted: on the keys A types and B closes.
                if (!alone) Row(Modifier.padding(horizontal = FocusRoomSide, vertical = 2.dp).graphicsLayer { alpha = if (SettingsSearch.inResults) 1f else 0f }, horizontalArrangement = Arrangement.spacedBy(12.dp), content = resultHints)
            }
        }
    }
        if (alone) FitHints(Modifier.padding(top = 8.dp), if (SettingsSearch.inResults) resultHints else keyHints)
    }
}

@Composable
private fun ResultRow(h: Hit, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(
        modifier.fillMaxWidth(), glow = h.color, shape = SettingsGrid.RowShape, lifts = false,
        onFocus = { Selection.current = Selected.Setting(h.title, h.value, h.help, h.color, Tx.s(R.string.settings_search_go)) },
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = rowIconInset, end = SettingsGrid.RowEnd, top = SettingsGrid.RowPadding, bottom = SettingsGrid.RowPadding), verticalAlignment = Alignment.CenterVertically) {
            if (h.icon != null) { GlyphChip(h.icon, h.color); Spacer(Modifier.width(SettingsGrid.IconGap)) }
            Column(Modifier.weight(1f)) {
                Text(h.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                ShrinkText(h.where, MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = if (oneNarrow) 2 else 1)
            }
            if (h.value.isNotEmpty() && !oneNarrow) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(0.6f), contentAlignment = Alignment.CenterEnd) { ValuePill(h.value, h.color) }
            }
        }
    }
}

/**
 * Settings that live on a screen of their own, not in a Settings row: what a scrape fetches, the region and language
 * (the Scrape library screen), each art source (its card under Set up sources), and play stats. Search still finds
 * them and takes you there.
 */
/**
 * GIF icons while no tile wears one: the setting is not on any page then (there is nothing it would change), so
 * search finds its name with a line that says how to get one, and A says it again.
 */
private fun gifIconsHit(): List<Hit> {
    if (AnimatedArt.anyTile()) return emptyList()
    val name = Tx.s(R.string.look_grid_animated)
    val how = Tx.s(R.string.look_grid_animated_none)
    return listOf(
        Hit(
            "gif-icons", name, Tx.s(R.string.studio_title), "", Palette.Sky, Glyph.AnimIcon, how,
            name, "gif animated moving webp icons play ${englishWords(Tx.en(R.string.look_grid_animated), name)}", how,
        ) { Toasts.show(how) },
    )
}

private fun elsewhereHits(): List<Hit> {
    val cfg = io.github.zahakj.tandem.data.ScrapeConfig.settings
    val scrape = Tx.s(R.string.settings_search_where_scrape)
    fun open(then: () -> Unit) { jump(SettingsCategories.route("library"), rowKey("Artwork & accounts", "Scrape library")); then() }
    // Each found by its name in the language and in English.
    fun named(@StringRes id: Int) = Tx.s(id).let { it to englishWords(Tx.en(id), it) }
    val (kinds, kindsEn) = named(R.string.settings_search_kinds)
    val (shape, shapeEn) = named(R.string.scrape_shape_title)
    val (style, styleEn) = named(R.string.scrape_style_title)
    val (region, regionEn) = named(R.string.settings_search_region)
    val (language, languageEn) = named(R.string.settings_search_language)
    val (stats, statsEn) = named(R.string.settings_search_stats)
    val (bright, brightEn) = named(R.string.panels_quick_brightness)
    val (wifi, wifiEn) = named(R.string.panels_quick_wifi)
    val (blue, blueEn) = named(R.string.panels_quick_bluetooth)
    val quick = Tx.s(R.string.panels_quick_title)
    return listOf(
        Hit(
            "scrape:kinds", kinds, scrape, Tx.p(R.plurals.settings_search_kinds_value, cfg.kinds.size), Palette.Butter, Glyph.Image,
            Tx.s(R.string.settings_search_kinds_help),
            kinds, "media kinds box logo hero screenshot video scrape $kindsEn", "",
        ) { open { ScrapeUi.open(now = true) } },
        Hit(
            "scrape:shape", shape, scrape, cfg.coverShape.label, Palette.Butter, Glyph.Image,
            Tx.s(R.string.scrape_shape_note),
            shape, "cover shape square tall 1:1 aspect ratio proportions box art scrape $shapeEn", "",
        ) { open { ScrapeUi.open(now = true) } },
        Hit(
            "scrape:style", style, scrape, cfg.coverStyle.label, Palette.Butter, Glyph.Image,
            Tx.s(R.string.scrape_style_note),
            style, "cover style steamgriddb blurred white logo minimal material no logo box art scrape $styleEn", "",
        ) { open { ScrapeUi.open(now = true) } },
        Hit(
            "scrape:region", region, scrape, cfg.regionPref.label, Palette.Butter, Glyph.Sort,
            Tx.s(R.string.settings_search_region_help),
            region, "usa europe japan country scrape $regionEn", "",
        ) { open { ScrapeUi.open(now = true) } },
        Hit(
            "scrape:language", language, scrape, io.github.zahakj.tandem.data.LANGUAGES[cfg.languagePref] ?: cfg.languagePref, Palette.Butter, Glyph.Text,
            Tx.s(R.string.settings_search_language_help),
            language, "translation descriptions scrape $languageEn", "",
        ) { open { ScrapeUi.open(now = true) } },
        Hit(
            "stats", stats, Tx.s(R.string.settings_search_where_stats), "", Palette.Butter, Glyph.Chart,
            Tx.s(R.string.settings_search_stats_help),
            stats, "statistics time history sessions journal month year $statsEn", "",
        ) { JournalUi.show(io.github.zahakj.tandem.data.StatSpan.Year) },
        Hit(
            "quick:brightness", bright, Tx.s(R.string.panels_quick_title), "", Palette.Butter, Glyph.Screens, null,
            bright, "dim dark light screen bright $brightEn", "",
        ) { Panels.toggleQuick() },
        Hit("quick:wifi", wifi, quick, "", Palette.Sky, Glyph.Wifi, null, wifi, "wlan wireless network internet online connect $wifiEn ${Tx.s(R.string.settings_words_wifi)}", "") { RadioPanel.show(RadioPanel.Kind.Wifi) },
        Hit(
            "quick:bluetooth", blue, quick, "", Palette.Lavender, Glyph.Bluetooth, null,
            blue, "wireless controller gamepad headphones pair connect $blueEn", "",
        ) { RadioPanel.show(RadioPanel.Kind.Bluetooth) },
    ) + gifIconsHit() + cfg.sourceOrder.map { s ->
        Hit(
            "source:${s.name}", s.label, Tx.s(R.string.settings_search_where_sources), "", Palette.Butter, Glyph.Key, Tx.s(R.string.settings_search_source_help, s.gives),
            s.label, "scraper source account key token api order internet online ${s.name.lowercase()}", "",
        ) { open { ArtSetup.open(s) } }
    }
}

/** Opens Settings at row [key] of page [id] (a subpage over its page), from anywhere: the way to one setting. */
fun openSetting(id: String, key: String) {
    jump(SettingsCategories.route(id), key)
    SettingsUi.flash(key)
}

/** Opens [route] (from wherever we are) with [key] highlighted; a subpage over its page, with its row highlighted. */
private fun jump(route: Route, key: String) {
    FocusMemory.remember(route.key, key)
    val id = SettingsCategories.idOf(route)
    val parent = id?.let(SettingsCategories::parentOf)?.let(SettingsCategories::route)
    if (id != null && parent != null) SettingsPlan.linkKey(id)?.let { FocusMemory.remember(parent.key, it) }
    // From a subpage, search starts from its page (Back from the result goes there, not to this subpage).
    if (Nav.route != route && SettingsCategories.idOf(Nav.route)?.let(SettingsCategories::parentOf) != null) Nav.back()
    val here = Nav.route
    when {
        here == route -> Nav.focusTick++
        route == Route.Settings -> Nav.toggleSettings()
        parent != null && here == parent -> Nav.goNow(route)
        parent != null && SettingsCategories.idOf(here) != null -> { Nav.replace(parent); Nav.goNow(route) }
        parent != null -> { Nav.goNow(parent); Nav.goNow(route) }
        here == Route.Settings -> Nav.go(route)
        SettingsCategories.idOf(here) != null -> Nav.replace(route)
        else -> Nav.go(route)
    }
}

/** The Show hidden games row on Play & system › Privacy & hidden, where an empty home sends you when every game is hidden. */
const val ShowHiddenKey = "Privacy & hidden/Show hidden games"
